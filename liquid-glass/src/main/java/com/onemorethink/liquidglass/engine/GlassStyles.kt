package com.onemorethink.liquidglass.engine

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Curated Liquid Glass visual finish preset combining [material], [tint], [optics], and
 * optional [tintedColor] / [contentColor] so any component (`GlassButton`, `GlassCard`,
 * `GlassLayerBox`) can adopt rich optical styles in a single line.
 */
@Immutable
data class GlassStylePreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val material: GlassMaterial = GlassMaterial.Clear,
    val tint: Float = 0.6f,
    val optics: GlassOptics = GlassOptics.Default,
    val tintedColor: Color = Color(0xFF0A6CFF),
    val contentColor: Color? = null,
    val swatch: Color = Color(0xFFFFFFFF),
)

/**
 * Ready-to-use Liquid Glass optical finishes covering ultra-clear crystal, Glisse optical bezel,
 * frosted architectural milk, smoked obsidian, and translucent gemstone tints.
 */
object GlassStyles {
    /** Classic iOS 26 / liquidglass.onemorethink.dev clear balanced lens. */
    val AppleDefault = GlassStylePreset(
        id = "apple-default",
        name = "Liquid Clear",
        subtitle = "Signature balanced edge bend & soft frost",
        material = GlassMaterial.Clear,
        tint = 0.35f,
        optics = GlassOptics.Default,
        swatch = Color(0xFFE5E7EB),
    )

    /** Water-like optical crystal with crisp edge refraction and rainbow dispersion. */
    val Crystal = GlassStylePreset(
        id = "crystal",
        name = "Pure Crystal",
        subtitle = "Zero tint, vivid prism dispersion & clear lens",
        material = GlassMaterial.Clear,
        tint = 0.04f,
        optics = GlassOptics.Default.copy(
            refraction = 1.18f,
            dispersion = 1.35f,
            frostBlur = 0.8f,
            frostMix = 0.25f,
            saturation = 1.35f,
            rim = 1.2f,
            caustic = 1.25f,
        ),
        swatch = Color(0xFFF8FAFC),
    )

    /** Signature curved-bezel Glisse optics with diagonal specular rim shine & spectral split. */
    val GlisseBezel = GlassStylePreset(
        id = "glisse-bezel",
        name = "Glisse Bezel",
        subtitle = "Curved optical bezel with diagonal rim glint",
        material = GlassMaterial.Clear,
        tint = 0.14f,
        optics = GlassOptics.Default.copy(
            bendMode = GlassBendMode.Bezel,
            bendDepth = 0.32f,
            refraction = 1.15f,
            dispersion = 1.35f,
            zoom = 1.06f,
            bezelShine = 0.92f,
            frostBlur = 0.6f,
            frostMix = 0.2f,
            saturation = 1.3f,
        ),
        swatch = Color(0xFFCBD5E1),
    )

    /** Soft diffused architectural frosted glass tuned for maximum legibility over busy scenes. */
    val FrostedMilk = GlassStylePreset(
        id = "frosted-milk",
        name = "Frosted Milk",
        subtitle = "Silky 14dp Gaussian diffusion & soft rim",
        material = GlassMaterial.Clear,
        tint = 0.68f,
        optics = GlassOptics.Surface.copy(
            frostBlur = 14f,
            frostMix = 0.94f,
            saturation = 1.35f,
            borderAlpha = 0.14f,
        ),
        swatch = Color(0xFFF1F5F9),
    )

    /** Smoked dark obsidian lens with vivid specular rim on both light and dark canvases. */
    val Obsidian = GlassStylePreset(
        id = "obsidian",
        name = "Obsidian",
        subtitle = "Deep smoked lens with crisp rim highlight",
        material = GlassMaterial.Clear,
        tint = 0.72f,
        optics = GlassOptics.Default.copy(
            tintColor = Color(0xFF0D0E12),
            borderColor = Color.White,
            borderAlpha = 0.28f,
            borderWidth = 0.6f,
            frostBlur = 8f,
            frostMix = 0.85f,
            saturation = 1.4f,
            rim = 1.15f,
        ),
        contentColor = Color.White,
        swatch = Color(0xFF18181B),
    )

