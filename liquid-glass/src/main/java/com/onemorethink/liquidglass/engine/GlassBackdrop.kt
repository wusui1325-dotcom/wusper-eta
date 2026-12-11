package com.onemorethink.liquidglass.engine

import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Live GPU backdrop state captured via Compose `GraphicsLayer` (`RenderNode`).
 * Zero CPU readback: every glass lens replays [layer] inside its own `RenderEffect`-backed
 * `GraphicsLayer` so AGSL `uBack.eval(px)` samples the live animated scene behind and around it.
 */
@Stable
class GlassBackdropState(
    val layer: GraphicsLayer,
) {
    var originInRoot: Offset = Offset.Zero
    var sizePx: Size = Size.Zero
    var hasContent: Boolean = false
    var surfaceColor by mutableStateOf(Color(0xFFECECEE))
    var isDark by mutableStateOf(false)
    var frameTick by mutableLongStateOf(0L)
}

/** Snapshot of one registered button in the Cohesion registry (coordinates in DP relative to root). */
data class CohesionEntry(
    val id: Int,
    val zOrder: Int,
    val cxDp: Float,
    val cyDp: Float,
    val hxDp: Float,
    val hyDp: Float,
    val radiusDp: Float,
    val fieldRadiusDp: Float,
    val restHeightDp: Float,
    val unitDp: Float,
    val bevel: Float,
    val isClear: Boolean,
    val tint: Rgb,
    val frost: Float,
    val borderColor: Rgb,
    val borderAlpha: Float,
    val borderWidthDp: Float,
    val refract: Float,
    val shadow: Float,
    val shadowSoft: Float,
    val shadowOffset: Float,
    val mirrorStrength: Float,
    val mirrorDeepDp: Float,
    val mirrorReachDp: Float,
    val mirrorSoftDp: Float,
    val glowX: Float,
    val glowY: Float,
    val glowR: Float,
    val glowAmount: Float,
    val lightX: Float,
    val lightY: Float,
    val lightR: Float,
    val lightAmount: Float,
)

/**
 * Coordinates liquid fusion (`COHESION` in `engine.ts` lines 2369-2526) between nearby glass buttons.
 */
@Stable
class GlassCohesionRegistry {
    private val entries = LinkedHashMap<Int, CohesionEntry>()
    private var nextId = 1
    var version by mutableIntStateOf(0)
        private set

    fun allocateId(): Int = nextId++

    fun update(entry: CohesionEntry) {
        val prev = entries[entry.id]
        entries[entry.id] = entry
        if (prev != entry && entries.size > 1) version++
    }

    fun remove(id: Int) {
        if (entries.remove(id) != null) version++
    }

