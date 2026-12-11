package com.onemorethink.liquidglass.components

import androidx.compose.ui.unit.Density
import android.graphics.RenderEffect
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.engine.GlassEngineShader
import com.onemorethink.liquidglass.engine.GlassLensSpec
import com.onemorethink.liquidglass.engine.LocalGlassBackdrop
import com.onemorethink.liquidglass.engine.LocalGlassReducedMotion
import com.onemorethink.liquidglass.engine.LocalGlassSurfaceColor
import com.onemorethink.liquidglass.engine.clamp
import com.onemorethink.liquidglass.engine.toRgb
import kotlin.math.max
import kotlin.math.roundToInt
import com.onemorethink.liquidglass.engine.recordLayerSafe

private class BadgeEffectCache {
    var lastKey: Long = 0L
    var hasEffect: Boolean = false
}

/**
 * Verb: **Flow** — 1:1 port of `glass-badge.tsx`.
 * Compact pill (`64 × 22dp`) whose text and `4×4dp` square dots scroll smoothly *inside* the glass
 * (`OPTION_UNITS = 80, OPTICS = 0.9, refract = 19.8, magnify = 0.1, dispersion = 0.12`),
 * refracted and magnified along the curved rim.
 *
 * Performance: caches the AGSL `RenderEffect` per `(devW, devH, color, surfaceColor, tint)` so
 * marquee animation ticks NEVER re-bind uniforms or allocate native `RenderEffect`s (0 JNI churn!),
 * and automatically rests statically at 0% CPU when `LocalGlassReducedMotion` is enabled.
 */
