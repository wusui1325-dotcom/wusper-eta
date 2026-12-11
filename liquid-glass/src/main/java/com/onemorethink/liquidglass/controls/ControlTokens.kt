package com.onemorethink.liquidglass.controls

import androidx.compose.ui.graphics.Color
import com.onemorethink.liquidglass.engine.Rgb
import com.onemorethink.liquidglass.engine.clamp
import com.onemorethink.liquidglass.engine.hexToRgb
import com.onemorethink.liquidglass.engine.lerp
import kotlin.math.max
import kotlin.math.min

/** Exact tokens from `controls/glass/tokens.ts`. */
data class ControlThemeTokens(
    val surface: Color,
    val track: Color,
    val accent: Color,
    val accentDeep: Color,
    val frostCenter: Rgb,
    val frostEdge: Rgb,
    val text: Color,
    val textMuted: Color,
    val well: Color,
)

object ControlTokens {
    val Light = ControlThemeTokens(
        surface = Color(0xFFDEDFE2),
        track = Color(0xFFC6C5C9),
        accent = Color(0xFF3291FF),
        accentDeep = Color(0xFF02458F),
        frostCenter = hexToRgb("#f9fafc"),
        frostEdge = hexToRgb("#e2e4e9"),
        text = Color(0xFF1D1D1F),
        textMuted = Color(0xFF6E6E75),
        well = Color(0x0E000000), // rgba(0, 0, 0, 0.055)
    )

    val Dark = ControlThemeTokens(
        surface = Color(0xFF17181C),
        track = Color(0xFF34353B),
        accent = Color(0xFF3291FF),
        accentDeep = Color(0xFF02458F),
        frostCenter = hexToRgb("#2a2c31"),
        frostEdge = hexToRgb("#1c1d21"),
        text = Color(0xFFF5F5F7),
        textMuted = Color(0xFF8D8D95),
        well = Color(0x0FFFFFFF), // rgba(255, 255, 255, 0.06)
    )

    val WhiteFrostCenter = hexToRgb("#ffffff")
    val WhiteFrostEdge = hexToRgb("#e9ebef")

    fun forTheme(isDark: Boolean): ControlThemeTokens = if (isDark) Dark else Light
}

/** Exact `GlassOptics` defaults from `controls/glass/physics.ts`. */
data class ControlOptics(
    val refraction: Float = 37f,
    val restRefraction: Float = 6f,
    val bevelWidth: Float = 62f,
    val cornerRadius: Float = 126f,
    val magnification: Float = 0f,
    val dispersion: Float = 0.12f,
    val blurCenter: Float = 0.35f,
    val blurEdge: Float = 2.2f,
    val frostBlur: Float = 4f,
    val rimIntensity: Float = 0.55f,
    val topReflection: Float = 0.3f,
    val innerShading: Float = 0.1f,
    val causticStrength: Float = 0.08f,
    val shadowOpacity: Float = 0.12f,
    val shadowSoftness: Float = 34f,
    val shadowOffset: Float = 22f,
) {
    companion object {
        val SliderDefaults = ControlOptics()
    }
}

fun scaleControlOptics(o: ControlOptics, k: Float): ControlOptics = o.copy(
    refraction = o.refraction * k,
    restRefraction = o.restRefraction * k,
    bevelWidth = o.bevelWidth * k,
    shadowSoftness = o.shadowSoftness * k,
    shadowOffset = o.shadowOffset * k,
)

/** Per-frame control lens parameters in design units (`LensState` in `controls/glass/physics.ts`). */
data class ControlLensState(
    val x: Float,
    val y: Float,
    val hx: Float,
    val hy: Float,
    val radius: Float,
    val bevel: Float,
    val refract: Float,
    val mag: Float,
    val disp: Float,
    val blurCenter: Float,
    val blurEdge: Float,
    val frost: Float,
    val rim: Float,
    val caustic: Float,
    val inner: Float,
    val topRefl: Float,
    val shadowOpacity: Float,
    val shadowSoftness: Float,
    val shadowOffset: Float,
    val stretchX: Float = 1f,
    val stretchY: Float = 1f,
    val shiftX: Float = 0f,
    val frostCenter: Rgb? = null,
    val frostEdge: Rgb? = null,
    val visible: Boolean = true,
)

/** Exact 1:1 port of `pressedLens` in `controls/glass/physics.ts`. */
fun pressedControlLens(
    press: Float,
    restW: Float,
    restH: Float,
    lensW: Float,
    lensH: Float,
    frostAtRest: Float,
    o: ControlOptics = ControlOptics.SliderDefaults,
    x: Float = 0f,
    y: Float = 0f,
    stretchX: Float = 1f,
    stretchY: Float = 1f,
    shiftX: Float = 0f,
    frostCenter: Rgb? = null,
    frostEdge: Rgb? = null,
): ControlLensState {
    val p = clamp(press, -0.12f, 1.15f)
    val pc = clamp(press, 0f, 1f)
    val hx = lerp(restW / 2f, lensW / 2f, p)
    val hy = lerp(restH / 2f, lensH / 2f, p)
    val frost = frostAtRest * (1f - pc)
    val clear = 1f - frost
    val radius = min(lerp(restH / 2f, o.cornerRadius, pc), min(hx, hy) - 1f).coerceAtLeast(0f)
    val bevel = max(lerp(restH * 0.42f, o.bevelWidth, pc), 2f)
    return ControlLensState(
        x = x,
        y = y,
        hx = hx,
        hy = hy,
        radius = radius,
        bevel = bevel,
        refract = lerp(o.restRefraction, o.refraction, pc) * lerp(0.06f, 1f, clear),
        mag = o.magnification * pc,
        disp = o.dispersion * clear,
        blurCenter = lerp(o.blurCenter, o.frostBlur, frost),
        blurEdge = lerp(o.blurEdge, o.frostBlur, frost),
        frost = frost,
        rim = o.rimIntensity * lerp(0.04f, 1f, clear),
        caustic = o.causticStrength * clear,
        inner = o.innerShading * clear,
        topRefl = o.topReflection * clear,
        shadowOpacity = o.shadowOpacity * lerp(0.55f, 1f, pc) * clear,
        shadowSoftness = o.shadowSoftness * lerp(0.6f, 1f, pc),
        shadowOffset = o.shadowOffset * lerp(0.5f, 1f, pc),
        stretchX = stretchX,
        stretchY = stretchY,
        shiftX = shiftX,
        frostCenter = frostCenter,
        frostEdge = frostEdge,
    )
}