    /** Computes up to 2 nearest melted buttons for [selfId], matching `cohere()` in `engine.ts`. */
    fun neighborsFor(selfId: Int): List<GlassNearSpec> {
        if (!GlassCohesion.on) return emptyList()
        val a = entries[selfId] ?: return emptyList()
        val to = 1f / max(a.unitDp, 1e-3f)
        val candidates = ArrayList<Pair<Float, GlassNearSpec>>()
        for ((id, b) in entries) {
            if (id == selfId) continue
            val soft = GlassCohesion.softness(min(a.restHeightDp, b.restHeightDp))
            if (soft <= 0f) continue
            val gap = max(abs(b.cxDp - a.cxDp) - a.hxDp - b.hxDp, abs(b.cyDp - a.cyDp) - a.hyDp - b.hyDp)
            val k = soft * (1f - smooth(0.5f, 1f, gap / soft))
            if (k <= 0.05f) continue
            val join = (1f - smooth(soft / 4f, soft / 2f, gap)) * clamp(GlassCohesion.LIGHT)
            val spec = GlassNearSpec(
                x = (b.cxDp - a.cxDp) * to,
                y = (b.cyDp - a.cyDp) * to,
                hx = b.hxDp * to,
                hy = b.hyDp * to,
                r = b.radiusDp * to,
                fieldR = b.fieldRadiusDp * to,
                softness = max(k * to, 1e-3f),
                bevel = max(b.bevel, 2f) * b.unitDp * to,
                tint = b.tint,
                tintFrost = if (b.isClear) clamp(b.frost) else 0f,
                lineColor = b.borderColor,
                lineAlpha = if (b.borderWidthDp > 0f) clamp(b.borderAlpha) else 0f,
                refract = b.refract * b.unitDp * to,
                isClear = b.isClear,
                lineWidth = b.borderWidthDp * to,
                lightAngle = -1.5707964f,
                shadow = b.shadow,
                shadowSoft = b.shadowSoft * b.unitDp * to,
                shadowOffset = b.shadowOffset * b.unitDp * to,
                unitScale = b.unitDp * to,
                mirrorDeep = b.mirrorDeepDp * to,
                mirrorReach = b.mirrorReachDp * to,
                mirrorSoft = b.mirrorSoftDp * to,
                mirrorRatio = if (a.mirrorStrength > 1e-3f) b.mirrorStrength / a.mirrorStrength else 0f,
                glowX = (b.cxDp + b.glowX - a.cxDp) * to,
                glowY = (b.cyDp + b.glowY - a.cyDp) * to,
                glowR = max(b.glowR * to, 1f),
                glowAmount = max(0f, b.glowAmount),
                lightX = (b.cxDp + b.lightX - a.cxDp) * to,
                lightY = (b.cyDp + b.lightY - a.cyDp) * to,
                lightR = max(b.lightR * to, 1e-3f),
                lightAmount = max(0f, b.lightAmount),
                isOver = b.zOrder > a.zOrder,
                join = join,
            )
            candidates.add(gap to spec)
        }
        candidates.sortBy { it.first }
        return candidates.take(2).map { it.second }
    }
}

val LocalGlassBackdrop = compositionLocalOf<GlassBackdropState?> { null }
val LocalGlassCohesion = compositionLocalOf<GlassCohesionRegistry?> { null }
val LocalGlassTempo = compositionLocalOf { GlassTempo.Default }
val LocalGlassSurfaceColor = compositionLocalOf { Color(0xFFECECEE) }
val LocalGlassIsDark = compositionLocalOf { false }

/**
 * Provides a shared GPU backdrop layer for all glass components placed in [overlay].
 * Everything drawn inside [backdrop] is recorded once into a hardware `GraphicsLayer`
 * and refracted/mirrored live at 60–120fps by every glass lens in [overlay].
 */
@Composable
fun GlassBackdropHost(
    modifier: Modifier = Modifier,
    surfaceColor: Color = LocalGlassSurfaceColor.current,
    isDark: Boolean = LocalGlassIsDark.current,
    staticBackdrop: Boolean = false,
    backdrop: @Composable BoxScope.() -> Unit,
    overlay: @Composable BoxScope.() -> Unit,
) {
    val safeDensity = LocalDensity.current
    val graphicsLayer = rememberGraphicsLayer()
    val state = remember(graphicsLayer) { GlassBackdropState(graphicsLayer) }
    val cohesion = remember { GlassCohesionRegistry() }
    val staticCache = remember {
        object {
            var width: Float = -1f
            var height: Float = -1f
            var dark: Boolean = false
            var surface: Color = Color.Unspecified
            var recorded: Boolean = false
        }
    }
    state.surfaceColor = surfaceColor
    state.isDark = isDark

    Box(
        modifier = modifier.onGloballyPositioned { coords ->
            if (!coords.isAttached) return@onGloballyPositioned
            state.originInRoot = coords.positionInRoot()
            state.sizePx = Size(coords.size.width.toFloat(), coords.size.height.toFloat())
        },
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawWithContent {
                    val needsRecord = !staticBackdrop || !staticCache.recorded ||
                        staticCache.width != size.width ||
                        staticCache.height != size.height ||
                        staticCache.dark != isDark ||
                        staticCache.surface != surfaceColor
                    if (needsRecord) {
                        graphicsLayer.record {
                            this@drawWithContent.drawContext.density = safeDensity
                            this@drawWithContent.drawContent()
                        }
                        staticCache.width = size.width
                        staticCache.height = size.height
                        staticCache.dark = isDark
                        staticCache.surface = surfaceColor
                        staticCache.recorded = true
                        if (staticBackdrop) state.frameTick++
                    }
                    state.hasContent = true
                    drawLayer(graphicsLayer)
                },
            content = backdrop,
        )
        CompositionLocalProvider(
            LocalGlassBackdrop provides state,
            LocalGlassCohesion provides cohesion,
            LocalGlassSurfaceColor provides surfaceColor,
            LocalGlassIsDark provides isDark,
        ) {
            overlay()
        }
    }
}