@Composable
fun GlassBadge(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color(0xFF3291FF),
    textColor: Color = Color.White,
    dotColor: Color = textColor,
    speed: Float = 0.4f,
    tint: Float = 0.82f,
    width: Dp = 64.dp,
    height: Dp = 22.dp,
) {
    val density = LocalDensity.current.density
    val backdrop = LocalGlassBackdrop.current
    val surfaceColor = backdrop?.surfaceColor ?: LocalGlassSurfaceColor.current
    val reducedMotion = LocalGlassReducedMotion.current
    val textMeasurer = rememberTextMeasurer()
    val lensLayer = rememberGraphicsLayer()
    val effectCache = remember(lensLayer) { BadgeEffectCache() }
    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) runCatching { GlassEngineShader.acquire() }.getOrNull() else null
    }
    val originHolder = remember { object { var offset = Offset.Zero } }
    var phase by remember { mutableFloatStateOf(0f) }

    val textStyle = remember(textColor) {
        TextStyle(
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.12).sp,
        )
    }
    val textLayout = remember(text, textStyle) { textMeasurer.measure(text, textStyle) }

    LaunchedEffect(speed, reducedMotion) {
        if (speed <= 0f || reducedMotion) {
            phase = 0f
            return@LaunchedEffect
        }
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (lastNanos == 0L) 1f / 60f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = now
                phase = (phase + dt * speed) % 1f
            }
        }
    }

    Box(
        modifier = modifier
            .size(width = width, height = height)
            .onGloballyPositioned { if (it.isAttached) originHolder.offset = it.positionInRoot() }
            .drawBehind {
                val w = size.width / density
                val h = size.height / density
                if (w < 2f || h < 2f) return@drawBehind
                val padX = 6f
                val padTop = 8f
                val padBottom = (h * 0.9f + 6f).roundToInt().toFloat()
                val unit = h / 80f

                val devW = max(2, ((w + 2f * padX) * density).roundToInt())
                val devH = max(2, ((h + padTop + padBottom) * density).roundToInt())
                val padXPx = padX * density
                val padTopPx = padTop * density
                val stridePx = textLayout.size.width + 12f * density

                fun androidx.compose.ui.graphics.drawscope.DrawScope.paintInterior() {
                    drawRect(color = surfaceColor)
                    if (backdrop != null && backdrop.hasContent && !backdrop.layer.isReleased && backdrop.layer !== lensLayer) {
                        val relX = originHolder.offset.x - backdrop.originInRoot.x - padXPx
                        val relY = originHolder.offset.y - backdrop.originInRoot.y - padTopPx
                        translate(left = -relX, top = -relY) {
                            drawLayer(backdrop.layer)
                        }
                    }
                    // Tint fill (`globalAlpha = tint`)
                    drawRoundRect(
                        color = color.copy(alpha = clamp(tint)),
                        topLeft = Offset(padXPx, padTopPx),
                        size = Size(w * density, h * density),
                        cornerRadius = CornerRadius(h * density / 2f, h * density / 2f),
                    )
                    val ty = padTopPx + (h * density - textLayout.size.height) / 2f
                    if (reducedMotion || speed <= 0f) {
                        drawText(
                            textLayoutResult = textLayout,
                            topLeft = Offset(padXPx + (w * density - textLayout.size.width) / 2f, ty),
                        )
                    } else {
                        // Flowing text + 4x4 square dots
                        val scrollPx = phase * stridePx
                        var x = padXPx - scrollPx
                        val dotSize = 4f * density
                        while (x < padXPx + w * density + stridePx) {
                            drawText(
                                textLayoutResult = textLayout,
                                topLeft = Offset(x, ty),
                            )
                            val dotX = x + textLayout.size.width + 6f * density - dotSize / 2f
                            drawRect(
                                color = dotColor,
                                topLeft = Offset(dotX, padTopPx + h * density / 2f - dotSize * 0.42f),
                                size = Size(dotSize, dotSize),
                            )
                            x += stridePx
                        }
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null && !lensLayer.isReleased) {
                    var effectKey = 17L
                    effectKey = effectKey * 31L + devW
                    effectKey = effectKey * 31L + devH
                    effectKey = effectKey * 31L + color.value.toLong()
                    effectKey = effectKey * 31L + surfaceColor.value.toLong()
                    effectKey = effectKey * 31L + tint.toRawBits()
                    effectKey = effectKey * 31L + density.toRawBits()

                    if (!effectCache.hasEffect || effectCache.lastKey != effectKey) {
                        val spec = GlassLensSpec(
                            canvasWidthDp = w + 2f * padX,
                            canvasHeightDp = h + padTop + padBottom,
                            unitDp = unit,
                            cxDp = padX + w / 2f,
                            cyDp = padTop + h / 2f,
                            hxDp = w / 2f,
                            hyDp = h / 2f,
                            radiusDp = 999f,
                            bevel = 33.6f,
                            shadow = 0.1f,
                            shadowSoftness = 27f,
                            shadowOffset = 10.8f,
                            strength = 1f,
                            color = color.toRgb(),
                            surface = surfaceColor.toRgb(),
                            edgeClear = 0f,
                            textured = true,
                            refract = 19.8f,
                            magnify = 0.1f,
                            dispersion = 0.12f,
                            blurCenter = 0f,
                            blurEdge = 2.2f,
                            frost = 0f,
                            mirrorHeightDp = if (tint <= 0.6f) h else 0f,
                        )
                        GlassEngineShader.bindUniforms(shader, spec, density)
                        lensLayer.renderEffect = RenderEffect
                            .createRuntimeShaderEffect(shader, "uBack")
                            .asComposeRenderEffect()
                        effectCache.hasEffect = true
                        effectCache.lastKey = effectKey
                    }

                    if (recordLayerSafe(lensLayer, devW, devH) { paintInterior() }) {
                        translate(left = -padXPx, top = -padTopPx) {
                            drawLayer(lensLayer)
                        }
                    } else {
                        drawRoundRect(
                            color = color.copy(alpha = clamp(tint)),
                            size = size,
                            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                        )
                        drawText(
                            textLayoutResult = textLayout,
                            topLeft = Offset(
                                (size.width - textLayout.size.width) / 2f,
                                (size.height - textLayout.size.height) / 2f,
                            ),
                        )
                    }
                } else {
                    drawRoundRect(
                        color = color.copy(alpha = clamp(tint)),
                        size = size,
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                    )
                    drawText(
                        textLayoutResult = textLayout,
                        topLeft = Offset(
                            (size.width - textLayout.size.width) / 2f,
                            (size.height - textLayout.size.height) / 2f,
                        ),
                    )
                }
            },
    )
}
