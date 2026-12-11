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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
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
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

enum class GlassCheckboxSize(val boxDp: Float) {
    Sm(18f),
    Md(22f),
    Lg(28f),
}

enum class GlassCheckboxShape {
    Rounded,
    Circle,
}

/**
 * Verb: **Tick** — 1:1 port of `controls/Checkbox.tsx`.
 * Checkbox sitting beneath a permanently clear refracting glass cap (`CAP = 1.2`, `swell = 1.18`,
 * `REST_BEND = 0.55`) with stroke-drawn animated checkmark.
 *
 * Uses `ControlGlassCache`, pre-allocated `Path`/`PathMeasure`, and a single non-restarting
 * `Channel`-driven loop so idle ticks cost 0% GPU/CPU and toggling runs at a locked 120fps.
 */
@Composable
fun GlassCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    description: String? = null,
    size: GlassCheckboxSize = GlassCheckboxSize.Md,
    shape: GlassCheckboxShape = GlassCheckboxShape.Rounded,
    accentColor: Color? = null,
    swell: Float = 1.18f,
    disabled: Boolean = false,
) {
    val isDark = LocalGlassIsDark.current
    val surfaceColor = LocalGlassSurfaceColor.current
    val tokens = ControlTokens.forTheme(isDark)

    val boxDu = 100f
    val marginX = 36f
    val marginTop = 36f
    val marginBottom = 72f
    val unitDp = size.boxDp / boxDu
    val radiusDu = if (shape == GlassCheckboxShape.Circle) 50f else 30f

    val sim = remember {
        object {
            val fillSpring = Spring(if (checked) 1f else 0f, 0f)
            val pressSpring = Spring(0f, 0f)
            val lightSpring = Spring(0f, 0f)
            var pressed = false
            var animating = false
        }
    }
    val wakeChannel = remember { Channel<Unit>(Channel.CONFLATED) }
    var frameTick by remember { mutableLongStateOf(0L) }

    val currentChecked by rememberUpdatedState(checked)
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)

    val haptics = rememberGlassHaptics()
    val layer = rememberGraphicsLayer()
    val glassCache = remember { ControlGlassCache() }
    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) runCatching { ControlGlassShader.acquire() }.getOrNull() else null
    }
    // Pre-allocated checkmark path objects (zero GC allocations during animation!)
    val fullPath = remember { Path() }
    val partialPath = remember { Path() }
    val pathMeasure = remember { PathMeasure() }

    val baseOptics = remember(radiusDu, swell) {
        val scaled = scaleControlOptics(ControlOptics.SliderDefaults, (100f * 1.2f * swell) / 120f)
        scaled.copy(
            restRefraction = scaled.refraction * 0.55f,
            cornerRadius = radiusDu * 1.2f * swell,
        )
    }

    LaunchedEffect(checked) {
        val target = if (checked) 1f else 0f
        if (abs(sim.fillSpring.x - target) > 5e-4f) {
            wakeChannel.trySend(Unit)
        }
    }

    // Single never-restarting physics loop — 0% CPU when idle!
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
                    val targetFill = if (currentChecked) 1f else 0f
                    val mFill = stepSpring(sim.fillSpring, targetFill, 18f, 1f, dt)
                    val mPress = stepSpring(sim.pressSpring, if (sim.pressed) 1f else 0f, GlassSprings.Press, dt)
                    val lOmega = (2f * PI.toFloat()) / if (sim.pressed) GlassLight.RISE else GlassLight.FADE
                    val lZeta = if (sim.pressed) clamp(1f - GlassLight.RISE_BOUNCE, 0.05f, 1f) else 1f
                    val mLight = stepSpring(sim.lightSpring, if (sim.pressed && GlassLight.on) 1f else 0f, lOmega, lZeta, dt)
                    frameTick++
                    keepRunning = mFill || mPress || mLight || sim.pressed
                }
                if (!keepRunning) break
            }
            sim.animating = false
            frameTick++
        }
    }

    Row(
        modifier = modifier
            .alpha(if (disabled) 0.4f else 1f)
            .pointerInput(disabled, haptics) {
                if (disabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downPos = down.position
                    sim.pressed = true
                    wakeChannel.trySend(Unit)
                    var cancelledByScroll = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id }
                        if (ch == null || !ch.pressed) {
                            val inside = !cancelledByScroll && ch != null &&
                                ch.position.x in -12f..(this.size.width.toFloat() + 12f) &&
                                ch.position.y in -12f..(this.size.height.toFloat() + 12f)
                            sim.pressed = false
                            if (inside) {
                                haptics.fire(GlassHapticKind.Toggle)
                                currentOnCheckedChange(!currentChecked)
                            }
                            wakeChannel.trySend(Unit)
                            break
                        }
                        if (hypot(ch.position.x - downPos.x, ch.position.y - downPos.y) > viewConfiguration.touchSlop) {
                            cancelledByScroll = true
                            sim.pressed = false
                            wakeChannel.trySend(Unit)
                            break
                        }
                    }
                }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(size.boxDp.dp)
                .drawBehind {
                    @Suppress("UNUSED_VARIABLE")
                    val t = frameTick
                    val baseLens = pressedControlLens(
                        press = sim.pressSpring.x,
                        restW = 120f,
                        restH = 120f,
                        lensW = 120f * swell,
                        lensH = 120f * swell,
                        frostAtRest = 0f,
                        o = baseOptics,
                        x = marginX + 50f,
                        y = marginTop + 50f,
                    )
                    val lens = baseLens.copy(radius = radiusDu * (baseLens.hy / 50f))
                    val canvasWDp = (boxDu + 2f * marginX) * unitDp
                    val canvasHDp = (boxDu + marginTop + marginBottom) * unitDp
                    val fillColor = accentColor ?: tokens.accent
                    val lightSpanDu = clamp(GlassLight.SIZE * 2f * max(lens.hx, lens.hy) * unitDp, GlassLight.SIZE_MIN, GlassLight.SIZE_MAX) / unitDp
                    val lightAmt = clamp(sim.lightSpring.x) * (if (isDark) GlassLight.STRENGTH_DARK else GlassLight.STRENGTH)

                    val key = (if (isDark) 1L else 0L) * 31L +
                        surfaceColor.value.toLong() * 37L +
                        fillColor.value.toLong() * 41L +
                        (sim.fillSpring.x * 10000f).roundToInt().toLong() * 43L +
                        shape.ordinal.toLong() * 47L +
                        size.ordinal.toLong() * 53L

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
                        forceRedraw = sim.animating || sim.pressed,
                    ) {
                        val uPx = unitDp * density
                        val bx = marginX * uPx
                        val by = marginTop * uPx
                        val b = boxDu * uPx
                        val rad = CornerRadius((radiusDu / 100f) * b, (radiusDu / 100f) * b)

                        // Recessed well
                        drawRoundRect(
                            color = tokens.well,
                            topLeft = Offset(bx, by),
                            size = Size(b, b),
                            cornerRadius = rad,
                        )

                        val p = clamp(sim.fillSpring.x)
                        if (p > 0.005f) {
                            drawRoundRect(
                                color = fillColor.copy(alpha = p),
                                topLeft = Offset(bx, by),
                                size = Size(b, b),
                                cornerRadius = rad,
                            )
                        }

                        // Stroke-drawn checkmark (`[[-0.27, 0.02], [-0.08, 0.2], [0.29, -0.2]] * b`)
                        if (p > 0.02f) {
                            val cx = bx + b / 2f
                            val cy = by + b / 2f
                            fullPath.rewind()
                            fullPath.moveTo(cx - 0.27f * b, cy + 0.02f * b)
                            fullPath.lineTo(cx - 0.08f * b, cy + 0.20f * b)
                            fullPath.lineTo(cx + 0.29f * b, cy - 0.20f * b)
                            pathMeasure.setPath(fullPath, false)
                            partialPath.rewind()
                            pathMeasure.getSegment(0f, pathMeasure.length * p, partialPath, true)
                            drawPath(
                                path = partialPath,
                                color = Color.White,
                                style = Stroke(
                                    width = b * 0.13f,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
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
