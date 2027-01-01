package com.onemorethink.liquidglass.engine

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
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
    var contentVersion: Long = 0L
    /** True when [layer] holds a pre-blurred frosted bitmap so scroll coordinate hashes can use coarse steps. */
    var isFrosted: Boolean = false
    /** Resolution scale factor of [layer] relative to screen pixels (e.g. 0.25f for frosted backdrops = 16x less VRAM). */
    var layerScale: Float = 1f
    var surfaceColor by mutableStateOf(Color(0xFFECECEE))
    var isDark by mutableStateOf(false)
    var frameTick by mutableLongStateOf(0L)
}

/**
 * Safely records drawing commands into [layer] using a plain value-type `Density(density, fontScale)`.
 * Never passes `this: DrawScope` as `density`, preventing Compose `CanvasDrawScope.getDensity()`
 * self-referential `StackOverflowError` recursion and catching released-layer / GPU size edge cases.
 */
fun DrawScope.recordLayerSafe(
    layer: GraphicsLayer,
    widthPx: Int,
    heightPx: Int,
    block: DrawScope.() -> Unit,
): Boolean {
    if (layer.isReleased || widthPx < 1 || heightPx < 1) return false
    val plainDensity = Density(density, fontScale)
    return try {
        layer.record(
            density = plainDensity,
            layoutDirection = layoutDirection,
            size = IntSize(widthPx.coerceIn(1, 4096), heightPx.coerceIn(1, 4096)),
            block = block,
        )
        true
    } catch (_: Throwable) {
        false
    }
}

/**
 * Safely records `this@ContentDrawScope.drawContent()` into [layer] using a plain `Density`,
 * properly redirecting `drawContext.canvas`, `size`, `layoutDirection`, `density`, and
 * `graphicsLayer` to [layer]'s recording canvas and restoring them in `finally`.
 */
