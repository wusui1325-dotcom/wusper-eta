package com.onemorethink.liquidglass.components

import android.graphics.RenderEffect
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.engine.GlassEngineShader
import com.onemorethink.liquidglass.engine.GlassGlow
import com.onemorethink.liquidglass.engine.GlassGlowSpec
import com.onemorethink.liquidglass.engine.GlassLensSpec
import com.onemorethink.liquidglass.engine.GlassSprings
import com.onemorethink.liquidglass.engine.LocalGlassBackdrop
import com.onemorethink.liquidglass.engine.LocalGlassIsDark
import com.onemorethink.liquidglass.engine.LocalGlassSurfaceColor
import com.onemorethink.liquidglass.engine.Rgb
import com.onemorethink.liquidglass.engine.Spring
import com.onemorethink.liquidglass.engine.SpringSpec
import com.onemorethink.liquidglass.engine.clamp
import com.onemorethink.liquidglass.engine.lerp
import com.onemorethink.liquidglass.engine.mixRgb
import com.onemorethink.liquidglass.engine.smooth
import com.onemorethink.liquidglass.engine.stepSpring
import com.onemorethink.liquidglass.engine.toRgb
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class GlassSlideState {
    Idle,
    Pending,
    Success,
}

enum class GlassSlideSize(
    val trackHeightDp: Dp,
    val thumbSizeDp: Dp,
    val fontSize: TextUnit,
    val iconSizeDp: Dp,
) {
    Sm(40.dp, 32.dp, 13.sp, 16.dp),
    Md(48.dp, 40.dp, 14.sp, 18.dp),
    Lg(56.dp, 48.dp, 15.sp, 20.dp),
    Xl(96.dp, 88.dp, 20.sp, 32.dp),
}

/**
 * Verb: **Drag** — 1:1 port of `glass-slide-to-confirm.tsx`.
 * Features every exact detail from the kit:
 * - Idle periodic nudge (`HINT_EVERY = 4200ms`, `x.v = 8 * d`)
 * - 2-second sweeping label shimmer refracted through the thumb glass
 * - Drag + flick velocity (`0.6 dp/ms` over `80ms`) + start wall give + end rubber overflow
 * - Velocity stretch (`STRETCH_W = 0.2, STRETCH_H = 0.12`) & return wall squash
 * - Track collapse (`DRAW = {13.4, 1}`) -> Spinner (`SPIN_AT = 0.6`) -> Chevron-to-Checkmark
 *   vector morph (`MORPH = {20, 1}`) -> Success pop (`popX.v += 29, popY.v += 18.7`) + brief press halo
 * - `mirror = true` environmental rim reflection (picks up colored buttons above it!)
 * - `onProgress` callback for wiring directly into `pullPage` on the Landing Page hero!
 */
