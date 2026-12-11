package com.onemorethink.liquidglass.effects

import com.onemorethink.liquidglass.engine.Rgb
import com.onemorethink.liquidglass.engine.clamp
import com.onemorethink.liquidglass.engine.cubicBezier
import com.onemorethink.liquidglass.engine.lerp
import com.onemorethink.liquidglass.engine.mixRgb
import com.onemorethink.liquidglass.engine.rgb255ToOklab
import com.onemorethink.liquidglass.engine.rgbToOklab
import com.onemorethink.liquidglass.engine.smooth
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Exact 1:1 port of `glass-wave-model.ts` (Distortion Waves 0.1.0 by Jakub Antalik, MIT,
 * adapted by bilalgursen/liquid-glass).
 */
enum class WaveType {
    Vertical,
    Horizontal,
    Center,
}

data class WavePalette(
    val colors: List<Rgb>,
    val ahead: Rgb,
    val behind: Rgb,
)

data class CosinePalette(
    val a: Rgb,
    val b: Rgb,
    val c: Rgb,
    val d: Rgb,
) {
    fun sample(t: Float): Rgb = Rgb(
        r = clamp(a.r + b.r * cos(6.2831855f * (c.r * t + d.r))),
        g = clamp(a.g + b.g * cos(6.2831855f * (c.g * t + d.g))),
        b = clamp(a.b + b.b * cos(6.2831855f * (c.b * t + d.b))),
    )
}

object WavePalettes {
    private fun rgb255(r: Int, g: Int, b: Int) = Rgb(r / 255f, g / 255f, b / 255f)

    val Colorful = WavePalette(
        colors = listOf(
            rgb255(255, 201, 21),
            rgb255(126, 196, 255),
            rgb255(180, 40, 230),
            rgb255(235, 100, 160),
            rgb255(255, 176, 122),
            rgb255(154, 160, 255),
            rgb255(127, 217, 238),
        ),
        ahead = rgb255(255, 122, 182),
        behind = rgb255(90, 190, 255),
    )

    val Green = WavePalette(
        colors = listOf(
            rgb255(53, 186, 0),
            rgb255(140, 235, 90),
            rgb255(0, 196, 110),
            rgb255(190, 250, 130),
            rgb255(40, 160, 60),
            rgb255(110, 225, 160),
            rgb255(90, 210, 40),
        ),
        ahead = rgb255(196, 255, 120),
        behind = rgb255(0, 150, 70),
    )

    val DefaultSweepCosine = CosinePalette(
        a = Rgb(0.3868f, 0.4775f, 0.9051f),
        b = Rgb(0.3987f, 0.2431f, 0.0931f),
        c = Rgb(0.5f, 0.5f, 0.5f),
        d = Rgb(0.4333f, 0.0268f, 0.7671f),
    )

    val ThemeDarkCosine = CosinePalette(
        a = Rgb(0.6845f, 0.4668f, 0.5485f),
        b = Rgb(0.3523f, 0.3275f, 0.4449f),
        c = Rgb(0.5f, 0.5f, 0.5f),
        d = Rgb(0.8777f, 0.2144f, 0.525f),
    )

    val ThemeLightCosine = CosinePalette(
        a = Rgb(0.2145f, 0.5587f, 0.8347f),
        b = Rgb(0.258f, 0.2285f, 0.173f),
        c = Rgb(0.5f, 0.5f, 0.5f),
        d = Rgb(0.3511f, 0.9302f, 0.6401f),
    )

    /** Converts 4-stop caller palette `[deep, vivid, light, pale]` into a 7-color `WavePalette`. */
    fun fromFourColors(deep: Rgb, vivid: Rgb, light: Rgb, pale: Rgb): WavePalette = WavePalette(
        colors = listOf(
            vivid,
            light,
            deep,
            pale,
            vivid,
            mixRgb(light, pale, 0.5f),
            mixRgb(vivid, deep, 0.5f),
        ),
        ahead = pale,
        behind = deep,
    )

    fun fromCosine(pal: CosinePalette): WavePalette {
        val stops = List(7) { i -> pal.sample(i / 7f) }
        return WavePalette(
            colors = stops,
            ahead = mixRgb(stops[1], Rgb.White, 0.35f),
            behind = mixRgb(stops[4], Rgb.Black, 0.25f),
        )
    }
}

