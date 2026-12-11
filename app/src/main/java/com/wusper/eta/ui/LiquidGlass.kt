package com.wusper.eta.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.components.GlassButton
import com.onemorethink.liquidglass.components.GlassButtonSize
import com.onemorethink.liquidglass.components.GlassCard
import com.onemorethink.liquidglass.components.GlassToaster
import com.onemorethink.liquidglass.components.LocalGlassToast
import com.onemorethink.liquidglass.components.rememberGlassToastController
import com.onemorethink.liquidglass.controls.ControlGlassShader
import com.onemorethink.liquidglass.controls.GlassCheckbox
import com.onemorethink.liquidglass.controls.GlassCheckboxShape
import com.onemorethink.liquidglass.controls.GlassCheckboxSize
import com.onemorethink.liquidglass.controls.GlassSwitch
import com.onemorethink.liquidglass.controls.GlassSwitchSize
import com.onemorethink.liquidglass.effects.GlassGatherShader
import com.onemorethink.liquidglass.effects.GlassSweepHost
import com.onemorethink.liquidglass.effects.GlassWaveShader
import com.onemorethink.liquidglass.engine.GlassBackdropHost
import com.onemorethink.liquidglass.engine.GlassBackdropState
import com.onemorethink.liquidglass.engine.GlassBendMode
import com.onemorethink.liquidglass.engine.GlassCohesionRegistry
import com.onemorethink.liquidglass.engine.GlassDarkOptics
import com.onemorethink.liquidglass.engine.GlassEngineShader
import com.onemorethink.liquidglass.engine.GlassLayerBox
import com.onemorethink.liquidglass.engine.GlassLensContainer
import com.onemorethink.liquidglass.engine.GlassLensSlot
import com.onemorethink.liquidglass.engine.GlassMaterial
import com.onemorethink.liquidglass.engine.GlassOptics
import com.onemorethink.liquidglass.engine.GlassStylePreset
import com.onemorethink.liquidglass.engine.GlassStyles
import com.onemorethink.liquidglass.engine.GlassTempo
import com.onemorethink.liquidglass.engine.LocalGlassBackdrop
import com.onemorethink.liquidglass.engine.LocalGlassCohesion
import com.onemorethink.liquidglass.engine.LocalGlassHapticsEnabled
import com.onemorethink.liquidglass.engine.LocalGlassIsDark
import com.onemorethink.liquidglass.engine.LocalGlassReducedMotion
import com.onemorethink.liquidglass.engine.LocalGlassSurfaceColor
import com.onemorethink.liquidglass.engine.LocalGlassTempo
import com.onemorethink.liquidglass.engine.rememberGlassLensState
import com.onemorethink.liquidglass.engine.rememberSystemReducedMotion
import com.onemorethink.liquidglass.popup.GlassPopupOverlayHost
import com.wusper.eta.R
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.Help
import com.wusper.eta.data.LiquidBgMode
import com.wusper.eta.data.Tab
import com.wusper.eta.data.UiPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Curated Light & Dark studio palettes for Liquid Glass mode, aligned with
 * `com.onemorethink.liquidglass` (`liquidglass.onemorethink.dev`) optical tokens.
 * ColorTheme overrides are disabled whenever Liquid Glass is active.
 */
data class LiquidGlassPalette(
    val isDark: Boolean,
    val stage: Color,
    val gridLine: Color,
    val surface: Color,
    val well: Color,
    val muted: Color,
    val foreground: Color,
    val mutedForeground: Color,
    val border: Color,
    val brand: Color,
    val brandSolid: Color,
    val emerald: Color,
    val amber: Color,
    val crimson: Color,
) {
    val rail: Color get() = border.copy(alpha = if (isDark) 0.22f else 0.34f)
}

object LiquidGlassPalettes {
    val Light = LiquidGlassPalette(
        isDark = false,
        stage = Color(0xFFECECEE),
        gridLine = Color(0x14000000),
        surface = Color(0x88FFFFFF),
        well = Color(0x40FFFFFF),
        muted = Color(0x33FFFFFF),
        foreground = Color(0xFF0A0D14),
        mutedForeground = Color(0xFF363D49),
        border = Color(0x55FFFFFF),
        brand = Color(0xFF0066FF),
        brandSolid = Color(0xFF0A6CFF),
        emerald = Color(0xFF059669),
        amber = Color(0xFFD97706),
        crimson = Color(0xFFDC2626),
    )

    val Dark = LiquidGlassPalette(
        isDark = true,
        stage = Color(0xFF101218),
        gridLine = Color(0x14FFFFFF),
        surface = Color(0x66161922),
        well = Color(0x33FFFFFF),
        muted = Color(0x22FFFFFF),
        foreground = Color(0xFFF6F7FA),
        mutedForeground = Color(0xFFBCC3CF),
        border = Color(0x40FFFFFF),
        brand = Color(0xFF60A5FA),
        brandSolid = Color(0xFF0A84FF),
        emerald = Color(0xFF34D399),
        amber = Color(0xFFFBBF24),
        crimson = Color(0xFFF87171),
    )

    fun forTheme(isDark: Boolean): LiquidGlassPalette = if (isDark) Dark else Light
}

