package com.onemorethink.liquidglass.effects

import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import com.onemorethink.liquidglass.engine.clamp
import com.onemorethink.liquidglass.engine.rgbToOklab
import kotlin.math.max
import kotlin.math.min

/**
 * Exact 1:1 Android AGSL (`RuntimeShader`) ports of:
 * 1. `GlassWaveShader` (`MAIN_FRAG` from `glass-wave-renderer.ts` — Distortion Waves 0.1.0, MIT):
 *    Organic waving SDF front, 5-tap spectral chromatic dispersion, progressive spiral blur,
 *    iOS continuous squircle SDF (`n = 3.26`), 7-lump perimeter rim glow, OKLab palette & shading,
 *    shimmering hairline, and triangular dither, blending frozen `uOld` -> live `uNew`!
 * 2. `GlassBandShader` (`bandOf` from `glass-sweep.ts`):
 *    Cosine-palette Fresnel glass band sweep used for the 1:1 Header Theme Toggle (`TURN` + `PALETTE`).
 */
object GlassWaveShader {

    const val WAVE_AGSL: String = """
uniform shader uNew;
uniform shader uOld;

uniform float2 uSize;
uniform float2 uPx;
uniform float uFlipX;
uniform float uFlipY;

uniform float4 uF0; // ox, oy, spine, radius
uniform float4 uF1; // squash, time, energy, swell
uniform float4 uF2; // gravity, glow, clearRadius, rim
uniform float4 uF3; // tilt, ring, hold, launched
uniform float uHairClear;

uniform float uAmplitude;
uniform float uLensWidth;
uniform float uAberration;
uniform float uBlur;
uniform float uBlurAhead;
uniform float uBlurBehind;

uniform float3 uPal0;
uniform float3 uPal1;
uniform float3 uPal2;
uniform float3 uPal3;
uniform float3 uPal4;
uniform float3 uPal5;
uniform float3 uPal6;
uniform float3 uAhead;
uniform float3 uBehind;

uniform float uLead;
uniform float uTail;
uniform float uStrength;
uniform float uRimWidth;
uniform float uRimSoftness;
uniform float uCorner;
uniform float uUneven;
uniform float uPulse;
uniform float uHairW;
uniform float uHairO;
uniform float uHairWhite;

uniform float3 uLump0;
uniform float3 uLump1;
uniform float3 uLump2;
uniform float3 uLump3;
uniform float3 uLump4;
uniform float3 uLump5;
uniform float3 uLump6;

const float COVER_ZONE = 60.0;
const float PI = 3.14159265;

float heldAt(float2 p) {
    if (uF3.z <= 0.0) return 1.0;
    return smoothstep(uF3.z * 0.9, uF3.z * 1.8, length(p - uF0.xy));
}

float2 toScreenPx(float2 pt) {
    float2 u = clamp(pt / max(uSize, float2(1.0)), float2(0.0005), float2(0.9995));
    if (uFlipX > 0.5) u.x = 1.0 - u.x;
    if (uFlipY > 0.5) u.y = 1.0 - u.y;
    return u * uPx;
}

float3 sampleSide(bool isOld, float2 pt, float blurPt) {
    float2 px = toScreenPx(pt);
    if (blurPt < 0.6) {
        return isOld ? float3(uOld.eval(px).rgb) : float3(uNew.eval(px).rgb);
    }
    float rPx = blurPt * (uPx.x / max(uSize.x, 1.0));
    float3 acc = isOld ? float3(uOld.eval(px).rgb) : float3(uNew.eval(px).rgb);
    for (int i = 1; i < 12; i++) {
        float fi = float(i);
        float a = fi * 2.39996323;
        float2 off = float2(cos(a), sin(a)) * sqrt(fi / 12.0) * rPx;
        float2 q = clamp(px + off, float2(0.5), uPx - 0.5);
        acc += isOld ? float3(uOld.eval(q).rgb) : float3(uNew.eval(q).rgb);
    }
    return acc / 12.0;
}

float3 lensedSide(bool isOld, float2 s, float2 split, float blurPt) {
    if (dot(split, split) < 0.0625) {
        return sampleSide(isOld, s, blurPt);
    }
    float3 o = float3(0.0);
    o += sampleSide(isOld, s - split, blurPt) * float3(0.571, 0.0, 0.0);
    o += sampleSide(isOld, s - split * 0.5, blurPt) * float3(0.343, 0.206, 0.0);
    o += sampleSide(isOld, s, blurPt) * float3(0.086, 0.588, 0.086);
    o += sampleSide(isOld, s + split * 0.5, blurPt) * float3(0.0, 0.206, 0.343);
    o += sampleSide(isOld, s + split, blurPt) * float3(0.0, 0.0, 0.571);
    return o;
}

float continuousRectSDF(float2 p, float2 halfSize, float radius) {
    float a = min(radius * 1.528665, min(halfSize.x, halfSize.y));
    float2 q = abs(p) - (halfSize - a);
    if (q.x <= 0.0 || q.y <= 0.0) return max(abs(p.x) - halfSize.x, abs(p.y) - halfSize.y);
    const float n = 3.26;
    float2 u = q / max(a, 1e-3);
    float norm = pow(pow(max(u.x, 1e-5), n) + pow(max(u.y, 1e-5), n), 1.0 / n);
    float2 gg = pow(max(u / max(norm, 1e-4), float2(1e-5)), float2(n - 1.0));
    return (norm - 1.0) * a / max(length(gg), 1e-3);
}

float2 perimeterAt(float2 p, float2 halfSize, float r) {
    float ex = max(halfSize.x - r, 0.0);
    float ey = max(halfSize.y - r, 0.0);
    float arc = 0.5 * PI * r;
    float P = max(4.0 * (ex + ey + arc), 1.0);
    float ax = abs(p.x);
    float ay = abs(p.y);
    if (ax > ex && ay > ey) {
        float sx = p.x >= 0.0 ? 1.0 : -1.0;
        float sy = p.y >= 0.0 ? 1.0 : -1.0;
        float2 v = p - float2(sx * ex, sy * ey);
        float a = 0.0;
        float base = 0.0;
        if (p.x >= 0.0 && p.y < 0.0) { a = atan(v.x, -v.y); base = ex; }
        else if (p.x >= 0.0) { a = atan(v.y, v.x); base = ex + arc + 2.0 * ey; }
        else if (p.y >= 0.0) { a = atan(-v.x, v.y); base = 3.0 * ex + 2.0 * arc + 2.0 * ey; }
        else { a = atan(-v.y, -v.x); base = 3.0 * ex + 3.0 * arc + 4.0 * ey; }
        return float2(base + r * clamp(a, 0.0, 0.5 * PI), P);
    }
    bool sideHit = ax > ex ? true : (ay > ey ? false : (halfSize.x - ax) < (halfSize.y - ay));
    if (sideHit) return float2(p.x >= 0.0 ? ex + arc + (p.y + ey) : 3.0 * ex + 3.0 * arc + 2.0 * ey + (ey - p.y), P);
    return float2(p.y < 0.0 ? (p.x >= 0.0 ? p.x : P + p.x) : ex + 2.0 * arc + 2.0 * ey + (ex - p.x), P);
}

float lumpContrib(float s, float P, float3 lump) {
    float ds = s - lump.x;
    ds -= P * floor(ds / P + 0.5);
    float k = ds / max(lump.y, 1.0);
    return lump.z * exp(-k * k);
}

float rimThickness(float s, float P) {
    float t = 0.08;
    t += lumpContrib(s, P, uLump0);
    t += lumpContrib(s, P, uLump1);
    t += lumpContrib(s, P, uLump2);
    t += lumpContrib(s, P, uLump3);
    t += lumpContrib(s, P, uLump4);
    t += lumpContrib(s, P, uLump5);
    t += lumpContrib(s, P, uLump6);
    return t / 1.0498;
}

float3 palIndex(int idx) {
    if (idx == 0) return uPal0;
    if (idx == 1) return uPal1;
    if (idx == 2) return uPal2;
    if (idx == 3) return uPal3;
    if (idx == 4) return uPal4;
    if (idx == 5) return uPal5;
    return uPal6;
}

float3 paletteAt(float u) {
    float x = fract(u) * 7.0;
    int i = int(min(floor(x), 6.0));
    int j = i == 6 ? 0 : i + 1;
    float m = fract(x);
    m = m * m * (3.0 - 2.0 * m);
    return mix(palIndex(i), palIndex(j), m);
}

float3 oklabToSRGB(float3 c) {
    float l = c.x + 0.3963377774 * c.y + 0.2158037573 * c.z;
    float m = c.x - 0.1055613458 * c.y - 0.0638541728 * c.z;
    float s = c.x - 0.0894841775 * c.y - 1.2914855480 * c.z;
    l = l * l * l;
    m = m * m * m;
    s = s * s * s;
    float3 lin = clamp(float3(
        4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
        -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
        -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s
    ), 0.0, 1.0);
    return mix(12.92 * lin, 1.055 * pow(max(lin, float3(1e-5)), float3(1.0 / 2.4)) - 0.055, step(float3(0.0031308), lin));
}

float dither(float2 p) {
    return fract(52.9829189 * fract(dot(p, float2(0.06711056, 0.00583715)))) - 0.5;
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uPx, float2(1.0));
    if (uFlipX > 0.5) uv.x = 1.0 - uv.x;
    if (uFlipY > 0.5) uv.y = 1.0 - uv.y;
    float2 p = uv * uSize;

    // Field evaluation (`fieldAt` in glass-wave-renderer.ts)
    float2 raw = p - uF0.xy;
    float cs = cos(uF3.x);
    float sn = sin(uF3.x);
    float2 q = float2(cs * raw.x + sn * raw.y, -sn * raw.x + cs * raw.y);
    float spine = uF0.z;
    float radius = uF0.w;
    float squash = uF1.x;
    float time = uF1.y;
    float energy = uF1.z;
    float swell = uF1.w;
    bool ring = uF3.y > 0.5;

    float mx = q.x * squash;
    float2 v = float2(max(abs(mx) - spine, 0.0), q.y);
    float l = max(length(v), 1e-3);
    float sx = q.x >= 0.0 ? 1.0 : -1.0;
    float2 grad = float2(v.x * sx * squash, v.y) / l;
    float g = max(length(grad), 1e-3);
    float bend;
    if (ring) {
        float a = atan(q.y, q.x);
        bend = 0.62 * sin(2.0 * a + time * 1.1) + 0.38 * sin(3.0 * a - time * 1.5 + 1.7);
    } else {
        float sCoord = mx * 0.0058;
        bend = 0.62 * sin(sCoord + time * 1.1) + 0.38 * sin(sCoord * 2.1 - time * 1.5 + 1.7);
    }
    float2 nLoc = grad / g;
    float wd = (l - radius) / g + swell * bend;
    float2 wn = float2(cs * nLoc.x - sn * nLoc.y, sn * nLoc.x + cs * nLoc.y);

    float gravity = uF2.x;
    float glow = uF2.y;
    float clearRadius = uF2.z;
    float rim = uF2.w;
    float held = heldAt(p);

    // Lens refraction + 5-tap chromatic aberration
    float2 s = p;
    float2 split = float2(0.0);
    if (energy > 0.0 || gravity > 0.0) {
        float u = wd / max(uLensWidth * (wd > 0.0 ? 0.85 : 1.5), 1.0);
        float lift = exp(-u * u);
        float rDist = max(length(raw), 1.0);
        float2 swollen = wn * energy * uAmplitude * lift * held;
        float2 inward = raw / rDist;
        s = p - swollen + inward * gravity * exp(-rDist / 900.0) * held;
        split = (swollen - inward * gravity * exp(-rDist / 240.0) * held) * uAberration;
    }

    float bu = wd / max(wd > 0.0 ? uBlurAhead : uBlurBehind, 1.0);
    float blurPt = energy * uBlur * exp(-bu * bu) * held;

    float cover = uF3.w > 0.5 ? smoothstep(-COVER_ZONE, COVER_ZONE, wd) : 1.0;
    float3 col = float3(0.0);
    if (cover < 0.999) {
        col = lensedSide(false, s, split, blurPt);
    }
    if (cover > 0.001) {
        float3 oldCol = lensedSide(true, s, split, blurPt);
        col = cover >= 0.999 ? oldCol : mix(col, oldCol, cover);
    }

    // Color wave band + perimeter rim + hairline (`waveBand`)
    float2 c = p - uSize * 0.5;
    float inset = max(-continuousRectSDF(c, uSize * 0.5, uCorner), 0.0);
    bool nearEdge = rim > 0.0 && inset < max(uRimWidth * 2.2 * (1.0 + 1.9 * uUneven), uHairW * 0.5 + 0.75);
    if (glow <= 0.0 && !nearEdge) {
        return half4(clamp(col + dither(fragCoord) / 255.0, 0.0, 1.0), 1.0);
    }

    float turn = atan(q.y, q.x);
    float along = q.x * 0.0068;
    float lobes = ring
        ? 0.5 + 0.5 * sin(2.0 * turn + time * 1.4) * cos(turn - time * 0.7 + 1.2)
        : 0.5 + 0.5 * sin(along * 1.3 + time * 1.4) * cos(along * 0.6 - time * 0.7 + 1.2);

    float bandA = 0.0;
    if (glow > 0.0 && wd < uLead) {
        if (wd >= 0.0) {
            float k = 1.0 - wd / max(uLead, 1.0);
            bandA = k * k * k * (k * (k * 6.0 - 15.0) + 10.0);
        } else {
            bandA = pow(max(1.0 - clamp(-wd / max(uTail * mix(0.6, 1.3, lobes), 1.0), 0.0, 1.0), 1e-5), 2.3);
        }
        bandA *= glow * uStrength * mix(0.6, 1.0, exp(-inset / 140.0)) * held;
    }

    float aroundA = atan(c.y / max(uSize.y, 1.0), c.x / max(uSize.x, 1.0));
    float rimA = 0.0;
    float hairA = 0.0;
    float shimmer = 0.5;
    if (nearEdge) {
        float2 edge = perimeterAt(c, uSize * 0.5, uCorner);
        float thickness = uUneven > 0.0 ? max(1.0 + (rimThickness(edge.x, edge.y) - 1.0) * uUneven, 0.04) : 1.0;
        float hk = inset / max(uRimWidth * thickness, 0.1);
        float hug = exp(-hk * hk);
        float reached = 1.0 - smoothstep(-uLead * 0.7, uLead * 0.5, wd);
        float kept = smoothstep(-uRimSoftness, uRimSoftness, wd + (radius - clearRadius) / g);
        shimmer = 0.5 + 0.5 * sin(time * 3.4 - edge.x / edge.y * 4.0 * PI);
        rimA = hug * reached * kept * rim * mix(1.0, 0.7 + 0.3 * shimmer, uPulse);
        if (uHairW > 0.0) {
            float line = 1.0 - smoothstep(uHairW * 0.5, uHairW * 0.5 + 0.75, inset);
            float hairKept = smoothstep(-uRimSoftness, uRimSoftness, wd + (radius - uHairClear) / g);
            hairA = line * reached * hairKept * rim * uHairO
                * mix(0.5, 1.0, smoothstep(0.1, 1.5, thickness))
                * mix(1.0, 0.55 + 0.45 * shimmer, uPulse);
        }
    }

    float a = 1.0 - (1.0 - bandA) * (1.0 - rimA);
    float total = 1.0 - (1.0 - a) * (1.0 - hairA);
    if (total <= 0.0005) {
        return half4(clamp(col + dither(fragCoord) / 255.0, 0.0, 1.0), 1.0);
    }

    float flow = 0.62 + (ring ? turn / (2.0 * PI) : along * 0.2) + time * 0.13 + wd * 0.0015 + (ring ? 0.0 : 0.05 * sin(q.y * 0.009 + time));
    float3 lab = paletteAt(flow);
    float aArg = (wd - 30.0) / 50.0;
    float bArg = (wd + 84.0) / 72.0;
    float wArg = (wd + 8.0) / 26.0;
    lab = mix(lab, uAhead, 0.5 * exp(-(aArg * aArg)));
    lab = mix(lab, uBehind, 0.5 * exp(-(bArg * bArg)));
    lab.yz *= 1.22;
    lab = mix(lab, float3(0.99, 0.0, 0.0), 0.7 * exp(-(wArg * wArg)));

    float3 rimLab = paletteAt(aroundA / (2.0 * PI) + time * (0.12 + 0.25 * uPulse) + inset * 0.0012);
    rimLab.yz *= 1.1;
    lab = mix(lab, rimLab, rimA / (rimA + bandA + 1e-4));
    float3 rgb = oklabToSRGB(lab);
    if (hairA > 0.0) {
        float3 hair = mix(oklabToSRGB(rimLab), float3(1.0), uHairWhite * (0.5 + 0.5 * shimmer));
        rgb = (rgb * a * (1.0 - hairA) + hair * hairA) / total;
    }

    float noise = dither(fragCoord) * 2.0 / 255.0;
    float over = clamp(total + noise, 0.0, 1.0);
    float3 outRgb = col * (1.0 - over) + clamp(rgb + noise, 0.0, 1.0) * over;
    return half4(clamp(outRgb, 0.0, 1.0), 1.0);
}
"""

