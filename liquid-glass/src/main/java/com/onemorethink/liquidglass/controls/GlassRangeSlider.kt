package com.onemorethink.liquidglass.controls

import android.os.Build
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.engine.GlassLight
import com.onemorethink.liquidglass.engine.LocalGlassIsDark
import com.onemorethink.liquidglass.engine.LocalGlassSurfaceColor
import com.onemorethink.liquidglass.engine.Spring
import com.onemorethink.liquidglass.engine.clamp
import com.onemorethink.liquidglass.engine.stepSpring
import com.onemorethink.liquidglass.engine.toRgb
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

enum class GlassSliderSize(val trackHeightDp: Float) {
    Sm(8f),
    Md(12f),
    Lg(18f),
    Xl(26f),
}

/**
 * Verb: **Slide** — 1:1 port of `controls/RangeSlider.tsx`.
 * Range slider whose frosted pill opens into a wide refracting lens (`245 × 120` design units)
 * with velocity squash-and-stretch (`motionStretch`) and press lead (`PRESS_LEAD = 22`).
 */
@Composable
fun GlassRangeSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..100f,
    step: Float = 1f,
    label: String? = "Volume",
    showValue: Boolean = true,
    size: GlassSliderSize = GlassSliderSize.Md,
    accentColor: Color? = null,
    disabled: Boolean = false,
    restFrost: Float = 1f,
    lensScale: Float = 1f,
    refraction: Float = 37f,
    dispersion: Float = 0.12f,
    rimIntensity: Float = 0.55f,
    magnification: Float = 0f,
    motionStretch: Float = 3f,
    motionSmoothing: Float = 30f,
    pressSpeed: Float = 16f,
    pressBounce: Float = 0.4f,
    startIcon: (@Composable () -> Unit)? = null,
    endIcon: (@Composable () -> Unit)? = null,
) {
    val isDark = LocalGlassIsDark.current
    val surfaceColor = LocalGlassSurfaceColor.current
    val tokens = ControlTokens.forTheme(isDark)
    val density = LocalDensity.current.density

    // Exact design units from RangeSlider.tsx
    val trackUnitH = 32f
    val lensW = 245f
    val lensH = 120f
    val restW = 132f
    val restH = 68f
    val pressLead = 22f
    val minLens = restH / lensH
    val marginX = 80f
    val marginTop = 80f
    val marginBottom = 220f

    val unitDp = size.trackHeightDp / trackUnitH
    val areaHDp = restH * unitDp + 8f
    val scale = clamp(lensScale, minLens, 1f)

    val span = max(valueRange.endInclusive - valueRange.start, 1e-4f)
    val targetFraction = clamp((value - valueRange.start) / span)

    val valueSpring = remember { Spring(targetFraction, 0f) }
    val pressSpring = remember { Spring(0f, 0f) }
    val lightSpring = remember { Spring(0f, 0f) }
    var stretch by remember { mutableFloatStateOf(0f) }
    var pressed by remember { mutableStateOf(false) }
    val widthHolder = remember { object { var widthDp = 240f } }
    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentRange by rememberUpdatedState(valueRange)
    val currentStep by rememberUpdatedState(step)
    var frameTick by remember { mutableLongStateOf(0L) }

    val layer = rememberGraphicsLayer()
    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ControlGlassShader.create() else null
    }

    val needsTick = pressed ||
        abs(valueSpring.x - targetFraction) > 5e-4f || abs(valueSpring.v) > 0.005f ||
        abs(pressSpring.x) > 5e-4f || abs(pressSpring.v) > 0.005f ||
        abs(lightSpring.x) > 5e-4f || abs(stretch) > 1e-4f

    LaunchedEffect(needsTick, targetFraction, pressed) {
        if (!needsTick) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            var keepRunning = false
            withFrameNanos { now ->
                val dt = if (lastNanos == 0L) 1f / 60f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = now
                val lengthDu = max(widthHolder.widthDp / unitDp, 1f)
                val mVal = stepSpring(valueSpring, targetFraction, max(motionSmoothing, 0.01f), 1f, dt)
                val mPress = stepSpring(pressSpring, if (pressed) 1f else 0f, max(pressSpeed, 0.01f), clamp(1f - pressBounce, 0.05f, 1f), dt)
                val lSpecOmega = (2f * PI.toFloat()) / if (pressed) GlassLight.RISE else GlassLight.FADE
                val lSpecZeta = if (pressed) clamp(1f - GlassLight.RISE_BOUNCE, 0.05f, 1f) else 1f
                val mLight = stepSpring(lightSpring, if (pressed && GlassLight.on) 1f else 0f, lSpecOmega, lSpecZeta, dt)

                val speed = valueSpring.v * lengthDu
                val stretchTarget = clamp(speed * 3e-5f * motionStretch, -0.04f, 0.04f)
                stretch += (stretchTarget - stretch) * minOf(1f, dt * 18f)
                if (abs(stretch) < 1e-4f && !mVal) stretch = 0f

                frameTick++
                keepRunning = mVal || mPress || mLight || pressed || stretch != 0f
            }
            if (!keepRunning) break
        }
    }

    fun quantizeLatest(frac: Float): Float {
        val r = currentRange
        val st = currentStep
        val sp = max(r.endInclusive - r.start, 1e-4f)
        val raw = r.start + clamp(frac) * sp
        val stepped = if (st > 0f) {
            r.start + ((raw - r.start) / st).roundToInt() * st
        } else {
            raw
        }
        return clamp(stepped, r.start, r.endInclusive)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (disabled) 0.4f else 1f),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (label != null || showValue) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (label != null) {
                    Text(
                        text = label,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = tokens.text,
                    )
                }
                if (showValue) {
                    Text(
                        text = value.roundToInt().toString(),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = tokens.textMuted,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (startIcon != null) {
                Box(modifier = Modifier.size(max(14f, size.trackHeightDp + 4f).dp), contentAlignment = Alignment.Center) {
                    startIcon()
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(max(areaHDp, 44f).dp)
                    .onSizeChanged { widthHolder.widthDp = max(it.width / density, 1f) }
                    .pointerInput(disabled) {
                        if (disabled) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            pressed = true
                            val wDp = max(widthHolder.widthDp, 1f)
                            val downX = down.position.x / density
                            val downY = down.position.y / density
                            val r = currentRange
                            val sp = max(r.endInclusive - r.start, 1e-4f)
                            val curFrac = clamp((currentValue - r.start) / sp)
                            val lengthDu = max(wDp / unitDp, 1f)
                            val gx = curFrac * lengthDu
                            var startFraction = curFrac
                            if (abs(downX / unitDp - gx) > (restW / 2f) + 12f) {
                                startFraction = clamp(downX / wDp)
                                currentOnValueChange(quantizeLatest(startFraction))
                            }
                            down.consume()
                            var moved = false
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id }
                                if (ch == null || !ch.pressed) {
                                    pressed = false
                                    break
                                }
                                val curX = ch.position.x / density
                                val curY = ch.position.y / density
                                val dx = curX - downX
                                val dy = curY - downY
                                if (!moved && (abs(dx) > 2f || abs(dx) >= abs(dy))) moved = true
                                if (moved) {
                                    ch.consume()
                                    val nextFrac = clamp(startFraction + dx / max(widthHolder.widthDp, 1f))
                                    currentOnValueChange(quantizeLatest(nextFrac))
                                }
                            }
                        }
                    }
                    .drawBehind {
                        @Suppress("UNUSED_VARIABLE")
                        val t = frameTick
                        val wDp = this.size.width / density
                        val hDp = this.size.height / density
                        val lengthDu = max(wDp / unitDp, 1f)

                        val fullOpt = ControlOptics.SliderDefaults.copy(
                            refraction = refraction,
                            dispersion = dispersion,
                            rimIntensity = rimIntensity,
                            magnification = magnification,
                        )
                        val opt = if (scale == 1f) fullOpt else scaleControlOptics(fullOpt, scale)
                        val pc = clamp(pressSpring.x)
                        val baseLens = pressedControlLens(
                            press = pressSpring.x,
                            restW = restW,
                            restH = restH,
                            lensW = lensW * scale,
                            lensH = lensH * scale,
                            frostAtRest = restFrost,
                            o = opt,
                            stretchX = 1f + abs(stretch),
                            stretchY = 1f - abs(stretch) * 0.45f,
                            shiftX = stretch * -60f,
                            frostCenter = ControlTokens.WhiteFrostCenter,
                            frostEdge = ControlTokens.WhiteFrostEdge,
                        )
                        val inset = baseLens.hx * (1f - 0.44f * pc)
                        val lensX = marginX + clamp(valueSpring.x * lengthDu - pressLead * scale * pc, inset, max(inset, lengthDu - inset))
                        val lens = baseLens.copy(x = lensX, y = marginTop)

                        val canvasWDp = wDp + marginX * 2f * unitDp
                        val canvasHDp = (marginTop + marginBottom) * unitDp
                        val offXDp = -marginX * unitDp
                        val offYDp = hDp / 2f - marginTop * unitDp
                        val fillColor = accentColor ?: tokens.accent

                        val lightSpanDu = clamp(GlassLight.SIZE * 2f * max(lens.hx, lens.hy) * unitDp, GlassLight.SIZE_MIN, GlassLight.SIZE_MAX) / unitDp
                        val lightAmt = clamp(lightSpring.x) * (if (isDark) GlassLight.STRENGTH_DARK else GlassLight.STRENGTH)

                        drawControlGlass(
                            canvasWidthDp = canvasWDp,
                            canvasHeightDp = canvasHDp,
                            offsetXDp = offXDp,
                            offsetYDp = offYDp,
                            unitDp = unitDp,
                            lens = lens,
                            tokens = tokens,
                            surfaceRgb = surfaceColor.toRgb(),
                            layer = layer,
                            shader = shader,
                            lightRDu = lightSpanDu,
                            lightAmt = lightAmt,
                        ) {
                            val uPx = unitDp * density
                            val trackH = trackUnitH * uPx
                            val tx = marginX * uPx
                            val ty = marginTop * uPx - trackH / 2f
                            val trackLen = lengthDu * uPx
                            val trackRad = CornerRadius(trackH / 2f, trackH / 2f)

                            // Inactive track pill
                            drawRoundRect(
                                color = tokens.track,
                                topLeft = Offset(tx, ty),
                                size = Size(trackLen, trackH),
                                cornerRadius = trackRad,
                            )
                            // Active fill pill
                            val fillEnd = (marginX + valueSpring.x * lengthDu) * uPx
                            if (fillEnd > tx) {
                                val endX = max(tx + trackH, fillEnd)
                                drawRoundRect(
                                    color = fillColor,
                                    topLeft = Offset(tx, ty),
                                    size = Size(endX - tx, trackH),
                                    cornerRadius = trackRad,
                                )
                            }
                        }
                    },
            )

            if (endIcon != null) {
                Box(modifier = Modifier.size(max(14f, size.trackHeightDp + 4f).dp), contentAlignment = Alignment.Center) {
                    endIcon()
                }
            }
        }
    }
}