data class WaveStyle(
    val anticipation: Float = 0f, // AT_ONCE = 0 under sweepPage
    val travel: Float = 2.28f,
    val launchGap: Float = 0f,
    val linger: Float = -0.35f,
    val rimFade: Float = 3.03f,
    val returnSpeed: Float = 1.45f,
    val pull: Float = 0f,
    val inhale: Float = 0f,
    val gatherGlow: Float = 0f,
    val gatherDots: Float = 0f,
    val amplitude: Float = 34f,
    val lensWidth: Float = 150f,
    val aberration: Float = 0.78f,
    val swell: Float = 22f,
    val blur: Float = 18f,
    val blurAhead: Float = 90f,
    val blurBehind: Float = 240f,
    val lead: Float = 130f,
    val tail: Float = 300f,
    val strength: Float = 0.92f,
    val rimWidth: Float = 14f,
    val rimUnevenness: Float = 1f,
    val rimStrength: Float = 0.82f,
    val rimSoftness: Float = 343f,
    val cornerRadius: Float = 62f,
    val rimPulse: Float = 0.6f,
    val hairlineWidth: Float = 1.5f,
    val hairlineOpacity: Float = 0.9f,
    val hairlineWhite: Float = 0.95f,
    val hairlineLinger: Float = 0.47f,
    val hairlineFade: Float = 3f,
    val orientation: Float = 0.5f,
    val particleCount: Int = 64,
    val particleSize: Float = 1.8f,
    val particleReach: Float = 150f,
    val particleFlight: Float = 30f,
    val particleGap: Float = 24f,
    val particleLife: Float = 2.19f,
    val particleSpread: Float = 1f,
    val palette: WavePalette = WavePalettes.Colorful,
) {
    companion object {
        const val COVER_ZONE = 60f
        const val ARC_SQUASH = 1.4f
        const val RELEASE = 0.22f
        const val OVERSHOOT = 100f
        const val MAX_TILT = 0.45f
        const val SETTLE_START = 0.2f
        const val SETTLE_END = 0.55f
        const val LUMPS = 7

        fun defaultFor(type: WaveType): WaveStyle = when (type) {
            WaveType.Vertical, WaveType.Horizontal -> WaveStyle()
            WaveType.Center -> WaveStyle(
                anticipation = 0f,
                travel = 3.43f,
                rimFade = 2.51f,
                hairlineLinger = 0.96f,
                strength = 0.6f,
                rimStrength = 0.6f,
                aberration = 0f,
                pull = 0f,
                inhale = 0f,
                amplitude = 20.4f,
                lensWidth = 90f,
                swell = 13.2f,
                blur = 10.8f,
                blurAhead = 54f,
                blurBehind = 144f,
                lead = 78f,
                tail = 180f,
                rimSoftness = 205.8f,
                cornerRadius = 48f,
                particleCount = 89,
                particleLife = 3.93f,
                particleSpread = 0.64f,
                particleReach = 90f,
                particleFlight = 18f,
                particleGap = 11f,
                palette = WavePalettes.Green,
            )
        }
    }

    fun durationSeconds(): Float = anticipation + max(
        max(travel * 0.6f, linger + rimFade),
        max(linger + hairlineLinger + hairlineFade, particleLife),
    )
}

data class WaveSourceRect(val x: Float, val y: Float, val w: Float, val h: Float)

data class WaveFront(
    val ox: Float,
    val oy: Float,
    val spine: Float,
    val radius: Float,
    val squash: Float,
    val time: Float,
    val energy: Float,
    val swell: Float,
    val width: Float,
    val height: Float,
    val gravity: Float,
    val glow: Float,
    val clearRadius: Float,
    val rim: Float,
    val tilt: Float,
    val ring: Boolean,
    val hold: Float,
    val launched: Boolean,
    val hairClearRadius: Float,
    val hasCleared: Boolean,
    val flying: Float,
)

data class WaveLump(val centre: Float, val length: Float, val depth: Float)