@Composable
fun GlassSlideToConfirm(
    label: String,
    onConfirm: suspend () -> Unit,
    modifier: Modifier = Modifier,
    pendingLabel: String = "Sending",
    successLabel: String = "Sent",
    threshold: Float = 0.9f,
    resetAfterMs: Long = 0L,
    hint: Boolean = true,
    shimmer: Boolean = true,
    size: GlassSlideSize = GlassSlideSize.Md,
    fillColor: Color = Color(0xFF3291FF),
    fillInkColor: Color = Color.White,
    fill: Boolean = true,
    mirror: Boolean = false,
    disabled: Boolean = false,
    icon: (@Composable (Color) -> Unit)? = null,
    onProgress: ((progress: Float, originInRoot: Offset) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val isDark = LocalGlassIsDark.current
    val backdrop = LocalGlassBackdrop.current
    val surfaceColor = backdrop?.surfaceColor ?: LocalGlassSurfaceColor.current
    val textMeasurer = rememberTextMeasurer()

    val lensLayer = rememberGraphicsLayer()
    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) GlassEngineShader.create() else null
    }

    val trackHDp = size.trackHeightDp.value
    val thumbDp = size.thumbSizeDp.value
    val padDp = (trackHDp - thumbDp) / 2f // 4dp

    var slideState by remember { mutableStateOf(GlassSlideState.Idle) }
    var trackWDp by remember { mutableFloatStateOf(300f) }
    var originInRoot by remember { mutableStateOf(Offset.Zero) }
    var touchedOnce by remember { mutableStateOf(false) }

    val xSpring = remember { Spring(0f, 0f) }
    val tailSpring = remember { Spring(0f, 0f) }
    val pressSpring = remember { Spring(0f, 0f) }
    val collapseSpring = remember { Spring(0f, 0f) }
    val spinSpring = remember { Spring(0f, 0f) }
    val dissolveSpring = remember { Spring(0f, 0f) }
    val morphSpring = remember { Spring(0f, 0f) }
    val popXSpring = remember { Spring(0f, 0f) }
    val popYSpring = remember { Spring(0f, 0f) }
    val glowSpring = remember { Spring(0f, 0f) }
    val glowSpreadSpring = remember { Spring(0f, 0f) }
    var glowHold by remember { mutableFloatStateOf(0f) }

    var dragging by remember { mutableStateOf(false) }
    var dragGoalDp by remember { mutableFloatStateOf(0f) }
    var shimmerPhase by remember { mutableFloatStateOf(0f) }
    var frameTick by remember { mutableLongStateOf(0L) }

    val travelDp = max(trackWDp - thumbDp - 2f * padDp, 1f)

    // Periodic idle hint (`HINT_EVERY = 4200ms`, `x.v = 8 * d`)
    LaunchedEffect(hint, slideState, touchedOnce, disabled) {
        if (!hint || slideState != GlassSlideState.Idle || touchedOnce || disabled) return@LaunchedEffect
        while (slideState == GlassSlideState.Idle && !touchedOnce && !disabled) {
            delay(4200L)
            if (slideState == GlassSlideState.Idle && !dragging && !touchedOnce) {
                xSpring.v = 8f * thumbDp
                frameTick++
            }
        }
    }

    // Auto-reset after success
    LaunchedEffect(slideState, resetAfterMs) {
        if (slideState == GlassSlideState.Success && resetAfterMs > 0L) {
            delay(resetAfterMs)
            slideState = GlassSlideState.Idle
            frameTick++
        }
    }

    fun confirmNow() {
        if (slideState != GlassSlideState.Idle) return
        dragging = false
        slideState = GlassSlideState.Pending
        scope.launch {
            try {
                onConfirm()
                slideState = GlassSlideState.Success
                popXSpring.v += 29f
                popYSpring.v += 18.7f
                glowSpreadSpring.snap(0f)
                glowHold = GlassGlow.brief(GlassGlow.Default).hold
                frameTick++
            } catch (_: Throwable) {
                slideState = GlassSlideState.Idle
                frameTick++
            }
        }
    }

    // Continuous physics & shimmer frame loop
    LaunchedEffect(slideState, dragging, shimmer, travelDp, disabled) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (lastNanos == 0L) 1f / 60f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = now

                if (shimmer && slideState == GlassSlideState.Idle) {
                    shimmerPhase = (shimmerPhase + dt / 2f) % 1f
                }

                val confirming = slideState != GlassSlideState.Idle
                val goalX = when {
                    confirming -> travelDp
                    dragging -> {
                        if (dragGoalDp < 0f) {
                            (padDp * dragGoalDp) / (thumbDp / 2f - dragGoalDp)
                        } else {
                            min(dragGoalDp, travelDp)
                        }
                    }
                    else -> 0f
                }
                val xSpec = when {
                    dragging -> GlassSprings.Drag
                    confirming -> SpringSpec(22f, 0.9f)
                    else -> SpringSpec(22f, 0.75f) // HOME
                }
                val mX = stepSpring(xSpring, goalX, xSpec, dt)
                val mTail = stepSpring(tailSpring, max(0f, xSpring.x), SpringSpec(17f, 0.8f), dt)

                val mCollapse = stepSpring(collapseSpring, if (confirming) 1f else 0f, SpringSpec(13.4f, 1f), dt)
                val showSpin = slideState == GlassSlideState.Pending && collapseSpring.x > 0.6f
                val mSpin = stepSpring(spinSpring, if (showSpin) 1f else 0f, SpringSpec(18f, 1f), dt)

                val dissolveTarget = when {
                    slideState == GlassSlideState.Success && collapseSpring.x > 0.85f -> 1f
                    collapseSpring.x <= 0.75f -> 0f
                    else -> dissolveSpring.x
                }
                val mDissolve = stepSpring(dissolveSpring, dissolveTarget, SpringSpec(40f, 1f), dt)
                val mMorph = stepSpring(morphSpring, if (slideState == GlassSlideState.Success) 1f else 0f, SpringSpec(20f, 1f), dt)

                val mPopX = stepSpring(popXSpring, 0f, GlassSprings.HoverX, dt)
                val mPopY = stepSpring(popYSpring, 0f, GlassSprings.HoverY, dt)

                val traveling = dragging || abs(xSpring.x) > 1.5f || confirming
                val openGlass = (dragging || (abs(xSpring.x) > 1.5f && !confirming)) && dissolveSpring.x < 0.5f
                val mPress = stepSpring(pressSpring, if (openGlass) 1f else 0f, GlassSprings.Press, dt)

                val brief = GlassGlow.brief(GlassGlow.Default)
                val gHold = glowHold > 0f
                glowHold = max(0f, glowHold - dt)
                val mGlow = stepSpring(glowSpring, if (gHold) 1f else 0f, SpringSpec(if (gHold) brief.riseSpeed else brief.fadeSpeed, 1f), dt)
                val mSpread = stepSpring(glowSpreadSpring, if (gHold || glowSpring.x > 0.004f) 1f else 0f, SpringSpec(brief.spreadSpeed, 1f), dt)

                // Notify external pullPage hook
                val frac = clamp(xSpring.x / travelDp)
                if (onProgress != null && (dragging || mX || slideState == GlassSlideState.Idle)) {
                    val endCenter = Offset(
                        originInRoot.x + (trackWDp - trackHDp / 2f) * density,
                        originInRoot.y + (trackHDp / 2f) * density,
                    )
                    onProgress(frac, endCenter)
                }

                frameTick++
                val active = (shimmer && slideState == GlassSlideState.Idle) ||
                    dragging || mX || mTail || mCollapse || mSpin || mDissolve || mMorph ||
                    mPopX || mPopY || mPress || mGlow || gHold || (mSpread && glowSpring.x > 0.004f) ||
                    slideState == GlassSlideState.Pending
                if (!active) return@withFrameNanos
            }
            if (!shimmer && slideState == GlassSlideState.Idle && !dragging &&
                abs(xSpring.x) < 0.05f && abs(xSpring.v) < 0.05f &&
                abs(collapseSpring.x) < 0.01f && abs(pressSpring.x) < 0.01f &&
                abs(popXSpring.x) < 0.01f && abs(popYSpring.x) < 0.01f &&
                glowSpring.x < 0.004f
            ) break
        }
    }

    val labelStyle = remember(size, isDark) {
        TextStyle(
            fontSize = size.fontSize,
            fontWeight = FontWeight.Medium,
            color = if (isDark) Color(0xFF737373) else Color(0xFFA3A3A3),
        )
    }
    val brightLabelStyle = remember(size, isDark) {
        labelStyle.copy(color = if (isDark) Color.White else Color.Black)
    }
    val fillLabelStyle = remember(size, fillInkColor) {
        labelStyle.copy(color = fillInkColor)
    }
    val statusText = when (slideState) {
        GlassSlideState.Pending -> pendingLabel
        GlassSlideState.Success -> successLabel
        GlassSlideState.Idle -> ""
    }
    val labelLayout = remember(label, labelStyle) { textMeasurer.measure(label, labelStyle) }
    val brightLayout = remember(label, brightLabelStyle) { textMeasurer.measure(label, brightLabelStyle) }
    val fillLayout = remember(label, fillLabelStyle) { textMeasurer.measure(label, fillLabelStyle) }
    val statusLayout = remember(statusText, brightLabelStyle) {
        if (statusText.isEmpty()) null else textMeasurer.measure(statusText, brightLabelStyle)
    }

    val trackBgColor = if (isDark) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.06f)
    val thumbXNow = padDp + xSpring.x
    val iconColor = when {
        dissolveSpring.x > 0.5f -> fillInkColor
        pressSpring.x > 0.35f && fill -> fillInkColor
        pressSpring.x > 0.35f && isDark -> Color.White
        else -> Color(0xFF171717)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(size.trackHeightDp)
            .alpha(if (disabled) 0.4f else 1f)
            .onSizeChanged { trackWDp = max(it.width / density, thumbDp + 16f) }
            .onGloballyPositioned { originInRoot = it.positionInRoot() }
            .pointerInput(disabled, slideState, travelDp, threshold) {
                if (disabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (slideState != GlassSlideState.Idle) return@awaitEachGesture
                    val downXDp = down.position.x / density
                    // Only grab if pressing near the thumb
                    if (downXDp < thumbXNow - 14f || downXDp > thumbXNow + thumbDp + 14f) return@awaitEachGesture

                    touchedOnce = true
                    dragging = true
                    val startOffset = xSpring.x
                    dragGoalDp = startOffset
                    val samples = ArrayDeque<Pair<Long, Float>>()
                    samples.addLast(System.currentTimeMillis() to downXDp)

                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id }
                        if (ch == null || !ch.pressed) {
                            val nowMs = System.currentTimeMillis()
                            val way = clamp(xSpring.x / travelDp)
                            val oldest = samples.firstOrNull { nowMs - it.first <= 80L } ?: samples.firstOrNull()
                            val newest = samples.lastOrNull()
                            val dtMs = if (oldest != null && newest != null) newest.first - oldest.first else 0L
                            val vel = if (dtMs in 5L..120L && oldest != null && newest != null) {
                                (newest.second - oldest.second) / dtMs.toFloat()
                            } else {
                                0f
                            }
                            dragging = false
                            if (way >= threshold || (way >= 0.5f && vel >= 0.6f)) {
                                confirmNow()
                            }
                            break
                        }
                        ch.consume()
                        val curXDp = ch.position.x / density
                        val nextGoal = startOffset + (curXDp - downXDp)
                        dragGoalDp = nextGoal
                        val nowMs = System.currentTimeMillis()
                        samples.addLast(nowMs to curXDp)
                        while (samples.size > 8 && nowMs - samples.first().first > 100L) samples.removeFirst()

                        if (nextGoal >= travelDp) {
                            confirmNow()
                            break
                        }
                    }
                }
            }
            .drawBehind {
                @Suppress("UNUSED_VARIABLE")
                val tick = frameTick
                val wDp = this.size.width / density
                val hDp = this.size.height / density
                val c = clamp(collapseSpring.x)

                // Track bed shrinks from left toward right-aligned thumb during confirm (`DRAW`)
                val bedLeftDp = lerp(0f, travelDp, c)
                val bedWidthDp = max(hDp, wDp - bedLeftDp)
                val bedRadPx = hDp * density / 2f

                // Paint track scene helper (reused for BOTH visible canvas and AGSL thumb `uBack`!)
                fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTrackScene(oxPx: Float, oyPx: Float) {
                    // Track bed
                    drawRoundRect(
                        color = trackBgColor,
                        topLeft = Offset(oxPx + bedLeftDp * density, oyPx),
                        size = Size(bedWidthDp * density, hDp * density),
                        cornerRadius = CornerRadius(bedRadPx, bedRadPx),
                    )

                    // Label + Shimmer band (visible while not collapsed)
                    val labelAlpha = 1f - smooth(0f, 0.4f, c)
                    if (labelAlpha > 0.01f) {
                        val labelRegionLeft = oxPx + hDp * density
                        val labelRegionW = max(1f, (wDp - hDp) * density)
                        val lx = labelRegionLeft + (labelRegionW - labelLayout.size.width) / 2f
                        val ly = oyPx + (hDp * density - labelLayout.size.height) / 2f
                        drawText(labelLayout, topLeft = Offset(lx, ly), alpha = labelAlpha)

                        if (shimmer && slideState == GlassSlideState.Idle) {
                            val sweepX = lerp(lx - 48f * density, lx + labelLayout.size.width + 48f * density, shimmerPhase)
                            val bandBrush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    if (isDark) Color.White else Color.Black,
                                    Color.Transparent,
                                ),
                                startX = sweepX - 36f * density,
                                endX = sweepX + 36f * density,
                            )
                            drawText(
                                textLayoutResult = brightLayout,
                                brush = bandBrush,
                                topLeft = Offset(lx, ly),
                                alpha = labelAlpha,
                            )
                        }
                    }

                    // Active fill trailing behind thumb
                    if (fill && tailSpring.x > 1f) {
                        val fillAlpha = clamp(tailSpring.x / 6f) * (1f - smooth(0.8f, 1f, c))
                        val fillW = max(thumbDp, padDp + tailSpring.x + thumbDp)
                        val fillLeft = lerp(padDp, travelDp + padDp, c)
                        val drawW = max(thumbDp, fillW - (fillLeft - padDp))
                        drawRoundRect(
                            color = fillColor.copy(alpha = fillAlpha),
                            topLeft = Offset(oxPx + fillLeft * density, oyPx + padDp * density),
                            size = Size(drawW * density, thumbDp * density),
                            cornerRadius = CornerRadius(thumbDp * density / 2f, thumbDp * density / 2f),
                        )
                        // White copy of label inside fill
                        val lx = oxPx + hDp * density + ((wDp - hDp) * density - fillLayout.size.width) / 2f
                        val ly = oyPx + (hDp * density - fillLayout.size.height) / 2f
                        if (fillLeft * density + drawW * density > lx + 4f * density) {
                            drawText(fillLayout, topLeft = Offset(lx, ly), alpha = fillAlpha * labelAlpha)
                        }
                    }

                    // Done colored pill behind collapsed thumb on success
                    if (c > 0.5f && dissolveSpring.x > 0.01f) {
                        drawRoundRect(
                            color = fillColor.copy(alpha = clamp(dissolveSpring.x)),
                            topLeft = Offset(oxPx + bedLeftDp * density, oyPx),
                            size = Size(bedWidthDp * density, hDp * density),
                            cornerRadius = CornerRadius(bedRadPx, bedRadPx),
                        )
                    }
                }

                // Draw track scene onto screen
                drawTrackScene(0f, 0f)

                // Status text to the left of collapsed thumb (`Sending` / `Sent`)
                val stAlpha = smooth(0.5f, 1f, c)
                if (statusLayout != null && stAlpha > 0.01f) {
                    drawText(
                        textLayoutResult = statusLayout,
                        topLeft = Offset(
                            bedLeftDp * density - statusLayout.size.width - 12f * density,
                            (hDp * density - statusLayout.size.height) / 2f,
                        ),
                        alpha = stAlpha,
                    )
                }

                // Compute AGSL glass thumb lens (`OPTION_UNITS = 80, OPTICS = 0.9`)
                val p = clamp(pressSpring.x, -0.12f, 1.15f)
                val pc = clamp(pressSpring.x)
                val frost = 1f - pc
                val speed = clamp(abs(xSpring.v) / max(22f * thumbDp, 1f))
                val stretchX = (1f + 0.2f * speed) * (1f + 0.12f * popXSpring.x)
                val stretchY = (1f - 0.12f * speed) * (1f + 0.12f * popYSpring.x)

                val unit = thumbDp / 80f
                val hx = (thumbDp / 2f) * (1f + 0.12f * p) * stretchX
                val hy = (thumbDp / 2f) * (1f + 0.12f * p) * stretchY
                val thumbCxDp = padDp + xSpring.x + thumbDp / 2f
                val thumbCyDp = hDp / 2f

                val padX = max(24f, if (mirror) 44f else 24f)
                val padTop = max(24f, if (mirror) 48f else 24f)
                val padBottom = max(ceil(thumbDp * 0.85f + 12f), if (mirror) 44f else 32f)

                val discColor = mixRgb(Rgb.White, fillColor.toRgb(), clamp(dissolveSpring.x))
                val glowSpec = if (glowSpring.x > 0.004f) {
                    val b = GlassGlow.brief(GlassGlow.Default)
                    val far = clamp(glowSpreadSpring.x)
                    GlassGlowSpec(
                        x = 0f,
                        y = 0f,
                        r = thumbDp * (b.reach + b.spread * far),
                        amount = max(0f, glowSpring.x) * b.amount,
                        haloAmount = b.halo,
                    )
                } else {
                    null
                }

                val spec = GlassLensSpec(
                    canvasWidthDp = wDp + 2f * padX,
                    canvasHeightDp = hDp + padTop + padBottom,
                    unitDp = unit,
                    cxDp = padX + thumbCxDp,
                    cyDp = padTop + thumbCyDp,
                    hxDp = hx,
                    hyDp = hy,
                    radiusDp = 999f,
                    bevel = lerp(33.6f, 55.8f, pc),
                    shadow = 0.12f * lerp(0.55f, 1f, pc),
                    shadowSoftness = 30.6f * lerp(0.6f, 1f, pc),
                    shadowOffset = 19.8f * lerp(0.5f, 1f, pc),
                    strength = 1f,
                    color = discColor,
                    surface = surfaceColor.toRgb(),
                    edgeClear = 0f,
                    textured = true,
                    refract = lerp(6f, 37f, pc) * 0.9f * lerp(0.06f, 1f, pc),
                    magnify = 0.12f * pc,
                    dispersion = 0.12f * pc,
                    blurCenter = lerp(0.35f, 4f, frost),
                    blurEdge = lerp(2.2f, 4f, frost),
                    frost = frost,
                    mirrorHeightDp = if (mirror) thumbDp else 0f,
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
                        if (backdrop != null && backdrop.hasContent) {
                            val relX = originInRoot.x - backdrop.originInRoot.x - padXPx
                            val relY = originInRoot.y - backdrop.originInRoot.y - padTopPx
                            translate(left = -relX, top = -relY) {
                                drawLayer(backdrop.layer)
                            }
                        }
                        drawTrackScene(padXPx, padTopPx)
                    }
                    translate(left = -padXPx, top = -padTopPx) {
                        drawLayer(lensLayer)
                    }
                } else {
                    drawCircle(
                        color = discColor.toColor(lerp(0.35f, 0.96f, frost)),
                        radius = min(hx, hy) * density,
                        center = Offset(thumbCxDp * density, thumbCyDp * density),
                    )
                }
            },
    ) {
        // Thumb glyph / chevron-to-check morph / spinner overlay
        val cxPx = (padDp + xSpring.x) * density
        Box(
            modifier = Modifier
                .size(size.thumbSizeDp)
                .align(Alignment.CenterStart)
                .graphicsLayer {
                    translationX = cxPx
                    scaleX = 1f + 0.12f * popXSpring.x
                    scaleY = 1f + 0.12f * popYSpring.x
                },
            contentAlignment = Alignment.Center,
        ) {
            val spinA = clamp(spinSpring.x)
            if (spinA > 0.02f) {
                Box(modifier = Modifier.alpha(spinA)) {
                    GlassSpinner(color = iconColor, size = size.iconSizeDp)
                }
            }
            val markA = 1f - spinA
            if (markA > 0.02f) {
                if (icon != null && morphSpring.x < 0.5f) {
                    Box(
                        modifier = Modifier
                            .size(size.iconSizeDp)
                            .alpha(markA * (1f - clamp(morphSpring.x * 2f))),
                        contentAlignment = Alignment.Center,
                    ) {
                        icon(iconColor)
                    }
                } else {
                    // Exact chevron [9.5,5.5 -> 16,12 -> 9.5,18.5] morphing into check [4.5,12.75 -> 10.5,18.75 -> 19.5,5.25]
                    val m = clamp(morphSpring.x)
                    Canvas(
                        modifier = Modifier
                            .size(size.iconSizeDp)
                            .alpha(markA),
                    ) {
                        val sx = this.size.width / 24f
                        val sy = this.size.height / 24f
                        val p0x = lerp(9.5f, 4.5f, m) * sx
                        val p0y = lerp(5.5f, 12.75f, m) * sy
                        val p1x = lerp(16f, 10.5f, m) * sx
                        val p1y = lerp(12f, 18.75f, m) * sy
                        val p2x = lerp(9.5f, 19.5f, m) * sx
                        val p2y = lerp(18.5f, 5.25f, m) * sy
                        val path = Path().apply {
                            moveTo(p0x, p0y)
                            lineTo(p1x, p1y)
                            lineTo(p2x, p2y)
                        }
                        drawPath(
                            path = path,
                            color = iconColor,
                            style = Stroke(width = 2.25.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                }
            }
        }
    }
}
