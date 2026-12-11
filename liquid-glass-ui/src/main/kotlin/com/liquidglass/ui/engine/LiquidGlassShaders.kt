package com.liquidglass.ui.engine

/**
 * AGSL (Android Graphics Shading Language) shaders for Android 13+ (`RuntimeShader`).
 *
 * Ported directly from the WebGL2 GLSL fragment shaders in `bilalgursen/liquid-glass`:
 * - SDF rounded rectangle (`roundRect`) + polynomial smooth minimum (`melt` / `smin`)
 * - Bevel dome height profile: `t = pow(clamp(-d / bevel, 0, 1), 1 / 1.4)`, `h = sqrt(1 - (1 - t)^2)`
 * - Optical magnification + inward rim refraction + RGB chromatic dispersion (`split = dispersion * 0.35`)
 * - Golden-angle spiral frost blur (`2.39996323` rad)
 * - Studio top reflection (`vec3(1.0, 1.0, 0.72)`), inner rim bands, Fresnel (`pow(1 - nz, 6)`) & pointer-tracking rim specular
 */
object LiquidGlassShaders {

    /**
     * Full-backdrop refraction shader used with `RenderEffect.createRuntimeShaderEffect(shader, "content")`.
     * Samples the live composable pixels behind the glass lens at `uRect` (left, top, right, bottom in px),
     * optionally melting a secondary gooey droplet (`uDrop`: cx, cy, radius, softness k).
     */
    const val BACKDROP_REFRACT_AGSL = """
        uniform shader content;
        uniform float4 uRect;          // left, top, right, bottom (px)
        uniform float uRadius;         // corner radius (px)
        uniform float uBevel;          // bevel width (px)
        uniform float uRefract;        // refraction displacement (px)
        uniform float uMag;            // center magnification factor
        uniform float uDisp;           // chromatic dispersion
        uniform float uBendCurve;      // rim bend exponent
        uniform float uFrostBlur;      // frost blur sigma (px), 0 = sharp clear
        uniform float uFrostMix;       // 0..1 blend between sharp refraction and frost
        uniform float uSaturation;     // vibrancy multiplier
        uniform float4 uTint;          // rgba tint
        uniform float uRim;            // rim specular strength
        uniform float uFresnel;        // fresnel glow strength
        uniform float uInner;          // inner bevel shading
        uniform float uTopRefl;        // top studio reflection
        uniform float uEdgeClear;      // tinted glass rim thinning
        uniform float uIsTinted;       // 1.0 if tinted material, 0.0 otherwise
        uniform float4 uBorder;        // border rgba
        uniform float uBorderWidth;    // border width (px)
        uniform float2 uLightDir;      // normalized pointer/studio light direction
        uniform float4 uDrop;          // optional gooey droplet: cx, cy, radius, smoothness k (radius <= 0 disables)
        uniform float uPressGlow;      // 0..1 press highlight intensity

        float roundRect(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + r;
            return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
        }

        float melt(float a, float b, float k) {
            float h = clamp(0.5 + 0.5 * (a - b) / max(k, 0.001), 0.0, 1.0);
            return mix(a, b, h) - k * h * (1.0 - h);
        }

        float shapeDist(float2 p, float2 center, float2 halfSize) {
            float d = roundRect(p - center, halfSize, uRadius);
            if (uDrop.z > 0.5) {
                float dd = length(p - uDrop.xy) - uDrop.z;
                d = melt(dd, d, max(uDrop.w, 1.0));
            }
            return d;
        }

        float bevelHeight(float d, float bevel) {
            float t = pow(clamp(-d / max(bevel, 1.0), 0.0, 1.0), 1.0 / 1.4);
            return sqrt(max(1.0 - (1.0 - t) * (1.0 - t), 0.0));
        }

        float3 dimSrgb(float3 k) {
            return pow(clamp(k, float3(0.0), float3(1.0)), float3(1.0 / 2.2));
        }

        float3 sampleBent(float2 at, float2 bend, float split) {
            float r = content.eval(at + bend * (1.0 + split)).r;
            float g = content.eval(at + bend).g;
            float b = content.eval(at + bend * (1.0 - split)).b;
            return float3(r, g, b);
        }

        float3 sampleFrosted(float2 p, float sigma) {
            float3 sum = float3(0.0);
            float total = 0.0;
            // 16-tap golden-angle spiral gaussian (fast on mobile GPUs)
            for (int i = 0; i < 16; i++) {
                float fi = float(i) + 0.5;
                float r = sqrt(fi / 16.0) * 2.2 * sigma;
                float a = fi * 2.39996323;
                float w = exp(-0.5 * (r * r) / max(sigma * sigma, 0.01));
                sum += content.eval(p + float2(cos(a), sin(a)) * r).rgb * w;
                total += w;
            }
            return sum / max(total, 0.001);
        }

        half4 main(float2 fragCoord) {
            float2 center = 0.5 * (uRect.xy + uRect.zw);
            float2 halfSize = 0.5 * (uRect.zw - uRect.xy);
            float d = shapeDist(fragCoord, center, halfSize);

            // Outside the glass lens: pass through backdrop untouched (plus soft drop shadow)
            if (d > 24.0) {
                return content.eval(fragCoord);
            }

            half4 bg = content.eval(fragCoord);

            // Soft drop shadow outside glass edge
            float shadowD = shapeDist(fragCoord - float2(0.0, 4.0), center, halfSize);
            float shadowAlpha = (1.0 - smoothstep(0.0, 18.0, max(shadowD, 0.0))) * 0.16;

            float mask = 1.0 - smoothstep(-0.75, 0.75, d);
            if (mask <= 0.001) {
                return half4(bg.rgb * half(1.0 - shadowAlpha), bg.a);
            }

            // Analytical-like gradient via finite differences
            float e = 1.25;
            float dx = shapeDist(fragCoord + float2(e, 0.0), center, halfSize) - d;
            float dy = shapeDist(fragCoord + float2(0.0, e), center, halfSize) - d;
            float2 dir = normalize(float2(dx, dy) + float2(1e-5, 0.0));

            float bevel = max(uBevel, 4.0);
            float h = bevelHeight(d, bevel);
            float edge = 1.0 - smoothstep(0.0, bevel, -d);

            // Surface normal from bevel slope
            float slope = edge * 0.85;
            float3 normal = normalize(float3(dir * slope, sqrt(max(1.0 - slope * slope, 0.05))));

            // Optical refraction + chromatic dispersion
            float2 local = fragCoord - center;
            float2 magnified = local / (uMag * h + 1.0);
            float2 bend = -dir * uRefract * pow(edge, uBendCurve);
            float2 sampleAt = center + magnified;
            float split = uDisp * 0.35;

            float3 glass;
            if (uFrostBlur > 0.5 && uFrostMix > 0.01) {
                float3 frostedCol = sampleFrosted(sampleAt + bend, uFrostBlur);
                if (uFrostMix < 0.99) {
                    glass = mix(sampleBent(sampleAt, bend, split), frostedCol, uFrostMix);
                } else {
                    glass = frostedCol;
                }
            } else {
                glass = sampleBent(sampleAt, bend, split);
            }

            // Vibrancy / saturation boost
            float luma = dot(glass, float3(0.2126, 0.7152, 0.0722));
            glass = max(mix(float3(luma), glass, uSaturation), float3(0.0));

            // Material tinting (clear vs tinted vs frosted)
            if (uIsTinted > 0.5) {
                float tintMix = uTint.a * (1.0 - edge * uEdgeClear);
                glass = mix(glass, uTint.rgb, clamp(tintMix, 0.0, 0.94));
            } else {
                glass = mix(glass, uTint.rgb, uTint.a);
            }

            // Top studio reflection
            float ny = local.y / max(halfSize.y, 1.0);
            float nx = local.x / max(halfSize.x, 1.0);
            float top = (1.0 - smoothstep(-0.05, 0.75, ny)) * (1.0 - nx * 0.12) * uTopRefl * 0.6;
            glass *= dimSrgb(float3(1.0) - float3(1.0, 1.0, 0.72) * top * 0.25);
            glass += float3(1.0, 1.0, 0.98) * top * 0.35;

            // Inner rim shading (subtle depth ring inside the bevel)
            float up = clamp(-dir.y, 0.0, 1.0);
            float right = clamp(dir.x, 0.0, 1.0);
            float left = clamp(-dir.x, 0.0, 1.0);
            float down = clamp(dir.y, 0.0, 1.0);
            float innerBand = smoothstep(bevel * -0.22, bevel * -0.02, d);
            glass *= dimSrgb(float3(1.0 - innerBand * (up * 0.7 + left * 0.4 + right * 0.2 + down * 0.15) * uInner));

            // Rim specular light + Fresnel glow tracking lightDir
            float fresnel = pow(clamp(1.0 - normal.z, 0.0, 1.0), 6.0);
            float rimLine = 1.0 - smoothstep(0.0, max(uBorderWidth * 1.8, 2.2), abs(d + uBorderWidth * 1.1));
            float lightCos = dot(dir, normalize(uLightDir));
            float facing = clamp(lightCos, 0.0, 1.0);
            float away = clamp(-lightCos, 0.0, 1.0);
            float rimDir = facing * facing * 0.92 + away * away * 0.48 + up * 0.28;
            glass += float3(1.0) * (rimLine * rimDir * uRim * 0.55 + fresnel * facing * uFresnel);

            // Crisp 1px specular border
            float borderLine = 1.0 - smoothstep(0.0, max(uBorderWidth, 1.0), abs(d + uBorderWidth * 0.5));
            glass = mix(glass, uBorder.rgb, borderLine * uBorder.a);

            // Interactive press glow
            glass += float3(1.0) * uPressGlow * 0.12;

            float3 outRgb = mix(bg.rgb * (1.0 - shadowAlpha), clamp(glass, float3(0.0), float3(1.0)), mask);
            return half4(half3(outRgb), 1.0);
        }
    """