val LocalLiquidGlassPalette = compositionLocalOf { LiquidGlassPalettes.Light }

/**
 * True crystal-transparent optical presets tuned specifically for Liquid Glass cards and floating
 * chrome over full-resolution wallpapers: low milky tint (16%–26%), pronounced curved-bezel
 * refraction, subtle spectral dispersion, and luminous white specular rim highlights.
 */
object LiquidGlassOpticalPresets {
    val CardLight = GlassOptics.Card.copy(
        bendMode = GlassBendMode.Bezel,
        bendDepth = 0.24f,
        refraction = 1.20f,
        dispersion = 0.40f,
        zoom = 1.03f,
        frostMix = 0.62f,
        frostEdge = 1.15f,
        saturation = 1.42f,
        rim = 1.32f,
        rimShine = 0.72f,
        caustic = 0.90f,
        light = 0.65f,
        shadow = 0.45f,
        borderColor = Color.White,
        borderAlpha = 0.38f,
        borderWidth = 0.85f,
        dark = GlassDarkOptics(
            tint = 0.24f,
            tintColor = Color(0xFF0D111A),
            borderColor = Color.White,
            borderAlpha = 0.28f,
        ),
    )

    val Chrome = GlassOptics.Surface.copy(
        bendMode = GlassBendMode.Bezel,
        bendDepth = 0.30f,
        refraction = 1.28f,
        dispersion = 0.52f,
        zoom = 1.05f,
        frostMix = 0.66f,
        saturation = 1.48f,
        rim = 1.45f,
        rimShine = 0.88f,
        caustic = 1.0f,
        borderColor = Color.White,
        borderAlpha = 0.42f,
        borderWidth = 0.85f,
        dark = GlassDarkOptics(
            tint = 0.28f,
            tintColor = Color(0xFF0B0E16),
            borderColor = Color.White,
            borderAlpha = 0.30f,
        ),
    )
}

/**
 * Compatibility token bridge for call sites that read Liquid Glass palette properties statically.
 */
object LiquidGlassTokens {
    val palette: LiquidGlassPalette get() = LiquidGlassPalettes.forTheme(Ink.night)

    val accentSolid: Color get() = palette.brandSolid
    val accent: Color get() = palette.brand
    val inkPrimary: Color get() = palette.foreground
    val inkSecondary: Color get() = palette.mutedForeground
    val stageBg: Color get() = palette.stage
    val border: Color get() = palette.border
    val well: Color get() = palette.well

    fun paper(night: Boolean): Color = LiquidGlassPalettes.forTheme(night).stage
    fun text(night: Boolean): Color = LiquidGlassPalettes.forTheme(night).foreground
    fun textMuted(night: Boolean): Color = LiquidGlassPalettes.forTheme(night).mutedForeground
    fun rimMid(night: Boolean): Color = LiquidGlassPalettes.forTheme(night).border
    fun frostCenter(night: Boolean): Color = LiquidGlassPalettes.forTheme(night).surface
    fun surfacePressed(night: Boolean): Color = LiquidGlassPalettes.forTheme(night).well
    fun bar(night: Boolean): Color = LiquidGlassPalettes.forTheme(night).surface
    fun barInk(night: Boolean): Color = LiquidGlassPalettes.forTheme(night).foreground
}

/**
 * Zero-re-decode in-memory cache for full-resolution built-in wallpapers (`drawable-nodpi`)
 * and user-selected device media (`filesDir/liquid_glass_bg.img`).
 * Built-in images are decoded with `inScaled = false` to preserve 100% original pixel resolution.
 */
object LiquidBgCache {
    private val mem = ConcurrentHashMap<String, ImageBitmap>()

    fun peek(key: String): ImageBitmap? = mem[key]

    fun clearCustom() {
        mem.keys.filter { it.startsWith("custom:") }.forEach { mem.remove(it) }
    }

    suspend fun loadDrawableFullRes(context: Context, resId: Int): ImageBitmap? {
        val key = "res:$resId"
        mem[key]?.let { return it }
        return withContext(Dispatchers.IO) {
            mem[key]?.let { return@withContext it }
            runCatching {
                val opts = BitmapFactory.Options().apply {
                    inScaled = false
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeResource(context.resources, resId, opts)?.asImageBitmap()
            }.getOrNull()?.also { mem[key] = it }
        }
    }

    suspend fun loadDrawableThumb(context: Context, resId: Int): ImageBitmap? {
        val key = "thumb:$resId"
        mem[key]?.let { return it }
        return withContext(Dispatchers.IO) {
            mem[key]?.let { return@withContext it }
            runCatching {
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = 4
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                BitmapFactory.decodeResource(context.resources, resId, opts)?.asImageBitmap()
            }.getOrNull()?.also { mem[key] = it }
        }
    }

    suspend fun loadCustomFile(context: Context, version: Long, maxDim: Int = 3840): ImageBitmap? {
        val key = "custom:$version:$maxDim"
        mem[key]?.let { return it }
        return withContext(Dispatchers.IO) {
            mem[key]?.let { return@withContext it }
            val file: File = UiPrefs.customBgFile(context)
            if (!file.isFile || file.length() <= 0L) return@withContext null
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                val rawW = bounds.outWidth
                val rawH = bounds.outHeight
                if (rawW <= 0 || rawH <= 0) return@withContext null
                var sample = 1
                while (rawW / sample > maxDim || rawH / sample > maxDim) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val bmp = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return@withContext null
                val oriented = applyExifOrientation(file.absolutePath, bmp)
                oriented.asImageBitmap()
            }.getOrNull()?.also { mem[key] = it }
        }
    }