    /** Translucent ocean sapphire glass with rich saturation. */
    val Sapphire = GlassStylePreset(
        id = "sapphire",
        name = "Sapphire",
        subtitle = "Translucent cobalt glass with bright edge",
        material = GlassMaterial.Clear,
        tint = 0.56f,
        optics = GlassOptics.Default.copy(
            tintColor = Color(0xFF0A6CFF),
            borderColor = Color(0xFF93C5FD),
            borderAlpha = 0.42f,
            borderWidth = 0.6f,
            frostBlur = 6f,
            frostMix = 0.78f,
            saturation = 1.45f,
            dispersion = 1.15f,
        ),
        tintedColor = Color(0xFF0A6CFF),
        contentColor = Color.White,
        swatch = Color(0xFF0A6CFF),
    )

    /** Botanical emerald glass with luminous rim caustic. */
    val Emerald = GlassStylePreset(
        id = "emerald",
        name = "Emerald",
        subtitle = "Botanical translucent green optical finish",
        material = GlassMaterial.Clear,
        tint = 0.54f,
        optics = GlassOptics.Default.copy(
            tintColor = Color(0xFF059669),
            borderColor = Color(0xFF6EE7B7),
            borderAlpha = 0.4f,
            borderWidth = 0.6f,
            frostBlur = 6f,
            frostMix = 0.76f,
            saturation = 1.4f,
        ),
        tintedColor = Color(0xFF059669),
        contentColor = Color.White,
        swatch = Color(0xFF10B981),
    )

    /** Warm sunlit amber glass with golden internal bounce. */
    val AmberGold = GlassStylePreset(
        id = "amber-gold",
        name = "Amber Gold",
        subtitle = "Warm solar glass with golden rim sheen",
        material = GlassMaterial.Clear,
        tint = 0.52f,
        optics = GlassOptics.Default.copy(
            tintColor = Color(0xFFD97706),
            borderColor = Color(0xFFFDE68A),
            borderAlpha = 0.45f,
            borderWidth = 0.6f,
            frostBlur = 5.5f,
            frostMix = 0.72f,
            saturation = 1.5f,
            caustic = 1.4f,
        ),
        tintedColor = Color(0xFFD97706),
        contentColor = Color.White,
        swatch = Color(0xFFF59E0B),
    )

    /** Delicate translucent rose quartz finish. */
    val RoseQuartz = GlassStylePreset(
        id = "rose-quartz",
        name = "Rose Quartz",
        subtitle = "Soft coral-pink glass with prism dispersion",
        material = GlassMaterial.Clear,
        tint = 0.50f,
        optics = GlassOptics.Default.copy(
            tintColor = Color(0xFFDB2777),
            borderColor = Color(0xFFFBCFE8),
            borderAlpha = 0.42f,
            borderWidth = 0.6f,
            frostBlur = 6f,
            frostMix = 0.75f,
            saturation = 1.45f,
            dispersion = 1.25f,
        ),
        tintedColor = Color(0xFFDB2777),
        contentColor = Color.White,
        swatch = Color(0xFFEC4899),
    )

    /** Deep iridescent violet aurora glass with Bezel refraction. */
    val VioletAurora = GlassStylePreset(
        id = "violet-aurora",
        name = "Violet Aurora",
        subtitle = "Iridescent violet with curved bezel refraction",
        material = GlassMaterial.Clear,
        tint = 0.52f,
        optics = GlassOptics.Default.copy(
            bendMode = GlassBendMode.Bezel,
            bendDepth = 0.28f,
            tintColor = Color(0xFF6D28D9),
            borderColor = Color(0xFFDDD6FE),
            borderAlpha = 0.44f,
            borderWidth = 0.6f,
            bezelShine = 0.75f,
            frostBlur = 5f,
            frostMix = 0.72f,
            saturation = 1.5f,
            dispersion = 1.3f,
        ),
        tintedColor = Color(0xFF7C3AED),
        contentColor = Color.White,
        swatch = Color(0xFF7C3AED),
    )

    /** Complete catalog of curated Liquid Glass style presets. */
    val all: List<GlassStylePreset> = listOf(
        AppleDefault,
        Crystal,
        GlisseBezel,
        FrostedMilk,
        Obsidian,
        Sapphire,
        Emerald,
        AmberGold,
        RoseQuartz,
        VioletAurora,
    )
}
