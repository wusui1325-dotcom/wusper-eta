package com.onemorethink.liquidglass.engine

import android.graphics.RenderEffect
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.channels.Channel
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
 * - Arrival within 6% triggers subtle `GLOW_BRIEF` soft light
 *
 * Uses a conflated `Channel<Unit>` so pointer/arrival wakeups NEVER cancel or restart the
 * animation coroutine mid-flight.
 */
@Stable
class GlassLensState {
    companion object {
        const val OPTION_UNITS = 80f
        const val OPTICS = (OPTION_UNITS * 1.35f) / 120f // 0.9f
        const val TRAVEL_W = 0.12f
        const val TRAVEL_H = 0.35f
        const val HOLD_MS = 100L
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
    internal var wasTraveling = false
    internal var pressed = false
    internal var apart = false
    internal var leaving = false
    internal var dragXDp: Float? = null
    internal var dragYDp: Float? = null

    var active by mutableStateOf(false)
        internal set
    var isMoving by mutableStateOf(false)
        internal set
    var isTraveling by mutableStateOf(false)
        internal set
    var frameTick by mutableLongStateOf(0L)
        internal set

    internal val wakeChannel = Channel<Unit>(Channel.CONFLATED)

    fun wake() {
        wakeChannel.trySend(Unit)
    }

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
        wake()
    }

    fun fireArrivalLight() {
        val brief = GlassGlow.brief(GlassGlow.Default)
        glowSpread.snap(0f)
        glowHold = brief.hold
    }
}

@Composable
fun rememberGlassLensState(): GlassLensState = remember { GlassLensState() }

