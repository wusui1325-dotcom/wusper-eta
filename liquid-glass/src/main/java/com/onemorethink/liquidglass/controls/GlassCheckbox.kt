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
import com.onemorethink.liquidglass.engine.GlassLight
import com.onemorethink.liquidglass.engine.GlassSprings
import com.onemorethink.liquidglass.engine.LocalGlassIsDark
import com.onemorethink.liquidglass.engine.LocalGlassSurfaceColor
import com.onemorethink.liquidglass.engine.Spring
import com.onemorethink.liquidglass.engine.clamp
import com.onemorethink.liquidglass.engine.stepSpring
import com.onemorethink.liquidglass.engine.toRgb
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max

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
    val marginX = 40f
    val marginTop = 40f
    val marginBottom = 120f
    val unitDp = size.boxDp / boxDu
    val radiusDu = if (shape == GlassCheckboxShape.Circle) 50f else 30f

    val fillSpring = remember { Spring(if (checked) 1f else 0f, 0f) }
    val pressSpring = remember { Spring(0f, 0f) }
    val lightSpring = remember { Spring(0f, 0f) }
    var pressed by remember { mutableStateOf(false) }
    var frameTick by remember { mutableLongStateOf(0L) }

    val layer = rememberGraphicsLayer()
    val cache = remember { ControlGlassCache() }
    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ControlGlassShader.create() else null
    }

    val targetFill = if (checked) 1f else 0f
    val needsTick = pressed ||
        abs(fillSpring.x - targetFill) > 5e-4f || abs(fillSpring.v) > 0.005f ||
        abs(pressSpring.x) > 5e-4f || abs(pressSpring.v) > 0.005f ||
        abs(lightSpring.x) > 5e-4f

    LaunchedEffect(needsTick, targetFill, pressed) {
        if (!needsTick) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (lastNanos == 0L) 1f / 60f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = now
                val mFill = stepSpring(fillSpring, targetFill, 18f, 1f, dt)
                val mPress = stepSpring(pressSpring, if (pressed) 1f else 0f, GlassSprings.Press, dt)
                val lOmega = (2f * PI.toFloat()) / if (pressed) GlassLight.RISE else GlassLight.FADE
                val lZeta = if (pressed) clamp(1f - GlassLight.RISE_BOUNCE, 0.05f, 1f) else 1f
                val mLight = stepSpring(lightSpring, if (pressed && GlassLight.on) 1f else 0f, lOmega, lZeta, dt)
                frameTick++
                if (!mFill && !mPress && !mLight && !pressed) return@withFrameNanos
            }
            if (!pressed && abs(fillSpring.x - targetFill) <= 5e-4f && abs(fillSpring.v) <= 0.005f &&
                abs(pressSpring.x) <= 5e-4f && abs(pressSpring.v) <= 0.005f && abs(lightSpring.x) <= 5e-4f
            ) break
        }
    }

    val currentChecked by rememberUpdatedState(checked)
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)

    Row(
        modifier = modifier
            .alpha(if (disabled) 0.4f else 1f)
            .pointerInput(disabled) {
                if (disabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id }
                        if (ch == null || !ch.pressed) {
                            val inside = ch != null &&
                                ch.position.x in 0f..this.size.width.toFloat() &&
                                ch.position.y in 0f..this.size.height.toFloat()
                            pressed = false
                            if (inside) currentOnCheckedChange(!currentChecked)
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
                    val scaled = scaleControlOptics(ControlOptics.SliderDefaults, (100f * 1.2f * swell) / 120f)
                    val opt = scaled.copy(
                        restRefraction = scaled.refraction * 0.55f,
                        cornerRadius = radiusDu * 1.2f * swell,
                    )
                    val baseLens = pressedControlLens(
                        press = pressSpring.x,
                        restW = 120f,
                        restH = 120f,
                        lensW = 120f * swell,
                        lensH = 120f * swell,
                        frostAtRest = 0f,
                        o = opt,
                        x = marginX + 50f,
                        y = marginTop + 50f,
                    )
                    val lens = baseLens.copy(radius = radiusDu * (baseLens.hy / 50f))
                    val canvasWDp = 180f * unitDp
                    val canvasHDp = 260f * unitDp
                    val fillColor = accentColor ?: tokens.accent
                    val lightSpanDu = clamp(GlassLight.SIZE * 2f * max(lens.hx, lens.hy) * unitDp, GlassLight.SIZE_MIN, GlassLight.SIZE_MAX) / unitDp
                    val lightAmt = clamp(lightSpring.x) * (if (isDark) GlassLight.STRENGTH_DARK else GlassLight.STRENGTH)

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
                        cache = cache,
                        contentKey = Triple(fillSpring.x, fillColor, shape),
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

                        val p = clamp(fillSpring.x)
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
                            val fullPath = Path().apply {
                                moveTo(cx - 0.27f * b, cy + 0.02f * b)
                                lineTo(cx - 0.08f * b, cy + 0.20f * b)
                                lineTo(cx + 0.29f * b, cy - 0.20f * b)
                            }
                            val pm = PathMeasure()
                            pm.setPath(fullPath, false)
                            val partial = Path()
                            pm.getSegment(0f, pm.length * p, partial, true)
                            drawPath(
                                path = partial,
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