data class WaveParticle(
    val column: Float,
    val heading: Float,
    val pace: Float,
    val drift: Float,
    val sway: Float,
    val swayRate: Float,
    val twinkleRate: Float,
    val phase: Float,
    val life: Float,
    val size: Float,
    val brightness: Float,
)

data class ParticleDot(val x: Float, val y: Float, val sizePt: Float, val alpha: Float)

object WaveEngine {
    fun evaluateFront(
        type: WaveType,
        style: WaveStyle,
        viewW: Float,
        viewH: Float,
        source: WaveSourceRect,
        progress: Float,
    ): WaveFront {
        val dur = style.durationSeconds()
        val t = clamp(progress) * dur
        val sinceLaunch = t - style.anticipation
        val gathered = smooth(0f, max(style.anticipation, 0.001f), t)
        val x = clamp(sinceLaunch / max(style.travel, 0.01f))
        val moved = cubicBezier(0.22f, 1f, 0.36f, 1f, x)

        val ring = type == WaveType.Center
        val sideways = type == WaveType.Horizontal
        val fullSquash = if (ring) 1f else WaveStyle.ARC_SQUASH
        val startRadius = min(source.w, source.h) / 2f
        val len = if (sideways) source.h else source.w
        val startSpine = if (ring) 0f else max(0f, len / 2f - startRadius)
        val turned = if (sideways) (PI / 2.0).toFloat() else 0f
        val tiltOffset = if (ring) 0f else (style.orientation - 0.5f) * 2f * WaveStyle.MAX_TILT
        val fullTilt = turned + tiltOffset
        val ox = source.x + source.w / 2f
        val oy = source.y + source.h / 2f

        val cs = cos(fullTilt)
        val sn = sin(fullTilt)
        val corners = arrayOf(
            floatArrayOf(0f, 0f),
            floatArrayOf(viewW, 0f),
            floatArrayOf(0f, viewH),
            floatArrayOf(viewW, viewH),
        )
        var reach = 0f
        for (c in corners) {
            val dx = c[0] - ox
            val dy = c[1] - oy
            val d = hypot((cs * dx + sn * dy) * fullSquash, -sn * dx + cs * dy)
            if (d > reach) reach = d
        }

        val crossed = reach + (style.swell + WaveStyle.COVER_ZONE) * fullSquash
        val launchRadius = startRadius + max(style.launchGap, 0f)
        val radius = if (sinceLaunch < 0f) {
            launchRadius + style.inhale * (1f - gathered)
        } else {
            launchRadius + (crossed + WaveStyle.OVERSHOOT - launchRadius) * moved
        }
        val spine = lerp(startSpine, startSpine * 0.5f, moved)
        val energy = smooth(0f, 0.05f, x) * (1f - smooth(WaveStyle.SETTLE_START, WaveStyle.SETTLE_END, x))
        val gravity = style.pull * gathered * (1f - smooth(0f, WaveStyle.RELEASE, sinceLaunch))
        val gatheredGlow = 0.5f * style.gatherGlow
        val settling = 1f - smooth(0.6f, 1f, x)
        val glow = if (sinceLaunch < 0f) {
            gatheredGlow * gathered
        } else {
            (gatheredGlow + (1f - gatheredGlow) * smooth(0f, 0.07f, x)) * settling
        }

        val clearStart = startRadius - style.rimSoftness
        val clearEnd = reach + (style.rimSoftness + style.swell) * fullSquash
        val rimT = clamp((sinceLaunch - style.linger) / max(style.rimFade, 0.01f))
        val clearRadius = lerp(clearStart, clearEnd, cubicBezier(0.42f, 0f, 0.58f, 1f, rimT))
        val hairT = clamp((sinceLaunch - style.linger - style.hairlineLinger) / max(style.hairlineFade, 0.01f))
        val hairClearRadius = lerp(clearStart, clearEnd, cubicBezier(0.42f, 0f, 0.58f, 1f, hairT))
        val rim = style.rimStrength * smooth(0f, 0.1f, x) * (1f - smooth(0.9f, 1f, t / max(dur, 0.01f)))

        return WaveFront(
            ox = ox,
            oy = oy,
            spine = spine,
            radius = radius,
            squash = fullSquash,
            time = t,
            energy = energy,
            swell = style.swell,
            width = viewW,
            height = viewH,
            gravity = gravity,
            glow = glow,
            clearRadius = clearRadius,
            rim = rim,
            tilt = fullTilt,
            ring = ring,
            hold = if (ring) startRadius * 0.5f else 0f,
            launched = sinceLaunch >= 0f,
            hairClearRadius = hairClearRadius,
            hasCleared = radius > crossed,
            flying = max(0f, sinceLaunch),
        )
    }

