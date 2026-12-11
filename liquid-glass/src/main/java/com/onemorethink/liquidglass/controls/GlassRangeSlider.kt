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
import androidx.compose.runtime.mutableLongStateOf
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
import com.onemorethink.liquidglass.engine.GlassHapticKind
import com.onemorethink.liquidglass.engine.GlassLight
import com.onemorethink.liquidglass.engine.LocalGlassIsDark
import com.onemorethink.liquidglass.engine.LocalGlassSurfaceColor
import com.onemorethink.liquidglass.engine.Spring
import com.onemorethink.liquidglass.engine.clamp
import com.onemorethink.liquidglass.engine.rememberGlassHaptics
import com.onemorethink.liquidglass.engine.stepSpring
import com.onemorethink.liquidglass.engine.toRgb
import kotlinx.coroutines.channels.Channel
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

    // Exact design units from RangeSlider.tsx (marginBottom trimmed to tight shadow bounds for GPU perf)
    val trackUnitH = 32f
    val lensW = 245f
    val lensH = 120f
    val restW = 132f
    val restH = 68f
    val pressLead = 22f
    val minLens = restH / lensH
    val marginX = 80f
    val marginTop = 76f
    val marginBottom = 130f

    val unitDp = size.trackHeightDp / trackUnitH
    val areaHDp = restH * unitDp + 8f
    val scale = clamp(lensScale, minLens, 1f)

    val span = max(valueRange.endInclusive - valueRange.start, 1e-4f)
    val targetFraction = clamp((value - valueRange.start) / span)

    val sim = remember {
        object {
            val valueSpring = Spring(targetFraction, 0f)
            val pressSpring = Spring(0f, 0f)
            val lightSpring = Spring(0f, 0f)
            var stretch = 0f
            var pressed = false
            var dragFraction: Float? = null
            var animating = false
            var widthDp = 240f
        }
    }
    val wakeChannel = remember { Channel<Unit>(Channel.CONFLATED) }
    var frameTick by remember { mutableLongStateOf(0L) }

    val currentTargetFraction by rememberUpdatedState(targetFraction)
    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentRange by rememberUpdatedState(valueRange)
    val currentStep by rememberUpdatedState(step)
    val currentUnitDp by rememberUpdatedState(unitDp)
    val currentMotionStretch by rememberUpdatedState(motionStretch)
    val currentMotionSmoothing by rememberUpdatedState(motionSmoothing)
    val currentPressSpeed by rememberUpdatedState(pressSpeed)
    val currentPressBounce by rememberUpdatedState(pressBounce)

    val haptics = rememberGlassHaptics()
    val layer = rememberGraphicsLayer()
    val glassCache = remember { ControlGlassCache() }
    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) runCatching { ControlGlassShader.acquire() }.getOrNull() else null
    }

    // Wake loop when external value changes without ever cancelling or restarting the physics coroutine!
    LaunchedEffect(targetFraction) {
        if (abs(sim.valueSpring.x - targetFraction) > 5e-4f) {
            wakeChannel.trySend(Unit)
        }
    }

    // Single never-restarting physics loop — silky 120fps dragging + 0% CPU when idle!
    LaunchedEffect(Unit) {
        while (true) {
            wakeChannel.receive()
            sim.animating = true
            var lastNanos = 0L
            while (true) {
                var keepRunning = false
                withFrameNanos { now ->
                    val dt = if (lastNanos == 0L) 1f / 60f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    lastNanos = now
                    val lengthDu = max(sim.widthDp / currentUnitDp, 1f)
                    val goalFrac = sim.dragFraction ?: currentTargetFraction
                    val mVal = stepSpring(sim.valueSpring, goalFrac, max(currentMotionSmoothing, 0.01f), 1f, dt)
                    val mPress = stepSpring(
                        sim.pressSpring,
                        if (sim.pressed) 1f else 0f,
                        max(currentPressSpeed, 0.01f),
                        clamp(1f - currentPressBounce, 0.05f, 1f),
                        dt,
                    )
                    val lSpecOmega = (2f * PI.toFloat()) / if (sim.pressed) GlassLight.RISE else GlassLight.FADE
                    val lSpecZeta = if (sim.pressed) clamp(1f - GlassLight.RISE_BOUNCE, 0.05f, 1f) else 1f
                    val mLight = stepSpring(sim.lightSpring, if (sim.pressed && GlassLight.on) 1f else 0f, lSpecOmega, lSpecZeta, dt)

                    val speed = sim.valueSpring.v * lengthDu
                    val stretchTarget = clamp(speed * 3e-5f * currentMotionStretch, -0.04f, 0.04f)
                    sim.stretch += (stretchTarget - sim.stretch) * minOf(1f, dt * 18f)
                    if (abs(sim.stretch) < 1e-4f && !mVal) sim.stretch = 0f

                    frameTick++
                    keepRunning = mVal || mPress || mLight || sim.pressed || sim.stretch != 0f
                }
                if (!keepRunning) break
            }
            sim.animating = false
            frameTick++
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
                    .onSizeChanged { sim.widthDp = max(it.width / density, 1f) }
                    .pointerInput(disabled, haptics) {
                        if (disabled) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            sim.pressed = true
                            val wDp = max(sim.widthDp, 1f)
                            val downX = down.position.x / density
                            val r = currentRange
                            val sp = max(r.endInclusive - r.start, 1e-4f)
                            val curFrac = clamp((currentValue - r.start) / sp)
                            val uDp = currentUnitDp
                            val lengthDu = max(wDp / uDp, 1f)
                            val gx = curFrac * lengthDu
                            var startFraction = curFrac
                            var lastQuantized = quantizeLatest(curFrac)
                            var hitEnd = curFrac <= 0.001f || curFrac >= 0.999f
                            if (abs(downX / uDp - gx) > (restW / 2f) + 12f) {
                                startFraction = clamp(downX / wDp)
                                sim.dragFraction = startFraction
                                val nextVal = quantizeLatest(startFraction)
                                lastQuantized = nextVal
                                haptics.fire(GlassHapticKind.Tick)
                                currentOnValueChange(nextVal)
                            } else {
                                sim.dragFraction = startFraction
                            }
                            wakeChannel.trySend(Unit)

                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id }
                                if (ch == null || !ch.pressed) {
                                    sim.pressed = false
                                    sim.dragFraction = null
                                    wakeChannel.trySend(Unit)
                                    break
                                }
                                ch.consume()
                                val curX = ch.position.x / density
                                val dx = curX - downX
                                val nextFrac = clamp(startFraction + dx / max(sim.widthDp, 1f))
                                sim.dragFraction = nextFrac
                                val nextVal = quantizeLatest(nextFrac)
                                val atEnd = nextFrac <= 0.001f || nextFrac >= 0.999f
                                if ((currentStep > 0f && nextVal != lastQuantized) || (atEnd && !hitEnd)) {
                                    haptics.fire(GlassHapticKind.Tick)
                                }
                                lastQuantized = nextVal
                                hitEnd = atEnd
                                currentOnValueChange(nextVal)
                                wakeChannel.trySend(Unit)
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
                        val pc = clamp(sim.pressSpring.x)
                        val baseLens = pressedControlLens(
                            press = sim.pressSpring.x,
                            restW = restW,
                            restH = restH,
                            lensW = lensW * scale,
                            lensH = lensH * scale,
                            frostAtRest = restFrost,
                            o = opt,
                            stretchX = 1f + abs(sim.stretch),
                            stretchY = 1f - abs(sim.stretch) * 0.45f,
                            shiftX = sim.stretch * -60f,
                            frostCenter = ControlTokens.WhiteFrostCenter,
                            frostEdge = ControlTokens.WhiteFrostEdge,
                        )
                        val inset = baseLens.hx * (1f - 0.44f * pc)
                        val lensX = marginX + clamp(sim.valueSpring.x * lengthDu - pressLead * scale * pc, inset, max(inset, lengthDu - inset))
                        val lens = baseLens.copy(x = lensX, y = marginTop)

                        val canvasWDp = wDp + marginX * 2f * unitDp
                        val canvasHDp = (marginTop + marginBottom) * unitDp
                        val offXDp = -marginX * unitDp
                        val offYDp = hDp / 2f - marginTop * unitDp
                        val fillColor = accentColor ?: tokens.accent

                        val lightSpanDu = clamp(GlassLight.SIZE * 2f * max(lens.hx, lens.hy) * unitDp, GlassLight.SIZE_MIN, GlassLight.SIZE_MAX) / unitDp
                        val lightAmt = clamp(sim.lightSpring.x) * (if (isDark) GlassLight.STRENGTH_DARK else GlassLight.STRENGTH)

                        val key = (if (isDark) 1L else 0L) * 31L +
                            surfaceColor.value.toLong() * 37L +
                            fillColor.value.toLong() * 41L +
                            (sim.valueSpring.x * 10000f).roundToInt().toLong() * 43L +
                            this.size.width.roundToInt().toLong() * 53L +
                            refraction.toBits().toLong() * 59L +
                            dispersion.toBits().toLong() * 61L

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
                            cache = glassCache,
                            cacheKey = key,
                            forceRedraw = sim.animating || sim.pressed,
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
                            val fillEnd = (marginX + sim.valueSpring.x * lengthDu) * uPx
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