    private fun applyExifOrientation(path: String, src: Bitmap): Bitmap {
        val deg = runCatching {
            when (ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        if (deg == 0f) return src
        return runCatching {
            val m = Matrix().apply { postRotate(deg) }
            val rotated = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
            if (rotated !== src) src.recycle()
            rotated
        }.getOrDefault(src)
    }
}

/** Resolves the active built-in drawable resource for Random / Crystal / Obsidian modes. */
fun resolveBuiltInBgRes(mode: LiquidBgMode): Int? = when (mode) {
    LiquidBgMode.Random -> if (Ink.sessionRandomBgIndex == 0) R.drawable.bg_liquid_glass_crystal else R.drawable.bg_liquid_glass_obsidian
    LiquidBgMode.Crystal -> R.drawable.bg_liquid_glass_crystal
    LiquidBgMode.Obsidian -> R.drawable.bg_liquid_glass_obsidian
    LiquidBgMode.Custom, LiquidBgMode.None -> null
}

/** Top & bottom overlay clearance so scrolled content passes smoothly underneath floating glass chrome. */
val LiquidTopOverlayPadding: Dp = 74.dp
val LiquidBottomOverlayPadding: Dp = 92.dp

/** Internal live-backdrop tick callback provided by [LiquidGlassLiveChromeHost]. */
private val LocalLiquidLiveTick = compositionLocalOf<(() -> Unit)?> { null }

/**
 * Provides `com.onemorethink.liquidglass` CompositionLocals (`LocalGlassIsDark`,
 * `LocalGlassSurfaceColor`, `LocalGlassTempo`, `LocalGlassHapticsEnabled`,
 * `LocalGlassReducedMotion`, `LocalLiquidGlassPalette`) and warms up AGSL shaders
 * once after the first frame so first-touch interactions never stutter.
 */
@Composable
fun LiquidGlassThemeHost(
    dark: Boolean,
    content: @Composable () -> Unit,
) {
    val palette = LiquidGlassPalettes.forTheme(dark)
    val systemReducedMotion = rememberSystemReducedMotion()
    val reducedMotion = Ink.reduceMotion || systemReducedMotion
    val tempo = if (reducedMotion) GlassTempo.Quick else GlassTempo.Default

    LaunchedEffect(Ink.isLiquidGlass) {
        if (!Ink.isLiquidGlass) return@LaunchedEffect
        withFrameNanos { }
        GlassEngineShader.prewarm()
        ControlGlassShader.prewarm()
        GlassWaveShader.prewarm()
        GlassGatherShader.prewarm()
    }

    CompositionLocalProvider(
        LocalLiquidGlassPalette provides palette,
        LocalGlassIsDark provides dark,
        LocalGlassSurfaceColor provides palette.stage,
        LocalGlassTempo provides tempo,
        LocalGlassHapticsEnabled provides true,
        LocalGlassReducedMotion provides reducedMotion,
        content = content,
    )
}

/**
 * Full-resolution Liquid Glass wallpaper + studio canvas.
 * Recorded ONCE inside `GlassBackdropHost(staticBackdrop = true)` so per-frame backdrop cost is 0ms.
 */
@Composable
private fun LiquidGlassBackdropCanvas(
    loadedBitmap: ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLiquidGlassPalette.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.stage),
    ) {
        if (loadedBitmap != null) {
            Image(
                bitmap = loadedBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // Ultra-subtle adaptive readability veil so glass cards remain transparent AND legible
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (palette.isDark) Color(0x28080A10) else Color(0x14FFFFFF),
                    ),
            )
        } else {
            // Architectural studio canvas when user picks "None" or while async decode finishes
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                drawRect(color = palette.stage)

                val primaryBloom = if (palette.isDark) Color(0x2E0A84FF) else Color(0x1F0A6CFF)
                val secondaryBloom = if (palette.isDark) Color(0x2034D399) else Color(0x14059669)
                val tertiaryBloom = if (palette.isDark) Color(0x1A60A5FA) else Color(0x106366F1)

                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(primaryBloom, Color.Transparent),
                        center = Offset(w * 0.14f, h * 0.10f),
                        radius = max(w, h) * 0.62f,
                    ),
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(secondaryBloom, Color.Transparent),
                        center = Offset(w * 0.88f, h * 0.82f),
                        radius = max(w, h) * 0.56f,
                    ),
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(tertiaryBloom, Color.Transparent),
                        center = Offset(w * 0.82f, h * 0.24f),
                        radius = max(w, h) * 0.44f,
                    ),
                )

                val stepPx = 40.dp.toPx()
                val stroke = 0.75.dp.toPx()
                var x = stepPx
                while (x < w) {
                    drawLine(palette.gridLine, Offset(x, 0f), Offset(x, h), strokeWidth = stroke)
                    x += stepPx
                }
                var y = stepPx
                while (y < h) {
                    drawLine(palette.gridLine, Offset(0f, y), Offset(w, y), strokeWidth = stroke)
                    y += stepPx
                }
            }
        }
    }
}

