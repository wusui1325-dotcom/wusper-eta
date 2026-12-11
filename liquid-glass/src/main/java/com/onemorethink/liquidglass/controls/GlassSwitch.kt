package com.onemorethink.liquidglass.controls

import android.os.Build
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.engine.GlassHapticKind
import com.onemorethink.liquidglass.engine.GlassLight
import com.onemorethink.liquidglass.engine.GlassSprings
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

enum class GlassSwitchSize(val heightDp: Float) {
    Sm(22f),
    Md(28f),
    Lg(36f),
}

/**
 * Verb: **Flip** — 1:1 port of `controls/Switch.tsx`.
 * On/off switch (`TRACK = 137 × 60`, `KNOB = 81 × 51`) whose frosted knob swells into clear
 * refracting glass (`lensScale = 1.55`) as it crosses the track, with flick velocity detection.
 */
@Composable
fun GlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    description: String? = null,
    size: GlassSwitchSize = GlassSwitchSize.Md,
    accentColor: Color? = null,
    disabled: Boolean = false,
    lensScale: Float = 1.55f,
    refraction: Float = 26f,
    knobBounce: Float = 0.3f,
) {
    val isDark = LocalGlassIsDark.current
    val surfaceColor = LocalGlassSurfaceColor.current
    val tokens = ControlTokens.forTheme(isDark)
    val density = LocalDensity.current.density

    val trackW = 137f
    val trackH = 60f
    val knobW = 81f
    val knobH = 51f
    val pad = (trackH - knobH) / 2f // 4.5
    val travel = trackW - knobW - 2f * pad // 47
    val marginX = 56f
    val marginTop = 48f
    val marginBottom = 96f
    val unitDp = size.heightDp / trackH

    val sim = remember {
        object {
            val posSpring = Spring(if (checked) 1f else 0f, 0f)
            val pressSpring = Spring(0f, 0f)
            val lightSpring = Spring(0f, 0f)
            var pressed = false
            var dragPos: Float? = null
            var animating = false
        }
    }
    val wakeChannel = remember { Channel<Unit>(Channel.CONFLATED) }
    var frameTick by remember { mutableLongStateOf(0L) }

    val currentChecked by rememberUpdatedState(checked)
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)
    val currentUnitDp by rememberUpdatedState(unitDp)
    val currentKnobBounce by rememberUpdatedState(knobBounce)

    val haptics = rememberGlassHaptics()
    val layer = rememberGraphicsLayer()
    val glassCache = remember { ControlGlassCache() }
    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) runCatching { ControlGlassShader.acquire() }.getOrNull() else null
    }

    LaunchedEffect(checked) {
        val target = if (checked) 1f else 0f
        if (abs(sim.posSpring.x - target) > 5e-4f) {
            wakeChannel.trySend(Unit)
        }
    }

    // Single never-restarting physics loop — silky dragging & flicking + 0% idle CPU!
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

                    val chGoal = if (currentChecked) 1f else 0f
                    val dPos = sim.dragPos
                    val isDragging = dPos != null
                    val mPos = if (isDragging) {
                        stepSpring(sim.posSpring, dPos!!, 40f, 1f, dt)
                    } else {
                        stepSpring(sim.posSpring, chGoal, 15f, clamp(1f - currentKnobBounce, 0.05f, 1f), dt)
                    }
                    val travelling = !isDragging && abs(sim.posSpring.x - chGoal) > 0.08f
                    val mPress = stepSpring(sim.pressSpring, if (sim.pressed || travelling) 1f else 0f, GlassSprings.Press, dt)
                    val lOmega = (2f * PI.toFloat()) / if (sim.pressed) GlassLight.RISE else GlassLight.FADE
                    val lZeta = if (sim.pressed) clamp(1f - GlassLight.RISE_BOUNCE, 0.05f, 1f) else 1f
                    val mLight = stepSpring(sim.lightSpring, if (sim.pressed && GlassLight.on) 1f else 0f, lOmega, lZeta, dt)

                    frameTick++
                    keepRunning = mPos || mPress || mLight || sim.pressed || isDragging
                }
                if (!keepRunning) break
            }
            sim.animating = false
            frameTick++
        }
    }

    Row(
        modifier = modifier.alpha(if (disabled) 0.4f else 1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(width = (trackW * unitDp).dp, height = size.heightDp.dp)
                .pointerInput(disabled, haptics) {
                    if (disabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        sim.pressed = true
                        wakeChannel.trySend(Unit)
                        val downX = down.position.x / density
                        val startPos = sim.posSpring.x
                        var moved = false
                        val samples = ArrayDeque<Pair<Long, Float>>()
                        samples.addLast(System.currentTimeMillis() to downX)

                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id }
                            if (ch == null || !ch.pressed) {
                                sim.pressed = false
                                val nowMs = System.currentTimeMillis()
                                val finalDrag = sim.dragPos
                                sim.dragPos = null
                                val wasChecked = currentChecked
                                if (!moved) {
                                    haptics.fire(GlassHapticKind.Toggle)
                                    currentOnCheckedChange(!wasChecked)
                                } else {
                                    val oldest = samples.firstOrNull { nowMs - it.first <= 160L } ?: samples.firstOrNull()
                                    val newest = samples.lastOrNull()
                                    val dtMs = if (oldest != null && newest != null) newest.first - oldest.first else 0L
                                    val speed = if (dtMs in 5L..160L && oldest != null && newest != null) {
                                        (newest.second - oldest.second) / dtMs.toFloat()
                                    } else {
                                        0f
                                    }
                                    val next = if (abs(speed) >= 0.11f) speed > 0f else (finalDrag ?: 0f) > 0.5f
                                    if (next != wasChecked) {
                                        haptics.fire(GlassHapticKind.Toggle)
                                        currentOnCheckedChange(next)
                                    }
                                }
                                wakeChannel.trySend(Unit)
                                break
                            }
                            val curX = ch.position.x / density
                            val dx = curX - downX
                            if (!moved && abs(dx) > 3f) moved = true
                            if (moved) {
                                ch.consume()
                                sim.dragPos = clamp(startPos + dx / max(travel * currentUnitDp, 1f))
                                val nowMs = System.currentTimeMillis()
                                samples.addLast(nowMs to curX)
                                while (samples.size > 8 && nowMs - samples.first().first > 120L) samples.removeFirst()
                                wakeChannel.trySend(Unit)
                            }
                        }
                    }
                }
                .drawBehind {
                    @Suppress("UNUSED_VARIABLE")
                    val t = frameTick
                    val k = (knobH * lensScale) / 120f
                    val opt = scaleControlOptics(ControlOptics.SliderDefaults, k).copy(
                        refraction = refraction,
                        cornerRadius = 999f,
                    )
                    val cx = marginX + pad + knobW / 2f + sim.posSpring.x * travel
                    val cy = marginTop + trackH / 2f
                    val lens = pressedControlLens(
                        press = sim.pressSpring.x,
                        restW = knobW,
                        restH = knobH,
                        lensW = knobW * lensScale,
                        lensH = knobH * lensScale,
                        frostAtRest = 1f,
                        o = opt,
                        x = cx,
                        y = cy,
                        frostCenter = ControlTokens.WhiteFrostCenter,
                        frostEdge = ControlTokens.WhiteFrostEdge,
                    )
                    val canvasWDp = (trackW + 2f * marginX) * unitDp
                    val canvasHDp = (trackH + marginTop + marginBottom) * unitDp
                    val fillColor = accentColor ?: tokens.accent
                    val lightSpanDu = clamp(GlassLight.SIZE * 2f * max(lens.hx, lens.hy) * unitDp, GlassLight.SIZE_MIN, GlassLight.SIZE_MAX) / unitDp
                    val lightAmt = clamp(sim.lightSpring.x) * (if (isDark) GlassLight.STRENGTH_DARK else GlassLight.STRENGTH)

                    val key = (if (isDark) 1L else 0L) * 31L +
                        surfaceColor.value.toLong() * 37L +
                        fillColor.value.toLong() * 41L +
                        (sim.posSpring.x * 10000f).roundToInt().toLong() * 43L +
                        size.heightDp.toBits().toLong() * 47L

                    drawControlGlass(
                        canvasWidthDp = canvasWDp,
                        canvasHeightDp = canvasHDp,
                        offsetXDp = -marginX * unitDp,
                        offsetYDp = -marginTop * unitDp,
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
                        forceRedraw = sim.animating || sim.pressed || sim.dragPos != null,
                    ) {
                        val uPx = unitDp * density
                        val tx = marginX * uPx
                        val ty = marginTop * uPx
                        val tw = trackW * uPx
                        val th = trackH * uPx
                        val rad = CornerRadius(th / 2f, th / 2f)

                        drawRoundRect(
                            color = tokens.track,
                            topLeft = Offset(tx, ty),
                            size = Size(tw, th),
                            cornerRadius = rad,
                        )
                        val op = clamp(sim.posSpring.x)
                        if (op > 0.005f) {
                            drawRoundRect(
                                color = fillColor.copy(alpha = op),
                                topLeft = Offset(tx, ty),
                                size = Size(tw, th),
                                cornerRadius = rad,
                            )
                        }
                    }
                },
        )

        if (label != null || description != null) {
            Column {
                if (label != null) {
                    Text(text = label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = tokens.text)
                }
                if (description != null) {
                    Text(text = description, fontSize = 12.sp, color = tokens.textMuted)
                }
            }
        }
    }
}