    /**
     * Standalone AGSL surface shader for composables rendered outside a `LiquidGlassHost`.
     * Draws the SDF shape (with optional gooey droplet), bevel dome shading, specular rim,
     * Fresnel glow, and subtle prismatic dispersion on the edges.
     */
    const val STANDALONE_GLASS_AGSL = """
        uniform float2 uSize;
        uniform float uRadius;
        uniform float uBevel;
        uniform float4 uTint;
        uniform float4 uBorder;
        uniform float uBorderWidth;
        uniform float uRim;
        uniform float uFresnel;
        uniform float2 uLightDir;
        uniform float4 uDrop;       // cx, cy, r, k
        uniform float uPressGlow;

        float roundRect(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + r;
            return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
        }

        float melt(float a, float b, float k) {
            float h = clamp(0.5 + 0.5 * (a - b) / max(k, 0.001), 0.0, 1.0);
            return mix(a, b, h) - k * h * (1.0 - h);
        }

        float shapeDist(float2 p, float2 center, float2 halfSize) {
            float d = roundRect(p - center, halfSize, uRadius);
            if (uDrop.z > 0.5) {
                float dd = length(p - uDrop.xy) - uDrop.z;
                d = melt(dd, d, max(uDrop.w, 1.0));
            }
            return d;
        }

        half4 main(float2 fragCoord) {
            float2 center = uSize * 0.5;
            float2 halfSize = max(center - float2(2.0), float2(1.0));
            float d = shapeDist(fragCoord, center, halfSize);
            float mask = 1.0 - smoothstep(-0.8, 0.8, d);
            if (mask <= 0.001) return half4(0.0);

            float e = 1.2;
            float dx = shapeDist(fragCoord + float2(e, 0.0), center, halfSize) - d;
            float dy = shapeDist(fragCoord + float2(0.0, e), center, halfSize) - d;
            float2 dir = normalize(float2(dx, dy) + float2(1e-5, 0.0));

            float bevel = max(uBevel, 4.0);
            float edge = 1.0 - smoothstep(0.0, bevel, -d);
            float slope = edge * 0.85;
            float3 normal = normalize(float3(dir * slope, sqrt(max(1.0 - slope * slope, 0.05))));

            float2 local = fragCoord - center;
            float ny = local.y / max(halfSize.y, 1.0);
            float topRefl = (1.0 - smoothstep(-0.1, 0.75, ny)) * 0.24;

            float fresnel = pow(clamp(1.0 - normal.z, 0.0, 1.0), 5.0);
            float rimLine = 1.0 - smoothstep(0.0, max(uBorderWidth * 1.9, 2.2), abs(d + uBorderWidth));
            float lightCos = dot(dir, normalize(uLightDir));
            float facing = clamp(lightCos, 0.0, 1.0);
            float away = clamp(-lightCos, 0.0, 1.0);

            // Subtle chromatic edge shimmer
            float3 prism = float3(
                0.5 + 0.5 * dir.x,
                0.75,
                0.5 - 0.5 * dir.x
            ) * edge * 0.14;

            float3 col = uTint.rgb + prism;
            col += float3(1.0) * (topRefl + rimLine * (facing * 0.85 + away * 0.45) * uRim * 0.6 + fresnel * uFresnel);
            col += float3(1.0) * uPressGlow * 0.14;

            float borderLine = 1.0 - smoothstep(0.0, max(uBorderWidth, 1.0), abs(d + uBorderWidth * 0.5));
            col = mix(col, uBorder.rgb, borderLine * uBorder.a);

            float alpha = clamp(uTint.a + edge * 0.22 + borderLine * uBorder.a * 0.55 + topRefl * 0.35, 0.0, 0.96) * mask;
            return half4(half3(clamp(col, float3(0.0), float3(1.0))), half(alpha));
        }
    """

