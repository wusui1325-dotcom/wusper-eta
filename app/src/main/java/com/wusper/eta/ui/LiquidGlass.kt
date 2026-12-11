package com.wusper.eta.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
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
import com.onemorethink.liquidglass.engine.GlassCohesionRegistry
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
import com.wusper.eta.data.Tab
import kotlinx.coroutines.flow.distinctUntilChanged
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
    val background: Color,
    val foreground: Color,
    val muted: Color,
    val mutedForeground: Color,
    val faint: Color,
    val border: Color,
    val borderStrong: Color,
    val stage: Color,
    val code: Color,
    val surface: Color,
    val brand: Color,
    val brandSolid: Color,
    val ring: Color,
    val rail: Color,
    val node: Color,
    val well: Color,
)

object LiquidGlassPalettes {
    val Light = LiquidGlassPalette(
        isDark = false,
        background = Color(0xFFFBFBFC),
        foreground = Color(0xFF0B0B0E),
        muted = Color(0xFFF2F3F7),
        mutedForeground = Color(0xFF5A5D68),
        faint = Color(0xFF6E717C),
        border = Color(0x16000000),
        borderStrong = Color(0x28000000),
        stage = Color(0xFFECEEF3),
        code = Color(0xFFF6F6F7),
        surface = Color(0xFFFFFFFF),
        brand = Color(0xFF2589FF),
        brandSolid = Color(0xFF0A6CFF),
        ring = Color(0xFF2788F5),
        rail = Color(0x140A1428),
        node = Color(0x360A1428),
        well = Color(0x0F0A1428),
    )

    val Dark = LiquidGlassPalette(
        isDark = true,
        background = Color(0xFF08090C),
        foreground = Color(0xFFF5F6FA),
        muted = Color(0xFF14161B),
        mutedForeground = Color(0xFF989CA8),
        faint = Color(0xFF7E8290),
        border = Color(0x18FFFFFF),
        borderStrong = Color(0x2CFFFFFF),
        stage = Color(0xFF0E1015),
        code = Color(0xFF0D0E12),
        surface = Color(0xFF1B1D24),
        brand = Color(0xFF4BA0FF),
        brandSolid = Color(0xFF0A6CFF),
        ring = Color(0xFF3291FF),
        rail = Color(0x18DCE6FF),
        node = Color(0x42DCE6FF),
        well = Color(0x16FFFFFF),
    )

    fun forTheme(dark: Boolean): LiquidGlassPalette = if (dark) Dark else Light
}

val LocalLiquidGlassPalette = compositionLocalOf { LiquidGlassPalettes.Light }

/** Notifies an enclosing live overlay `GlassBackdropHost` to refresh when scrollable content moves. */
val LocalLiquidLiveTick = compositionLocalOf<(() -> Unit)?> { null }

/**
 * Bridge tokens consumed by `Ink` and `Shell.kt` MaterialTheme so every text style, icon tint,
 * divider, and background remains crisp and consistent in both Light and Dark Liquid Glass modes.
 */
object LiquidGlassTokens {
    val accent = Color(0xFF3291FF)
    val accentSolid = Color(0xFF0A6CFF)

    fun palette(dark: Boolean): LiquidGlassPalette = LiquidGlassPalettes.forTheme(dark)
    fun paper(dark: Boolean): Color = palette(dark).stage
    fun text(dark: Boolean): Color = palette(dark).foreground
    fun textMuted(dark: Boolean): Color = palette(dark).mutedForeground
    fun frostCenter(dark: Boolean): Color = palette(dark).surface
    fun surfacePressed(dark: Boolean): Color = palette(dark).muted
    fun bar(dark: Boolean): Color = palette(dark).background
    fun barInk(dark: Boolean): Color = palette(dark).foreground
    fun rimMid(dark: Boolean): Color = palette(dark).border
    fun well(dark: Boolean): Color = palette(dark).well
}

/** Top padding reserved beneath the floating `LiquidGlassTopBar` on scrollable pages. */
internal val LiquidTopOverlayPadding: Dp = 78.dp

