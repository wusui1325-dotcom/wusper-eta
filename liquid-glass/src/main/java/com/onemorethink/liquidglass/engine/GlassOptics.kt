package com.onemorethink.liquidglass.engine

import androidx.compose.ui.graphics.Color

enum class GlassMaterial {
    Clear,
    Tinted,
}

enum class GlassDroplet {
    None,
    Apart,
    Merged,
}

enum class GlassBendMode {
    Edge,
    Radial,
    Bezel,
}

data class GlassDarkOptics(
    val tint: Float? = null,
    val tintColor: Color? = null,
    val borderColor: Color? = null,
    val borderAlpha: Float? = null,
    val outlineColor: Color? = null,
    val outlineAlpha: Float? = null,
)

/**
 * Fine-tuning parameters matching `GlassOptics` in `glass-layer.tsx` (lines 78-148).
 */
data class GlassOptics(
    val tintColor: Color? = null,
    val borderColor: Color? = null,
    val borderAlpha: Float = 0f,
    val borderWidth: Float = 1f,
    val outlineColor: Color? = null,
    val outlineAlpha: Float = 0f,
    val outlineWidth: Float = 1f,
    val frostMix: Float = 1f,
    val frostEdge: Float = 1f,
    val saturation: Float = 1f,
    val clearBlur: Float = 0.35f,
    val clearBlurEdge: Float = 2.2f,
    val refraction: Float = 1f,
    val bendMode: GlassBendMode = GlassBendMode.Edge,
    val bendDepth: Float? = null,
    val bendCurve: Float = 1.6f,
    val dispersion: Float = 0.12f,
    val magnify: Float = 0f,
    val zoom: Float = 1f,
    val rimShine: Float = 0f,
    val light: Float = 1f,
    val rim: Float = 1f,
    val rimWidth: Float = 1f,
    val bevel: Float = 1f,
    val fresnel: Float = 1f,
    val inner: Float = 1f,
    val reflection: Float = 1f,
    val caustic: Float = 1f,
    val mirror: Float = 1f,
    val cursorLight: Boolean = true,
    val shadow: Float = 1f,
    val shadowSoftness: Float = 1f,
    val shadowOffset: Float = 1f,
    val shadowFlush: Boolean = false,
    val dark: GlassDarkOptics? = null,
) {
    companion object {
        val Default = GlassOptics()

        /** Shared optics for frosted cards (`CARD_OPTICS` in `glass-card.tsx`). */
        val Card = GlassOptics(
            bendMode = GlassBendMode.Radial,
            refraction = 1f,
            bendDepth = 0.7f,
            bendCurve = 12f,
            frostMix = 1f,
            frostEdge = 1f,
            saturation = 1.5f,
            dispersion = 0f,
            magnify = 0f,
            light = 0f,
            cursorLight = false,
            shadow = 0f,
            borderColor = Color.Black,
            borderAlpha = 0f,
            borderWidth = 0.95f,
            outlineColor = Color.Black,
            outlineAlpha = 0f,
            outlineWidth = 0.1f,
            dark = GlassDarkOptics(
                tint = 0.62f,
                tintColor = Color(0xFF282828),
                borderColor = Color.White,
                borderAlpha = 0.45f,
                outlineColor = Color.Black,
                outlineAlpha = 0.17f,
            ),
        )

        /** Shared optics for popups, dialogs, accordions, toasts (`SURFACE_CARD` / `PANE`). */
        val Surface = GlassOptics(
            bendMode = GlassBendMode.Radial,
            refraction = 1f,
            bendDepth = 0.7f,
            bendCurve = 12f,
            frostMix = 0.89f,
            frostEdge = 1.15f,
            saturation = 1.5f,
            dispersion = 0f,
            magnify = 0f,
            light = 0f,
            cursorLight = false,
            shadow = 0f,
            borderColor = Color.Black,
            borderAlpha = 0.08f,
            borderWidth = 0.3f,
            dark = GlassDarkOptics(
                tint = 0.6f,
                tintColor = Color.Black,
                borderColor = Color.White,
                borderAlpha = 0.79f,
            ),
        )

        /** Shared optics for `GlassSearch` and `GlassInput`. */
        val Field = GlassOptics(
            outlineColor = Color.Black,
            outlineAlpha = 0.13f,
            outlineWidth = 0.85f,
            inner = 0.25f,
            reflection = 0.25f,
            caustic = 0.25f,
            rim = 0.75f,
            mirror = 0.25f,
            saturation = 2f,
            shadow = 1.74f,
            shadowSoftness = 4.17f,
            shadowOffset = 1.82f,
            shadowFlush = true,
        )
    }
}

data class GlassDropletSpec(
    val x: Float,
    val y: Float = 0f,
    val r: Float,
    val k: Float,
)