    fun buildRimLumps(viewW: Float, viewH: Float, cornerRadius: Float): List<WaveLump> {
        val ex = max(viewW / 2f - cornerRadius, 0f)
        val ey = max(viewH / 2f - cornerRadius, 0f)
        val perimeter = 4f * (ex + ey + 0.5f * PI.toFloat() * cornerRadius)
        fun hash(i: Int, salt: Float): Float {
            val v = sin((i + 1) * 12.9898f + salt * 78.233f) * 43758.5453f
            return v - floor(v)
        }
        return List(WaveStyle.LUMPS) { i ->
            WaveLump(
                centre = (i + 0.5f + (hash(i, 1f) - 0.5f) * 0.6f) / WaveStyle.LUMPS * perimeter,
                length = perimeter * (0.04f + 0.09f * hash(i, 2f)),
                depth = 0.45f + 0.85f * hash(i, 3f),
            )
        }
    }

    fun makeParticles(style: WaveStyle): List<WaveParticle> {
        val count = style.particleCount.coerceIn(0, 128)
        fun frac(v: Float): Float = v - floor(v)
        return List(count) { i ->
            val fi = i.toFloat() + 1f
            WaveParticle(
                column = frac(fi * 0.61803398f),
                heading = frac(fi * 0.75487766f) * (2f * PI.toFloat()),
                pace = 0.35f + 0.72f * sqrt(frac(fi * 0.56984029f)),
                drift = 15f + 50f * frac(fi * 0.4301597f),
                sway = 3f + 11f * frac(fi * 0.381966f),
                swayRate = 2.5f + 3.5f * frac(fi * 0.245122f),
                twinkleRate = 8f + 12f * frac(fi * 0.819172f),
                phase = frac(fi * 0.912871f) * (2f * PI.toFloat()),
                life = style.particleLife * (0.4f + 0.6f * frac(fi * 0.324718f)),
                size = style.particleSize * (0.55f + 0.45f * frac(fi * 0.682328f)),
                brightness = 0.3f + 0.7f * frac(fi * 0.465571f),
            )
        }
    }

    fun sampleParticles(
        particles: List<WaveParticle>,
        front: WaveFront,
        style: WaveStyle,
    ): List<ParticleDot> {
        if (!front.launched || front.flying <= 0f) return emptyList()
        val out = ArrayList<ParticleDot>(particles.size)
        val cs = cos(front.tilt)
        val sn = sin(front.tilt)
        for (p in particles) {
            if (front.flying >= p.life) continue
            val burning = 1f - smooth(p.life * 0.55f, p.life, front.flying)
            val born = smooth(0f, 0.14f, front.flying)
            val twinkle = 0.45f + 0.55f * (0.5f + 0.5f * sin(p.twinkleRate * front.flying + p.phase))
            val alpha = clamp(born * burning * twinkle * p.brightness)
            if (alpha < 0.02f) continue

            val dist = (front.radius - style.particleGap) * p.pace + p.drift * front.flying * style.particleSpread
            val sway = p.sway * sin(p.swayRate * front.flying + p.phase) * min(front.flying / 0.25f, 1f)
            val px: Float
            val py: Float
            if (front.ring) {
                val a = p.heading
                px = front.ox + cos(a) * dist - sin(a) * sway
                py = front.oy + sin(a) * dist + cos(a) * sway
            } else {
                val lateral = (p.column - 0.5f) * (front.spine * 2f + style.particleReach) + sway
                val qx = lateral / front.squash
                val qy = -dist
                px = front.ox + cs * qx - sn * qy
                py = front.oy + sn * qx + cs * qy
            }
            if (px >= -10f && px <= front.width + 10f && py >= -10f && py <= front.height + 10f) {
                out.add(ParticleDot(px, py, p.size, alpha))
            }
        }
        return out
    }
}