/** Bottom padding reserved above the floating `LiquidGlassDock` on scrollable pages. */
internal val LiquidBottomOverlayPadding: Dp = 104.dp

/**
 * Provides `com.onemorethink.liquidglass` CompositionLocals (`LocalGlassIsDark`,
 * `LocalGlassSurfaceColor`, `LocalGlassTempo`, `LocalGlassHapticsEnabled`, `LocalGlassReducedMotion`)
 * and lazily prewarms AGSL shaders right after the first frame when Liquid Glass is active.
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

    if (Ink.isLiquidGlass) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            GlassEngineShader.prewarm()
            ControlGlassShader.prewarm()
            GlassGatherShader.prewarm()
            GlassWaveShader.prewarm()
        }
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
 * Luminous architectural studio backdrop (`staticBackdrop = true`, recorded ONCE per viewport/theme
 * into a hardware `GraphicsLayer` for zero per-frame GPU cost):
 * Combines subtle atmospheric light blooms with a precision 40dp architectural grid and micro
 * crosshairs so every clear & frosted optical lens visibly bends, magnifies, and disperses light.
 */
@Composable
fun LiquidGlassArchitecturalCanvas(
    modifier: Modifier = Modifier,
    cellSizeDp: Float = 40f,
) {
    val palette = LocalLiquidGlassPalette.current
    val isDark = palette.isDark
    val baseLineColor = if (isDark) Color.White else Color.Black

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(palette.stage),
    ) {
        val w = size.width
        val h = size.height
        if (w < 1f || h < 1f) return@Canvas

        // Atmospheric studio light blooms — gives optical refraction & chromatic dispersion rich tonal depth
        val maxDim = max(w, h)
        drawRect(
            brush = Brush.radialGradient(
                colors = if (isDark) {
                    listOf(Color(0xFF0A6CFF).copy(alpha = 0.16f), Color.Transparent)
                } else {
                    listOf(Color(0xFF3291FF).copy(alpha = 0.12f), Color.Transparent)
                },
                center = Offset(w * 0.14f, h * 0.10f),
                radius = maxDim * 0.62f,
            ),
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = if (isDark) {
                    listOf(Color(0xFF6D28D9).copy(alpha = 0.13f), Color.Transparent)
                } else {
                    listOf(Color(0xFF6366F1).copy(alpha = 0.08f), Color.Transparent)
                },
                center = Offset(w * 0.88f, h * 0.42f),
                radius = maxDim * 0.56f,
            ),
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = if (isDark) {
                    listOf(Color(0xFF0EA5E9).copy(alpha = 0.10f), Color.Transparent)
                } else {
                    listOf(Color(0xFFF59E0B).copy(alpha = 0.07f), Color.Transparent)
                },
                center = Offset(w * 0.28f, h * 0.88f),
                radius = maxDim * 0.52f,
            ),
        )

        val cellPx = cellSizeDp * density
        if (cellPx <= 1f) return@Canvas
        val cols = max(13, ceil(w / cellPx).toInt() + 2)
        val rows = max(9, ceil(h / cellPx).toInt() + 2)
        val gridW = cols * cellPx
        val gridH = rows * cellPx
        val startX = (w - gridW) / 2f
        val startY = (h - gridH) / 2f
        val strokePx = 0.85f * density
        val tickPx = 3f * density

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val nx = (c - (cols - 1) / 2f) / (cols / 2f)
                val ny = (r - (rows - 1) / 2f) / (rows / 2f)
                val dist = hypot(nx * 0.72f, ny * 0.55f)
                val fade = min(1f, max(0.28f, (1.15f - dist) / 0.55f))
                val lineColor = baseLineColor.copy(alpha = (if (isDark) 0.085f else 0.075f) * fade)
                val x0 = startX + c * cellPx
                val y0 = startY + r * cellPx
                drawLine(lineColor, Offset(x0, y0), Offset(x0 + cellPx, y0), strokeWidth = strokePx)
                drawLine(lineColor, Offset(x0, y0), Offset(x0, y0 + cellPx), strokeWidth = strokePx)
                if (r % 4 == 0 && c % 4 == 0) {
                    val nodeColor = palette.node.copy(alpha = (if (isDark) 0.34f else 0.24f) * fade)
                    drawLine(nodeColor, Offset(x0 - tickPx, y0), Offset(x0 + tickPx, y0), strokeWidth = strokePx * 1.2f)
                    drawLine(nodeColor, Offset(x0, y0 - tickPx), Offset(x0, y0 + tickPx), strokeWidth = strokePx * 1.2f)
                }
            }
        }
    }
}