/**
 * Root backdrop scene:
 * - Liquid Glass active: wraps content inside `GlassSweepHost` -> `GlassPopupOverlayHost`
 *   -> `GlassBackdropHost(staticBackdrop = true)` backed by the full-resolution wallpaper.
 * - Non-Liquid Glass modes: plain `Box` with `Ink.paper` (zero overhead, zero visual bleed).
 */
@Composable
fun LiquidGlassRootScene(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    if (!Ink.isLiquidGlass) {
        Box(modifier.fillMaxSize().background(Ink.paper), content = content)
        return
    }
    val context = LocalContext.current
    val palette = LocalLiquidGlassPalette.current
    val bgMode = Ink.liquidBgMode
    val customVer = Ink.liquidBgCustomVersion
    val toastController = rememberGlassToastController()

    val builtInRes = resolveBuiltInBgRes(bgMode)
    val initialCached = remember(bgMode, builtInRes, customVer) {
        when (bgMode) {
            LiquidBgMode.None -> null
            LiquidBgMode.Custom -> LiquidBgCache.peek("custom:$customVer:3840")
            else -> builtInRes?.let { LiquidBgCache.peek("res:$it") }
        }
    }
    var loadedBg by remember(bgMode, builtInRes, customVer) { mutableStateOf(initialCached) }
    var bgEpoch by remember { mutableLongStateOf(0L) }

    LaunchedEffect(bgMode, builtInRes, customVer) {
        val bmp = when (bgMode) {
            LiquidBgMode.None -> null
            LiquidBgMode.Custom -> {
                LiquidBgCache.loadCustomFile(context, customVer, maxDim = 3840)
                    ?: LiquidBgCache.loadDrawableFullRes(
                        context,
                        if (Ink.sessionRandomBgIndex == 0) R.drawable.bg_liquid_glass_crystal else R.drawable.bg_liquid_glass_obsidian,
                    )
            }
            else -> builtInRes?.let { LiquidBgCache.loadDrawableFullRes(context, it) }
        }
        loadedBg = bmp
        bgEpoch++
    }

    GlassSweepHost(modifier = modifier.fillMaxSize()) {
        GlassPopupOverlayHost(modifier = Modifier.fillMaxSize()) {
            GlassBackdropHost(
                modifier = Modifier.fillMaxSize(),
                surfaceColor = palette.stage,
                isDark = palette.isDark,
                staticBackdrop = true,
                backdropKey = Triple(palette.isDark, bgMode, bgEpoch),
                backdrop = { LiquidGlassBackdropCanvas(loadedBg) },
                overlay = {
                    CompositionLocalProvider(LocalGlassToast provides toastController) {
                        content()
                        if (toastController.items.isNotEmpty()) {
                            GlassToaster(
                                controller = toastController,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 96.dp),
                            )
                        }
                    }
                },
            )
        }
    }
}

/**
 * Live overlay host for `MainShell` pure-Compose pages (`Tabs` and `Settings`):
 * - Replays BOTH `rootBackdrop.layer` (full-res wallpaper!) AND `pageContent` (scrolling cards)
 *   into `liveLayer` so the floating `LiquidGlassTopBar` and `LiquidGlassDock` are genuinely
 *   transparent and refract both wallpaper & scrolling cards in real time!
 * - Throttles live re-recording during flings (<= 30Hz) and skips recording when idle so
 *   TopBar & Dock hit `GlassLensCache` (~0.02ms GPU blit) with near-0% idle GPU load!
 */
