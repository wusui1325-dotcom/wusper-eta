package com.onemorethink.liquidglass.engine

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/** RGB triplet in linear-display 0..1 sRGB coordinates (matches `Rgb` in `engine.ts`). */
data class Rgb(val r: Float, val g: Float, val b: Float) {
    fun toColor(alpha: Float = 1f): Color = Color(
        red = clamp(r, 0f, 1f),
        green = clamp(g, 0f, 1f),
        blue = clamp(b, 0f, 1f),
        alpha = clamp(alpha, 0f, 1f),
    )

    companion object {
        val White = Rgb(1f, 1f, 1f)
        val Black = Rgb(0f, 0f, 0f)
        val Brand = Rgb(0x32 / 255f, 0x91 / 255f, 1f)
    }
}

fun Color.toRgb(): Rgb = Rgb(red, green, blue)

fun hexToRgb(hex: String): Rgb {
    val clean = hex.trim().removePrefix("#")
    return when (clean.length) {
        3 -> Rgb(
            r = clean.substring(0, 1).repeat(2).toInt(16) / 255f,
            g = clean.substring(1, 2).repeat(2).toInt(16) / 255f,
            b = clean.substring(2, 3).repeat(2).toInt(16) / 255f,
        )
        6 -> Rgb(
            r = clean.substring(0, 2).toInt(16) / 255f,
            g = clean.substring(2, 4).toInt(16) / 255f,
            b = clean.substring(4, 6).toInt(16) / 255f,
        )
        8 -> Rgb(
            r = clean.substring(2, 4).toInt(16) / 255f,
            g = clean.substring(4, 6).toInt(16) / 255f,
            b = clean.substring(6, 8).toInt(16) / 255f,
        )
        else -> Rgb.White
    }
}

/** Spring parameters: `omega` = angular speed (rad/s), `zeta` = damping ratio (< 1 bounces). */
data class SpringSpec(val omega: Float, val zeta: Float)

/** Mutable damped harmonic oscillator state (`Spring` in `engine.ts`). */
class Spring(var x: Float = 0f, var v: Float = 0f) {
    fun snap(value: Float) {
        x = value
        v = 0f
    }
}

/**
 * Exact analytical damped spring step ported 1:1 from `stepSpring` in `engine.ts` (lines 313-338).
 * Returns `true` while still moving, `false` once settled.
 */
fun stepSpring(s: Spring, target: Float, spec: SpringSpec, dt: Float): Boolean =
    stepSpring(s, target, spec.omega, spec.zeta, dt)

fun stepSpring(s: Spring, target: Float, omega: Float, zeta: Float, dt: Float): Boolean {
    val safeDt = dt.coerceIn(0f, 0.05f)
    val d = s.x - target
    if (zeta > 0.9995f) {
        val b = s.v + omega * d
        val e = exp(-omega * safeDt)
        s.x = target + (d + b * safeDt) * e
        s.v = (s.v - omega * b * safeDt) * e
    } else {
        val wd = omega * sqrt(max(1f - zeta * zeta, 1e-6f))
        val b = (s.v + zeta * omega * d) / wd
        val e = exp(-zeta * omega * safeDt)
        val c = cos(wd * safeDt)
        val sn = sin(wd * safeDt)
        val x = (d * c + b * sn) * e
        s.x = target + x
        s.v = e * wd * (b * c - d * sn) - zeta * omega * x
    }
    val scale = max(1f, abs(target))
    val settled = abs(s.x - target) < 5e-4f * scale && abs(s.v) < 0.005f * scale
    if (settled) {
        s.x = target
        s.v = 0f
    }
    return !settled
}

/**
 * Sub-stepped Euler spring (mass, stiffness, damping) used by `GlassAccordion` tiles and `GlassSearch`.
 * Max substep 0.00025s matches `glass-accordion.tsx`.
 */
fun stepMassSpring(
    s: Spring,
    target: Float,
    stiffness: Float,
    damping: Float,
    mass: Float = 1f,
    dt: Float,
    posTol: Float = 0.05f,
    velTol: Float = 0.5f,
): Boolean {
    var rem = dt.coerceIn(0f, 0.05f)
    val maxStep = 0.00025f
    val invMass = 1f / max(mass, 1e-4f)
    while (rem > 0f) {
        val h = min(rem, maxStep)
        val a = (-stiffness * (s.x - target) - damping * s.v) * invMass
        s.v += a * h
        s.x += s.v * h
        rem -= h
    }
    val settled = abs(s.x - target) < posTol && abs(s.v) < velTol
    if (settled) {
        s.x = target
        s.v = 0f
    }
    return !settled
}

