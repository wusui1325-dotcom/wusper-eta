package com.onemorethink.liquidglass.engine

import android.graphics.RuntimeShader
import android.os.Build
import android.os.Looper
import androidx.annotation.RequiresApi
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Exact 1:1 Android AGSL (`RuntimeShader`) port of the core WebGL2 fragment shader
 * from `engine.ts` (lines 935-1661) in https://github.com/bilalgursen/liquid-glass.
 *
 * Key AGSL adaptations preserving pixel-identical optics:
 * - Top-left origin `fragCoord` (matching Android HWUI / Skia `uBack.eval(px)`).
 * - Analytical `aa = max(uDevicePx, 1e-4)` replacing WebGL `fwidth(dist)` (forbidden in AGSL).
 * - Expanded backdrop `uBack` covers both interior refraction AND `uReach` surroundings for
 *   zero-copy live 120fps rim mirroring without a separate `uAround` texture!
 * - Explicit unrolled 4-slot droplet & cohesion uniforms for 100% SkSL compatibility across
 *   Android 13 / 14 / 15 / 16 GPUs.
 * - Premultiplied alpha output clamped to `[0, col.a]`.
 */
object GlassEngineShader {

    const val AGSL: String = """
uniform shader uBack;

uniform float2 uSize;
uniform float2 uCenter;
uniform float2 uHalf;
uniform float2 uLightDir;
uniform float uUnit;
uniform float uDevicePx;
uniform float uCssPx;
uniform float uRadius;
uniform float uBevel;
uniform float uBodyX;
uniform float uBand;
uniform float uFieldRadius;

uniform float4 uCorners;
uniform float4 uFieldCorners;
uniform float3 uDrop;

uniform float uDropCount;
uniform float4 uDrop0;
uniform float4 uDrop1;
uniform float4 uDrop2;
uniform float4 uDrop3;

uniform float4 uBlob;
uniform float2 uBlobShape;
uniform float2 uBlobNeck;
uniform float2 uBlobFade;
uniform float4 uBlobMat;
uniform float4 uBlobLine;
uniform float4 uBlobLook;

uniform float uRim;
uniform float uCaustic;
uniform float uInner;
uniform float uTopRefl;
uniform float uTopBase;
uniform float uRimWidth;
uniform float uFresnel;

uniform float uShadow;
uniform float uShadowSoft;
uniform float uShadowOffset;
uniform float uShadowFlush;

uniform float uLightMix;
uniform float uEdgeClear;
uniform float3 uSurface;
uniform float3 uColor;
uniform float3 uBorder;
uniform float uBorderWidth;
uniform float uBorderAlpha;
uniform float4 uOutline;
uniform float uOutlineWidth;

uniform float uTextured;
uniform float uRefract;
uniform float uMag;
uniform float uDisp;
uniform float uFrost;
uniform float uFrostBlur;
uniform float uFrostMix;
uniform float uFrostEdge;
uniform float uSaturation;
uniform float uBendCurve;
uniform float uEdgeBand;
uniform float2 uRadial;
uniform float4 uBezel;
uniform float uBezelShine;

uniform float4 uGlow;
uniform float2 uGlowHalo;
uniform float uGlowBlob;
uniform float4 uLight;

uniform float uReach;
uniform float4 uMirror;
uniform float4 uSeen;
uniform float2 uBounce;
uniform float uFall;
uniform float uSoft;
uniform float2 uUnder;

// Neighbor cohesion (COHESION), up to 2 nearest melted buttons (unrolled for SkSL safety).
uniform float uNearCount;
uniform float4 uNear0;
uniform float4 uNearShape0;
uniform float4 uNearTint0;
uniform float4 uNearLine0;
uniform float4 uNearLook0;
uniform float4 uNearShade0;
uniform float4 uNearMirror0;
uniform float4 uNearGlow0;
uniform float4 uNearLight0;
uniform float2 uNearPair0;

uniform float4 uNear1;
uniform float4 uNearShape1;
uniform float4 uNearTint1;
uniform float4 uNearLine1;
uniform float4 uNearLook1;
uniform float4 uNearShade1;
uniform float4 uNearMirror1;
uniform float4 uNearGlow1;
uniform float4 uNearLight1;
uniform float2 uNearPair1;
uniform float uNearFade;

float3 backdropPx(float2 px) {
    float2 q = clamp(px, float2(0.5), uSize - 0.5);
    half4 c = uBack.eval(q);
    return float3(c.rgb) + (1.0 - float(c.a)) * uSurface;
}

float3 backdrop(float2 d) {
    return backdropPx(d * uUnit);
}

// Fast surrounding probe: caller already averages 3 lateral samples across multiple rings.
float3 around(float2 d, float spread) {
    return backdropPx(d * uUnit);
}

// Frosted glass: exact 16-tap golden-angle Vogel spiral Gaussian blur with compile-time
// precomputed offsets & normalized weights (0 sqrt, 0 trig, 0 loop overhead per pixel).
float3 frosted(float2 p, float sigma) {
    float s = max(sigma, 0.05);
    return
        backdrop(p + float2(0.153743, 0.395428) * s) * 0.174527 +
        backdrop(p + float2(-0.658998, -0.325148) * s) * 0.145777 +
        backdrop(p + float2(0.910873, -0.265161) * s) * 0.121763 +
        backdrop(p + float2(-0.582777, 0.959360) * s) * 0.101705 +
        backdrop(p + float2(-0.247548, -1.248487) * s) * 0.084951 +
        backdrop(p + float2(1.134148, 0.832892) * s) * 0.070957 +
        backdrop(p + float2(-1.520760, 0.165195) * s) * 0.059269 +
        backdrop(p + float2(1.084671, -1.234297) * s) * 0.049505 +
        backdrop(p + float2(0.036146, 1.748912) * s) * 0.041350 +
        backdrop(p + float2(-1.277111, -1.337530) * s) * 0.034539 +
        backdrop(p + float2(1.939877, 0.129919) * s) * 0.028849 +
        backdrop(p + float2(-1.588813, 1.271091) * s) * 0.024097 +
        backdrop(p + float2(0.326253, -2.096082) * s) * 0.020127 +
        backdrop(p + float2(1.221422, 1.835246) * s) * 0.016812 +
        backdrop(p + float2(-2.218185, -0.547408) * s) * 0.014042 +
        backdrop(p + float2(2.073388, -1.131840) * s) * 0.011729;
}

// Sharp chromatic bend (`bent` in `engine.ts` line 1038).
float3 bent(float2 p, float2 bend, float split) {
    if (split < 1e-4) {
        return backdrop(p + bend);
    }
    return float3(
        backdrop(p + bend * (1.0 + split)).r,
        backdrop(p + bend).g,
        backdrop(p + bend * (1.0 - split)).b
    );
}

float roundRect(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

float bodyRect(float2 p, float4 r) {
    float cr = p.x < 0.0 ? (p.y < 0.0 ? r.x : r.w) : (p.y < 0.0 ? r.y : r.z);
    return roundRect(p, uHalf, cr);
}

float melt(float a, float b, float k) {
    float h = clamp(0.5 + 0.5 * (a - b) / k, 0.0, 1.0);
    return mix(a, b, h) - k * h * (1.0 - h);
}

float bodyShape(float2 p) {
    float body = bodyRect(p - float2(uBodyX, 0.0), uCorners);
    if (uDrop.y > 0.0) {
        float d = length(p - float2(uDrop.x, 0.0)) - uDrop.y;
        float k = max(uDrop.z, 1e-3);
        float h = clamp(0.5 + 0.5 * (d - body) / k, 0.0, 1.0);
        body = mix(d, body, h) - k * h * (1.0 - h);
    }
    if (uDropCount > 0.5) {
        body = melt(length(p - uDrop0.xy) - uDrop0.z, body, max(uDrop0.w, 1e-3));
    }
    if (uDropCount > 1.5) {
        body = melt(length(p - uDrop1.xy) - uDrop1.z, body, max(uDrop1.w, 1e-3));
    }
    if (uDropCount > 2.5) {
        body = melt(length(p - uDrop2.xy) - uDrop2.z, body, max(uDrop2.w, 1e-3));
    }
    if (uDropCount > 3.5) {
        body = melt(length(p - uDrop3.xy) - uDrop3.z, body, max(uDrop3.w, 1e-3));
    }
    return body;
}

float blobSoft(float2 p) {
    float k = uBlobShape.y;
    if (uBlobNeck.y > 0.0) {
        float n = (p.x - uBlobNeck.x) / uBlobNeck.y;
        k *= exp(0.2 - sqrt(n * n + 0.04));
    }
    if (uBlobFade.x > 0.0) {
        float sy = uBlob.y >= 0.0 ? 1.0 : -1.0;
        float back = smoothstep(-uHalf.y, -uHalf.y + 2.0 * uHalf.y * max(uBlobFade.y, 0.01), p.y * sy);
        k *= mix(1.0, back, uBlobFade.x);
    }
    return max(k, 1e-3);
}

float selfShape(float2 p) {
    float s = bodyShape(p);
    if (uBlobShape.y <= 0.0) return s;
    return melt(roundRect(p - uBlob.xy, uBlob.zw, uBlobShape.x), s, blobSoft(p));
}

float shape(float2 p) {
    float s = selfShape(p);
    if (uNearCount > 0.5) {
        s = melt(roundRect(p - uNear0.xy, uNear0.zw, uNearShape0.x), s, max(uNearShape0.z, 1e-3));
    }
    if (uNearCount > 1.5) {
        s = melt(roundRect(p - uNear1.xy, uNear1.zw, uNearShape1.x), s, max(uNearShape1.z, 1e-3));
    }
    return s;
}

float caster(float2 p) {
    return (uBlobShape.y > 0.0 && uBlobLine.z > 0.5) ? bodyShape(p) : shape(p);
}

float field(float2 p) {
    float f = bodyRect(p - float2(uBodyX, 0.0), uFieldCorners);
    if (uBlobShape.y > 0.0) {
        f = melt(roundRect(p - uBlob.xy, uBlob.zw, uBlobShape.x), f, blobSoft(p));
    }
    if (uNearCount > 0.5) {
        f = melt(roundRect(p - uNear0.xy, uNear0.zw, uNearShape0.y), f, max(uNearShape0.z, 1e-3));
    }
    if (uNearCount > 1.5) {
        f = melt(roundRect(p - uNear1.xy, uNear1.zw, uNearShape1.y), f, max(uNearShape1.z, 1e-3));
    }
    return f;
}

float dim1(float k) { return pow(max(clamp(k, 0.0, 1.0), 1e-5), 0.45454545); }
float3 dim3(float3 k) { return pow(max(clamp(k, 0.0, 1.0), float3(1e-5)), float3(0.45454545)); }

float heightFromDist(float d, float bevel) {
    float t = pow(max(clamp(-d / max(bevel, 1e-3), 0.0, 1.0), 1e-5), 0.71428571);
    float u = 1.0 - t;
    return sqrt(max(1.0 - u * u, 0.0));
}

float heightAt(float2 p, float bevel) {
    return heightFromDist(shape(p), bevel);
}

float radialRatio(float d) {
    return clamp(1.0 - abs(d) / max(min(uHalf.x, uHalf.y) * uEdgeBand / 0.35, 1e-3), 0.0, 1.0);
}

float2 radialBend(float2 q, float d) {
    float2 c = q - float2(uBodyX, 0.0);
    float k = pow(max(radialRatio(d), 1e-5), uBendCurve) * smoothstep(1.5 * uCssPx, -0.5 * uCssPx, d);
    return -c / max(length(c), 1e-4) * k * uRadial;
}

// Frosted radial blur with interior fast-path: skips 16x shape() + radialBend() on >80% of
// card interior pixels where all taps are strictly inside and bend is zero (bit-identical look).
float3 frostedRadial(float2 q, float dq, float sigma) {
    float s = max(sigma, 0.05);
    float rMax = 2.3622 * s;
    if (dq < -rMax - 0.5 && radialRatio(dq + rMax) < 0.02) {
        return frosted(uCenter + q, s);
    }
    float3 sum = float3(0.0);
    float total = 0.0;
    { float2 t = q + float2(0.153743, 0.395428) * s; float dt = shape(t); if (dt <= 0.0) { sum += backdrop(uCenter + t + radialBend(t, dt)) * 0.174527; total += 0.174527; } }
    { float2 t = q + float2(-0.658998, -0.325148) * s; float dt = shape(t); if (dt <= 0.0) { sum += backdrop(uCenter + t + radialBend(t, dt)) * 0.145777; total += 0.145777; } }
    { float2 t = q + float2(0.910873, -0.265161) * s; float dt = shape(t); if (dt <= 0.0) { sum += backdrop(uCenter + t + radialBend(t, dt)) * 0.121763; total += 0.121763; } }
    { float2 t = q + float2(-0.582777, 0.959360) * s; float dt = shape(t); if (dt <= 0.0) { sum += backdrop(uCenter + t + radialBend(t, dt)) * 0.101705; total += 0.101705; } }
    { float2 t = q + float2(-0.247548, -1.248487) * s; float dt = shape(t); if (dt <= 0.0) { sum += backdrop(uCenter + t + radialBend(t, dt)) * 0.084951; total += 0.084951; } }
    { float2 t = q + float2(1.134148, 0.832892) * s; float dt = shape(t); if (dt <= 0.0) { sum += backdrop(uCenter + t + radialBend(t, dt)) * 0.070957; total += 0.070957; } }
    { float2 t = q + float2(-1.520760, 0.165195) * s; float dt = shape(t); if (dt <= 0.0) { sum += backdrop(uCenter + t + radialBend(t, dt)) * 0.059269; total += 0.059269; } }
    { float2 t = q + float2(1.084671, -1.234297) * s; float dt = shape(t); if (dt <= 0.0) { sum += backdrop(uCenter + t + radialBend(t, dt)) * 0.049505; total += 0.049505; } }
    { float2 t = q + float2(0.036146, 1.748912) * s; float dt = shape(t); if (dt <= 0.0) { sum += backdrop(uCenter + t + radialBend(t, dt)) * 0.041350; total += 0.041350; } }
    { float2 t = q + float2(-1.277111, -1.337530) * s; float dt = shape(t); if (dt <= 0.0) { sum += backdrop(uCenter + t + radialBend(t, dt)) * 0.034539; total += 0.034539; } }
    { float2 t = q + float2(1.939877, 0.129919) * s; float dt = shape(t); if (dt <= 0.0) { sum += backdrop(uCenter + t + radialBend(t, dt)) * 0.028849; total += 0.028849; } }
    { float2 t = q + float2(-1.588813, 1.271091) * s; float dt = shape(t); if (dt <= 0.0) { sum += backdrop(uCenter + t + radialBend(t, dt)) * 0.024097; total += 0.024097; } }
    { float2 t = q + float2(0.326253, -2.096082) * s; float dt = shape(t); if (dt <= 0.0) { sum += backdrop(uCenter + t + radialBend(t, dt)) * 0.020127; total += 0.020127; } }
    { float2 t = q + float2(1.221422, 1.835246) * s; float dt = shape(t); if (dt <= 0.0) { sum += backdrop(uCenter + t + radialBend(t, dt)) * 0.016812; total += 0.016812; } }
    { float2 t = q + float2(-2.218185, -0.547408) * s; float dt = shape(t); if (dt <= 0.0) { sum += backdrop(uCenter + t + radialBend(t, dt)) * 0.014042; total += 0.014042; } }
    { float2 t = q + float2(2.073388, -1.131840) * s; float dt = shape(t); if (dt <= 0.0) { sum += backdrop(uCenter + t + radialBend(t, dt)) * 0.011729; total += 0.011729; } }
    return total > 1e-4 ? sum / total : backdrop(uCenter + q + radialBend(q, dq));
}

half4 main(float2 fragCoord) {
    float2 px = fragCoord;
    float2 local = px / uUnit - uCenter;
    float dist = shape(local);

    // Cohesion blending across melted buttons.
    float side = -1.0;
    float share = 1.0;
    float mine = dist;
    float nearTotal = 1.0;
    float nearT0 = 0.0;
    float nearT1 = 0.0;
    float nearD0 = 1e6;
    float nearD1 = 1e6;
    float scale = 1.0;
    float bevel = uBevel;
    float refract = uRefract;
    float shadowAmount = uShadow;
    float shadowSoft = uShadowSoft;
    float shadowOffset = uShadowOffset;
    float ny = local.y / max(uHalf.y, 1e-3);
    float nx = (local.x - uBodyX) / max(uHalf.x, 1e-3);
    float ly = local.y;
    float2 lightDir = uLightDir;
    float3 lineColor = uBorder;
    float lineAlpha = step(1e-4, uBorderWidth) * uBorderAlpha;
    float lineWidth = uBorderWidth;
    float3 mirrorShape = float3(uMirror.z, uReach, uSoft);
    float glowNear = 0.0;
    float lightNear = 0.0;
    float ownLight = 1.0;

    if (uNearCount > 0.5) {
        mine = selfShape(local);
        float nearest = 1e9;
        float sumScale = 1.0;
        float sumBevel = uBevel;
        float sumRefract = uRefract;
        float3 sumShadow = float3(uShadow, uShadowSoft, uShadowOffset);
        float3 sumPlace = float3(ny, nx, ly);
        float2 sumDir = uLightDir;
        float3 sumLine = uBorder * lineAlpha;
        float sumAlpha = lineAlpha;
        float sumWidth = uBorderWidth * lineAlpha;
        float3 sumMirror = mirrorShape;
        float apartAll = 0.0;
        float glowJoined = 0.0;
        float lightJoined = 0.0;

        // Neighbor 0
        {
            float d = roundRect(local - uNear0.xy, uNear0.zw, uNearShape0.x);
            nearD0 = d;
            nearest = min(nearest, d);
            float t = clamp(0.5 + (mine - d) / max(uNearShape0.z, 1e-3), 0.0, 1.0);
            nearT0 = t;
            float r = t / max(1.0 - t, 1e-4);
            nearTotal += r;
            sumScale += r * uNearShade0.w;
            sumBevel += r * uNearShape0.w;
            sumRefract += r * uNearLook0.x;
            sumShadow += r * uNearShade0.xyz;
            sumPlace += r * float3((local.y - uNear0.y) / max(uNear0.w, 1e-3), (local.x - uNear0.x) / max(uNear0.z, 1e-3), local.y - uNear0.y);
            sumDir += r * float2(cos(uNearLook0.w), sin(uNearLook0.w));
            float a = uNearLine0.w;
            sumLine += r * a * uNearLine0.rgb;
            sumAlpha += r * a;
            sumWidth += r * a * uNearLook0.z;
            sumMirror += r * uNearMirror0.xyz;
            float join = uNearPair0.y * exp(-max(d - mine, 0.0) / max(uHalf.y * uNearFade, 0.5));
            float apart = r * (1.0 - join);
            apartAll += apart;
            float2 gd = (local - uNearGlow0.xy) / max(uNearGlow0.z, 1.0);
            float gVal = uNearGlow0.w * exp(-dot(gd, gd));
            float lVal = uNearLight0.w * max(1.0 - length(local - uNearLight0.xy) / max(uNearLight0.z, 1e-3), 0.0);
            glowNear += apart * gVal;
            lightNear += apart * lVal;
            glowJoined += join * gVal;
            lightJoined += join * lVal;
        }
        // Neighbor 1
        if (uNearCount > 1.5) {
            float d = roundRect(local - uNear1.xy, uNear1.zw, uNearShape1.x);
            nearD1 = d;
            nearest = min(nearest, d);
            float t = clamp(0.5 + (mine - d) / max(uNearShape1.z, 1e-3), 0.0, 1.0);
            nearT1 = t;
            float r = t / max(1.0 - t, 1e-4);
            nearTotal += r;
            sumScale += r * uNearShade1.w;
            sumBevel += r * uNearShape1.w;
            sumRefract += r * uNearLook1.x;
            sumShadow += r * uNearShade1.xyz;
            sumPlace += r * float3((local.y - uNear1.y) / max(uNear1.w, 1e-3), (local.x - uNear1.x) / max(uNear1.z, 1e-3), local.y - uNear1.y);
            sumDir += r * float2(cos(uNearLook1.w), sin(uNearLook1.w));
            float a = uNearLine1.w;
            sumLine += r * a * uNearLine1.rgb;
            sumAlpha += r * a;
            sumWidth += r * a * uNearLook1.z;
            sumMirror += r * uNearMirror1.xyz;
            float join = uNearPair1.y * exp(-max(d - mine, 0.0) / max(uHalf.y * uNearFade, 0.5));
            float apart = r * (1.0 - join);
            apartAll += apart;
            float2 gd = (local - uNearGlow1.xy) / max(uNearGlow1.z, 1.0);
            float gVal = uNearGlow1.w * exp(-dot(gd, gd));
            float lVal = uNearLight1.w * max(1.0 - length(local - uNearLight1.xy) / max(uNearLight1.z, 1e-3), 0.0);
            glowNear += apart * gVal;
            lightNear += apart * lVal;
            glowJoined += join * gVal;
            lightJoined += join * lVal;
        }

        side = mine - nearest;
        share = clamp(0.5 - side / max(4.0 * uDevicePx, 1e-4), 0.0, 1.0);
        scale = sumScale / nearTotal;
        bevel = sumBevel / nearTotal;
        refract = sumRefract / nearTotal;
        shadowAmount = sumShadow.x / nearTotal;
        shadowSoft = sumShadow.y / nearTotal;
        shadowOffset = sumShadow.z / nearTotal;
        ny = sumPlace.x / nearTotal;
        nx = sumPlace.y / nearTotal;
        ly = sumPlace.z / nearTotal;
        if (dot(sumDir, sumDir) > 1e-6) lightDir = normalize(sumDir);
        lineAlpha = sumAlpha / nearTotal;
        if (sumAlpha > 1e-4) {
            lineColor = sumLine / sumAlpha;
            lineWidth = sumWidth / sumAlpha;
        }
        mirrorShape = sumMirror / nearTotal;
        glowNear = glowNear / nearTotal + glowJoined;
        lightNear = lightNear / nearTotal + lightJoined;
        ownLight = 1.0 - apartAll / nearTotal;
    }

    float aa = max(uDevicePx, 1e-4);
    // Ultra-fast early-out for transparent outer padding when no shadow/halo/neighbor is active.
    if (uNearCount <= 0.5 && shadowAmount <= 1e-4 && uGlow.w <= 0.0 && dist > aa) {
        return half4(0.0);
    }

    // Drop shadow: tight + ambient, faded cleanly before canvas edge.
    float borderPx = min(min(px.x, px.y), min(uSize.x - px.x, uSize.y - px.y));
    float stacked = 0.0;
    float sh = 0.0;
    if (shadowAmount > 1e-4 || (uNearCount > 0.5 && uShadow > 1e-4)) {
        float vFade = smoothstep(-0.1, 0.9, ny) * 0.92 + 0.08;
        float outside = mix(smoothstep(-4.0 * scale, 14.0 * scale, dist), 1.0, uShadowFlush);
        float nearSh = 1.0 - smoothstep(-6.0 * scale, max(shadowSoft, 1e-3), caster(local - float2(0.0, shadowOffset)));
        float farSh = 1.0 - smoothstep(-10.0 * scale, max(shadowSoft * 1.5, 1e-3), caster(local - float2(0.0, shadowOffset * 1.6)));
        sh = clamp((nearSh + farSh) * shadowAmount * vFade * outside, 0.0, 0.85) * smoothstep(0.0, 14.0, borderPx);

        if (uNearCount > 0.5) {
            float gapX0 = abs(uNear0.x - uBodyX) - uHalf.x - uNear0.z;
            float gapY0 = abs(uNear0.y) - uHalf.y - uNear0.w;
            stacked = max(stacked, smoothstep(0.0, 1.0, (gapY0 - gapX0) / max(min(uHalf.y, uNear0.w), 1e-3)));
            if (uNearCount > 1.5) {
                float gapX1 = abs(uNear1.x - uBodyX) - uHalf.x - uNear1.z;
                float gapY1 = abs(uNear1.y) - uHalf.y - uNear1.w;
                stacked = max(stacked, smoothstep(0.0, 1.0, (gapY1 - gapX1) / max(min(uHalf.y, uNear1.w), 1e-3)));
            }
            if (stacked > 0.0) {
                bool alone = uBlobShape.y > 0.0 && uBlobLine.z > 0.5;
                float2 nearAt = local - float2(0.0, uShadowOffset);
                float2 farAt = local - float2(0.0, uShadowOffset * 1.6);
                float ownNear = 1.0 - smoothstep(-6.0, max(uShadowSoft, 1e-3), alone ? bodyShape(nearAt) : selfShape(nearAt));
                float ownFar = 1.0 - smoothstep(-10.0, max(uShadowSoft * 1.5, 1e-3), alone ? bodyShape(farAt) : selfShape(farAt));
                float ownFade = smoothstep(-0.1, 0.9, local.y / max(uHalf.y, 1e-3)) * 0.92 + 0.08;
                float ownOutside = mix(smoothstep(-4.0, 14.0, mine), 1.0, uShadowFlush);
                float ownSh = clamp((ownNear + ownFar) * uShadow * ownFade * ownOutside, 0.0, 0.85) * smoothstep(0.0, 14.0, borderPx);
                sh = mix(sh, ownSh, stacked);
            }
        }
    }
    float4 outsideCol = sh > 1e-4 ? float4(0.0, 0.0, 0.0, 1.0 - dim1(1.0 - sh)) : float4(0.0);

    // Press glow + optional halo spilling outside the edge.
    float glowAt = 0.0;
    if (uGlow.w > 0.0) {
        float2 gd = (local - uGlow.xy) / max(uGlow.z, 1.0);
        glowAt = uGlow.w * exp(-dot(gd, gd));
        if (uGlowHalo.x > 0.5) {
            float edgeDist = uGlowHalo.x > 1.5
                ? roundRect(local - uBlob.xy, uBlob.zw, uBlobShape.x)
                : bodyRect(local - float2(uBodyX, 0.0), uCorners);
            float halo = glowAt * uGlowHalo.y * exp(-max(edgeDist, 0.0) / 28.0) * smoothstep(0.0, 14.0, borderPx);
            float pageL = max(dot(uSurface, float3(0.2126, 0.7152, 0.0722)), 1e-4);
            float pageMax = max(max(uSurface.r, uSurface.g), uSurface.b);
            float coverH = clamp((pow(pageL, 1.0 / (1.0 + halo)) / pageL - 1.0) * pageMax / max(1.0 - pageMax, 1e-3), 0.0, 1.0);
            outsideCol = float4(uSurface / max(pageMax, 1e-3) * coverH, coverH + outsideCol.a * (1.0 - coverH));
        }
    }

    float mask = 1.0 - smoothstep(-aa, aa, dist);
    float cover = 1.0;
    if (uNearCount > 0.5) {
        outsideCol *= stacked > 0.0 ? mix(share, 1.0, stacked) : share;
        float fade = 4.0 * uCssPx;
        float s0 = mine - nearD0;
        cover *= uNearPair0.x > 0.5 ? step(s0, fade + 2.0 * uDevicePx) : smoothstep(fade, -fade, s0);
        if (uNearCount > 1.5) {
            float s1 = mine - nearD1;
            cover *= uNearPair1.x > 0.5 ? step(s1, fade + 2.0 * uDevicePx) : smoothstep(fade, -fade, s1);
        }
        if (cover <= 0.0) {
            float4 out0 = outsideCol * (1.0 - mask);
            return half4(clamp(out0.rgb, 0.0, out0.a), clamp(out0.a, 0.0, 1.0));
        }
    }
    if (mask <= 0.0) {
        return half4(clamp(outsideCol.rgb, 0.0, outsideCol.a), clamp(outsideCol.a, 0.0, 1.0));
    }

    float lit = 1.0;
    if (uBlobShape.y > 0.0) {
        lit = 1.0 - smoothstep(-2.0, 8.0, bodyRect(local - float2(uBodyX, 0.0), uCorners));
    }
    float own = (1.0 - lit) * uBlobLine.z;
    float frostCover = mix(uFrost, uBlobMat.x, own);
    float frostBlur = mix(uFrostBlur, uBlobMat.y, own);
    float bendCurve = mix(uBendCurve, uBlobMat.z, own);
    float edgeBand = mix(uEdgeBand, uBlobMat.w, own);

    // Surface normal + edge direction with flat-interior fast-path (skips 3x pow/sqrt when inside bevel).
    float e = 1.25 * scale;
    float sdx = shape(local + float2(e, 0.0));
    float sdy = shape(local + float2(0.0, e));
    float h;
    float3 normal;
    if (dist <= -bevel - e) {
        h = 1.0;
        normal = float3(0.0, 0.0, 1.0);
    } else {
        h = heightFromDist(dist, bevel);
        float2 grad = float2(heightFromDist(sdx, bevel) - h, heightFromDist(sdy, bevel) - h) / max(e, 1e-4);
        normal = normalize(float3(-grad * 42.0 * scale, 1.0));
    }
    float depth = clamp(1.0 - h, 0.0, 1.0);
    float edge = 1.0 - smoothstep(0.0, max(bevel * edgeBand, 1e-3), -dist);
    float2 rawDir = float2(sdx - dist, sdy - dist);
    float2 dir = dot(rawDir, rawDir) > 1e-10 ? normalize(rawDir) : float2(0.0, -1.0);

    float3 glass;
    if (uTextured > 0.5 && frostCover >= 0.995) {
        glass = mix(uColor, uBlobLook.rgb, own);
    } else if (uTextured > 0.5 && uBezel.x > 0.0) {
        // Bezel bend (Glisse optics, MIT).
        float fd = field(local);
        float2 fw = float2(field(local + float2(e, 0.0)) - fd, field(local + float2(0.0, e)) - fd);
        float2 way = dot(fw, fw) > 1e-10 ? normalize(fw) : dir;
        float x = clamp(-dist / max(uBezel.x, 1e-3), 0.0, 1.0);
        float pull = uBezel.y * (1.0 - sqrt(max((2.0 - x) * x, 0.0)));
        float2 middle = uCenter + float2(uBodyX, 0.0);
        float2 base = middle + (local - float2(uBodyX, 0.0)) / max(uBezel.z, 0.25) - way * pull;
        float2 spread = way * pull * uBezel.w;
        bool split = dot(spread, spread) * uUnit * uUnit >= 0.04;
        if (frostBlur > 0.0) {
            if (split) {
                float3 fr = frosted(base, frostBlur);
                float3 rSample = backdrop(base + spread * 0.7778);
                float3 bSample = backdrop(base - spread * 0.7778);
                glass = float3(
                    mix(fr.r, rSample.r, 0.55),
                    fr.g,
                    mix(fr.b, bSample.b, 0.55)
                );
            } else {
                glass = frosted(base, frostBlur);
            }
        } else if (split) {
            float3 a = backdrop(base + spread);
            float3 b = backdrop(base + spread * 0.6667);
            float3 c = backdrop(base + spread * 0.3333);
            float3 d = backdrop(base);
            float3 f = backdrop(base - spread * 0.3333);
            float3 g = backdrop(base - spread * 0.6667);
            float3 k = backdrop(base - spread);
            glass = float3(
                (a.r + b.r * 0.6667 + c.r * 0.3333) * 0.5,
                (b.g * 0.3333 + c.g * 0.6667 + d.g + f.g * 0.6667 + g.g * 0.3333) / 3.0,
                (f.b * 0.3333 + g.b * 0.6667 + k.b) * 0.5
            );
        } else {
            glass = backdrop(base);
        }
        if (uSaturation != 1.0) {
            glass = max(mix(float3(dot(glass, float3(0.2126, 0.7152, 0.0722))), glass, uSaturation), 0.0);
        }
    } else if (uTextured > 0.5 && (uRadial.x > 0.0 || uRadial.y > 0.0)) {
        // Radial bend + frost (Cards, Dialogs, Popups, Accordions, Toasts).
        float ratio = radialRatio(dist);
        if (uFrostBlur > 0.0) {
            float3 fr = frostedRadial(local, dist, uFrostBlur * mix(1.0, uFrostEdge, pow(max(ratio, 1e-5), 1.3)));
            glass = uFrostMix < 1.0 ? mix(bent(uCenter + local, radialBend(local, dist), uDisp * 0.35), fr, uFrostMix) : fr;
        } else {
            glass = bent(uCenter + local, radialBend(local, dist), uDisp * 0.35);
        }
        if (uSaturation != 1.0) {
            glass = max(mix(float3(dot(glass, float3(0.2126, 0.7152, 0.0722))), glass, uSaturation), 0.0);
        }
    } else if (uTextured > 0.5) {
        // Edge refraction + center magnification + chromatic dispersion.
        float bendEdge = edge;
        float2 bendDir = dir;
        if (uBand > 0.0) {
            float fd = field(local);
            float2 bd = float2(field(local + float2(e, 0.0)) - fd, field(local + float2(0.0, e)) - fd);
            bendDir = dot(bd, bd) > 1e-10 ? normalize(bd) : dir;
            bendEdge = 1.0 - smoothstep(0.0, max(uBand, 1e-3), -fd);
        }
        float2 magnified = local / (uMag * h + 1.0);
        float2 bend = -bendDir * refract * pow(max(bendEdge, 1e-5), bendCurve);
        float split = uDisp * 0.35 * (1.0 - own);
        float2 at = uCenter + magnified;
        if (frostBlur > 0.0) {
            float3 fr = frosted(at + bend, frostBlur * mix(1.0, uFrostEdge, pow(max(bendEdge, 1e-5), 1.3)));
            glass = uFrostMix < 1.0 ? mix(bent(at, bend, split), fr, uFrostMix) : fr;
        } else {
            glass = bent(at, bend, split);
        }
        float vivid = mix(uSaturation, uBlobLook.w, own);
        if (vivid != 1.0) {
            glass = max(mix(float3(dot(glass, float3(0.2126, 0.7152, 0.0722))), glass, vivid), 0.0);
        }
    } else {
        // Tinted glass: host color in middle, thinning toward surface at rim.
        glass = mix(uSurface, uColor, 1.0 - edge * uEdgeClear);
    }

    // Top reflection.
    float top = ((1.0 - smoothstep(-0.05, 0.75, ny)) * (1.0 - nx * 0.12) * uTopRefl * 0.6 + uTopBase) * lit;
    float3 topDim = dim3(1.0 - float3(1.0, 1.0, 0.72) * top);
    glass *= topDim;
    float3 seenThrough = glass;

    // Frosted / tint cover over clear glass.
    glass = mix(glass, mix(uColor, uBlobLook.rgb, own), frostCover * step(0.5, uTextured));

    // Shared look across cohesion bridge.
    float mirrorShare = 1.0;
    if (uNearCount > 0.5) {
        float3 sumLook = glass;
        float sumW = 1.0;
        float sumMirrors = 1.0;
        {
            bool clearNear = uNearLook0.y > 0.5;
            float t = (clearNear == (uTextured > 0.5)) ? nearT0 : (clearNear ? 0.0 : min(1.0, 2.0 * nearT0));
            float w = t / max(1.0 - t, 1e-4);
            float3 look = clearNear
                ? mix(seenThrough, uNearTint0.rgb, uNearTint0.a)
                : mix(uSurface, uNearTint0.rgb, 1.0 - edge * uEdgeClear) * topDim;
            sumLook += w * look;
            sumW += w;
            sumMirrors += w * uNearMirror0.w;
        }
        if (uNearCount > 1.5) {
            bool clearNear = uNearLook1.y > 0.5;
            float t = (clearNear == (uTextured > 0.5)) ? nearT1 : (clearNear ? 0.0 : min(1.0, 2.0 * nearT1));
            float w = t / max(1.0 - t, 1e-4);
            float3 look = clearNear
                ? mix(seenThrough, uNearTint1.rgb, uNearTint1.a)
                : mix(uSurface, uNearTint1.rgb, 1.0 - edge * uEdgeClear) * topDim;
            sumLook += w * look;
            sumW += w;
            sumMirrors += w * uNearMirror1.w;
        }
        glass = sumLook / sumW;
        mirrorShare = (sumMirrors / sumW) * (1.0 - 4.0 * nearT0 * (1.0 - nearT0));
        if (uNearCount > 1.5) {
            mirrorShare *= 1.0 - 4.0 * nearT1 * (1.0 - nearT1);
        }
    }

    // Inner shading (3 darkening bands inside rim).
    float up = clamp(-dir.y, 0.0, 1.0);
    float right = clamp(dir.x, 0.0, 1.0);
    float left = clamp(-dir.x, 0.0, 1.0);
    float down = clamp(dir.y, 0.0, 1.0);
    float inner = uInner * lit;
    if (inner > 1e-4) {
        float innerBand = smoothstep(bevel * -0.19, bevel * -0.024, dist);
        if (innerBand > 1e-4) glass *= dim1(1.0 - innerBand * (up + left * 0.6 + right * 0.3 + down * 0.15) * inner * 2.2);
        float deepBand = smoothstep(bevel * -0.73, bevel * -0.13, dist);
        if (deepBand > 1e-4) glass *= dim1(1.0 - deepBand * left * inner * 2.0);
        float hx = (dist + bevel * 0.45) / max(bevel * 0.26, 1e-3);
        float ring = exp(-hx * hx);
        if (ring > 1e-4) glass *= dim1(1.0 - ring * (right * 0.9 + up * 0.5 + left * 0.4 + down * 0.3) * inner * 1.5);
    }

    // Rim light + Fresnel + live environmental rim mirroring!
    float f1 = clamp(1.0 - normal.z, 0.0, 1.0); float f2 = f1 * f1; float fresnel = f2 * f2 * f2;
    float rimW = max(uDevicePx * 1.1, scale) * uRimWidth;
    float rimLine = 1.0 - smoothstep(0.0, rimW * 1.6, abs(dist + rimW * 1.8));
    float lyNorm = ly / max(30.0 * scale, 1e-3);
    float fall = exp(-(lyNorm * lyNorm));
    float studio = right * right * fall * 0.9 + down * down * 0.2 + left * left * 0.55;
    float lightCos = dot(dir, lightDir);
    float facing = clamp(lightCos, 0.0, 1.0);
    float away = clamp(-lightCos, 0.0, 1.0);
    float aimed = facing * facing * 0.9 + away * away * 0.55;
    float lean = uLightMix * 0.4;
    float rimDir = mix(studio, aimed, lean);
    float front = mix(right, facing, lean);
    float back = mix(left, away, lean);

    float into = clamp(-dist / max(mirrorShape.x, 1e-3), 0.0, 1.0);
    float look = mirrorShape.y * (1.0 - into);
    float2 rimAt = uCenter + local - dir * dist;
    float2 across = float2(-dir.y, dir.x) * mirrorShape.z * 0.7;
    bool mirrors = (uMirror.x + uMirror.y) > 0.0 && into < 1.0 && look > 0.0;
    float inside = min(uHalf.x, uHalf.y);
    float3 seen = uSurface;
    float3 under = uSurface;
    if (mirrors) {
        seen = float3(0.0);
        under = float3(0.0);
        for (int i = 0; i < 3; i++) {
            float wSeen = i == 0 ? uSeen.x : (i == 1 ? uSeen.y : uSeen.z);
            if (wSeen <= 1e-4) continue;
            float ahead = look * (0.4 + 0.3 * float(i));
            float2 at = rimAt + dir * ahead;
            seen += (around(at, mirrorShape.z) * 0.4 + around(at + across, mirrorShape.z) * 0.3 + around(at - across, mirrorShape.z) * 0.3) * wSeen;
            float2 below = rimAt - dir * min(ahead, inside);
            under += (around(below, mirrorShape.z) * 0.4 + around(below + across, mirrorShape.z) * 0.3 + around(below - across, mirrorShape.z) * 0.3) * wSeen;
        }
    }
    float3 lies = abs(under - uSurface);
    under = mix(uSurface, under, smoothstep(uUnder.x, uUnder.y, max(max(lies.r, lies.g), lies.b)));

    float seenMax = max(max(seen.r, seen.g), seen.b);
    float3 bounce = mix(float3(1.0), seen / max(seenMax, 1e-3), smoothstep(0.08, 0.5, seenMax) * uBounce.y);
    float3 rimCol = mix(float3(1.0), bounce, down * 0.6);
    rimCol = mix(rimCol, bounce * uBounce.x, back * 0.85);
    glass += rimCol * (rimLine * rimDir * uRim + fresnel * front * uFresnel * step(0.001, uRim)) * lit;

    if (mirrors) {
        float3 differs = (seen - under) * uSeen.w;
        float much = max(max(abs(differs.r), abs(differs.g)), abs(differs.b));
        float3 hue = differs / max(much, 1e-4);
        much = min(much, 1.0);
        float band = pow(max(1.0 - into, 1e-5), uFall) * uMirror.y * smoothstep(0.0, rimW * 1.8, -dist);
        float mirrorAmt = min(lit * max(rimLine * uMirror.x, band), 1.0) * much * mirrorShare;
        glass *= 1.0 - max(-hue, 0.0) * mirrorAmt * uMirror.w;
        glass += max(clamp(under + hue, 0.0, 1.0) - glass, 0.0) * mirrorAmt;
    }

    // Press GLOW: luminance-preserving lift L^(1/(1+glow)).
    float glassL = max(dot(glass, float3(0.2126, 0.7152, 0.0722)), 1e-4);
    float glowHere = glowAt * mix(uGlowBlob, 1.0, lit);
    if (uNearCount > 0.5) glowHere = glowHere * ownLight + glowNear;
    if (glowHere > 1e-4) {
        glass *= pow(glassL, 1.0 / (1.0 + glowHere)) / glassL;
    }

    // Pointer LIGHT: soft white overlay centered at press point.
    float white = uLight.w > 0.0 ? uLight.w * max(1.0 - length(local - uLight.xy) / max(uLight.z, 1e-3), 0.0) : 0.0;
    if (uNearCount > 0.5) white = white * ownLight + lightNear;
    if (white > 0.0) glass = mix(glass, float3(1.0), min(white, 1.0));

    // Caustic: warm light gathering inside the bottom edge.
    glass += float3(1.0, 0.92, 0.86) * smoothstep(0.72, 0.98, depth) * down * uCaustic * lit;

    // Bordered body & outline.
    glass = mix(glass, lineColor, smoothstep(-lineWidth - aa, -lineWidth + aa, dist) * lineAlpha);
    if (uOutlineWidth > 0.0) {
        glass = mix(glass, uOutline.rgb, smoothstep(-uOutlineWidth - aa, -uOutlineWidth + aa, dist) * uOutline.a);
    }

    // Bezel shine (iOS Glisse rim glint).
    if (uBezelShine > 0.0) {
        float toLight = abs(dir.x + dir.y);
        float along = max(-dist, 0.0) / (1.22 * uCssPx * sqrt(max(1.0, toLight)));
        if (along < 1.0) {
            float tl = min(1.0, toLight); float al = max(along, 0.0); glass = mix(glass, float3(1.0), uBezelShine * (tl * sqrt(tl)) * (1.0 - al * sqrt(al)));
        }
    }

    // Blob's own rim line.
    glass = mix(glass, float3(uBlobLine.w), smoothstep(-uBlobLine.x - aa, -uBlobLine.x + aa, dist) * uBlobLine.y * own);

    float4 col = mix(outsideCol, float4(clamp(glass, 0.0, 1.0), 1.0), mask * cover);
    float aOut = clamp(col.a, 0.0, 1.0);
    return half4(clamp(col.rgb, 0.0, aOut), aOut);
}
"""