    /**
     * Liquid Glass 3.0 `sweepPage` wave transition shader (AGSL).
     * Bends the screen along a travelling wave front with chromatic fringes and a colour band.
     */
    const val SWEEP_WAVE_AGSL = """
        uniform shader content;
        uniform float2 uSize;
        uniform float uProgress;      // 0..1 wave sweep progress
        uniform float4 uBandColor;    // colour band sweeping across the page
        uniform float uDirection;     // 0 = left->right, 1 = bottom->top

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(uSize, float2(1.0));
            float axis = mix(uv.x, 1.0 - uv.y, uDirection);
            float waveCenter = uProgress * 1.4 - 0.2;
            float dist = axis - waveCenter;

            // Gaussian wave envelope
            float bandWidth = 0.14;
            float wave = exp(-(dist * dist) / (2.0 * bandWidth * bandWidth));
            float slope = -dist / (bandWidth * bandWidth) * wave;

            // Bend and chromatically split pixels as the glass wave passes
            float2 bendDir = mix(float2(1.0, 0.0), float2(0.0, -1.0), uDirection);
            float disp = slope * 28.0;
            float split = wave * 12.0;

            float r = content.eval(fragCoord + bendDir * (disp + split)).r;
            float g = content.eval(fragCoord + bendDir * disp).g;
            float b = content.eval(fragCoord + bendDir * (disp - split)).b;
            float3 col = float3(r, g, b);

            // Add luminous glass highlight & colour band
            col = mix(col, uBandColor.rgb, wave * uBandColor.a * 0.65);
            col += float3(1.0) * pow(wave, 3.0) * 0.32;

            return half4(half3(clamp(col, float3(0.0), float3(1.0))), 1.0);
        }
    """
}
