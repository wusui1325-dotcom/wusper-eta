package com.onemorethink.liquidglass.effects

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import com.onemorethink.liquidglass.engine.clamp
import com.onemorethink.liquidglass.engine.easeSmooth
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/** Exact 1:1 constants from `GATHER` in `glass-gather.ts`. */
object GlassGatherConstants {
    const val SPAN = 420f
    const val REACH = 1.15f
    const val IN_MS = 360f
    const val RELEASE_MS = 220f
    const val RUN_MS = 1100f
    const val RAMP_MS = 140f
    const val RING_IN_MS = 120f
    const val PEEK = 0.08f
    const val TIGHT = 28f
    const val PULL = 0.16f
    const val FALLOFF = 0.45f
    const val HAZE = 16f
    const val CREST = 22f
    const val TROUGH = 8f
    const val WAKE = 14f
    const val SPLIT = 2f
    const val DEEPEST = 2f
}

/** One animated frame of page gather / ripple distortion. */
data class GatherFrame(
    val active: Boolean = false,
    val originXPx: Float = 0f,
    val originYPx: Float = 0f,
    val spanPx: Float = 420f,
    val gather: Float = 0f,
    val haze: Float = 0f,
    val frontPx: Float = 0f,
    val ring: Float = 0f,
    val keepCxPx: Float = 0f,
    val keepCyPx: Float = 0f,
    val keepHxPx: Float = 0f,
    val keepHyPx: Float = 0f,
    val keepRPx: Float = 0f,
    val keepSoftPx: Float = 0f,
)

/** Evaluates `gatherPage(tMs)` curve 1:1 from `glass-gather.ts`. */
fun evaluateGatherCurve(elapsedMs: Float, spanPx: Float, from: Float = 0f): GatherFrame? {
    val reach = spanPx * GlassGatherConstants.REACH
    return if (elapsedMs < GlassGatherConstants.IN_MS) {
        val pull = clamp(elapsedMs / GlassGatherConstants.IN_MS)
        val top0 = from + (1f - from) * easeSmooth(pull) * pull
        GatherFrame(
            active = true,
            spanPx = spanPx,
            gather = top0,
            haze = top0,
            frontPx = 0f,
            ring = 0f,
        )
    } else {
        val since = elapsedMs - GlassGatherConstants.IN_MS
        val k = clamp(since / GlassGatherConstants.RUN_MS)
        if (k >= 1f) return null
        val g = max(0f, 1f - since / GlassGatherConstants.RELEASE_MS).pow(2f)
        val front = (GlassGatherConstants.PEEK + (1f - GlassGatherConstants.PEEK) * (1f - (1f - k).pow(2.4f))) * reach
        val ring = (1f - k).pow(1.2f) *
            easeSmooth(clamp(since / GlassGatherConstants.RAMP_MS)) *
            easeSmooth(clamp(since / GlassGatherConstants.RING_IN_MS))
        GatherFrame(
            active = true,
            spanPx = spanPx,
            gather = g,
            haze = g,
            frontPx = front,
            ring = ring,
        )
    }
}

/**
 * Exact 1:1 AGSL port of `glass-gather.ts` WebGL2 shader:
 * Pulls the entire live page toward `uO`, softens peripheral regions with a 16-tap golden-angle
 * spiral, and fires a crest/trough refractive ripple with chromatic RGB split.
 */
object GlassGatherShader {