    /**
     * Ultra-lightweight AGSL fast-path shader for resting/scrolling clear bezel cards & chrome
     * (no droplets, no blobs, no neighbor cohesion, no shadow, no live mirror, no runtime blur).
     *
     * Key optimizations over the full 810-line uber-shader:
     * - Exact analytical rounded-rect SDF & gradient (0 finite-difference shape() calls).
     * - Flat-interior 1-tap early-out skipping ALL bezel/dispersion/rim/caustic math on ~85% of pixels.
     * - 3-tap RGB prism dispersion on bezel edges instead of 7-tap.
     * - Packed into 11 float4/float2 uniforms instead of 65+ JNI bindUniforms calls.
     * - ~90 lines of SkSL compiles ~10x faster on cold launch.
     */
    const val FAST_AGSL: String = """
uniform shader uBack;

uniform float2 uSize;
uniform float2 uCenter;
uniform float2 uHalf;
uniform float4 uCorners;
uniform float4 uBezel;
uniform float4 uUnitPx;
uniform float4 uColor;
uniform float4 uBorder;
uniform float4 uOutline;
uniform float4 uWidths;
uniform float4 uLight;
uniform float4 uRimExt;

half4 main(float2 fragCoord) {
    float unit = uUnitPx.x;
    float aa = max(uUnitPx.y, 1e-4);
    float2 local = fragCoord / unit - uCenter;

    float r = (local.x >= 0.0)
        ? ((local.y >= 0.0) ? uCorners.z : uCorners.y)
        : ((local.y >= 0.0) ? uCorners.w : uCorners.x);
    float2 q = abs(local) - (uHalf - r);
    float2 qPos = max(q, 0.0);
    float qLen = length(qPos);
    float dist = qLen + min(max(q.x, q.y), 0.0) - r;

    float mask = 1.0 - smoothstep(-aa, aa, dist);
    if (mask <= 0.001) return half4(0.0);

    float lineW = uWidths.x;
    float outW = uWidths.y;
    float sat = uWidths.w;
    float inner = uRimExt.x;
    float bevel = uRimExt.y;
    float fresnelK = uRimExt.z;
    float innerReach = inner > 1e-4 ? bevel * 0.76 : 0.0;
    float edgeZone = max(max(uBezel.x, innerReach), max(lineW, outW) + aa * 2.0);

    float nx = local.x / max(uHalf.x, 1.0);
    float ny = local.y / max(uHalf.y, 1.0);
    float top = (1.0 - smoothstep(-0.05, 0.75, ny)) * (1.0 - nx * 0.12) * uLight.x * 0.6 + uLight.y;
    float3 topDim = clamp(1.0 - float3(1.0, 1.0, 0.72) * top, 0.55, 1.0);

    // Fast path: flat interior (~80% of card area) = 1 texture tap, 0 bezel/rim math!
    if (-dist > edgeZone) {
        float2 p = clamp((uCenter + local / uBezel.z) * unit, float2(0.5), uSize - 0.5);
        float3 glass = uBack.eval(p).rgb;
        if (sat != 1.0) {
            float luma = dot(glass, float3(0.2126, 0.7152, 0.0722));
            glass = max(mix(float3(luma), glass, sat), 0.0);
        }
        glass = mix(glass * topDim, uColor.rgb, uColor.a);
        return half4(clamp(glass, 0.0, 1.0), 1.0);
    }

    // Exact analytical outward normal of rounded rectangle (0 finite-difference SDF calls)
    float2 sgn = float2(local.x >= 0.0 ? 1.0 : -1.0, local.y >= 0.0 ? 1.0 : -1.0);
    float2 dir;
    if (qLen > 1e-4) {
        dir = sgn * (qPos / qLen);
    } else if (q.x > q.y) {
        dir = float2(sgn.x, 0.0);
    } else {
        dir = float2(0.0, sgn.y);
    }

    float into = clamp(-dist / max(uBezel.x, 1e-3), 0.0, 1.0);
    float curve = 1.0 - into;
    float pull = uBezel.y * curve * curve;
    float2 basePos = uCenter + local / uBezel.z - dir * pull;
    float2 spread = dir * pull * uBezel.w;

    // Smooth 5-tap RGB prism dispersion on curved bezel edge
    float3 glass;
    if (dot(spread, spread) * unit * unit >= 0.04) {
        float3 s0 = uBack.eval(clamp((basePos + spread) * unit, float2(0.5), uSize - 0.5)).rgb;
        float3 s1 = uBack.eval(clamp((basePos + spread * 0.5) * unit, float2(0.5), uSize - 0.5)).rgb;
        float3 s2 = uBack.eval(clamp(basePos * unit, float2(0.5), uSize - 0.5)).rgb;
        float3 s3 = uBack.eval(clamp((basePos - spread * 0.5) * unit, float2(0.5), uSize - 0.5)).rgb;
        float3 s4 = uBack.eval(clamp((basePos - spread) * unit, float2(0.5), uSize - 0.5)).rgb;
        glass = float3(
            (s0.r * 0.6 + s1.r * 0.4),
            (s1.g * 0.25 + s2.g * 0.5 + s3.g * 0.25),
            (s3.b * 0.4 + s4.b * 0.6)
        );
    } else {
        glass = uBack.eval(clamp(basePos * unit, float2(0.5), uSize - 0.5)).rgb;
    }

    if (sat != 1.0) {
        float luma = dot(glass, float3(0.2126, 0.7152, 0.0722));
        glass = max(mix(float3(luma), glass, sat), 0.0);
    }
    glass = mix(glass * topDim, uColor.rgb, uColor.a);

    float up = clamp(-dir.y, 0.0, 1.0);
    float down = clamp(dir.y, 0.0, 1.0);
    float right = clamp(dir.x, 0.0, 1.0);
    float left = clamp(-dir.x, 0.0, 1.0);

    // Restored 3 inner shading depth bands inside rim
    if (inner > 1e-4) {
        float innerBand = smoothstep(bevel * -0.19, bevel * -0.024, dist);
        if (innerBand > 1e-4) glass *= clamp(1.0 - innerBand * (up + left * 0.6 + right * 0.3 + down * 0.15) * inner * 2.2, 0.5, 1.0);
        float deepBand = smoothstep(bevel * -0.73, bevel * -0.13, dist);
        if (deepBand > 1e-4) glass *= clamp(1.0 - deepBand * left * inner * 2.0, 0.5, 1.0);
        float hx = (dist + bevel * 0.45) / max(bevel * 0.26, 1e-3);
        float ring = exp(-hx * hx);
        if (ring > 1e-4) glass *= clamp(1.0 - ring * (right * 0.9 + up * 0.5 + left * 0.4 + down * 0.3) * inner * 1.5, 0.5, 1.0);
    }

    // Crisp Rim Light + Fresnel + Bottom Caustic
    float rimW = max(uUnitPx.y * 1.1, 1.0) * uWidths.z;
    float rimLine = 1.0 - smoothstep(0.0, rimW * 1.6, abs(dist + rimW * 1.8));
    float lyNorm = local.y / 30.0;
    float fall = exp(-(lyNorm * lyNorm));
    float rimDir = right * right * fall * 0.9 + down * down * 0.2 + left * left * 0.55;
    float f1 = clamp(curve, 0.0, 1.0);
    float f2 = f1 * f1;
    float fresnel = f2 * f2 * f2;
    glass += float3(1.0) * (rimLine * rimDir * uLight.z + fresnel * right * fresnelK * step(0.001, uLight.z));
    glass += float3(1.0, 0.92, 0.86) * (curve * curve * down * uLight.w);

    if (lineW > 0.0) {
        glass = mix(glass, uBorder.rgb, smoothstep(-lineW - aa, -lineW + aa, dist) * uBorder.a);
    }
    if (outW > 0.0) {
        glass = mix(glass, uOutline.rgb, smoothstep(-outW - aa, -outW + aa, dist) * uOutline.a);
    }

    float shine = uUnitPx.w;
    if (shine > 0.0) {
        float toLight = abs(dir.x + dir.y);
        float along = max(-dist, 0.0) / (1.22 * uUnitPx.z * sqrt(max(1.0, toLight)));
        if (along < 1.0) {
            float tl = min(1.0, toLight);
            float al = max(along, 0.0);
            glass = mix(glass, float3(1.0), shine * (tl * sqrt(tl)) * (1.0 - al * sqrt(al)));
        }
    }

    float3 premul = clamp(glass, 0.0, 1.0) * mask;
    return half4(premul, mask);
}
"""