data class GlassBlobMaterial(
    val frost: Float,
    val blur: Float,
    val bendCurve: Float = 1.6f,
    val bendDepth: Float = 1f,
    val borderAlpha: Float = 0f,
    val borderWidth: Float = 0f,
    val color: Rgb? = null,
    val saturation: Float? = null,
    val borderShade: Float = 1f,
)

data class GlassBlobSpec(
    val x: Float,
    val y: Float,
    val hx: Float,
    val hy: Float,
    val r: Float,
    val k: Float,
    val neckX: Float = 0f,
    val neckW: Float = 0f,
    val fadeAmount: Float = 0f,
    val fadeReach: Float = 0.5f,
    val material: GlassBlobMaterial? = null,
)

data class GlassOutlineSpec(
    val color: Rgb,
    val alpha: Float,
    val width: Float,
)

data class GlassBezelSpec(
    val depth: Float,
    val bend: Float,
    val zoom: Float = 1f,
    val split: Float = 0f,
    val shine: Float = 0f,
)

data class GlassGlowSpec(
    val x: Float = 0f,
    val y: Float = 0f,
    val r: Float = 1f,
    val amount: Float = 0f,
    val blob: Float = 1f,
    val haloAroundBlob: Boolean = false,
    val haloAmount: Float = 0f,
)

data class GlassLightSpec(
    val x: Float = 0f,
    val y: Float = 0f,
    val r: Float = 1f,
    val amount: Float = 0f,
)

/** Neighboring button melted via COHESION (in current lens's design units). */
data class GlassNearSpec(
    val x: Float,
    val y: Float,
    val hx: Float,
    val hy: Float,
    val r: Float,
    val fieldR: Float,
    val softness: Float,
    val bevel: Float,
    val tint: Rgb,
    val tintFrost: Float,
    val lineColor: Rgb,
    val lineAlpha: Float,
    val refract: Float,
    val isClear: Boolean,
    val lineWidth: Float,
    val lightAngle: Float,
    val shadow: Float,
    val shadowSoft: Float,
    val shadowOffset: Float,
    val unitScale: Float,
    val mirrorDeep: Float,
    val mirrorReach: Float,
    val mirrorSoft: Float,
    val mirrorRatio: Float,
    val glowX: Float = 0f,
    val glowY: Float = 0f,
    val glowR: Float = 1f,
    val glowAmount: Float = 0f,
    val lightX: Float = 0f,
    val lightY: Float = 0f,
    val lightR: Float = 1f,
    val lightAmount: Float = 0f,
    val isOver: Boolean = false,
    val join: Float = 0f,
)

/**
 * Complete per-frame lens specification matching `GlassLens` in `engine.ts` (lines 23-205).
 * Lengths are in DP unless explicitly noted in design units (`bevel`, `band`, `refract`, `shadowSoftness`, `shadowOffset`).
 */
data class GlassLensSpec(
    val canvasWidthDp: Float,
    val canvasHeightDp: Float,
    val unitDp: Float,
    val cxDp: Float,
    val cyDp: Float,
    val hxDp: Float,
    val hyDp: Float,
    val radiusDp: Float,
    val cornersDp: FloatArray? = null,
    val bodyXDp: Float = 0f,
    val droplet: GlassDropletSpec? = null,
    val droplets: List<GlassDropletSpec> = emptyList(),
    val blob: GlassBlobSpec? = null,
    val bevel: Float,
    val band: Float? = null,
    val shadow: Float,
    val shadowSoftness: Float,
    val shadowOffset: Float,
    val shadowFlush: Boolean = false,
    val strength: Float = 1f,
    val color: Rgb,
    val surface: Rgb,
    val edgeClear: Float = 0.2f,
    val border: Rgb? = null,
    val borderAlpha: Float = 1f,
    val borderWidthDp: Float = 1f,
    val outline: GlassOutlineSpec? = null,
    val textured: Boolean = true,
    val refract: Float = 44f,
    val magnify: Float = 0f,
    val dispersion: Float = 0.12f,
    val blurCenter: Float = 0.35f,
    val blurEdge: Float = 2.2f,
    val frost: Float = 0.6f,
    val blurDp: Float = 0f,
    val blurMix: Float = 1f,
    val radialFraction: Float = 0f,
    val viewportWidthDp: Float = 393f,
    val viewportHeightDp: Float = 852f,
    val bezel: GlassBezelSpec? = null,
    val mirrorHeightDp: Float = 0f,
    val optics: GlassOptics = GlassOptics.Default,
    val lightDirX: Float = 0f,
    val lightDirY: Float = -1f,
    val lightMix: Float = 0f,
    val glow: GlassGlowSpec? = null,
    val light: GlassLightSpec? = null,
    val nears: List<GlassNearSpec> = emptyList(),
)