    const val AGSL: String = """
uniform shader uPage;

uniform float2 uRes;
uniform float2 uO;
uniform float uSpan;
uniform float uReach;
uniform float uScale;
uniform float uGather;
uniform float uHaze;
uniform float uFront;
uniform float uWidth;
uniform float uRing;
uniform float2 uLean;
uniform float4 uWave;
uniform float uSplit;
uniform float4 uKeep;
uniform float uKeepR;
uniform float uKeepSoft;

float4 samplePage(float2 p) {
    return float4(uPage.eval(clamp(p, float2(0.5), uRes - 0.5)));
}

float4 softPage(float2 p, float r) {
    if (r < 0.4) return samplePage(p);
    float4 acc = samplePage(p);
    for (int i = 1; i < 16; i++) {
        float fi = float(i);
        float a = fi * 2.39996;
        acc += samplePage(p + float2(cos(a), sin(a)) * sqrt(fi / 16.0) * r);
    }
    return acc / 16.0;
}

half4 main(float2 fragCoord) {
    float2 px = fragCoord;
    float4 base = samplePage(px);
    float2 d = px - uO;
    float dist = length(d);
    float2 dir = dist > 0.001 ? d / dist : float2(0.0);
    float within = 1.0 - smoothstep(0.6 * uReach, max(uReach, 1.0), dist);

    float near = exp(-dist / max(uLean.y * uSpan, 1.0));
    float2 move = d * uGather * uLean.x * near;
    float blur = uHaze * uWave.x * uScale * near * near * smoothstep(48.0, 48.0 + 0.22 * uSpan, dist);

    float u = (dist - uFront) / max(uWidth, 1.0);
    float crest = exp(-u * u);
    float tArg = (u + 2.6) / 1.4;
    float trough = exp(-(tArg * tArg));
    move -= dir * (crest * uWave.y - trough * uWave.z) * uRing * uScale;
    float wArg = (u * 0.5 + 0.2) / 0.9;
    blur += uWave.w * uScale * uRing * exp(-(wArg * wArg));

    move *= within;
    blur *= within;

    float shown = smoothstep(0.2, 1.2, length(move) + blur);
    if (uKeep.z > 0.0) {
        float2 q = abs(px - uKeep.xy) - uKeep.zw + uKeepR;
        shown *= smoothstep(-0.5 - uKeepSoft, 0.5, length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - uKeepR);
    }
    if (shown <= 0.001) {
        return half4(base);
    }

    float2 sp = px + move;
    float4 col = softPage(sp, blur);

    float split = crest * uRing * uSplit * uScale * within;
    if (split > 0.3) {
        col.r = samplePage(sp + dir * split).r;
        col.b = samplePage(sp - dir * split).b;
    }

    float4 outCol = mix(base, col, shown);
    float aOut = clamp(outCol.a, 0.0, 1.0);
    return half4(clamp(outCol.rgb, 0.0, aOut), aOut);
}
"""

    private val pooledShader = ThreadLocal<RuntimeShader>()

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun create(): RuntimeShader = RuntimeShader(AGSL)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun acquire(): RuntimeShader {
        var s = pooledShader.get()
        if (s == null) {
            s = RuntimeShader(AGSL)
            pooledShader.set(s)
        }
        return s
    }

    fun prewarm() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { acquire() }
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun bindUniforms(
        shader: RuntimeShader,
        widthPx: Float,
        heightPx: Float,
        density: Float,
        frame: GatherFrame,
    ) {
        val spanPx = max(frame.spanPx, 120f * density)
        val reachPx = spanPx * GlassGatherConstants.REACH
        val scale = clamp((spanPx / density) / 600f, 0.25f, 1f) * density
        val uWidth = (0.5f * reachPx) / sqrt(GlassGatherConstants.TIGHT)

        shader.setFloatUniform("uRes", max(widthPx, 2f), max(heightPx, 2f))
        shader.setFloatUniform("uO", frame.originXPx, frame.originYPx)
        shader.setFloatUniform("uSpan", spanPx)
        shader.setFloatUniform("uReach", reachPx)
        shader.setFloatUniform("uScale", scale)
        shader.setFloatUniform("uGather", clamp(frame.gather, 0f, GlassGatherConstants.DEEPEST))
        shader.setFloatUniform("uHaze", clamp(frame.haze, 0f, 1f))
        shader.setFloatUniform("uFront", frame.frontPx)
        shader.setFloatUniform("uWidth", max(uWidth, 1f))
        shader.setFloatUniform("uRing", clamp(frame.ring, 0f, GlassGatherConstants.DEEPEST))
        shader.setFloatUniform("uLean", GlassGatherConstants.PULL, GlassGatherConstants.FALLOFF)
        shader.setFloatUniform(
            "uWave",
            GlassGatherConstants.HAZE,
            GlassGatherConstants.CREST,
            GlassGatherConstants.TROUGH,
            GlassGatherConstants.WAKE,
        )
        shader.setFloatUniform("uSplit", GlassGatherConstants.SPLIT)
        shader.setFloatUniform("uKeep", frame.keepCxPx, frame.keepCyPx, frame.keepHxPx, frame.keepHyPx)
        shader.setFloatUniform("uKeepR", frame.keepRPx)
        shader.setFloatUniform("uKeepSoft", frame.keepSoftPx)
    }
}