    /**
     * Exact 1:1 AGSL port of the cosine-palette Fresnel glass band sweep (`FRAGMENT` in `glass-sweep.ts`
     * lines 300-416) used for the site header Theme Toggle (`TURN` + `PALETTE.dark / PALETTE.light`):
     * - Parabolic bow centered at the toggle button (`uCenter`) with perpendicular width correction
     * - Soft Gaussian dissolve (`softHalf = uSoft * sqrt(ln2 / uTight)`) between old and new themes
     * - Smoothly decaying inward gather warp (`uLeanRelease`) on `uOld` so the old page relaxes naturally
     * - Anticipate dusk darkening (`uDusk`) + cosine palette gradient + slope-normal Fresnel & specular glint
     */
    const val BAND_AGSL: String = """
uniform shader uNew;
uniform shader uOld;

uniform float2 uRes;
uniform float2 uOrigin;
uniform float uProgress;
uniform float uFade;
uniform float uTime;
uniform float uHue;
uniform float uTight;
uniform float uCurve;
uniform float uAlpha;
uniform float uBrightness;
uniform float uSwell;
uniform float uDusk;
uniform float uSoft;
uniform float uLeanRelease;
uniform float uFromMode; // 0=top, 1=bottom, 2=left, 3=right, 4=center
uniform float3 uPalA;
uniform float3 uPalB;
uniform float3 uPalC;
uniform float3 uPalD;

float3 pal(float t) {
    return clamp(uPalA + uPalB * cos(6.2831855 * (uPalC * t + uPalD)), 0.0, 1.0);
}

half4 main(float2 fragCoord) {
    float2 px = fragCoord;
    float2 s = px / max(uRes, float2(1.0)); // top-left 0..1
    float uvY = 1.0 - s.y; // bottom-left Y matching GLSL uv.y

    // Travel range matching glass-sweep.ts: starts above edge (-0.25) and sweeps past bottom (1.25 + uCurve)
    float pos = -0.25 + uProgress * (1.50 + uCurve);
    float cross = s.x;
    float d;
    if (uFromMode > 3.5) {
        d = length(px - uOrigin) / max(uRes.y, 1.0) - pos;
    } else {
        bool sideways = uFromMode > 1.5;
        float axis = sideways ? s.x : s.y;
        if (sideways) cross = s.y;
        float center = sideways ? (uOrigin.y / max(uRes.y, 1.0)) : (uOrigin.x / max(uRes.x, 1.0));
        if (uFromMode == 1.0 || uFromMode == 3.0) axis = 1.0 - axis;
        float shape = sideways ? (uRes.x / max(uRes.y, 1.0)) : (uRes.y / max(uRes.x, 1.0));

        // Exact parabolic trail centered under the pressed Theme button (`glass-sweep.ts` lines 327-335)
        float c = (cross - center) / 0.5;
        float cc = clamp(c, -1.0, 1.0);
        d = axis - pos + uCurve * cc * cc;
        float bend = 2.0 * uCurve * cc / 0.5 * (1.0 - smoothstep(1.0, 1.5, abs(c))) * shape;
        d /= sqrt(1.0 + bend * bend);
    }

    // Old page retains decaying inward lean (`release = 220ms`) as the band takes over!
    float2 oldPx = px;
    if (uLeanRelease > 0.002) {
        float2 dv = px - uOrigin;
        float distO = length(dv);
        float span = max(min(uRes.x, uRes.y), 320.0);
        float nearO = exp(-distO / max(0.32 * span, 1.0));
        oldPx = clamp(px + dv * uLeanRelease * 0.14 * nearO, float2(0.5), uRes - 0.5);
    }

    float3 newCol = float3(uNew.eval(px).rgb);
    float3 oldCol = float3(uOld.eval(oldPx).rgb);

    // Exact glimm soft dissolve: `soft` half-widths of the Gaussian crest either side of d = 0
    float halfW = sqrt(0.693147 / max(uTight, 1.0));
    float softW = max(uSoft * halfW, 0.008);
    float reveal = 1.0 - smoothstep(-softW, softW, d);
    float3 base = mix(oldCol, newCol, reveal);

    // Anticipate dusk darkening away from uOrigin while the page transitions
    if (uDusk > 0.0) {
        float nearD = exp(-length(px - uOrigin) / max(0.45 * min(uRes.x, uRes.y), 1.0));
        float duskAmt = uDusk * (1.0 - nearD) * (1.0 - reveal) * uFade;
        base *= (1.0 - duskAmt);
    }

    // Exact Gaussian crest, slope normal, wake trail, and mid-screen halo (`glass-sweep.ts` lines 381-415)
    float band = exp(-d * d * uTight);
    float slope = -2.0 * d * uTight * band;
    float3 N = normalize(float3(0.0, -slope * 0.18, 1.0));

    float behind = max(-d, 0.0);
    float trail = smoothstep(0.0, 0.08, behind) * (1.0 - smoothstep(0.12, 0.65, behind)) * 0.10;
    float halo = exp(-d * d * 2.5) * 0.05 * 4.0 * uProgress * (1.0 - uProgress);
    float intensity = clamp(max(band, trail) + halo * (1.0 - band), 0.0, 1.0);

    float ripple = sin(cross * 12.0 + uvY * 3.0 + uTime * 0.40) * 0.015;
    float t = N.y * 0.08 + uvY * 0.90 + cross * 0.16 + ripple + uHue + uTime * 0.04;
    float3 col = (pal(t) * 0.50 + pal(t - 0.18) * 0.25 + pal(t + 0.18) * 0.25) * uBrightness;

    float3 H = normalize(normalize(float3(0.35, 0.55, 0.9)) + float3(0.0, 0.0, 1.0));
    float fresnel = pow(max(1.0 - clamp(N.z, 0.0, 1.0), 1e-5), 3.0);
    float spec = pow(max(clamp(dot(N, H), 0.0, 1.0), 1e-5), 80.0);

    float entry = mix(0.2, 1.0, 4.0 * uProgress * (1.0 - uProgress)) * uFade;
    float bodyA = clamp(intensity * uAlpha * entry, 0.0, 1.0);
    float high = band * uAlpha * entry * uSwell;
    float3 emit = (col * fresnel * 0.55 + float3(spec) * 1.1) * high;
    float bandAlpha = clamp(bodyA + (fresnel * 0.4 + spec * 0.9) * high, 0.0, 1.0);

    // Premultiplied source-over compositing of the luminous ribbon over the soft-dissolved page
    float3 outRgb = base * (1.0 - bandAlpha) + col * bodyA + emit;
    return half4(clamp(outRgb, 0.0, 1.0), 1.0);
}
"""