/**
 * Draws a [GlassLensSpec] onto the current [DrawScope] at `(-padLeftPx, -padTopPx)`:
 * - Android 13+ (API 33+): Hardware GPU AGSL `RuntimeShader` with live `backdrop.layer` refraction
 *   and environmental rim mirroring.
 * - Android 8–12 (API 26–32): Graceful high-craft Compose Canvas glass fallback (matching the
 *   kit's progressive enhancement rule: never a blank box).
 */
/**
 * Zero-visual-loss RenderNode frame cache for [drawGlassLens]:
 * Skips AGSL uniform binding, `RenderEffect` allocation, and `GraphicsLayer.record`
 * whenever the lens spec, backdrop frame, and relative root offset are unchanged.
 */
@Stable
class GlassLensCache {
    var spec: GlassLensSpec? = null
    var backdropTick: Long = -1L
    var hasContent: Boolean = false
    var relX: Float = Float.NaN
    var relY: Float = Float.NaN
    var devW: Int = -1
    var devH: Int = -1
    var density: Float = -1f
    var valid: Boolean = false
}

fun DrawScope.drawGlassLens(
    spec: GlassLensSpec,
    padLeftPx: Float,
    padTopPx: Float,
    lensLayer: GraphicsLayer,
    shader: RuntimeShader?,
    backdrop: GlassBackdropState?,
    hostOriginInRoot: Offset,
    cache: GlassLensCache? = null,
) {
    val devW = max(2, (spec.canvasWidthDp * density).roundToInt())
    val devH = max(2, (spec.canvasHeightDp * density).roundToInt())

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null) {
        val hasContent = backdrop != null && backdrop.hasContent
        val backdropTick = backdrop?.frameTick ?: 0L
        val relX = if (hasContent) hostOriginInRoot.x - backdrop!!.originInRoot.x - padLeftPx else 0f
        val relY = if (hasContent) hostOriginInRoot.y - backdrop!!.originInRoot.y - padTopPx else 0f

        val hit = cache != null &&
            cache.valid &&
            cache.devW == devW &&
            cache.devH == devH &&
            cache.density == density &&
            cache.hasContent == hasContent &&
            cache.backdropTick == backdropTick &&
            abs(cache.relX - relX) < 0.25f &&
            abs(cache.relY - relY) < 0.25f &&
            cache.spec == spec

        if (!hit) {
            GlassEngineShader.bindUniforms(shader, spec, density)
            lensLayer.renderEffect = RenderEffect
                .createRuntimeShaderEffect(shader, "uBack")
                .asComposeRenderEffect()
            lensLayer.record(
                density = Density(density, fontScale),
                layoutDirection = layoutDirection,
                size = IntSize(devW, devH),
            ) {
                drawRect(color = spec.surface.toColor(1f))
                if (hasContent) {
                    translate(left = -relX, top = -relY) {
                        drawLayer(backdrop!!.layer)
                    }
                }
            }
            if (cache != null) {
                cache.spec = spec
                cache.backdropTick = backdropTick
                cache.hasContent = hasContent
                cache.relX = relX
                cache.relY = relY
                cache.devW = devW
                cache.devH = devH
                cache.density = density
                cache.valid = true
            }
        }
        translate(left = -padLeftPx, top = -padTopPx) {
            drawLayer(lensLayer)
        }
    } else {
        drawGlassLensFallback(spec, padLeftPx, padTopPx)
    }
}

