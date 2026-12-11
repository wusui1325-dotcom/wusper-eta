package com.onemorethink.liquidglass.controls

import androidx.compose.ui.unit.Density
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.IntSize
import com.onemorethink.liquidglass.engine.Rgb
import com.onemorethink.liquidglass.engine.clamp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import com.onemorethink.liquidglass.engine.recordLayerSafe

/**
 * Exact 1:1 AGSL (`RuntimeShader`) port of `FRAGMENT` in `controls/glass/runtime.ts`.
 * Preserves every constant, colour ramp (`vec3(0.82, 0.9, 1.08)` -> `vec3(1.2, 0.95, 0.78)` and
 * cool left rim `vec3(0.12, 0.6, 1.2)`), bevel height field, 3 inner shading bands, chromatic
 * dispersion, frosted rest gradient, pointer light, and tight+ambient drop shadow.
 */
object ControlGlassShader {

    const val AGSL: String = """
uniform shader uBack;

uniform float2 uSize;
uniform float uUnit;
uniform float2 uCenter;
uniform float2 uStretch;
uniform float2 uHalf;
uniform float uRadius;
uniform float uBevel;
uniform float uRefract;
uniform float2 uShift;
uniform float uMag;
uniform float uDisp;
uniform float3 uSurface;
uniform float uTopRefl;
uniform float3 uFrostCenter;
uniform float3 uFrostEdge;
uniform float uFrost;
uniform float uInner;
uniform float2 uLightDir;
uniform float uLightMix;
uniform float uDevicePx;
uniform float uRim;
uniform float uCaustic;
uniform float4 uLight;
uniform float uLensOn;
uniform float uShSoft;
uniform float uShOff;
uniform float uShOp;

float4 sampleBack(float2 px) {
    float2 q = clamp(px, float2(0.5), uSize - 0.5);
    half4 c = uBack.eval(q);
    return float4(c);
}

float sdRoundBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 fragCoord) {
    float2 px = fragCoord;
    float4 base = sampleBack(px);
    if (uLensOn <= 0.001) {
        return half4(base);
    }

    float2 p = px / max(uUnit, 1e-4);
    float2 local = (p - uCenter) / max(uStretch, float2(1e-3));
    float dist = sdRoundBox(local, uHalf, uRadius);

    // AA mask computed BEFORE heavy refraction/shading so outer pixels skip all interior math!
    float aa = max(uDevicePx, 1e-4);
    float mask = (1.0 - smoothstep(-aa, aa, dist)) * uLensOn;

    // Drop shadow (tight + ambient, faded 14px inside canvas edges)
    float ny = local.y / max(uHalf.y, 1e-3);
    float4 outside = base;
    if (uShOp > 1e-4 && dist > -4.0) {
        float dNear = sdRoundBox(local - float2(0.0, uShOff), uHalf, uRadius);
        float dFar = sdRoundBox(local - float2(0.0, uShOff * 1.6), uHalf, uRadius);
        float shNear = (1.0 - smoothstep(-6.0, max(uShSoft, 1e-3), dNear)) * uShOp;
        float shFar = (1.0 - smoothstep(-10.0, max(uShSoft * 1.5, 1e-3), dFar)) * uShOp;
        float shV = smoothstep(-0.1, 0.9, ny) * 0.92 + 0.08;
        float shOut = smoothstep(-4.0, 14.0, dist);
        float edgeFade = smoothstep(0.0, 14.0, min(min(px.x, px.y), min(uSize.x - px.x, uSize.y - px.y)));
        float shTotal = clamp((shNear + shFar) * shV * shOut, 0.0, 0.85) * edgeFade * uLensOn;
        if (shTotal > 1e-4) {
            float keep = pow(max(clamp(1.0 - shTotal, 0.0, 1.0), 1e-5), 0.4545454545);
            outside = float4(base.rgb * keep, base.a + (1.0 - base.a) * (1.0 - keep));
        }
    }
    if (mask <= 0.0) {
        float a0 = clamp(outside.a, 0.0, 1.0);
        return half4(clamp(outside.rgb, 0.0, a0), a0);
    }

    // Bevel height field (centre flatness 1.4 -> inverse 0.71428571)
    float invBevel = 1.0 / max(uBevel, 1e-3);
    float t0 = pow(max(clamp(-dist * invBevel, 0.0, 1.0), 1e-5), 0.7142857143);
    float h = sqrt(max(1.0 - (1.0 - t0) * (1.0 - t0), 0.0));

    float dx = sdRoundBox(local + float2(1.25, 0.0), uHalf, uRadius);
    float dy = sdRoundBox(local + float2(0.0, 1.25), uHalf, uRadius);
    float tx = pow(max(clamp(-dx * invBevel, 0.0, 1.0), 1e-5), 0.7142857143);
    float ty = pow(max(clamp(-dy * invBevel, 0.0, 1.0), 1e-5), 0.7142857143);
    float hx = sqrt(max(1.0 - (1.0 - tx) * (1.0 - tx), 0.0));
    float hy = sqrt(max(1.0 - (1.0 - ty) * (1.0 - ty), 0.0));
    float3 normal = normalize(float3(-((float2(hx - h, hy - h) / 1.25) * 42.0), 1.0));

    float depth = clamp(1.0 - h, 0.0, 1.0);
    float edge = 1.0 - smoothstep(0.0, max(uBevel * 0.35, 1e-3), -dist);
    float2 sdfSlope = float2(dx - dist, dy - dist);
    float2 sdfDir = dot(sdfSlope, sdfSlope) > 1e-10 ? normalize(sdfSlope) : float2(0.0, -1.0);

    // Chromatic refraction (skipped when 100% frosted)
    float nx = local.x / max(uHalf.x, 1e-3);
    float3 glass;
    if (uFrost >= 0.995) {
        glass = mix(uFrostCenter, uFrostEdge, pow(max(depth, 1e-5), 1.6));
    } else {
        float2 refr = -(sdfDir * uRefract * pow(max(edge, 1e-5), 1.6));
        float2 origin = uCenter + uShift;
        float2 magnified = local / (uMag * h + 1.0);
        float disp = uDisp * 0.35;

        if (disp < 1e-4) {
            float4 texel = sampleBack((origin + magnified + refr) * uUnit);
            glass = texel.rgb + (1.0 - texel.a) * uSurface;
        } else {
            float4 texelR = sampleBack((origin + magnified + refr * (1.0 + disp)) * uUnit);
            float4 texelG = sampleBack((origin + magnified + refr) * uUnit);
            float4 texelB = sampleBack((origin + magnified + refr * (1.0 - disp)) * uUnit);
            glass = float3(
                texelR.r + (1.0 - texelR.a) * uSurface.r,
                texelG.g + (1.0 - texelG.a) * uSurface.g,
                texelB.b + (1.0 - texelB.a) * uSurface.b
            );
        }

        // Top reflection
        float topFactor = (1.0 - smoothstep(-0.05, 0.75, ny)) * (1.0 - nx * 0.12) * uTopRefl * 0.6 + 0.02;
        glass *= pow(max(clamp(float3(1.0) - float3(1.0, 1.0, 0.72) * topFactor, 0.0, 1.0), float3(1e-5)), float3(0.4545454545));

        // Frosted resting state (radial depth gradient)
        if (uFrost > 1e-4) {
            glass = mix(glass, mix(uFrostCenter, uFrostEdge, pow(max(depth, 1e-5), 1.6)), uFrost);
        }
    }

    // Inner shading (3 darkening bands)
    float up = clamp(-sdfDir.y, 0.0, 1.0);
    float left = clamp(-sdfDir.x, 0.0, 1.0);
    float right = clamp(sdfDir.x, 0.0, 1.0);
    float down = clamp(sdfDir.y, 0.0, 1.0);
    float band1 = smoothstep(uBevel * -0.19, uBevel * -0.024, dist);
    glass *= pow(max(clamp(1.0 - band1 * (up + left * 0.6 + right * 0.3 + down * 0.15) * uInner * 2.2, 0.0, 1.0), 1e-5), 0.4545454545);
    float band2 = smoothstep(uBevel * -0.73, uBevel * -0.13, dist);
    glass *= pow(max(clamp(1.0 - band2 * left * uInner * 2.0, 0.0, 1.0), 1e-5), 0.4545454545);
    float ringArg = (dist + uBevel * 0.45) / max(uBevel * 0.26, 1e-3);
    float band3 = exp(-(ringArg * ringArg));
    glass *= pow(max(clamp(1.0 - band3 * (right * 0.9 + up * 0.5 + left * 0.4 + down * 0.3) * uInner * 1.5, 0.0, 1.0), 1e-5), 0.4545454545);

    // Rim light + Fresnel (exact warm/cool/blue studio bounce palette from controls/glass/runtime.ts)
    float lightCos = dot(sdfDir, uLightDir);
    float facing = clamp(lightCos, 0.0, 1.0);
    float away = clamp(-lightCos, 0.0, 1.0);
    float lean = uLightMix * 0.4;
    float3 warmCool = mix(float3(0.82, 0.9, 1.08), float3(1.2, 0.95, 0.78), 1.0 - smoothstep(-0.5, 0.1, nx));
    float3 rimCol = mix(float3(1.0), warmCool, down * 0.6);
    rimCol = mix(rimCol, float3(0.12, 0.6, 1.2), mix(left, away, lean) * 0.85);
    float rimW = max(uDevicePx * 1.1, 1.0);
    float rimLine = 1.0 - smoothstep(0.0, rimW * 1.6, abs(dist + rimW * 1.8));
    float yFall = exp(-((local.y / 30.0) * (local.y / 30.0)));
    float studio = right * right * yFall * 0.9 + down * down * 0.2 + left * left * 0.55;
    float aimed = facing * facing * 0.9 + away * away * 0.55;
    float fresnel = pow(max(clamp(1.0 - normal.z, 0.0, 1.0), 1e-5), 6.0);
    glass += rimCol * (rimLine * mix(studio, aimed, lean) * uRim + fresnel * mix(right, facing, lean) * 0.02);

    // Warm caustic inside bottom edge
    glass += float3(1.0, 0.92, 0.86) * smoothstep(0.72, 0.98, depth) * down * uCaustic;

    // Pointer press light (`LIGHT`)
    if (uLight.w > 0.0) {
        float lAmt = uLight.w * max(1.0 - length((p - uCenter) - uLight.xy) / max(uLight.z, 1e-3), 0.0);
        glass = mix(glass, float3(1.0), clamp(lAmt, 0.0, 1.0));
    }

    float4 col = mix(outside, float4(clamp(glass, 0.0, 1.0), 1.0), mask);
    float aOut = clamp(col.a, 0.0, 1.0);
    return half4(clamp(col.rgb, 0.0, aOut), aOut);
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
        devW: Float,
        devH: Float,
        unitPx: Float,
        lens: ControlLensState,
        tokens: ControlThemeTokens,
        surfaceRgb: Rgb,
        lightXDu: Float = 0f,
        lightYDu: Float = 0f,
        lightRDu: Float = 1f,
        lightAmt: Float = 0f,
    ) {
        val hx = max(lens.hx, 0.5f)
        val hy = max(lens.hy, 0.5f)
        val rad = max(0f, min(lens.radius, min(hx, hy) - 0.5f))
        val fc = lens.frostCenter ?: tokens.frostCenter
        val fe = lens.frostEdge ?: tokens.frostEdge

        shader.setFloatUniform("uSize", max(devW, 2f), max(devH, 2f))
        shader.setFloatUniform("uUnit", max(unitPx, 1e-3f))
        shader.setFloatUniform("uDevicePx", 1f / max(unitPx, 1e-3f))
        shader.setFloatUniform("uCenter", lens.x, lens.y)
        shader.setFloatUniform("uStretch", max(lens.stretchX, 0.25f), max(lens.stretchY, 0.25f))
        shader.setFloatUniform("uHalf", hx, hy)
        shader.setFloatUniform("uRadius", rad)
        shader.setFloatUniform("uBevel", max(lens.bevel, 1f))
        shader.setFloatUniform("uRefract", lens.refract)
        shader.setFloatUniform("uShift", lens.shiftX, 0f)
        shader.setFloatUniform("uMag", lens.mag)
        shader.setFloatUniform("uDisp", lens.disp)
        shader.setFloatUniform("uSurface", surfaceRgb.r, surfaceRgb.g, surfaceRgb.b)
        shader.setFloatUniform("uTopRefl", lens.topRefl)
        shader.setFloatUniform("uFrostCenter", fc.r, fc.g, fc.b)
        shader.setFloatUniform("uFrostEdge", fe.r, fe.g, fe.b)
        shader.setFloatUniform("uFrost", clamp(lens.frost))
        shader.setFloatUniform("uInner", lens.inner)
        shader.setFloatUniform("uLightDir", 0f, -1f)
        shader.setFloatUniform("uLightMix", 0f)
        shader.setFloatUniform("uRim", lens.rim)
        shader.setFloatUniform("uCaustic", lens.caustic)
        shader.setFloatUniform("uLight", lightXDu, lightYDu, max(lightRDu, 1e-3f), max(lightAmt, 0f))
        shader.setFloatUniform("uLensOn", if (lens.visible) 1f else 0f)
        shader.setFloatUniform("uShSoft", max(lens.shadowSoftness, 1f))
        shader.setFloatUniform("uShOff", lens.shadowOffset)
        shader.setFloatUniform("uShOp", max(lens.shadowOpacity, 0f))
    }
}

/**
 * Lightweight draw-phase cache for [drawControlGlass] so idle controls (Checkbox, Switch,
 * RangeSlider) skip `RenderEffect.createRuntimeShaderEffect(...)` and `layer.record(...)`
 * completely during scrolling or unrelated recompositions!
 */
class ControlGlassCache {
    var hasRecorded: Boolean = false
    var lastDevW: Int = 0
    var lastDevH: Int = 0
    var lastCacheKey: Long = Long.MIN_VALUE

    fun invalidate() {
        hasRecorded = false
        lastCacheKey = Long.MIN_VALUE
    }
}

/**
 * Renders a control's scene (`drawBg`) through [ControlGlassShader] on API 33+,
 * or a crisp fallback pill/cap on API 26–32.
 */
fun DrawScope.drawControlGlass(
    canvasWidthDp: Float,
    canvasHeightDp: Float,
    offsetXDp: Float,
    offsetYDp: Float,
    unitDp: Float,
    lens: ControlLensState,
    tokens: ControlThemeTokens,
    surfaceRgb: Rgb,
    layer: GraphicsLayer,
    shader: RuntimeShader?,
    lightXDu: Float = 0f,
    lightYDu: Float = 0f,
    lightRDu: Float = 1f,
    lightAmt: Float = 0f,
    cache: ControlGlassCache? = null,
    cacheKey: Long = 0L,
    forceRedraw: Boolean = true,
    drawBg: DrawScope.() -> Unit,
) {
    val devW = max(2, (canvasWidthDp * density).roundToInt())
    val devH = max(2, (canvasHeightDp * density).roundToInt())
    val unitPx = unitDp * density

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null && !layer.isReleased) {
        val canReuse = cache != null &&
            !forceRedraw &&
            cache.hasRecorded &&
            cache.lastDevW == devW &&
            cache.lastDevH == devH &&
            cache.lastCacheKey == cacheKey

        if (!canReuse) {
            ControlGlassShader.bindUniforms(
                shader = shader,
                devW = devW.toFloat(),
                devH = devH.toFloat(),
                unitPx = unitPx,
                lens = lens,
                tokens = tokens,
                surfaceRgb = surfaceRgb,
                lightXDu = lightXDu,
                lightYDu = lightYDu,
                lightRDu = lightRDu,
                lightAmt = lightAmt,
            )
            layer.renderEffect = RenderEffect
                .createRuntimeShaderEffect(shader, "uBack")
                .asComposeRenderEffect()
            val ok = recordLayerSafe(layer, devW, devH) {
                drawBg()
            }
            if (!ok) {
                cache?.invalidate()
                translate(left = offsetXDp * density, top = offsetYDp * density) {
                    drawBg()
                }
                return
            }
            if (cache != null) {
                cache.hasRecorded = true
                cache.lastDevW = devW
                cache.lastDevH = devH
                cache.lastCacheKey = cacheKey
            }
        }
        translate(left = offsetXDp * density, top = offsetYDp * density) {
            drawLayer(layer)
        }
    } else {
        translate(left = offsetXDp * density, top = offsetYDp * density) {
            drawBg()
            if (lens.visible) {
                val cx = lens.x * unitPx
                val cy = lens.y * unitPx
                val hx = lens.hx * lens.stretchX * unitPx
                val hy = lens.hy * lens.stretchY * unitPx
                val r = min(lens.radius * unitPx, min(hx, hy))
                val fc = (lens.frostCenter ?: tokens.frostCenter).toColor(clamp(lens.frost * 0.92f + 0.16f))
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.14f),
                    topLeft = Offset(cx - hx, cy - hy + 3f * density),
                    size = Size(hx * 2f, hy * 2f),
                    cornerRadius = CornerRadius(r, r),
                )
                drawRoundRect(
                    color = fc,
                    topLeft = Offset(cx - hx, cy - hy),
                    size = Size(hx * 2f, hy * 2f),
                    cornerRadius = CornerRadius(r, r),
                )
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.45f), Color.Transparent),
                        startY = cy - hy,
                        endY = cy + hy,
                    ),
                    topLeft = Offset(cx - hx, cy - hy),
                    size = Size(hx * 2f, hy * 2f),
                    cornerRadius = CornerRadius(r, r),
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.65f),
                    topLeft = Offset(cx - hx, cy - hy),
                    size = Size(hx * 2f, hy * 2f),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = 1.1f * density),
                )
            }
        }
    }
}