@Composable
fun LiquidGlassLiveChromeHost(
    refreshKey: Any?,
    modifier: Modifier = Modifier,
    pageContent: @Composable BoxScope.() -> Unit,
    floatingChrome: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalLiquidGlassPalette.current
    val safeDensity = LocalDensity.current
    val rootBackdrop = LocalGlassBackdrop.current
    val liveLayer = rememberGraphicsLayer()
    val liveState = remember(liveLayer) { GlassBackdropState(liveLayer) }
    val liveCohesion = remember { GlassCohesionRegistry() }
    val scope = rememberCoroutineScope()

    val syncState = remember(liveLayer) {
        object {
            var dirty: Boolean = true
            var lastRecordNanos: Long = 0L
            var lastRootVersion: Long = -1L
            var lastW: Int = -1
            var lastH: Int = -1
            var settleScheduled: Boolean = false
        }
    }

    SideEffect {
        if (liveState.surfaceColor != palette.stage) liveState.surfaceColor = palette.stage
        if (liveState.isDark != palette.isDark) liveState.isDark = palette.isDark
    }

    DisposableEffect(liveState) {
        onDispose {
            liveState.hasContent = false
        }
    }

    val notifyScroll: () -> Unit = remember(liveState, syncState, scope) {
        {
            syncState.dirty = true
            val now = System.nanoTime()
            if (now - syncState.lastRecordNanos >= 33_000_000L) {
                liveState.frameTick += 1L
            } else if (!syncState.settleScheduled) {
                syncState.settleScheduled = true
                scope.launch {
                    delay(40L)
                    syncState.settleScheduled = false
                    syncState.dirty = true
                    liveState.frameTick += 1L
                }
            }
        }
    }
    LaunchedEffect(refreshKey, liveState, palette.isDark, Ink.liquidBgMode, Ink.liquidBgCustomVersion) {
        syncState.dirty = true
        liveState.frameTick += 1L
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                if (!coords.isAttached) return@onGloballyPositioned
                liveState.originInRoot = coords.positionInRoot()
                liveState.sizePx = Size(coords.size.width.toFloat(), coords.size.height.toFloat())
            },
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawWithContent {
                    @Suppress("UNUSED_VARIABLE")
                    val tick = liveState.frameTick
                    val wPx = size.width.roundToInt().coerceIn(1, 4096)
                    val hPx = size.height.roundToInt().coerceIn(1, 4096)
                    val rootVer = rootBackdrop?.contentVersion ?: -1L
                    val canRecord = size.width >= 1f && size.height >= 1f && !liveLayer.isReleased
                    val needsRecord = canRecord && (
                        !liveState.hasContent ||
                            syncState.dirty ||
                            syncState.lastRootVersion != rootVer ||
                            syncState.lastW != wPx ||
                            syncState.lastH != hPx
                        )
                    if (needsRecord) {
                        val hasRoot = rootBackdrop != null && rootBackdrop.hasContent && !rootBackdrop.layer.isReleased && rootBackdrop.layer !== liveLayer
                        val dx = if (hasRoot) rootBackdrop!!.originInRoot.x - liveState.originInRoot.x else 0f
                        val dy = if (hasRoot) rootBackdrop!!.originInRoot.y - liveState.originInRoot.y else 0f
                        liveLayer.record(
                            density = safeDensity,
                            layoutDirection = layoutDirection,
                            size = IntSize(wPx, hPx),
                        ) {
                            this@drawWithContent.drawContext.density = safeDensity
                            if (hasRoot) {
                                translate(left = dx, top = dy) {
                                    drawLayer(rootBackdrop!!.layer)
                                }
                            }
                            this@drawWithContent.drawContent()
                        }
                        liveState.hasContent = true
                        liveState.contentVersion += 1L
                        syncState.dirty = false
                        syncState.lastRecordNanos = System.nanoTime()
                        syncState.lastRootVersion = rootVer
                        syncState.lastW = wPx
                        syncState.lastH = hPx
                    }
                    // Draw pageContent directly onto screen (transparent over root wallpaper)
                    this@drawWithContent.drawContent()
                },
        ) {
            CompositionLocalProvider(LocalLiquidLiveTick provides notifyScroll) {
                pageContent()
            }
        }
        CompositionLocalProvider(
            LocalGlassBackdrop provides liveState,
            LocalGlassCohesion provides liveCohesion,
            LocalGlassSurfaceColor provides palette.stage,
            LocalGlassIsDark provides palette.isDark,
        ) {
            floatingChrome()
        }
    }
}

/** Bumps the enclosing live chrome backdrop ONLY when a `LazyColumn` actually scrolls. */
@Composable
fun LiquidGlassScrollSync(listState: LazyListState) {
    val notify = LocalLiquidLiveTick.current ?: return
    LaunchedEffect(listState, notify) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collect { notify() }
    }
}

/** Bumps the enclosing live chrome backdrop ONLY when a `ScrollState` actually scrolls. */
@Composable
fun LiquidGlassScrollSync(scrollState: ScrollState) {
    val notify = LocalLiquidLiveTick.current ?: return
    LaunchedEffect(scrollState, notify) {
        snapshotFlow { scrollState.value }
            .distinctUntilChanged()
            .collect { notify() }
    }
}

/** Tactile subtle press scale for clickable `GlassCard` items. */
@Composable
fun rememberLiquidPress(pressed: Boolean, downScale: Float = 0.98f): Float {
    if (Ink.reduceMotion) return 1f
    val scale by animateFloatAsState(
        targetValue = if (pressed) downScale else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 520f),
        label = "liquidCardPress",
    )
    return scale
}

/**
 * Crystal-transparent frosted `GlassCard` wrapper built on `com.onemorethink.liquidglass.components.GlassCard`.
 * Uses low milky tint (16% light / 24% dark) + curved optical bezel refraction so wallpapers visibly
 * shine and refract through every card, while keeping `live = false` for `GlassLensCache` speed.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    preset: GlassStylePreset? = null,
    tinted: Boolean = false,
    tintedColor: Color = LiquidGlassTokens.accentSolid,
    blur: Float = 2.4f,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalLiquidGlassPalette.current
    val resolvedTint = preset?.tint ?: when {
        tinted -> 0.42f
        palette.isDark -> 0.24f
        else -> 0.16f
    }
    GlassCard(
        modifier = modifier,
        preset = preset,
        material = preset?.material ?: if (tinted) GlassMaterial.Tinted else GlassMaterial.Clear,
        tintedColor = preset?.tintedColor ?: tintedColor,
        tint = resolvedTint,
        blur = blur,
        cornerRadius = cornerRadius,
        live = false,
        optics = preset?.optics ?: LiquidGlassOpticalPresets.CardLight,
        contentAlignment = contentAlignment,
        content = content,
    )
}

/**
 * Floating crystal chrome surface (`LiquidGlassOpticalPresets.Chrome`) used for
 * floating toolbars, bottom dock shell, detail headers, and floating map overlays.
 */