/**
 * Root backdrop scene:
 * - When Liquid Glass is active: wraps content inside `GlassSweepHost` -> `GlassPopupOverlayHost`
 *   -> `GlassBackdropHost(staticBackdrop = true)` backed by `LiquidGlassArchitecturalCanvas` so
 *   every `GlassCard`, `GlassButton`, `GlassInput`, `GlassTabs`, `GlassDialog`, and popup samples
 *   a live GPU `GraphicsLayer` backdrop with zero cross-window replay and zero per-frame backdrop cost.
 * - When Liquid Glass is NOT active: renders a plain `Box` with `Ink.paper` (zero overhead and
 *   zero visual bleed into other design modes).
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
    val palette = LocalLiquidGlassPalette.current
    val toastController = rememberGlassToastController()
    GlassSweepHost(modifier = modifier.fillMaxSize()) {
        GlassPopupOverlayHost(modifier = Modifier.fillMaxSize()) {
            GlassBackdropHost(
                modifier = Modifier.fillMaxSize(),
                surfaceColor = palette.stage,
                isDark = palette.isDark,
                staticBackdrop = true,
                backdropKey = palette.isDark,
                backdrop = { LiquidGlassArchitecturalCanvas() },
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
 * Records [pageContent] into a live GPU `GraphicsLayer` with strict density/bounds/release guards
 * so the floating `LiquidGlassTopBar` and `LiquidGlassDock` refract scrolling cards underneath
 * while hitting `GlassLensCache` (~0.02ms GPU blit) whenever content is at rest.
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
    val liveLayer = rememberGraphicsLayer()
    val liveState = remember(liveLayer) { GlassBackdropState(liveLayer) }
    val liveCohesion = remember { GlassCohesionRegistry() }

    SideEffect {
        if (liveState.surfaceColor != palette.stage) liveState.surfaceColor = palette.stage
        if (liveState.isDark != palette.isDark) liveState.isDark = palette.isDark
    }

    DisposableEffect(liveState) {
        onDispose {
            liveState.hasContent = false
        }
    }

    val notifyScroll: () -> Unit = remember(liveState) {
        {
            liveState.contentVersion += 1L
            liveState.frameTick += 1L
        }
    }
    LaunchedEffect(refreshKey, liveState) {
        liveState.contentVersion += 1L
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
                    if (size.width >= 1f && size.height >= 1f && !liveLayer.isReleased) {
                        val wPx = size.width.roundToInt().coerceIn(1, 4096)
                        val hPx = size.height.roundToInt().coerceIn(1, 4096)
                        liveLayer.record(
                            density = safeDensity,
                            layoutDirection = layoutDirection,
                            size = IntSize(wPx, hPx),
                        ) {
                            this@drawWithContent.drawContext.density = safeDensity
                            this@drawWithContent.drawContent()
                        }
                        liveState.hasContent = true
                        liveState.contentVersion++
                        drawLayer(liveLayer)
                    } else {
                        this@drawWithContent.drawContent()
                    }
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
 * Standardized frosted `GlassCard` wrapper built directly on `com.onemorethink.liquidglass.components.GlassCard`.
 * Keeps `live = false` by default so idle cards inside `LazyColumn` hit `GlassLensCache` (~0.02ms GPU blit).
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    preset: GlassStylePreset? = null,
    tinted: Boolean = false,
    tintedColor: Color = LiquidGlassTokens.accentSolid,
    blur: Float = 3.5f,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    GlassCard(
        modifier = modifier,
        preset = preset,
        material = preset?.material ?: if (tinted) GlassMaterial.Tinted else GlassMaterial.Clear,
        tintedColor = preset?.tintedColor ?: tintedColor,
        blur = blur,
        cornerRadius = cornerRadius,
        live = false,
        optics = preset?.optics ?: GlassOptics.Card,
        contentAlignment = contentAlignment,
        content = content,
    )
}

/**
 * Floating frosted chrome surface (`GlassOptics.Surface` with subtle curved bezel glint) used for
 * floating toolbars, bottom dock shell, and floating map overlays.
 */