    private val pooledWave = ThreadLocal<RuntimeShader>()
    private val pooledBand = ThreadLocal<RuntimeShader>()

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createWaveShader(): RuntimeShader = RuntimeShader(WAVE_AGSL)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createBandShader(): RuntimeShader = RuntimeShader(BAND_AGSL)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun acquireWave(): RuntimeShader {
        var s = pooledWave.get()
        if (s == null) {
            s = RuntimeShader(WAVE_AGSL)
            pooledWave.set(s)
        }
        return s
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun acquireBand(): RuntimeShader {
        var s = pooledBand.get()
        if (s == null) {
            s = RuntimeShader(BAND_AGSL)
            pooledBand.set(s)
        }
        return s
    }

    fun prewarm() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { acquireWave() }
            runCatching { acquireBand() }
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun bindWaveUniforms(
        shader: RuntimeShader,
        oldBitmapShader: BitmapShader,
        viewWPt: Float,
        viewHPt: Float,
        pxW: Float,
        pxH: Float,
        flipX: Boolean,
        flipY: Boolean,
        front: WaveFront,
        style: WaveStyle,
        lumps: List<WaveLump>,
    ) {
        shader.setInputShader("uOld", oldBitmapShader)
        shader.setFloatUniform("uSize", max(viewWPt, 1f), max(viewHPt, 1f))
        shader.setFloatUniform("uPx", max(pxW, 2f), max(pxH, 2f))
        shader.setFloatUniform("uFlipX", if (flipX) 1f else 0f)
        shader.setFloatUniform("uFlipY", if (flipY) 1f else 0f)

        shader.setFloatUniform("uF0", front.ox, front.oy, front.spine, front.radius)
        shader.setFloatUniform("uF1", front.squash, front.time, front.energy, front.swell)
        shader.setFloatUniform("uF2", front.gravity, front.glow, front.clearRadius, front.rim)
        shader.setFloatUniform("uF3", front.tilt, if (front.ring) 1f else 0f, front.hold, if (front.launched) 1f else 0f)
        shader.setFloatUniform("uHairClear", front.hairClearRadius)

        shader.setFloatUniform("uAmplitude", style.amplitude)
        shader.setFloatUniform("uLensWidth", max(style.lensWidth, 1f))
        shader.setFloatUniform("uAberration", style.aberration)
        shader.setFloatUniform("uBlur", style.blur)
        shader.setFloatUniform("uBlurAhead", max(style.blurAhead, 1f))
        shader.setFloatUniform("uBlurBehind", max(style.blurBehind, 1f))

        val cols = style.palette.colors
        for (i in 0 until 7) {
            val c = cols[i % cols.size]
            val lab = rgbToOklab(c.r, c.g, c.b)
            shader.setFloatUniform("uPal$i", lab[0], lab[1], lab[2])
        }
        val ah = rgbToOklab(style.palette.ahead.r, style.palette.ahead.g, style.palette.ahead.b)
        val bh = rgbToOklab(style.palette.behind.r, style.palette.behind.g, style.palette.behind.b)
        shader.setFloatUniform("uAhead", ah[0], ah[1], ah[2])
        shader.setFloatUniform("uBehind", bh[0], bh[1], bh[2])

        shader.setFloatUniform("uLead", max(style.lead, 1f))
        shader.setFloatUniform("uTail", max(style.tail, 1f))
        shader.setFloatUniform("uStrength", style.strength)
        shader.setFloatUniform("uRimWidth", max(style.rimWidth, 0.5f))
        shader.setFloatUniform("uRimSoftness", max(style.rimSoftness, 1f))
        shader.setFloatUniform("uCorner", style.cornerRadius)
        shader.setFloatUniform("uUneven", style.rimUnevenness)
        shader.setFloatUniform("uPulse", style.rimPulse)
        shader.setFloatUniform("uHairW", style.hairlineWidth)
        shader.setFloatUniform("uHairO", style.hairlineOpacity)
        shader.setFloatUniform("uHairWhite", style.hairlineWhite)

        for (i in 0 until 7) {
            val l = lumps.getOrNull(i) ?: WaveLump(0f, 100f, 0.5f)
            shader.setFloatUniform("uLump$i", l.centre, max(l.length, 1f), l.depth)
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun bindBandUniforms(
        shader: RuntimeShader,
        oldBitmapShader: BitmapShader,
        pxW: Float,
        pxH: Float,
        originXPx: Float,
        originYPx: Float,
        progress: Float,
        fade: Float,
        timeSec: Float,
        hueSeed: Float,
        leanRelease: Float,
        from: SweepFrom,
        tune: SweepTune,
        palette: CosinePalette,
    ) {
        shader.setInputShader("uOld", oldBitmapShader)
        shader.setFloatUniform("uRes", max(pxW, 2f), max(pxH, 2f))
        shader.setFloatUniform("uOrigin", originXPx, originYPx)
        shader.setFloatUniform("uProgress", clamp(progress))
        shader.setFloatUniform("uFade", clamp(fade))
        shader.setFloatUniform("uTime", timeSec)
        shader.setFloatUniform("uHue", hueSeed)
        shader.setFloatUniform("uTight", tune.tight)
        shader.setFloatUniform("uCurve", tune.curve)
        shader.setFloatUniform("uAlpha", tune.alpha)
        shader.setFloatUniform("uBrightness", tune.brightness)
        shader.setFloatUniform("uSwell", tune.swell)
        shader.setFloatUniform("uDusk", tune.dusk)
        shader.setFloatUniform("uSoft", tune.soft)
        shader.setFloatUniform("uLeanRelease", clamp(leanRelease, 0f, 2f))
        val mode = when (from) {
            SweepFrom.Top -> 0f
            SweepFrom.Bottom -> 1f
            SweepFrom.Left -> 2f
            SweepFrom.Right -> 3f
            SweepFrom.Center -> 4f
        }
        shader.setFloatUniform("uFromMode", mode)
        shader.setFloatUniform("uPalA", palette.a.r, palette.a.g, palette.a.b)
        shader.setFloatUniform("uPalB", palette.b.r, palette.b.g, palette.b.b)
        shader.setFloatUniform("uPalC", palette.c.r, palette.c.g, palette.c.b)
        shader.setFloatUniform("uPalD", palette.d.r, palette.d.g, palette.d.b)
    }
}