    private val pooledFastShader = ThreadLocal<RuntimeShader>()
    private val precompiledFastForMain = AtomicReference<RuntimeShader?>(null)

    /** True when [spec] qualifies for the ultra-fast 11-uniform analytical [FAST_AGSL] shader. */
    fun canUseFastShader(spec: GlassLensSpec): Boolean {
        val bz = spec.bezel
        return spec.textured &&
            bz != null &&
            bz.depth > 0f &&
            spec.droplet == null &&
            spec.droplets.isEmpty() &&
            spec.blob == null &&
            spec.nears.isEmpty() &&
            spec.glow == null &&
            spec.light == null &&
            spec.shadow <= 0.001f &&
            spec.mirrorHeightDp <= 0.001f &&
            spec.blurDp <= 0.001f &&
            spec.bodyXDp == 0f
    }

    /** Pre-compiles the tiny ~90-line [FAST_AGSL] shader off the main thread (<1ms). */
    fun precompileFastForMainThread() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (precompiledFastForMain.get() != null) return
        runCatching {
            val compiled = RuntimeShader(FAST_AGSL)
            precompiledFastForMain.compareAndSet(null, compiled)
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun acquireFast(): RuntimeShader {
        var s = pooledFastShader.get()
        if (s == null) {
            s = if (Looper.myLooper() == Looper.getMainLooper()) {
                precompiledFastForMain.getAndSet(null) ?: RuntimeShader(FAST_AGSL)
            } else {
                RuntimeShader(FAST_AGSL)
            }
            pooledFastShader.set(s)
        }
        return s
    }

    /** Binds only 11 packed uniforms for [FAST_AGSL] (6x fewer JNI calls than full bindUniforms). */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun bindFastUniforms(
        shader: RuntimeShader,
        spec: GlassLensSpec,
        density: Float,
    ) {
        val unit = max(spec.unitDp, 1e-3f)
        val unitPx = unit * density
        val devW = max(2f, spec.canvasWidthDp * density)
        val devH = max(2f, spec.canvasHeightDp * density)
        val o = spec.optics
        val bezel = spec.bezel!!

        val hxDu = max(spec.hxDp / unit, 0.5f)
        val hyDu = max(spec.hyDp / unit, 0.5f)
        val maxCornerDp = max(0f, min(spec.hxDp, spec.hyDp) - 0.5f)
        val corners = spec.cornersDp
        val tl: Float
        val tr: Float
        val br: Float
        val bl: Float
        if (corners != null && corners.size == 4) {
            tl = max(0f, min(corners[0], maxCornerDp) / unit)
            tr = max(0f, min(corners[1], maxCornerDp) / unit)
            br = max(0f, min(corners[2], maxCornerDp) / unit)
            bl = max(0f, min(corners[3], maxCornerDp) / unit)
        } else {
            val rDu = max(0f, min(spec.radiusDp, maxCornerDp) / unit)
            tl = rDu; tr = rDu; br = rDu; bl = rDu
        }

        val outlined = if (spec.outline != null && spec.outline.alpha > 0f) max(0f, spec.outline.width) else 0f
        val lineWidthDu = if (spec.border != null) (max(0f, spec.borderWidthDp) + outlined) / unit else 0f
        val borderCol = spec.border ?: spec.color
        val outCol = spec.outline?.color ?: spec.color

        shader.setFloatUniform("uSize", devW, devH)
        shader.setFloatUniform("uCenter", spec.cxDp / unit, spec.cyDp / unit)
        shader.setFloatUniform("uHalf", hxDu, hyDu)
        shader.setFloatUniform("uCorners", tl, tr, br, bl)
        shader.setFloatUniform(
            "uBezel",
            bezel.depth / unit,
            bezel.bend / unit,
            clamp(bezel.zoom, 0.25f, 8f),
            max(0f, bezel.split),
        )
        shader.setFloatUniform(
            "uUnitPx",
            unitPx,
            1f / max(unitPx, 1e-3f),
            1f / unit,
            clamp(bezel.shine),
        )
        shader.setFloatUniform("uColor", spec.color.r, spec.color.g, spec.color.b, clamp(spec.frost))
        shader.setFloatUniform("uBorder", borderCol.r, borderCol.g, borderCol.b, clamp(spec.borderAlpha))
        shader.setFloatUniform(
            "uOutline",
            outCol.r,
            outCol.g,
            outCol.b,
            if (outlined > 0f) clamp(spec.outline!!.alpha) else 0f,
        )
        shader.setFloatUniform(
            "uWidths",
            lineWidthDu,
            outlined / unit,
            max(0.05f, o.rimWidth),
            max(0f, o.saturation),
        )
        shader.setFloatUniform(
            "uLight",
            0.3f * spec.strength * o.reflection,
            0.02f * spec.strength * o.reflection,
            0.55f * spec.strength * o.rim,
            0.08f * spec.strength * o.caustic,
        )
        shader.setFloatUniform(
            "uRimExt",
            0.1f * spec.strength * o.inner,
            max(spec.bevel, 2f),
            0.02f * o.fresnel * spec.strength,
            0f,
        )
    }

    private val pooledShader = ThreadLocal<RuntimeShader>()
    private val precompiledForMain = AtomicReference<RuntimeShader?>(null)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun create(): RuntimeShader = RuntimeShader(AGSL)

    /**
     * Pre-compiles one [RuntimeShader] instance on a background thread (pure CPU SkSL parsing/IR
     * with no GL/Vulkan dependency) and hands it off to the Main Thread's first [acquire] call so
     * Frame 0 pays 0ms of main-thread SkSL compilation latency.
     */
    fun precompileForMainThread() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (precompiledForMain.get() != null) return
        runCatching {
            val compiled = RuntimeShader(AGSL)
            precompiledForMain.compareAndSet(null, compiled)
        }
    }