/**
 * Travelling clear magnifying lens (`GlassLens` in `glass-lens.tsx`).
 * Strictly 3-layered so the frosted pill NEVER hides selected text and the swollen `+35%` lens is
 * NEVER clipped by the track pill:
 * 1. Bottom: [trackContent] (drawn directly at rest; recorded into `trackLayer` ONLY while travelling!)
 * 2. Middle: Unclipped AGSL `lensLayer` refracting & magnifying `trackLayer`
 * 3. Top: [selectedOverlayContent] drawn ABOVE the lens, clipped strictly to the lens pill with `alpha = frost`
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
    val safeDensity = LocalDensity.current
    val density = safeDensity.density
    val backdrop = LocalGlassBackdrop.current
    val haptics = rememberGlassHaptics()
    val trackLayer = rememberGraphicsLayer()
    val lensLayer = rememberGraphicsLayer()
    val shaderHolder = remember {
        object {
            var value: android.graphics.RuntimeShader? = null
            var tried: Boolean = false
        }
    }
    val originHolder = remember {
        object {
            var offset: Offset = Offset.Zero
        }
    }
    val clipPathObj = remember { Path() }
    val trackReadyHolder = remember { object { var ready = false } }

    DisposableEffect(trackLayer) {
        onDispose {
            trackReadyHolder.ready = false
        }
    }

    val currentSlots by rememberUpdatedState(slots)
    val currentSelectedKey by rememberUpdatedState(selectedKey)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentVertical by rememberUpdatedState(vertical)

    val targetSlot = remember(slots, selectedKey) { slots.firstOrNull { it.key == selectedKey } }
    val currentTargetSlot by rememberUpdatedState(targetSlot)
    val lastKeyHolder = remember { object { var value: Any? = selectedKey } }

    // Detect selection change -> wake lens to travel smoothly without restarting the physics loop!
    LaunchedEffect(selectedKey, targetSlot != null) {
        val t = currentTargetSlot ?: return@LaunchedEffect
        if (!state.initialized) {
            state.snapTo(t)
            lastKeyHolder.value = selectedKey
        } else if (selectedKey != lastKeyHolder.value) {
            state.apart = false
            state.leaving = false
            state.bud.snap(1f)
            state.active = true
            state.isMoving = true
            lastKeyHolder.value = selectedKey
            state.wake()
        }
    }

    // Single never-restarting physics loop — sleeps at 0% CPU on wakeChannel.receive() when idle!
    LaunchedEffect(state) {
        while (true) {
            if (!state.active) {
                state.wakeChannel.receive()
            }
            if (!state.active) continue
            var lastNanos = 0L
            while (state.active) {
                var keepRunning = true
                withFrameNanos { now ->
                    val dt = if (lastNanos == 0L) 1f / 60f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    lastNanos = now

                    val curSlots = currentSlots
                    val target = currentTargetSlot ?: curSlots.firstOrNull { it.key == currentSelectedKey }
                    if (target == null) {
                        state.active = false
                        state.isMoving = false
                        state.isTraveling = false
                        keepRunning = false
                        return@withFrameNanos
                    }
                    if (!state.initialized) {
                        state.snapTo(target)
                    }

                    val isVert = currentVertical
                    val dragging = state.dragXDp != null || state.dragYDp != null
                    val goal = when {
                        dragging && curSlots.isNotEmpty() -> {
                            val px = state.dragXDp ?: state.mx.x
                            val py = state.dragYDp ?: state.my.x
                            val near = nearestSlot(px, py, curSlots, isVert) ?: target
                            if (isVert) {
                                val minY = curSlots.minOf { it.cyDp }
                                val maxY = curSlots.maxOf { it.cyDp }
                                near.copy(cxDp = near.cxDp, cyDp = clamp(py, minY, maxY))
                            } else {
                                val minX = curSlots.minOf { it.cxDp }
                                val maxX = curSlots.maxOf { it.cxDp }
                                near.copy(cxDp = clamp(px, minX, maxX), cyDp = near.cyDp)
                            }
                        }
                        state.apart -> GlassLensSlot(
                            key = target.key,
                            cxDp = state.mx.x,
                            cyDp = state.my.x,
                            wDp = state.mw.x,
                            hDp = state.mh.x,
                            radiusDp = target.radiusDp,
                        )
                        else -> target
                    }

                    val spring = if (dragging) GlassSprings.Drag else GlassSprings.Slide
                    val a = stepSpring(state.mx, goal.cxDp, spring, dt)
                    val b = stepSpring(state.my, goal.cyDp, spring, dt)
                    val c = stepSpring(state.mw, goal.wDp, spring, dt)
                    val d = stepSpring(state.mh, goal.hDp, spring, dt)
                    val f = goal.radiusDp != null && stepSpring(state.mr, goal.radiusDp, spring, dt)

                    val axisSpan = max(if (isVert) target.hDp else target.wDp, 1f)
                    val traveling = !dragging && hypot(state.mx.x - goal.cxDp, state.my.x - goal.cyDp) > axisSpan * 0.06f
                    if (state.wasTraveling && !traveling && !state.pressed && !state.apart && !state.leaving) {
                        state.fireArrivalLight()
                    }
                    state.wasTraveling = traveling

                    val open = state.pressed || traveling || state.apart
                    state.isTraveling = open && !state.leaving
                    val e = stepSpring(state.press, if (open) 1f else 0f, GlassSprings.Press, dt)
                    val g = stepSpring(state.bud, if (state.leaving) 0f else 1f, GlassSprings.Press, dt)

                    // Subtle arrival glow brief flash (toned so labels stay crisp)
                    val brief = GlassGlow.brief(GlassGlow.Default)
                    val gHolding = state.glowHold > 0f
                    state.glowHold = max(0f, state.glowHold - dt)
                    val mg = stepSpring(
                        state.glow,
                        if (gHolding) brief.select * 0.55f else 0f,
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
                        state.glow.snap(0f)
                        state.snapTo(target)
                        keepRunning = false
                    } else {
                        val moving = a || b || c || d || e || f || g || mg || gHolding || (ms && state.glow.x > 0.004f)
                        if (!moving && !state.pressed && !state.apart && state.glow.x <= 0.004f) {
                            state.active = false
                            state.isMoving = false
                            state.isTraveling = false
                            state.press.snap(0f)
                            state.glow.snap(0f)
                            state.snapTo(target)
                            keepRunning = false
                        }
                    }
                }
                if (!keepRunning) break
            }
        }
    }

    val hlRgb = highlightColor.toRgb()
    val surfRgb = surfaceColor.toRgb()

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                if (coords.isAttached) originHolder.offset = coords.positionInRoot()
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val curSlots = currentSlots
                    if (curSlots.isEmpty()) return@awaitEachGesture
                    val isVert = currentVertical
                    val selKey = currentSelectedKey
                    val downX = down.position.x / density
                    val downY = down.position.y / density
                    val hit = nearestSlot(downX, downY, curSlots, isVert) ?: return@awaitEachGesture
                    val onSelected = hit.key == selKey
                    var dragged = false
                    val downTime = System.currentTimeMillis()
                    var budShown = false
                    var lastScrubKey: Any? = hit.key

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
                            val latestSlots = currentSlots
                            if (dragged) {
                                val chosen = nearestSlot(upX, upY, latestSlots, isVert)
                                if (chosen != null) {
                                    state.apart = false
                                    state.leaving = false
                                    if (chosen.key != currentSelectedKey && chosen.key != lastScrubKey) {
                                        haptics.fire(GlassHapticKind.Tick)
                                    }
                                    currentOnSelect(chosen.key)
                                }
                            } else if (!onSelected) {
                                state.apart = false
                                state.leaving = false
                                haptics.fire(GlassHapticKind.Tick)
                                currentOnSelect(hit.key)
                            }
                            state.wake()
                            break
                        }

                        val curX = ch.position.x / density
                        val curY = ch.position.y / density
                        val movedAxis = if (isVert) abs(curY - downY) else abs(curX - downX)
                        val movedDist = hypot(curX - downX, curY - downY)

                        if (!onSelected && !budShown && (movedDist >= 4f || System.currentTimeMillis() - downTime >= GlassLensState.HOLD_MS)) {
                            budShown = true
                            state.pressed = true
                            state.apart = true
                            state.leaving = false
                            state.snapTo(hit)
                            state.bud.snap(0f)
                            state.press.snap(1f)
                            state.active = true
                            state.isMoving = true
                            state.wake()
                        }

                        if (movedAxis >= 3.5f || dragged) {
                            ch.consume()
                            dragged = true
                            state.pressed = true
                            state.apart = false
                            state.leaving = false
                            if (!state.initialized) state.snapTo(hit)
                            state.active = true
                            state.isMoving = true
                            state.dragXDp = curX
                            state.dragYDp = curY
                            val overSlot = nearestSlot(curX, curY, currentSlots, isVert)
                            if (overSlot != null && overSlot.key != lastScrubKey) {
                                lastScrubKey = overSlot.key
                                haptics.fire(GlassHapticKind.Tick)
                            }
                            state.wake()
                        }
                    }
                }
            },
    ) {
        // Layer 1: Track pill + option labels. Direct draw when idle; recorded into `trackLayer` ONLY while active!
        Box(
            modifier = Modifier.drawWithContent {
                if (state.active && size.width >= 1f && size.height >= 1f && !trackLayer.isReleased) {
                    if (recordContentSafe(trackLayer, size.width.roundToInt(), size.height.roundToInt())) {
                        trackReadyHolder.ready = true
                        drawLayer(trackLayer)
                    } else {
                        this@drawWithContent.drawContent()
                    }
                } else {
                    this@drawWithContent.drawContent()
                }
            },
            content = trackContent,
        )

        // Layer 2: Unclipped AGSL magnifying glass lens drawn ABOVE Layer 1
        if (state.active) {
            Canvas(modifier = Modifier.matchParentSize()) {
                @Suppress("UNUSED_VARIABLE")
                val tick = state.frameTick
                val target = currentTargetSlot ?: return@Canvas
                if (state.mw.x < 4f || state.mh.x < 4f) return@Canvas
                val s = clamp(state.bud.x, 0f, 1.15f)
                if (s < 0.02f) return@Canvas

                val p = clamp(state.press.x, -0.12f, 1.15f)
                val pc = clamp(state.press.x)
                val frost = 1f - pc

                val padX = 18f
                val tall = max(target.hDp, state.mh.x)
                val padTop = ceil(tall * 0.35f + 8f)
                val padBottom = ceil(tall * 1.1f + 10f)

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
                    mirrorHeightDp = 0f,
                    glow = glowSpec,
                )

                val devW = (spec.canvasWidthDp * density).roundToInt().coerceIn(2, 4096)
                val devH = (spec.canvasHeightDp * density).roundToInt().coerceIn(2, 4096)
                val padXPx = padX * density
                val padTopPx = padTop * density

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !shaderHolder.tried) {
                    shaderHolder.tried = true
                    shaderHolder.value = runCatching { GlassEngineShader.acquire() }.getOrNull()
                }
                val shader = shaderHolder.value
                val hasBackdrop = backdrop != null && backdrop.hasContent && !backdrop.layer.isReleased &&
                    backdrop.layer !== lensLayer && backdrop.layer !== trackLayer

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null && !lensLayer.isReleased && trackReadyHolder.ready && !trackLayer.isReleased) {
                    GlassEngineShader.bindUniforms(shader, spec, density)
                    lensLayer.renderEffect = RenderEffect
                        .createRuntimeShaderEffect(shader, "uBack")
                        .asComposeRenderEffect()
                    val ok = recordLayerSafe(lensLayer, devW, devH) {
                        drawRect(color = surfaceColor)
                        if (hasBackdrop) {
                            val relX = originHolder.offset.x - backdrop!!.originInRoot.x - padXPx
                            val relY = originHolder.offset.y - backdrop!!.originInRoot.y - padTopPx
                            translate(left = -relX, top = -relY) {
                                drawLayer(backdrop!!.layer)
                            }
                        }
                        translate(left = padXPx, top = padTopPx) {
                            drawLayer(trackLayer)
                        }
                    }
                    if (ok) {
                        translate(left = -padXPx, top = -padTopPx) {
                            drawLayer(lensLayer)
                        }
                    } else {
                        val rPx = min(radius * density, min(hx * density, hy * density))
                        drawRoundRect(
                            color = highlightColor.copy(alpha = lerp(0.28f, 0.96f, frost)),
                            topLeft = Offset((state.mx.x - hx) * density, (state.my.x - hy) * density),
                            size = Size(hx * 2f * density, hy * 2f * density),
                            cornerRadius = CornerRadius(rPx, rPx),
                        )
                    }
                } else {
                    val rPx = min(radius * density, min(hx * density, hy * density))
                    drawRoundRect(
                        color = highlightColor.copy(alpha = lerp(0.28f, 0.96f, frost)),
                        topLeft = Offset((state.mx.x - hx) * density, (state.my.x - hy) * density),
                        size = Size(hx * 2f * density, hy * 2f * density),
                        cornerRadius = CornerRadius(rPx, rPx),
                    )
                }
            }
        }

        // Layer 3: Crisp selected-color labels ALWAYS rendered ABOVE the lens while active,
        // clipped cleanly to the moving lens pill with draw-phase `alpha = frost` (never hidden by white pill!)
        if (selectedOverlayContent != null && state.active) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        @Suppress("UNUSED_VARIABLE")
                        val t1 = state.frameTick
                        alpha = 1f - clamp(state.press.x)
                    }
                    .drawWithContent {
                        @Suppress("UNUSED_VARIABLE")
                        val t2 = state.frameTick
                        val frost = 1f - clamp(state.press.x)
                        if (frost <= 0.01f || state.mw.x < 4f || state.mh.x < 4f) return@drawWithContent
                        val s = clamp(state.bud.x, 0f, 1.15f)
                        val p = clamp(state.press.x, -0.12f, 1.15f)
                        val hx = (state.mw.x / 2f) * (1f + GlassLensState.TRAVEL_W * p) * s * density
                        val hy = (state.mh.x / 2f) * (1f + GlassLensState.TRAVEL_H * p) * s * density
                        val cx = state.mx.x * density
                        val cy = state.my.x * density
                        val r = min(hx, hy)
                        clipPathObj.rewind()
                        clipPathObj.addRoundRect(
                            RoundRect(
                                rect = Rect(cx - hx, cy - hy, cx + hx, cy + hy),
                                cornerRadius = CornerRadius(r, r),
                            ),
                        )
                        clipPath(clipPathObj) {
                            this@drawWithContent.drawContent()
                        }
                    },
                content = selectedOverlayContent,
            )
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