@Composable
fun LiquidGlassChromeSurface(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 999.dp,
    blur: Float = 5.5f,
    tint: Float = if (LocalLiquidGlassPalette.current.isDark) 0.28f else 0.18f,
    elevation: Dp = 18.dp,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    GlassLayerBox(
        modifier = modifier.shadow(
            elevation = elevation,
            shape = RoundedCornerShape(cornerRadius),
            ambientColor = Color.Black.copy(alpha = 0.16f),
            spotColor = Color.Black.copy(alpha = 0.20f),
        ),
        material = GlassMaterial.Clear,
        tint = tint,
        blur = blur,
        cornerRadius = cornerRadius,
        swell = false,
        pull = false,
        isButton = false,
        live = false,
        optics = LiquidGlassOpticalPresets.Chrome,
        contentAlignment = contentAlignment,
        content = content,
    )
}

/**
 * Floating crystal Liquid Glass Top Bar for `MainShell`, refracting live wallpaper + scrolling cards.
 */
@Composable
fun LiquidGlassTopBar(model: AppModel, modifier: Modifier = Modifier) {
    val palette = LocalLiquidGlassPalette.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        LiquidGlassChromeSurface(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth(),
            cornerRadius = 999.dp,
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_logo_mark),
                    contentDescription = "Wusper ETA",
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(palette.foreground),
                    modifier = Modifier.size(if (Ink.isElder) 30.dp else 26.dp),
                )
                Spacer(Modifier.width(9.dp))
                BasicText(
                    "Wusper ETA",
                    style = Ink.title.copy(
                        color = palette.foreground,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.weight(1f))
                val widgetSelected = model.widgetSizes
                val widgetFg = if (widgetSelected) Color.White else palette.foreground
                GlassButton(
                    onClick = { model.widgetSizes = !model.widgetSizes },
                    preset = if (widgetSelected) GlassStyles.Sapphire else GlassStyles.GlisseBezel,
                    contentColor = widgetFg,
                    size = GlassButtonSize.Sm,
                    icon = { Glyph(Glyphs.widget, stringResource(R.string.widget_add), widgetFg, 16.dp) },
                )
                if (model.started && !model.pinSupported) {
                    Spacer(Modifier.width(4.dp))
                    HelpMark { model.help = Help.WidgetPin }
                }
                Spacer(Modifier.width(6.dp))
                if (model.showSettings) {
                    GlassButton(
                        onClick = { model.closeSettings() },
                        preset = GlassStyles.Sapphire,
                        contentColor = Color.White,
                        size = GlassButtonSize.Sm,
                        icon = { Glyph(Glyphs.close, stringResource(R.string.cd_close), Color.White, 16.dp) },
                    )
                } else {
                    GlassButton(
                        onClick = { model.openSettings() },
                        preset = GlassStyles.GlisseBezel,
                        contentColor = palette.foreground,
                        size = GlassButtonSize.Sm,
                        icon = { Glyph(Glyphs.settings, stringResource(R.string.settings), palette.foreground, 16.dp) },
                    )
                }
            }
        }
    }
}

private data class LiquidDockItem(val tab: Tab, val icon: ImageVector, val labelRes: Int)

private val liquidDockItems = listOf(
    LiquidDockItem(Tab.Saved, Glyphs.saved, R.string.tab_saved),
    LiquidDockItem(Tab.Bus, Glyphs.bus, R.string.tab_bus),
    LiquidDockItem(Tab.Mtr, Glyphs.mtr, R.string.tab_mtr),
    LiquidDockItem(Tab.Search, Glyphs.search, R.string.tab_search),
    LiquidDockItem(Tab.Nav, Glyphs.nav, R.string.tab_nav),
)

/**
 * 5-slot floating Liquid Glass Bottom Dock built directly with `GlassLensContainer`.
 * Drag or tap any destination to glide the magnifying optical glass droplet across the 5 tabs.
 */