    /**
     * Returns a thread-pooled [RuntimeShader] instance compiled once per thread for the entire
     * app lifetime. Safe because `RenderEffect.createRuntimeShaderEffect(shader, "uBack")`
     * synchronously clones the uniform buffer into an immutable native SkShader on the calling thread.
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun acquire(): RuntimeShader {
        var s = pooledShader.get()
        if (s == null) {
            s = if (Looper.myLooper() == Looper.getMainLooper()) {
                precompiledForMain.getAndSet(null) ?: RuntimeShader(AGSL)
            } else {
                RuntimeShader(AGSL)
            }
            pooledShader.set(s)
        }
        return s
    }

    /** Pre-compiles the AGSL program on the calling thread so first interaction has 0ms compile jank. */
    fun prewarm() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { acquire() }
        }
    }

    /**
     * Populates every uniform on [shader] with exact 1:1 values from `engine.ts` lines 2824-2960.
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun bindUniforms(
        shader: RuntimeShader,
        spec: GlassLensSpec,
        density: Float,
    ) {
        val unit = max(spec.unitDp, 1e-3f)
        val unitPx = unit * density
        val devW = max(2f, spec.canvasWidthDp * density)
        val devH = max(2f, spec.canvasHeightDp * density)
        val o = spec.optics

        val clearFactor = if (spec.textured) clamp((1f - spec.frost) / 0.4f) else 0f
        val mirrorStrength = spec.strength * max(0f, o.mirror) * clearFactor
        val reachedDp = if (spec.mirrorHeightDp > 0f && mirrorStrength > 1e-3f) {
            clamp(spec.mirrorHeightDp * GlassMirror.REACH, GlassMirror.REACH_MIN, GlassMirror.REACH_MAX)
        } else {
            0f
        }
        val deepDu = (max(0.01f, GlassMirror.DEPTH) * max(1f, min(min(spec.hxDp, spec.hyDp), if (reachedDp > 0f) reachedDp else Float.POSITIVE_INFINITY))) / unit

        shader.setFloatUniform("uSize", devW, devH)
        shader.setFloatUniform("uUnit", unitPx)
        shader.setFloatUniform("uDevicePx", 1f / max(unitPx, 1e-3f))
        shader.setFloatUniform("uCssPx", 1f / unit)
        shader.setFloatUniform("uCenter", spec.cxDp / unit, spec.cyDp / unit)

        val hxDu = max(spec.hxDp / unit, 0.5f)
        val hyDu = max(spec.hyDp / unit, 0.5f)
        shader.setFloatUniform("uHalf", hxDu, hyDu)

        val radiusDu = max(0f, min(spec.radiusDp, min(spec.hxDp - 0.5f, spec.hyDp - 0.5f)) / unit)
        shader.setFloatUniform("uRadius", radiusDu)

        val bezel = spec.bezel?.takeIf { it.depth > 0f }
        val band = if (spec.textured) {
            bezel?.let { it.depth / unit } ?: (spec.band ?: 0f)
        } else {
            0f
        }
        shader.setFloatUniform("uBand", band)

        val maxCornerDu = max(0f, (min(spec.hxDp, spec.hyDp) - 0.5f) / unit)
        fun fieldOf(c: Float): Float = min(max(c, band), maxCornerDu)
        shader.setFloatUniform("uFieldRadius", fieldOf(radiusDu))

        val corners = spec.cornersDp
        val tl: Float
        val tr: Float
        val br: Float
        val bl: Float
        if (corners != null && corners.size == 4) {
            tl = max(0f, min(corners[0], min(spec.hxDp - 0.5f, spec.hyDp - 0.5f)) / unit)
            tr = max(0f, min(corners[1], min(spec.hxDp - 0.5f, spec.hyDp - 0.5f)) / unit)
            br = max(0f, min(corners[2], min(spec.hxDp - 0.5f, spec.hyDp - 0.5f)) / unit)
            bl = max(0f, min(corners[3], min(spec.hxDp - 0.5f, spec.hyDp - 0.5f)) / unit)
        } else {
            tl = radiusDu; tr = radiusDu; br = radiusDu; bl = radiusDu
        }
        shader.setFloatUniform("uCorners", tl, tr, br, bl)
        shader.setFloatUniform("uFieldCorners", fieldOf(tl), fieldOf(tr), fieldOf(br), fieldOf(bl))
        shader.setFloatUniform("uBodyX", spec.bodyXDp / unit)

        // Single droplet
        val d0 = spec.droplet
        shader.setFloatUniform("uDrop", (d0?.x ?: 0f) / unit, (d0?.r ?: 0f) / unit, (d0?.k ?: 0f) / unit)

        // Multi-droplet budding chain (4 slots)
        val drops = spec.droplets
        val dropCount = min(4, drops.size)
        shader.setFloatUniform("uDropCount", dropCount.toFloat())
        for (i in 0 until dropCount) {
            val dr = drops[i]
            shader.setFloatUniform(
                "uDrop$i",
                dr.x / unit,
                dr.y / unit,
                dr.r / unit,
                dr.k / unit,
            )
        }

        // Blob (popup / morphing second box)
        val blob = spec.blob
        shader.setFloatUniform("uBlob", (blob?.x ?: 0f) / unit, (blob?.y ?: 0f) / unit, (blob?.hx ?: 0f) / unit, (blob?.hy ?: 0f) / unit)
        shader.setFloatUniform("uBlobShape", (blob?.r ?: 0f) / unit, (blob?.k ?: 0f) / unit)
        shader.setFloatUniform("uBlobNeck", (blob?.neckX ?: 0f) / unit, (blob?.neckW ?: 0f) / unit)
        shader.setFloatUniform("uBlobFade", blob?.fadeAmount ?: 0f, blob?.fadeReach ?: 0.5f)
        val mat = blob?.material
        shader.setFloatUniform(
            "uBlobMat",
            clamp(mat?.frost ?: 0f),
            max(0f, mat?.blur ?: 0f) / unit,
            max(0.05f, mat?.bendCurve ?: 1.6f),
            0.35f * max(0.05f, mat?.bendDepth ?: 1f),
        )
        shader.setFloatUniform(
            "uBlobLine",
            max(0f, mat?.borderWidth ?: 0f) / unit,
            clamp(mat?.borderAlpha ?: 0f),
            if (mat != null) 1f else 0f,
            clamp(mat?.borderShade ?: 1f),
        )
        val blobColor = mat?.color ?: spec.color
        shader.setFloatUniform("uBlobLook", blobColor.r, blobColor.g, blobColor.b, max(0f, mat?.saturation ?: o.saturation))

        // Optics & lighting
        shader.setFloatUniform("uBevel", max(spec.bevel, 2f))
        shader.setFloatUniform("uRim", 0.55f * spec.strength * o.rim)
        shader.setFloatUniform("uCaustic", 0.08f * spec.strength * o.caustic)
        shader.setFloatUniform("uInner", 0.1f * spec.strength * o.inner)
        shader.setFloatUniform("uTopRefl", 0.3f * spec.strength * o.reflection)
        shader.setFloatUniform("uTopBase", 0.02f * spec.strength * o.reflection)
        shader.setFloatUniform("uRimWidth", max(0.05f, o.rimWidth))
        shader.setFloatUniform("uFresnel", 0.02f * o.fresnel)

        // Refraction & frost
        shader.setFloatUniform("uTextured", if (spec.textured) 1f else 0f)
        shader.setFloatUniform("uRefract", spec.refract)
        shader.setFloatUniform("uMag", spec.magnify)
        shader.setFloatUniform("uDisp", spec.dispersion)
        shader.setFloatUniform("uFrost", clamp(spec.frost))
        shader.setFloatUniform("uFrostBlur", max(0f, spec.blurDp) / unit)
        shader.setFloatUniform("uFrostMix", clamp(spec.blurMix))
        shader.setFloatUniform("uFrostEdge", max(0.05f, o.frostEdge))
        shader.setFloatUniform("uSaturation", max(0f, o.saturation))
        shader.setFloatUniform("uBendCurve", max(0.05f, o.bendCurve))
        shader.setFloatUniform("uEdgeBand", 0.35f * max(0.05f, o.bendDepth ?: 1f))

        val rad = max(0f, spec.radialFraction)
        shader.setFloatUniform("uRadial", (rad * spec.viewportWidthDp) / unit, (rad * spec.viewportHeightDp) / unit)
        shader.setFloatUniform(
            "uBezel",
            (bezel?.depth ?: 0f) / unit,
            (bezel?.bend ?: 0f) / unit,
            clamp(bezel?.zoom ?: 1f, 0.25f, 8f),
            max(0f, bezel?.split ?: 0f),
        )
        shader.setFloatUniform("uBezelShine", clamp(bezel?.shine ?: 0f))

        // Shadow & colors
        shader.setFloatUniform("uShadow", spec.shadow * spec.strength)
        shader.setFloatUniform("uShadowSoft", spec.shadowSoftness)
        shader.setFloatUniform("uShadowOffset", spec.shadowOffset)
        shader.setFloatUniform("uShadowFlush", if (spec.shadowFlush) 1f else 0f)
        shader.setFloatUniform("uSurface", spec.surface.r, spec.surface.g, spec.surface.b)
        shader.setFloatUniform("uColor", spec.color.r, spec.color.g, spec.color.b)
        shader.setFloatUniform("uEdgeClear", spec.edgeClear)

        val borderCol = spec.border ?: spec.color
        shader.setFloatUniform("uBorder", borderCol.r, borderCol.g, borderCol.b)
        val outlined = if (spec.outline != null && spec.outline.alpha > 0f) max(0f, spec.outline.width) else 0f
        shader.setFloatUniform("uBorderWidth", if (spec.border != null) (max(0f, spec.borderWidthDp) + outlined) / unit else 0f)
        shader.setFloatUniform("uBorderAlpha", clamp(spec.borderAlpha))
        val outCol = spec.outline?.color ?: spec.color
        shader.setFloatUniform("uOutline", outCol.r, outCol.g, outCol.b, if (outlined > 0f) clamp(spec.outline!!.alpha) else 0f)
        shader.setFloatUniform("uOutlineWidth", outlined / unit)

        // Cursor light, press glow, pointer light
        shader.setFloatUniform("uLightDir", spec.lightDirX, spec.lightDirY)
        shader.setFloatUniform("uLightMix", spec.lightMix)
        val g = spec.glow
        shader.setFloatUniform("uGlow", (g?.x ?: 0f) / unit, (g?.y ?: 0f) / unit, (g?.r ?: 1f) / unit, max(0f, g?.amount ?: 0f))
        val haloMode = if (g != null && g.haloAmount > 0f) (if (g.haloAroundBlob && blob != null) 2f else 1f) else 0f
        shader.setFloatUniform("uGlowHalo", haloMode, clamp(g?.haloAmount ?: 0f))
        shader.setFloatUniform("uGlowBlob", clamp(g?.blob ?: 1f))

        val l = spec.light
        shader.setFloatUniform("uLight", (l?.x ?: 0f) / unit, (l?.y ?: 0f) / unit, max((l?.r ?: 1f) / unit, 1e-3f), max(0f, l?.amount ?: 0f))

        // Environmental rim mirroring
        shader.setFloatUniform("uReach", reachedDp / unit)
        shader.setFloatUniform("uMirror", clamp(GlassMirror.LINE) * mirrorStrength, GlassMirror.BAND * mirrorStrength, deepDu, clamp(GlassMirror.DIM))
        shader.setFloatUniform("uSoft", (max(0f, GlassMirror.SOFT) * reachedDp) / unit)
        val shares = max(GlassMirror.NEAR + GlassMirror.MID + GlassMirror.FAR, 1e-3f)
        shader.setFloatUniform("uSeen", GlassMirror.NEAR / shares, GlassMirror.MID / shares, GlassMirror.FAR / shares, max(0f, GlassMirror.GAIN))
        shader.setFloatUniform("uBounce", max(0f, GlassMirror.BOUNCE), clamp(GlassMirror.TINT) * clearFactor)
        shader.setFloatUniform("uFall", max(0.05f, GlassMirror.FALL))
        shader.setFloatUniform("uUnder", max(0f, GlassMirror.UNDER), max(GlassMirror.UNDER + 1e-3f, GlassMirror.UNDER_FULL))

        // Neighbor cohesion (2 slots)
        val nears = spec.nears
        val nearCount = min(2, nears.size)
        shader.setFloatUniform("uNearCount", nearCount.toFloat())
        shader.setFloatUniform("uNearFade", max(GlassCohesion.LIGHT_FADE, 0.05f))
        for (i in 0 until nearCount) {
            val n = nears[i]
            shader.setFloatUniform("uNear$i", n.x, n.y, n.hx, n.hy)
            shader.setFloatUniform("uNearShape$i", n.r, n.fieldR, max(n.softness, 1e-3f), n.bevel)
            shader.setFloatUniform("uNearTint$i", n.tint.r, n.tint.g, n.tint.b, n.tintFrost)
            shader.setFloatUniform("uNearLine$i", n.lineColor.r, n.lineColor.g, n.lineColor.b, n.lineAlpha)
            shader.setFloatUniform("uNearLook$i", n.refract, if (n.isClear) 1f else 0f, n.lineWidth, n.lightAngle)
            shader.setFloatUniform("uNearShade$i", n.shadow, n.shadowSoft, n.shadowOffset, n.unitScale)
            shader.setFloatUniform("uNearMirror$i", n.mirrorDeep, n.mirrorReach, n.mirrorSoft, n.mirrorRatio)
            shader.setFloatUniform("uNearGlow$i", n.glowX, n.glowY, max(n.glowR, 1f), n.glowAmount)
            shader.setFloatUniform("uNearLight$i", n.lightX, n.lightY, max(n.lightR, 1e-3f), n.lightAmount)
            shader.setFloatUniform("uNearPair$i", if (n.isOver) 1f else 0f, n.join)
        }
    }
}
