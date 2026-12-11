package com.onemorethink.liquidglass.engine

import android.graphics.RenderEffect
import android.os.Build
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Measured option slot inside a `GlassLens` container (coordinates in DP relative to container). */
data class GlassLensSlot(
    val key: Any,
    val cxDp: Float,
    val cyDp: Float,
    val wDp: Float,
    val hDp: Float,
    val radiusDp: Float? = null, // null = full pill
)

/**
 * Exact 1:1 physics controller for `GlassLens` (`glass-lens.tsx`):
 * - `OPTION_UNITS = 80`, `OPTICS = (80 * 1.35) / 120 = 0.9`
 * - Travel swell: width `+12%`, height `+35%`
 * - `HOLD = 100ms` bud-out on pressing another option; quick tap slides via `SPRINGS.slide`
 * - Drag tracks pointer via `SPRINGS.drag` (`omega: 40, zeta: 0.999`)
 * - Arrival within 6% triggers brief `GLOW_BRIEF` soft light
 */
@Stable
class GlassLensState {
    companion object {
        const val OPTION_UNITS = 80f
        const val OPTICS = (OPTION_UNITS * 1.35f) / 120f // 0.9f
        const val TRAVEL_W = 0.12f
        const val TRAVEL_H = 0.35f
        const val HOLD_MS = 100L
        const val GRACE_MS = 80L
    }

    internal val mx = Spring()
    internal val my = Spring()
    internal val mw = Spring()
    internal val mh = Spring()
    internal val mr = Spring()
    internal val press = Spring()
    internal val bud = Spring(1f, 0f)
    internal val glow = Spring()
    internal val glowSpread = Spring()
    internal var glowHold = 0f

    internal var initialized = false
    internal var active = false
    internal var wasTraveling = false
    internal var pressed = false
    internal var apart = false
    internal var leaving = false
    internal var dragXDp: Float? = null
    internal var dragYDp: Float? = null

    var isMoving by mutableStateOf(false)
        internal set
    var isTraveling by mutableStateOf(false)
        internal set
    var frameTick by mutableLongStateOf(0L)
        internal set

    fun snapTo(slot: GlassLensSlot) {
        mx.snap(slot.cxDp)
        my.snap(slot.cyDp)
        mw.snap(slot.wDp)
        mh.snap(slot.hDp)
        mr.snap(slot.radiusDp ?: (min(slot.wDp, slot.hDp) / 2f))
        initialized = true
    }

    fun startIfNeeded(slot: GlassLensSlot) {
        if (!initialized) snapTo(slot)
        active = true
        isMoving = true
        frameTick++
    }

    fun fireArrivalLight() {
        val brief = GlassGlow.brief(GlassGlow.Default)
        glowSpread.snap(0f)
        glowHold = brief.hold
        frameTick++
    }
}

@Composable
fun rememberGlassLensState(): GlassLensState = remember { GlassLensState() }

/**
 * Travelling clear magnifying lens (`GlassLens` in `glass-lens.tsx`).
 * Captures [trackContent] into a GPU `GraphicsLayer` (`uBack`) so the lens bends and magnifies
 * every option it passes over at 120fps, while [selectedOverlayContent] renders crisp selected
 * labels clipped inside the resting frosted pill.
 */