@Composable
fun LiquidGlassDock(
    tab: Tab,
    onSelect: (Tab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLiquidGlassPalette.current
    val density = LocalDensity.current.density
    val lensState = rememberGlassLensState()
    val slotMap = remember { mutableStateMapOf<Tab, GlassLensSlot>() }
    val slots = remember(slotMap.size, slotMap.values.toList()) {
        liquidDockItems.mapNotNull { slotMap[it.tab] }
    }
    val dockHeight = if (Ink.isElder) 68.dp else 62.dp
    val iconSize = if (Ink.isElder) 21.dp else 19.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        LiquidGlassChromeSurface(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .height(dockHeight),
            cornerRadius = 999.dp,
            elevation = 22.dp,
        ) {
            GlassLensContainer(
                slots = slots,
                selectedKey = tab,
                onSelect = { key ->
                    val chosen = key as? Tab
                    if (chosen != null) onSelect(chosen)
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                state = lensState,
                trackContent = {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        liquidDockItems.forEach { item ->
                            val selected = item.tab == tab
                            val activeTint = palette.brand
                            val idleTint = palette.foreground.copy(alpha = 0.72f)
                            val label = stringResource(item.labelRes)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(dockHeight - 8.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .onGloballyPositioned { coords ->
                                        if (!coords.isAttached) return@onGloballyPositioned
                                        val pos = coords.positionInParent()
                                        val w = coords.size.width / density
                                        val h = coords.size.height / density
                                        if (w > 1f && h > 1f) {
                                            slotMap[item.tab] = GlassLensSlot(
                                                key = item.tab,
                                                cxDp = pos.x / density + w / 2f,
                                                cyDp = pos.y / density + h / 2f,
                                                wDp = w,
                                                hDp = h,
                                            )
                                        }
                                    }
                                    .clickable(
                                        interactionSource = remember(item.tab) { MutableInteractionSource() },
                                        indication = null,
                                        onClick = { onSelect(item.tab) },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Glyph(item.icon, label, if (selected) activeTint else idleTint, iconSize)
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = label,
                                        color = if (selected) activeTint else idleTint,
                                        fontSize = if (Ink.isElder) 12.sp else 10.5.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                },
            )
        }
    }
}

/** Notice banner rendered directly with `LiquidGlassCard`. */
@Composable
fun LiquidGlassNotice(text: String, modifier: Modifier = Modifier) {
    val palette = LocalLiquidGlassPalette.current
    LiquidGlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        blur = 3f,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph(Glyphs.info, null, palette.brand, 15.dp)
            Spacer(Modifier.width(8.dp))
            BasicText(
                text = text,
                style = Ink.meta.copy(color = palette.foreground, fontWeight = FontWeight.Medium),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Selection indicator built directly with `com.onemorethink.liquidglass.controls.GlassCheckbox`. */
@Composable
fun LiquidGlassCheckIndicator(
    selected: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = LocalLiquidGlassPalette.current
    GlassCheckbox(
        checked = selected && enabled,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        size = GlassCheckboxSize.Sm,
        shape = GlassCheckboxShape.Circle,
        accentColor = palette.brandSolid,
        disabled = !enabled,
    )
}

/** Boolean toggle built directly with `com.onemorethink.liquidglass.controls.GlassSwitch`. */
@Composable
fun LiquidGlassSwitchControl(
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLiquidGlassPalette.current
    GlassSwitch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        size = GlassSwitchSize.Sm,
        accentColor = palette.brandSolid,
        disabled = !enabled,
    )
}

@Composable
fun LiquidGlassToggleSwitch(
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) = LiquidGlassSwitchControl(checked, enabled, onCheckedChange, modifier)

@Composable
fun LiquidGlassCapBadge(
    selected: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) = LiquidGlassCheckIndicator(selected, enabled, onCheckedChange, modifier)

/**
 * Reusable visual Background Image Picker shared by Settings and Onboarding Step 4:
 * - Random on Launch (default — alternates between the two built-in full-res wallpapers)
 * - Crystal Drops (built-in wallpaper 1)
 * - Obsidian Stardust (built-in wallpaper 2)
 * - Device Media (gallery picker -> private app storage copy)
 * - Studio Canvas (no wallpaper)
 */
@Composable
fun BackgroundImagePicker(
    context: Context,
    modifier: Modifier = Modifier,
) {
    val mode = Ink.liquidBgMode
    val customVer = Ink.liquidBgCustomVersion
    val scope = rememberCoroutineScope()
    val hasCustom = remember(customVer, mode) { UiPrefs.hasCustomBg(context) }

    var crystalThumb by remember { mutableStateOf(LiquidBgCache.peek("thumb:${R.drawable.bg_liquid_glass_crystal}")) }
    var obsidianThumb by remember { mutableStateOf(LiquidBgCache.peek("thumb:${R.drawable.bg_liquid_glass_obsidian}")) }
    var customThumb by remember(customVer) { mutableStateOf(LiquidBgCache.peek("custom:$customVer:512")) }

    LaunchedEffect(Unit) {
        if (crystalThumb == null) crystalThumb = LiquidBgCache.loadDrawableThumb(context, R.drawable.bg_liquid_glass_crystal)
        if (obsidianThumb == null) obsidianThumb = LiquidBgCache.loadDrawableThumb(context, R.drawable.bg_liquid_glass_obsidian)
    }
    LaunchedEffect(customVer, hasCustom) {
        if (hasCustom) {
            customThumb = LiquidBgCache.loadCustomFile(context, customVer, maxDim = 512)
        }
    }

    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { UiPrefs.saveCustomBgFromUri(context, uri) }
                if (ok) {
                    LiquidBgCache.clearCustom()
                    UiPrefs.setLiquidBgMode(context, LiquidBgMode.Custom)
                    Ink.liquidBgCustomVersion += 1L
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Row 1: Visual 3-card thumbnail strip (Random / Crystal / Obsidian)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BgThumbTile(
                label = stringResource(R.string.bg_random),
                selected = mode == LiquidBgMode.Random,
                modifier = Modifier.weight(1f),
                preview = {
                    Row(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF8AB4E8))) {
                            crystalThumb?.let {
                                Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                        }
                        Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF1F2024))) {
                            obsidianThumb?.let {
                                Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                        }
                    }
                },
                onClick = { UiPrefs.setLiquidBgMode(context, LiquidBgMode.Random) },
            )
            BgThumbTile(
                label = stringResource(R.string.bg_crystal),
                selected = mode == LiquidBgMode.Crystal,
                modifier = Modifier.weight(1f),
                preview = {
                    Box(Modifier.fillMaxSize().background(Color(0xFF8AB4E8))) {
                        crystalThumb?.let {
                            Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                    }
                },
                onClick = { UiPrefs.setLiquidBgMode(context, LiquidBgMode.Crystal) },
            )
            BgThumbTile(
                label = stringResource(R.string.bg_obsidian),
                selected = mode == LiquidBgMode.Obsidian,
                modifier = Modifier.weight(1f),
                preview = {
                    Box(Modifier.fillMaxSize().background(Color(0xFF1F2024))) {
                        obsidianThumb?.let {
                            Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                    }
                },
                onClick = { UiPrefs.setLiquidBgMode(context, LiquidBgMode.Obsidian) },
            )
        }

        // Row 2: Device Media + Studio Canvas
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BgActionRowCard(
                icon = Glyphs.photo,
                title = stringResource(R.string.bg_custom),
                subtitle = stringResource(if (mode == LiquidBgMode.Custom && hasCustom) R.string.bg_custom_ready else R.string.bg_custom_sub),
                selected = mode == LiquidBgMode.Custom,
                thumb = customThumb,
                modifier = Modifier.weight(1.35f),
                onClick = {
                    pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            )
            BgActionRowCard(
                icon = Glyphs.design,
                title = stringResource(R.string.bg_none),
                subtitle = null,
                selected = mode == LiquidBgMode.None,
                thumb = null,
                modifier = Modifier.weight(0.65f),
                onClick = { UiPrefs.setLiquidBgMode(context, LiquidBgMode.None) },
            )
        }
    }
}

@Composable
private fun BgThumbTile(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    preview: @Composable BoxScope.() -> Unit,
    onClick: () -> Unit,
) {
    val palette = LocalLiquidGlassPalette.current
    val accent = if (Ink.isLiquidGlass) palette.brandSolid else Ink.accent
    val shape = RoundedCornerShape(18.dp)
    val tileBody: @Composable () -> Unit = {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .border(
                        width = if (selected) 2.dp else 0.75.dp,
                        color = if (selected) accent else Color.White.copy(alpha = 0.28f),
                        shape = RoundedCornerShape(13.dp),
                    ),
            ) {
                preview()
                if (selected) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(5.dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Glyph(Glyphs.check, null, Color.White, 12.dp)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            BasicText(
                text = label,
                style = Ink.meta.copy(
                    color = if (selected) accent else (if (Ink.isLiquidGlass) palette.foreground else Ink.black),
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    if (Ink.isLiquidGlass) {
        LiquidGlassCard(modifier = modifier, cornerRadius = 18.dp) { tileBody() }
    } else {
        Box(
            modifier
                .clip(shape)
                .background(if (selected) Ink.accentSoft else Ink.wash)
                .border(if (selected) 1.5.dp else Ink.lineWidth, if (selected) accent else Ink.line, shape),
        ) { tileBody() }
    }
}

@Composable
private fun BgActionRowCard(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    selected: Boolean,
    thumb: ImageBitmap?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalLiquidGlassPalette.current
    val accent = if (Ink.isLiquidGlass) palette.brandSolid else Ink.accent
    val shape = RoundedCornerShape(18.dp)
    val content: @Composable () -> Unit = {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(if (selected) 1.5.dp else 0.75.dp, if (selected) accent else Color.White.copy(alpha = 0.3f), RoundedCornerShape(10.dp)),
                )
            } else {
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) accent else (if (Ink.isLiquidGlass) palette.well else Ink.surface)),
                    contentAlignment = Alignment.Center,
                ) {
                    Glyph(icon, null, if (selected) Color.White else (if (Ink.isLiquidGlass) palette.foreground else Ink.black), 17.dp)
                }
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                BasicText(
                    text = title,
                    style = Ink.body.copy(
                        color = if (selected) accent else (if (Ink.isLiquidGlass) palette.foreground else Ink.black),
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    BasicText(
                        text = subtitle,
                        style = Ink.meta.copy(color = if (Ink.isLiquidGlass) palette.mutedForeground else Ink.mute),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    if (Ink.isLiquidGlass) {
        LiquidGlassCard(modifier = modifier, cornerRadius = 18.dp) { content() }
    } else {
        Box(
            modifier
                .clip(shape)
                .background(if (selected) Ink.accentSoft else Ink.wash)
                .border(if (selected) 1.5.dp else Ink.lineWidth, if (selected) accent else Ink.line, shape),
        ) { content() }
    }
}