fun ContentDrawScope.recordContentSafe(
    layer: GraphicsLayer,
    widthPx: Int,
    heightPx: Int,
): Boolean {
    if (layer.isReleased || widthPx < 1 || heightPx < 1) return false
    val plainDensity = Density(density, fontScale)
    val targetSize = IntSize(widthPx.coerceIn(1, 4096), heightPx.coerceIn(1, 4096))
    val outerContext = this@recordContentSafe.drawContext
    val prevDensity = outerContext.density
    val prevLayoutDirection = outerContext.layoutDirection
    val prevCanvas = outerContext.canvas
    val prevSize = outerContext.size
    val prevLayer = outerContext.graphicsLayer
    return try {
        layer.record(
            density = plainDensity,
            layoutDirection = layoutDirection,
            size = targetSize,
        ) {
            outerContext.density = plainDensity
            outerContext.layoutDirection = this.layoutDirection
            outerContext.canvas = this.drawContext.canvas
            outerContext.size = this.size
            outerContext.graphicsLayer = this.drawContext.graphicsLayer
            try {
                this@recordContentSafe.drawContent()
            } finally {
                outerContext.density = prevDensity
                outerContext.layoutDirection = prevLayoutDirection
                outerContext.canvas = prevCanvas
                outerContext.size = prevSize
                outerContext.graphicsLayer = prevLayer
            }
        }
        true
    } catch (_: Throwable) {
        outerContext.density = prevDensity
        outerContext.layoutDirection = prevLayoutDirection
        outerContext.canvas = prevCanvas
        outerContext.size = prevSize
        outerContext.graphicsLayer = prevLayer
        false
    }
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
 * Uses plain non-snapshot storage so reading/updating from the draw phase NEVER triggers Compose
 * snapshot write-in-draw invalidation loops.
 */
@Stable
class GlassCohesionRegistry {
    private val entries = LinkedHashMap<Int, CohesionEntry>()
    private var nextId = 1

    fun allocateId(): Int = nextId++

    fun update(entry: CohesionEntry) {
        entries[entry.id] = entry
    }

    fun remove(id: Int) {
        entries.remove(id)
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
 * Mutable per-lens GPU cache so resting glass surfaces (idle buttons, cards, open menus, badges)
 * reuse their already-rasterized hardware `GraphicsLayer` (`RenderNode`) across scroll frames with
 * ZERO JNI `bindUniforms`, ZERO `RenderEffect` allocations, and ZERO AGSL fragment executions!
 */
class GlassLensCache {
    var hasRecorded: Boolean = false
    var lastDevW: Int = -1
    var lastDevH: Int = -1
    var lastSpecHash: Long = 0L
    var lastUniformHash: Long = 0L
    var lastBackdropVersion: Long = -1L
    var cachedEffect: androidx.compose.ui.graphics.RenderEffect? = null

    fun invalidate() {
        hasRecorded = false
        cachedEffect = null
    }
}

private class StaticBackdropRecordCache {
    var recordedW: Int = -1
    var recordedH: Int = -1
    var recordedDark: Boolean = false
    var recordedSurface: Long = 0L
    var recordedKey: Any? = null
    var hasRecorded: Boolean = false
}

/**
 * Provides a shared GPU backdrop layer for all glass components placed in [overlay].
 * Everything drawn inside [backdrop] is recorded into a hardware `GraphicsLayer`
 * and refracted/mirrored live at 60–120fps by every glass lens in [overlay].
 *
 * Set [staticBackdrop] = `true` when [backdrop] is a static grid, gradient, or wallpaper so the
 * backdrop records once per `(size, isDark, surfaceColor, backdropKey)` instead of re-recording on
 * every scroll frame.
 */
@Composable
fun GlassBackdropHost(
    modifier: Modifier = Modifier,
    surfaceColor: Color = LocalGlassSurfaceColor.current,
    isDark: Boolean = LocalGlassIsDark.current,
    staticBackdrop: Boolean = false,
    backdropKey: Any? = null,
    backdrop: @Composable BoxScope.() -> Unit,
    overlay: @Composable BoxScope.() -> Unit,
) {
    val safeDensity = LocalDensity.current
    val graphicsLayer = rememberGraphicsLayer()
    val state = remember(graphicsLayer) { GlassBackdropState(graphicsLayer) }
    val cohesion = remember { GlassCohesionRegistry() }
    val recordCache = remember(graphicsLayer) { StaticBackdropRecordCache() }

    SideEffect {
        if (state.surfaceColor != surfaceColor) state.surfaceColor = surfaceColor
        if (state.isDark != isDark) state.isDark = isDark
    }

    LaunchedEffect(state, backdropKey, isDark, surfaceColor) {
        withFrameNanos { }
        if (!state.hasContent) {
            withFrameNanos { }
        }
        state.frameTick++
    }

    DisposableEffect(state) {
        onDispose {
            state.hasContent = false
            recordCache.hasRecorded = false
        }
    }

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
                    if (size.width >= 1f && size.height >= 1f && !graphicsLayer.isReleased) {
                        val wPx = size.width.roundToInt()
                        val hPx = size.height.roundToInt()
                        val surfBits = surfaceColor.value.toLong()
                        val canReuseStatic = staticBackdrop &&
                            recordCache.hasRecorded &&
                            state.hasContent &&
                            recordCache.recordedW == wPx &&
                            recordCache.recordedH == hPx &&
                            recordCache.recordedDark == isDark &&
                            recordCache.recordedSurface == surfBits &&
                            recordCache.recordedKey == backdropKey
                        if (!canReuseStatic) {
                            val ok = recordContentSafe(graphicsLayer, wPx, hPx)
                            if (ok) {
                                state.hasContent = true
                                state.contentVersion++
                                recordCache.hasRecorded = true
                                recordCache.recordedW = wPx
                                recordCache.recordedH = hPx
                                recordCache.recordedDark = isDark
                                recordCache.recordedSurface = surfBits
                                recordCache.recordedKey = backdropKey
                            }
                        }
                        // Always paint the visible backdrop directly onto the primary display list so
                        // HWUI layer eviction or MapView SurfaceView hole-punch transitions can NEVER
                        // blank the background behind Liquid Glass surfaces.
                        this@drawWithContent.drawContent()
                    } else {
                        this@drawWithContent.drawContent()
                    }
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

private fun mixHash(acc: Long, v: Long): Long = acc * 31L + v
private fun mixFloat(acc: Long, f: Float): Long = acc * 31L + f.toRawBits().toLong()

private fun computeGlassLensCacheHash(
    spec: GlassLensSpec,
    relXHalfPx: Int,
    relYHalfPx: Int,
    hasBackdropContent: Boolean,
    density: Float,
): Long {
    var h = 17L
    h = mixHash(h, relXHalfPx.toLong())
    h = mixHash(h, relYHalfPx.toLong())
    h = mixHash(h, if (hasBackdropContent) 1L else 0L)
    h = mixFloat(h, density)
    h = mixFloat(h, spec.unitDp)
    h = mixFloat(h, spec.cxDp)
    h = mixFloat(h, spec.cyDp)
    h = mixFloat(h, spec.hxDp)
    h = mixFloat(h, spec.hyDp)
    h = mixFloat(h, spec.bodyXDp)
    h = mixFloat(h, spec.radiusDp)
    h = mixFloat(h, spec.bevel)
    h = mixFloat(h, spec.shadow)
    h = mixFloat(h, spec.strength)
    h = mixFloat(h, spec.color.r)
    h = mixFloat(h, spec.color.g)
    h = mixFloat(h, spec.color.b)
    h = mixFloat(h, spec.surface.r)
    h = mixFloat(h, spec.surface.g)
    h = mixFloat(h, spec.surface.b)
    h = mixHash(h, if (spec.textured) 1L else 0L)
    h = mixFloat(h, spec.refract)
    h = mixFloat(h, spec.magnify)
    h = mixFloat(h, spec.dispersion)
    h = mixFloat(h, spec.frost)
    h = mixFloat(h, spec.blurDp)
    h = mixFloat(h, spec.blurMix)
    h = mixFloat(h, spec.radialFraction)
    h = mixFloat(h, spec.viewportWidthDp)
    h = mixFloat(h, spec.viewportHeightDp)
    h = mixFloat(h, spec.mirrorHeightDp)
    h = mixFloat(h, spec.borderAlpha)
    h = mixFloat(h, spec.borderWidthDp)
    h = mixHash(h, (spec.border?.hashCode() ?: 0).toLong())
    h = mixHash(h, (spec.outline?.hashCode() ?: 0).toLong())
    h = mixHash(h, (spec.bezel?.hashCode() ?: 0).toLong())
    h = mixHash(h, spec.optics.hashCode().toLong())
    h = mixHash(h, (spec.cornersDp?.contentHashCode() ?: 0).toLong())
    return h
}

/**
 * Draws a [GlassLensSpec] onto the current [DrawScope] at `(-padLeftPx, -padTopPx)`:
 * - Android 13+ (API 33+): Hardware GPU AGSL `RuntimeShader` with live `backdrop.layer` refraction
 *   and environmental rim mirroring. When [cache] is supplied and [forceRedraw] is `false`, idle
 *   lenses skip `bindUniforms` + `RenderEffect` allocation + `record` and blit their cached GPU
 *   `RenderNode` directly in ~0.02ms!
 * - Android 8–12 (API 26–32): Graceful high-craft Compose Canvas glass fallback (matching the
 *   kit's progressive enhancement rule: never a blank box).
 */
fun DrawScope.drawGlassLens(
    spec: GlassLensSpec,
    padLeftPx: Float,
    padTopPx: Float,
    lensLayer: GraphicsLayer,
    shader: RuntimeShader?,
    backdrop: GlassBackdropState?,
    hostOriginInRoot: Offset,
    cache: GlassLensCache? = null,
    forceRedraw: Boolean = true,
) {
    val rawW = (spec.canvasWidthDp * density).roundToInt()
    val rawH = (spec.canvasHeightDp * density).roundToInt()
    if (rawW > 4096 || rawH > 3200) {
        drawGlassLensFallback(spec, padLeftPx, padTopPx)
        return
    }
    val devW = rawW.coerceIn(2, 4096)
    val devH = rawH.coerceIn(2, 4096)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !lensLayer.isReleased) {
        val useFast = GlassEngineShader.canUseFastShader(spec)
        val activeShader = if (useFast) {
            runCatching { GlassEngineShader.acquireFast() }.getOrNull()
        } else {
            runCatching { GlassEngineShader.acquire() }.getOrNull()
        }
        if (activeShader == null) {
            drawGlassLensFallback(spec, padLeftPx, padTopPx)
            return
        }
        val hasDynamicEffects = spec.glow != null ||
            spec.light != null ||
            spec.droplet != null ||
            spec.droplets.isNotEmpty() ||
            spec.blob != null ||
            spec.nears.isNotEmpty()
        val hasBackdrop = backdrop != null && backdrop.hasContent && !backdrop.layer.isReleased && backdrop.layer !== lensLayer
        val relX = if (hasBackdrop) hostOriginInRoot.x - backdrop!!.originInRoot.x - padLeftPx else 0f
        val relY = if (hasBackdrop) hostOriginInRoot.y - backdrop!!.originInRoot.y - padTopPx else 0f
        val backdropVer = if (hasBackdrop) backdrop!!.contentVersion else -1L
        val backdropScale = if (hasBackdrop) backdrop!!.layerScale.coerceIn(0.1f, 1f) else 1f
        // Quantize scroll-only coordinate hash to 6px for frosted surfaces (imperceptible under 16dp+
        // pre-blurred frosted wallpaper, cuts scroll re-records by 6x) and 1px for crisp clear lenses.
        val relQScale = when {
            !hasBackdrop -> 0f
            backdrop!!.isFrosted || spec.blurDp >= 3f -> 0.5f
            else -> 1f
        }
        val uniformHash = if (cache != null && !hasDynamicEffects) {
            mixHash(
                computeGlassLensCacheHash(
                    spec = spec,
                    relXHalfPx = 0,
                    relYHalfPx = 0,
                    hasBackdropContent = hasBackdrop,
                    density = density,
                ),
                if (useFast) 1L else 0L,
            )
        } else {
            0L
        }
        val specHash = if (cache != null && !forceRedraw && !hasDynamicEffects) {
            var h = uniformHash
            h = mixHash(h, (relX * relQScale).roundToInt().toLong())
            h = mixHash(h, (relY * relQScale).roundToInt().toLong())
            h
        } else {
            0L
        }

        val canReuse = cache != null &&
            !forceRedraw &&
            !hasDynamicEffects &&
            cache.hasRecorded &&
            cache.lastDevW == devW &&
            cache.lastDevH == devH &&
            cache.lastBackdropVersion == backdropVer &&
            cache.lastSpecHash == specHash

        if (!canReuse) {
            try {
                // Reuse compiled RenderEffect + skip JNI bindUniforms calls whenever only scroll relX/relY changed!
                val canReuseEffect = cache != null &&
                    !hasDynamicEffects &&
                    cache.cachedEffect != null &&
                    cache.lastDevW == devW &&
                    cache.lastDevH == devH &&
                    cache.lastUniformHash == uniformHash
                if (canReuseEffect) {
                    lensLayer.renderEffect = cache!!.cachedEffect
                } else {
                    if (useFast) {
                        GlassEngineShader.bindFastUniforms(activeShader, spec, density)
                    } else {
                        GlassEngineShader.bindUniforms(activeShader, spec, density)
                    }
                    val effect = RenderEffect
                        .createRuntimeShaderEffect(activeShader, "uBack")
                        .asComposeRenderEffect()
                    lensLayer.renderEffect = effect
                    if (cache != null && !hasDynamicEffects) {
                        cache.cachedEffect = effect
                        cache.lastUniformHash = uniformHash
                    }
                }
                val ok = recordLayerSafe(lensLayer, devW, devH) {
                    drawRect(color = spec.surface.toColor(1f))
                    if (hasBackdrop) {
                        translate(left = -relX, top = -relY) {
                            if (backdropScale != 1f) {
                                val inv = 1f / backdropScale
                                scale(scaleX = inv, scaleY = inv, pivot = Offset.Zero) {
                                    drawLayer(backdrop!!.layer)
                                }
                            } else {
                                drawLayer(backdrop!!.layer)
                            }
                        }
                    }
                }
                if (!ok) {
                    cache?.invalidate()
                    drawGlassLensFallback(spec, padLeftPx, padTopPx)
                    return
                }
            } catch (_: Throwable) {
                cache?.invalidate()
                drawGlassLensFallback(spec, padLeftPx, padTopPx)
                return
            }
            if (cache != null) {
                cache.hasRecorded = !hasDynamicEffects
                cache.lastDevW = devW
                cache.lastDevH = devH
                cache.lastBackdropVersion = backdropVer
                cache.lastSpecHash = specHash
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
    val isDarkSurface = srgbLuma(spec.surface) <= 0.5f

    // Dual-layer soft ambient + tight contact drop shadow
    if (spec.shadow * spec.strength > 0.005f) {
        val offY = (spec.shadowOffset * spec.unitDp * density * 0.25f).coerceAtMost(24f * density)
        drawRoundRect(
            color = Color.Black.copy(alpha = clamp(spec.shadow * spec.strength * 0.55f, 0f, 0.16f)),
            topLeft = Offset(rect.left - 1.5f * density, rect.top + offY * 1.15f),
            size = Size(rect.width + 3f * density, rect.height + 1.5f * density),
            cornerRadius = CornerRadius(rad, rad),
        )
        drawRoundRect(
            color = Color.Black.copy(alpha = clamp(spec.shadow * spec.strength * 0.85f, 0f, 0.22f)),
            topLeft = Offset(rect.left, rect.top + offY * 0.55f),
            size = Size(rect.width, rect.height),
            cornerRadius = CornerRadius(rad, rad),
        )
    }

    // Body fill (tinted or translucent clear frost)
    val fillAlpha = if (spec.textured) clamp(spec.frost * 0.82f + 0.14f, 0.20f, 0.92f) else 0.96f
    val baseColor = spec.color.toColor(fillAlpha)
    drawRoundRect(
        color = baseColor,
        topLeft = rect.topLeft,
        size = rect.size,
        cornerRadius = CornerRadius(rad, rad),
    )

    // Specular glass sheen + warm internal bottom caustic bounce
    if (spec.strength > 0.02f) {
        val s = clamp(spec.strength, 0.25f, 1f)
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = (if (isDarkSurface) 0.22f else 0.42f) * s),
                    Color.White.copy(alpha = (if (isDarkSurface) 0.04f else 0.10f) * s),
                    Color.Transparent,
                    Color(0xFFFFE4D1).copy(alpha = (if (isDarkSurface) 0.07f else 0.14f) * s),
                ),
                startY = rect.top,
                endY = rect.bottom,
            ),
            topLeft = rect.topLeft,
            size = rect.size,
            cornerRadius = CornerRadius(rad, rad),
        )
        // Diagonal studio Fresnel rim glint (especially noticeable for Bezel/Crystal presets)
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = (if (isDarkSurface) 0.34f else 0.65f) * s),
                    Color.Transparent,
                    Color(0xFF93C5FD).copy(alpha = (if (isDarkSurface) 0.18f else 0.24f) * s),
                ),
                start = rect.topLeft,
                end = rect.bottomRight,
            ),
            topLeft = Offset(rect.left + 0.75f * density, rect.top + 0.75f * density),
            size = Size(max(1f, rect.width - 1.5f * density), max(1f, rect.height - 1.5f * density)),
            cornerRadius = CornerRadius(max(0f, rad - 0.75f * density), max(0f, rad - 0.75f * density)),
            style = Stroke(width = 1.25f * density),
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

    // Crisp outer glass rim border
    val strokeCol = spec.border?.toColor(clamp(spec.borderAlpha))
        ?: Color.White.copy(alpha = if (isDarkSurface) 0.26f else 0.55f)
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
