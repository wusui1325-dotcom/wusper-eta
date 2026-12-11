package com.liquidglass.ui.engine

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Optical material presets ported from Liquid Glass UI (`bilalgursen/liquid-glass`).
 *
 * - [Clear]: bends and disperses what lies behind it with minimal tint.
 * - [Tinted]: carries a saturated fill colour in the centre that thins towards the rim.
 * - [Frosted]: blurs and tints the backdrop so body text remains legible while the rim bends content.
 */
enum class GlassMaterial {
    Clear,
    Tinted,
    Frosted,
}

@Immutable
data class GlassOpticalSpec(
    val material: GlassMaterial = GlassMaterial.Clear,
    val tintColor: Color = Color(0xFFFFFFFF),
    val tintAlpha: Float = 0.14f,
    val surfaceColor: Color = Color(0xFFF5F7FA),
    val refractStrength: Float = 18f,
    val magnify: Float = 0.08f,
    val dispersion: Float = 0.35f,
    val bevelRatio: Float = 0.32f,
    val bendCurve: Float = 2.4f,
    val frostBlurRadius: Float = 0f,
    val frostMix: Float = 0f,
    val saturation: Float = 1.15f,
    val rimStrength: Float = 0.85f,
    val fresnelStrength: Float = 0.28f,
    val innerShade: Float = 0.18f,
    val topReflection: Float = 0.22f,
    val edgeClear: Float = 0.38f,
    val borderColor: Color = Color.White,
    val borderAlpha: Float = 0.55f,
    val borderWidthPx: Float = 1.5f,
) {
    companion object {
        fun clear(
            tintColor: Color = Color.White,
            tintAlpha: Float = 0.12f,
        ) = GlassOpticalSpec(
            material = GlassMaterial.Clear,
            tintColor = tintColor,
            tintAlpha = tintAlpha,
            refractStrength = 20f,
            magnify = 0.09f,
            dispersion = 0.42f,
            bevelRatio = 0.34f,
            bendCurve = 2.3f,
            frostBlurRadius = 0f,
            frostMix = 0f,
            saturation = 1.22f,
            rimStrength = 0.92f,
            fresnelStrength = 0.32f,
            innerShade = 0.16f,
            topReflection = 0.24f,
        )

        fun tinted(
            tintColor: Color = Color(0xFF0EA5E9),
            tintAlpha: Float = 0.72f,
        ) = GlassOpticalSpec(
            material = GlassMaterial.Tinted,
            tintColor = tintColor,
            tintAlpha = tintAlpha,
            refractStrength = 14f,
            magnify = 0.06f,
            dispersion = 0.25f,
            bevelRatio = 0.32f,
            bendCurve = 2.2f,
            frostBlurRadius = 4f,
            frostMix = 0.35f,
            saturation = 1.15f,
            rimStrength = 0.95f,
            fresnelStrength = 0.34f,
            innerShade = 0.14f,
            topReflection = 0.26f,
            edgeClear = 0.42f,
        )

        fun frosted(
            tintColor: Color = Color(0xFFF8FAFC),
            tintAlpha: Float = 0.46f,
            blurRadius: Float = 18f,
        ) = GlassOpticalSpec(
            material = GlassMaterial.Frosted,
            tintColor = tintColor,
            tintAlpha = tintAlpha,
            refractStrength = 24f,
            magnify = 0.04f,
            dispersion = 0.18f,
            bevelRatio = 0.28f,
            bendCurve = 2.6f,
            frostBlurRadius = blurRadius,
            frostMix = 0.82f,
            saturation = 1.12f,
            rimStrength = 0.78f,
            fresnelStrength = 0.24f,
            innerShade = 0.14f,
            topReflection = 0.18f,
            borderAlpha = 0.50f,
        )
    }
}