@Composable
fun GlassLensContainer(
    slots: List<GlassLensSlot>,
    selectedKey: Any?,
    onSelect: (Any) -> Unit,
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
    highlightColor: Color = Color.White,
    surfaceColor: Color = LocalGlassSurfaceColor.current,
    state: GlassLensState = rememberGlassLensState(),
    trackContent: @Composable BoxScope.() -> Unit,
    selectedOverlayContent: (@Composable BoxScope.() -> Unit)? = null,
) {
    val density = LocalDensity.current.density
    val trackLayer = rememberGraphicsLayer()
    val lensLayer = rememberGraphicsLayer()
    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) GlassEngineShader.create() else null
    }

    val targetSlot = remember(slots, selectedKey) { slots.firstOrNull { it.key == selectedKey } }
    var lastSelectedKey by remember { mutableStateOf(selectedKey) }

    // Detect selection change -> wake lens to travel!
    LaunchedEffect(selectedKey, targetSlot) {
        if (targetSlot == null) return@LaunchedEffect
        if (!state.initialized) {
            state.snapTo(targetSlot)
            lastSelectedKey = selectedKey
        } else if (selectedKey != lastSelectedKey) {
            state.apart = false
            state.leaving = false
            state.bud.snap(1f)
            state.active = true
            state.isMoving = true
            lastSelectedKey = selectedKey
            state.frameTick++
        }
    }

    // Physics loop (runs only while active)
    LaunchedEffect(state.active, targetSlot, vertical, slots) {
        if (!state.active || targetSlot == null) return@LaunchedEffect
        var lastNanos = 0L
        while (state.active) {
            withFrameNanos { now ->
                val dt = if (lastNanos == 0L) 1f / 60f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = now

                val dragging = state.dragXDp != null || state.dragYDp != null
                val goal = when {
                    dragging && slots.isNotEmpty() -> {
                        val px = state.dragXDp ?: state.mx.x
                        val py = state.dragYDp ?: state.my.x
                        val near = nearestSlot(px, py, slots, vertical) ?: targetSlot
                        if (vertical) {
                            val minY = slots.minOf { it.cyDp }
                            val maxY = slots.maxOf { it.cyDp }
                            near.copy(cxDp = near.cxDp, cyDp = clamp(py, minY, maxY))
                        } else {
                            val minX = slots.minOf { it.cxDp }
                            val maxX = slots.maxOf { it.cxDp }
                            near.copy(cxDp = clamp(px, minX, maxX), cyDp = near.cyDp)
                        }
                    }
                    state.apart -> GlassLensSlot(
                        key = targetSlot.key,
                        cxDp = state.mx.x,
                        cyDp = state.my.x,
                        wDp = state.mw.x,
                        hDp = state.mh.x,
                        radiusDp = targetSlot.radiusDp,
                    )
                    else -> targetSlot
                }

                val spring = if (dragging) GlassSprings.Drag else GlassSprings.Slide
                val a = stepSpring(state.mx, goal.cxDp, spring, dt)
                val b = stepSpring(state.my, goal.cyDp, spring, dt)
                val c = stepSpring(state.mw, goal.wDp, spring, dt)
                val d = stepSpring(state.mh, goal.hDp, spring, dt)
                val f = goal.radiusDp != null && stepSpring(state.mr, goal.radiusDp, spring, dt)

                val axisSpan = if (vertical) targetSlot.hDp else targetSlot.wDp
                val traveling = !dragging && hypot(state.mx.x - goal.cxDp, state.my.x - goal.cyDp) > axisSpan * 0.06f
                if (state.wasTraveling && !traveling && !state.pressed && !state.apart && !state.leaving) {
                    state.fireArrivalLight()
                }
                state.wasTraveling = traveling

                val open = state.pressed || traveling || state.apart
                state.isTraveling = open && !state.leaving
                val e = stepSpring(state.press, if (open) 1f else 0f, GlassSprings.Press, dt)
                val g = stepSpring(state.bud, if (state.leaving) 0f else 1f, GlassSprings.Press, dt)

                // Arrival glow brief flash
                val brief = GlassGlow.brief(GlassGlow.Default)
                val gHolding = state.glowHold > 0f
                state.glowHold = max(0f, state.glowHold - dt)
                val mg = stepSpring(
                    state.glow,
                    if (gHolding) brief.select else 0f,
                    SpringSpec(if (gHolding) brief.riseSpeed else brief.fadeSpeed, 1f),
                    dt,
                )
                val ms = stepSpring(
                    state.glowSpread,
                    if (gHolding || state.glow.x > 0.004f) 1f else 0f,
                    SpringSpec(brief.spreadSpeed, 1f),
                    dt,
                )

                state.frameTick++

                if (state.leaving && state.bud.x < 0.02f) {
                    state.active = false
                    state.isMoving = false
                    state.isTraveling = false
                    state.apart = false
                    state.leaving = false
                    state.press.snap(0f)
                    state.bud.snap(1f)
                    state.snapTo(targetSlot)
                    return@withFrameNanos
                }

                val moving = a || b || c || d || e || f || g || mg || gHolding || (ms && state.glow.x > 0.004f)
                if (!moving && !state.pressed && !state.apart && state.glow.x <= 0.004f) {
                    state.active = false
                    state.isMoving = false
                    state.isTraveling = false
                    state.snapTo(targetSlot)
                }
            }
        }
    }

    val hlRgb = highlightColor.toRgb()
    val surfRgb = surfaceColor.toRgb()

    Box(
        modifier = modifier
            .pointerInput(slots, selectedKey, vertical) {
                if (slots.isEmpty()) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val downX = down.position.x / density
                    val downY = down.position.y / density
                    val hit = nearestSlot(downX, downY, slots, vertical) ?: return@awaitEachGesture
                    val onSelected = hit.key == selectedKey
                    var dragged = false
                    val downTime = System.currentTimeMillis()
                    var budShown = false

                    if (onSelected) {
                        state.pressed = true
                        state.apart = false
                        state.leaving = false
                        state.bud.snap(1f)
                        state.startIfNeeded(hit)
                    }

                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val ch = ev.changes.firstOrNull { it.id == down.id }
                        if (ch == null || !ch.pressed) {
                            val upX = (ch?.position?.x ?: down.position.x) / density
                            val upY = (ch?.position?.y ?: down.position.y) / density
                            state.pressed = false
                            state.dragXDp = null
                            state.dragYDp = null
                            if (dragged) {
                                val chosen = nearestSlot(upX, upY, slots, vertical)
                                if (chosen != null) {
                                    state.apart = false
                                    onSelect(chosen.key)
                                }
                            } else if (!onSelected) {
                                if (budShown) {
                                    state.apart = false
                                    onSelect(hit.key)
                                }
                            }
                            state.frameTick++
                            break
                        }

                        val curX = ch.position.x / density
                        val curY = ch.position.y / density
                        val movedDist = hypot(curX - downX, curY - downY)

                        if (!onSelected && !budShown && (movedDist >= 4f || System.currentTimeMillis() - downTime >= GlassLensState.HOLD_MS)) {
                            budShown = true
                            state.pressed = true
                            state.apart = true
                            state.leaving = false
                            state.snapTo(hit)
                            state.bud.snap(0f)
                            state.active = true
                            state.isMoving = true
                            state.frameTick++
                        }

                        if (movedDist >= 4f) {
                            dragged = true
                            state.pressed = true
                            state.apart = false
                            state.active = true
                            state.isMoving = true
                            state.dragXDp = curX
                            state.dragYDp = curY
                            state.frameTick++
                        }
                    }
                }
            }
            .drawWithContent {
                // Record the track + unselected options into trackLayer
                trackLayer.record {
                    this@drawWithContent.drawContent()
                }
                drawLayer(trackLayer)

                // Touch frameTick for live redraws while lens is moving
                @Suppress("UNUSED_VARIABLE")
                val tick = state.frameTick
                val target = targetSlot ?: return@drawWithContent

                // Always draw active AGSL glass lens when moving, OR flat highlight pill at rest
                val s = clamp(state.bud.x, 0f, 1.15f)
                if (!state.active || s < 0.02f) return@drawWithContent

                val p = clamp(state.press.x, -0.12f, 1.15f)
                val pc = clamp(state.press.x)
                val frost = 1f - pc

                val padX = 16f
                val tall = max(target.hDp, state.mh.x)
                val padTop = ceil(tall * 0.3f + 6f)
                val padBottom = ceil(tall * 1.1f + 8f)

                val wDp = size.width / density
                val hDp = size.height / density
                val unit = max((state.mh.x / GlassLensState.OPTION_UNITS) * s, 0.05f)
                val swell = 1f + GlassLensState.TRAVEL_H * p
                val hx = (state.mw.x / 2f) * (1f + GlassLensState.TRAVEL_W * p) * s
                val hy = (state.mh.x / 2f) * swell * s
                val bevel = lerp(GlassLensState.OPTION_UNITS * 0.42f, 62f * GlassLensState.OPTICS, pc)
                val pill = target.radiusDp == null
                val radius = if (pill) 999f else min(state.mr.x * swell * s, min(hx, hy))

                val glowSpec = if (state.glow.x > 0.004f) {
                    val b = GlassGlow.brief(GlassGlow.Default)
                    val far = clamp(state.glowSpread.x)
                    GlassGlowSpec(
                        x = 0f,
                        y = 0f,
                        r = state.mh.x * (b.selectReach + b.selectSpread * far),
                        amount = max(0f, state.glow.x) * b.amount,
                    )
                } else {
                    null
                }

                val spec = GlassLensSpec(
                    canvasWidthDp = wDp + 2f * padX,
                    canvasHeightDp = hDp + padTop + padBottom,
                    unitDp = unit,
                    cxDp = padX + state.mx.x,
                    cyDp = padTop + state.my.x,
                    hxDp = hx,
                    hyDp = hy,
                    radiusDp = radius,
                    bevel = if (pill) bevel else min(bevel, (radius / unit) * 1.2f),
                    band = if (pill) null else bevel * 0.35f,
                    shadow = 0.12f * lerp(0.55f, 1f, pc),
                    shadowSoftness = 34f * GlassLensState.OPTICS * lerp(0.6f, 1f, pc),
                    shadowOffset = 22f * GlassLensState.OPTICS * lerp(0.5f, 1f, pc),
                    strength = max(pc, 1e-4f),
                    color = hlRgb,
                    surface = surfRgb,
                    edgeClear = 0f,
                    textured = true,
                    refract = lerp(6f, 37f, pc) * GlassLensState.OPTICS * lerp(0.06f, 1f, pc),
                    magnify = 0.12f * pc,
                    dispersion = 0.12f * pc,
                    blurCenter = lerp(0.35f, 4f, frost),
                    blurEdge = lerp(2.2f, 4f, frost),
                    frost = frost,
                    mirrorHeightDp = tall,
                    glow = glowSpec,
                )

                val devW = max(2, (spec.canvasWidthDp * density).roundToInt())
                val devH = max(2, (spec.canvasHeightDp * density).roundToInt())
                val padXPx = padX * density
                val padTopPx = padTop * density

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null) {
                    GlassEngineShader.bindUniforms(shader, spec, density)
                    lensLayer.renderEffect = RenderEffect
                        .createRuntimeShaderEffect(shader, "uBack")
                        .asComposeRenderEffect()
                    lensLayer.record(size = IntSize(devW, devH)) {
                        drawRect(color = surfaceColor)
                        translate(left = padXPx, top = padTopPx) {
                            drawLayer(trackLayer)
                        }
                    }
                    translate(left = -padXPx, top = -padTopPx) {
                        drawLayer(lensLayer)
                    }
                } else {
                    // Fallback clear/frosted lens on API < 33
                    val rPx = min(radius * density, min(hx * density, hy * density))
                    drawRoundRect(
                        color = highlightColor.copy(alpha = lerp(0.28f, 0.96f, frost)),
                        topLeft = Offset((state.mx.x - hx) * density, (state.my.x - hy) * density),
                        size = Size(hx * 2f * density, hy * 2f * density),
                        cornerRadius = CornerRadius(rPx, rPx),
                    )
                }
            },
    ) {
        trackContent()
        if (selectedOverlayContent != null && state.active) {
            val pc = clamp(state.press.x)
            val frost = 1f - pc
            if (frost > 0.02f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .drawWithContent {
                            val s = clamp(state.bud.x, 0f, 1.15f)
                            val p = clamp(state.press.x, -0.12f, 1.15f)
                            val hx = (state.mw.x / 2f) * (1f + GlassLensState.TRAVEL_W * p) * s * density
                            val hy = (state.mh.x / 2f) * (1f + GlassLensState.TRAVEL_H * p) * s * density
                            val cx = state.mx.x * density
                            val cy = state.my.x * density
                            val r = min(hx, hy)
                            val clip = Path().apply {
                                addRoundRect(
                                    RoundRect(
                                        rect = Rect(cx - hx, cy - hy, cx + hx, cy + hy),
                                        cornerRadius = CornerRadius(r, r),
                                    ),
                                )
                            }
                            clipPath(clip) {
                                this@drawWithContent.drawContent()
                            }
                        }
                        .alpha(frost),
                ) {
                    selectedOverlayContent()
                }
            }
        }
    }
}

private fun nearestSlot(xDp: Float, yDp: Float, slots: List<GlassLensSlot>, vertical: Boolean): GlassLensSlot? {
    var best: GlassLensSlot? = null
    var bestDist = Float.POSITIVE_INFINITY
    for (s in slots) {
        val d = if (vertical) {
            abs(s.cyDp - yDp) + max(0f, abs(s.cxDp - xDp) - s.wDp / 2f) * 4f
        } else {
            abs(s.cxDp - xDp) + abs(s.cyDp - yDp) * 4f
        }
        if (d < bestDist) {
            bestDist = d
            best = s
        }
    }
    return best
}