/** Rubber band resistance curve ported 1:1 from `rubberBand` in `engine.ts` (line 704). */
fun rubberBand(offset: Float, limit: Float, resistance: Float = 0.55f): Float {
    if (!(limit > 0f)) return 0f
    return sign(offset) * limit * (1f - 1f / ((abs(offset) * resistance) / limit + 1f))
}

fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

fun clamp(v: Float, lo: Float = 0f, hi: Float = 1f): Float = max(lo, min(hi, v))

fun smooth(a: Float, b: Float, v: Float): Float {
    if (abs(b - a) < 1e-6f) return if (v >= b) 1f else 0f
    val t = clamp((v - a) / (b - a), 0f, 1f)
    return t * t * (3f - 2f * t)
}

fun easeSmooth(t: Float): Float {
    val c = clamp(t, 0f, 1f)
    return c * c * (3f - 2f * c)
}

fun mixRgb(a: Rgb, b: Rgb, t: Float): Rgb = Rgb(
    r = lerp(a.r, b.r, t),
    g = lerp(a.g, b.g, t),
    b = lerp(a.b, b.b, t),
)

fun relativeLuminance(c: Rgb): Float {
    fun lin(v: Float): Float = if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
    return 0.2126f * lin(c.r) + 0.7152f * lin(c.g) + 0.0722f * lin(c.b)
}

fun srgbLuma(c: Rgb): Float = 0.2126f * c.r + 0.7152f * c.g + 0.0722f * c.b

fun contrastRatio(a: Rgb, b: Rgb): Float {
    val la = relativeLuminance(a)
    val lb = relativeLuminance(b)
    return (max(la, lb) + 0.05f) / (min(la, lb) + 0.05f)
}

/** Exact sRGB (0..255 or 0..1) -> OKLab conversion matching `glass-wave-model.ts`. */
fun rgbToOklab(r01: Float, g01: Float, b01: Float): FloatArray {
    fun lin(x: Float): Float = if (x <= 0.04045f) x / 12.92f else ((x + 0.055f) / 1.055f).pow(2.4f)
    val lr = lin(clamp(r01))
    val lg = lin(clamp(g01))
    val lb = lin(clamp(b01))
    val l = cbrt((0.4122214708f * lr + 0.5363325363f * lg + 0.0514459929f * lb).toDouble()).toFloat()
    val m = cbrt((0.2119034982f * lr + 0.6806995451f * lg + 0.1073969566f * lb).toDouble()).toFloat()
    val s = cbrt((0.0883024619f * lr + 0.2817188376f * lg + 0.6299787005f * lb).toDouble()).toFloat()
    return floatArrayOf(
        0.2104542553f * l + 0.7936177850f * m - 0.0040720468f * s,
        1.9779984951f * l - 2.4285922050f * m + 0.4505937099f * s,
        0.0259040371f * l + 0.7827717662f * m - 0.8086757660f * s,
    )
}

fun rgb255ToOklab(r: Int, g: Int, b: Int): FloatArray =
    rgbToOklab(r / 255f, g / 255f, b / 255f)

/** 24-step binary-search cubic-bezier evaluator matching `glass-wave-model.ts` & CSS easing. */
fun cubicBezier(x1: Float, y1: Float, x2: Float, y2: Float, x: Float): Float {
    val xc = clamp(x, 0f, 1f)
    if (xc <= 0f) return 0f
    if (xc >= 1f) return 1f
    fun sample(p1: Float, p2: Float, t: Float): Float {
        val u = 1f - t
        return 3f * u * u * t * p1 + 3f * u * t * t * p2 + t * t * t
    }
    var lo = 0f
    var hi = 1f
    for (i in 0 until 24) {
        val mid = 0.5f * (lo + hi)
        if (sample(x1, x2, mid) < xc) lo = mid else hi = mid
    }
    return sample(y1, y2, 0.5f * (lo + hi))
}