/** High-craft Canvas fallback for Android API 26–32 (no AGSL `RuntimeShader`). */
private fun DrawScope.drawGlassLensFallback(
    spec: GlassLensSpec,
    padLeftPx: Float,
    padTopPx: Float,
) {
    val cx = spec.cxDp * density - padLeftPx + spec.bodyXDp * density
    val cy = spec.cyDp * density - padTopPx
    val hx = spec.hxDp * density
    val hy = spec.hyDp * density
    val rad = min(spec.radiusDp * density, min(hx, hy))
    val rect = Rect(cx - hx, cy - hy, cx + hx, cy + hy)

    // Soft drop shadow
    if (spec.shadow * spec.strength > 0.005f) {
        val offY = (spec.shadowOffset * spec.unitDp * density * 0.25f).coerceAtMost(24f * density)
        drawRoundRect(
            color = Color.Black.copy(alpha = clamp(spec.shadow * spec.strength * 0.9f, 0f, 0.24f)),
            topLeft = Offset(rect.left, rect.top + offY),
            size = Size(rect.width, rect.height),
            cornerRadius = CornerRadius(rad, rad),
        )
    }

    // Body fill (tinted or translucent clear frost)
    val fillAlpha = if (spec.textured) clamp(spec.frost * 0.85f + 0.12f, 0.18f, 0.92f) else 0.96f
    val baseColor = spec.color.toColor(fillAlpha)
    drawRoundRect(
        color = baseColor,
        topLeft = rect.topLeft,
        size = rect.size,
        cornerRadius = CornerRadius(rad, rad),
    )

    // Specular glass sheen gradient
    if (spec.strength > 0.05f) {
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.28f * clamp(spec.strength)),
                    Color.Transparent,
                    Color(0xFFFFEBE0).copy(alpha = 0.08f * clamp(spec.strength)),
                ),
                startY = rect.top,
                endY = rect.bottom,
            ),
            topLeft = rect.topLeft,
            size = rect.size,
            cornerRadius = CornerRadius(rad, rad),
        )
    }

    // Droplet circle (if separated)
    spec.droplet?.takeIf { it.r > 1f }?.let { d ->
        val dcx = spec.cxDp * density - padLeftPx + d.x * density
        val dr = d.r * density
        drawCircle(
            color = baseColor,
            radius = dr,
            center = Offset(dcx, cy),
        )
    }
    for (d in spec.droplets) {
        if (d.r > 1f) {
            drawCircle(
                color = baseColor,
                radius = d.r * density,
                center = Offset(spec.cxDp * density - padLeftPx + d.x * density, cy + d.y * density),
            )
        }
    }

    // Subtle rim border
    val strokeCol = spec.border?.toColor(clamp(spec.borderAlpha))
        ?: Color.White.copy(alpha = if (srgbLuma(spec.surface) > 0.5f) 0.45f else 0.22f)
    val strokeW = max(1f, spec.borderWidthDp * density)
    drawRoundRect(
        color = strokeCol,
        topLeft = rect.topLeft,
        size = rect.size,
        cornerRadius = CornerRadius(rad, rad),
        style = Stroke(width = strokeW),
    )

    // Press glow / pointer light overlay
    val gAmt = (spec.glow?.amount ?: 0f) * 0.06f + (spec.light?.amount ?: 0f) * 0.5f
    if (gAmt > 0.01f) {
        drawRoundRect(
            color = Color.White.copy(alpha = clamp(gAmt, 0f, 0.35f)),
            topLeft = rect.topLeft,
            size = rect.size,
            cornerRadius = CornerRadius(rad, rad),
        )
    }
}