@Composable
fun LiquidGlassChromeSurface(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 999.dp,
    blur: Float = 10f,
    tint: Float = 0.60f,
    elevation: Dp = 18.dp,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    GlassLayerBox(
        modifier = modifier.shadow(
            elevation = elevation,
            shape = RoundedCornerShape(cornerRadius),
            ambientColor = Color.Black.copy(alpha = 0.10f),
            spotColor = Color.Black.copy(alpha = 0.15f),
            clip = false,
        ),
        material = GlassMaterial.Clear,
        tint = tint,
        blur = blur,
        cornerRadius = cornerRadius,
        swell = false,
        pull = false,
        isButton = false,
        live = false,
        optics = GlassOptics.Surface,
        contentAlignment = contentAlignment,
        content = content,
    )
}

/**
 * Floating Liquid Glass Top Bar built with `LiquidGlassChromeSurface` and cohesive `GlassButton`
 * action pills from `com.onemorethink.liquidglass`.
 */
@Composable
fun LiquidGlassTopBar(model: AppModel, modifier: Modifier = Modifier) {
    val palette = LocalLiquidGlassPalette.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        LiquidGlassChromeSurface(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth(),
            cornerRadius = 999.dp,
            blur = 10f,
            tint = if (palette.isDark) 0.56f else 0.62f,
            elevation = 16.dp,
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .padding(start = 16.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_logo_mark),
                    contentDescription = "Wusper ETA",
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(palette.foreground),
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(9.dp))
                BasicText(
                    "Wusper ETA",
                    style = Ink.title.copy(
                        color = palette.foreground,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.weight(1f))
                GlassButton(
                    onClick = { model.widgetSizes = !model.widgetSizes },
                    preset = if (model.widgetSizes) GlassStyles.Sapphire else GlassStyles.AppleDefault,
                    contentColor = if (model.widgetSizes) Color.White else palette.foreground,
                    size = GlassButtonSize.Sm,
                    icon = {
                        Glyph(
                            Glyphs.widget,
                            stringResource(R.string.widget_add),
                            if (model.widgetSizes) Color.White else palette.foreground,
                            16.dp,
                        )
                    },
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
                        icon = {
                            Glyph(Glyphs.close, stringResource(R.string.cd_close), Color.White, 16.dp)
                        },
                    )
                } else {
                    GlassButton(
                        onClick = { model.openSettings() },
                        preset = GlassStyles.AppleDefault,
                        contentColor = palette.foreground,
                        size = GlassButtonSize.Sm,
                        icon = {
                            Glyph(Glyphs.settings, stringResource(R.string.settings), palette.foreground, 16.dp)
                        },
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
 * Floating Liquid Glass Bottom Dock:
 * - Outer floating capsule rendered with `LiquidGlassChromeSurface` that refracts scrolling cards underneath.
 * - Inner 5-tab bar powered directly by `GlassLensContainer` (exact engine of `GlassTabs`):
 *   tapping or dragging lifts a live magnifying, chromatically refracting AGSL glass lens across
 *   the 5 tabs with native tactile haptics.
 */
@Composable
fun LiquidGlassDock(
    tab: Tab,
    onSelect: (Tab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLiquidGlassPalette.current
    val isDark = LocalGlassIsDark.current
    val density = LocalDensity.current.density
    val lensState = rememberGlassLensState()
    val slotMap = remember { mutableStateMapOf<Any, GlassLensSlot>() }

    val pillBg = if (isDark) Color(0xFF2B2F3A) else Color.White
    val selectedInk = if (isDark) Color.White else palette.brandSolid
    val unselectedInk = if (isDark) Color(0xFF9EA2B0) else Color(0xFF5D606C)
    val itemHeight = if (Ink.isElder) 60.dp else 54.dp
    val padDp = 5f
    val slots = liquidDockItems.mapNotNull { slotMap[it.tab] }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        LiquidGlassChromeSurface(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth(),
            cornerRadius = 999.dp,
            blur = 12f,
            tint = if (isDark) 0.58f else 0.64f,
            elevation = 20.dp,
        ) {
            GlassLensContainer(
                slots = slots,
                selectedKey = tab,
                onSelect = { key ->
                    (key as? Tab)?.let(onSelect)
                },
                vertical = false,
                highlightColor = pillBg,
                surfaceColor = palette.stage,
                state = lensState,
                modifier = Modifier.fillMaxWidth(),
                trackContent = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(padDp.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            liquidDockItems.forEach { item ->
                                val selected = item.tab == tab
                                val fg = if (selected && !lensState.active) selectedInk else unselectedInk
                                val label = stringResource(item.labelRes)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .onGloballyPositioned { coords ->
                                            if (!coords.isAttached) return@onGloballyPositioned
                                            val p = coords.positionInParent()
                                            val w = coords.size.width / density
                                            val h = coords.size.height / density
                                            slotMap[item.tab] = GlassLensSlot(
                                                key = item.tab,
                                                cxDp = p.x / density + w / 2f + padDp,
                                                cyDp = p.y / density + h / 2f + padDp,
                                                wDp = w,
                                                hDp = h,
                                                radiusDp = null,
                                            )
                                        }
                                        .height(itemHeight)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (selected && !lensState.active) pillBg else Color.Transparent)
                                        .clickable(
                                            interactionSource = remember(item.tab) { MutableInteractionSource() },
                                            indication = null,
                                        ) { onSelect(item.tab) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    DockTabGlyphAndLabel(item.icon, label, fg)
                                }
                            }
                        }
                    }
                },
                selectedOverlayContent = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(padDp.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            liquidDockItems.forEach { item ->
                                val label = stringResource(item.labelRes)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(itemHeight),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    DockTabGlyphAndLabel(item.icon, label, selectedInk)
                                }
                            }
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun DockTabGlyphAndLabel(icon: ImageVector, label: String, color: Color) {
    CompositionLocalProvider(LocalContentColor provides color) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 4.dp),
        ) {
            Glyph(icon, label, color, if (Ink.isElder) 21.dp else 19.dp)
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                fontSize = if (Ink.isElder) 12.sp else 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 13.sp,
            )
        }
    }
}

/**
 * Notice banner rendered directly with `GlassCard` (`com.onemorethink.liquidglass.components.GlassCard`).
 */
@Composable
fun LiquidGlassNotice(text: String, modifier: Modifier = Modifier) {
    val palette = LocalLiquidGlassPalette.current
    LiquidGlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 22.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Glyph(Glyphs.liquidGlass, null, palette.brand, 18.dp)
            Text(
                text = text,
                color = palette.mutedForeground,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 18.sp,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * Selection indicator built directly with `com.onemorethink.liquidglass.controls.GlassCheckbox`
 * (real AGSL refracting glass cap + animated stroke-drawn checkmark).
 */
@Composable
fun LiquidGlassCapBadge(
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
        size = GlassCheckboxSize.Md,
        shape = GlassCheckboxShape.Circle,
        accentColor = palette.brand,
        disabled = !enabled,
    )
}

/**
 * Boolean toggle built directly with `com.onemorethink.liquidglass.controls.GlassSwitch`
 * (real AGSL refracting flipping knob with `lensScale = 1.55` + flick physics).
 */
@Composable
fun LiquidGlassToggleSwitch(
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
        size = GlassSwitchSize.Md,
        accentColor = palette.brand,
        disabled = !enabled,
    )
}
