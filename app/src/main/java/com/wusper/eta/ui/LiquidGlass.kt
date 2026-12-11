package com.wusper.eta.ui

import com.onemorethink.liquidglass.components.rememberGlassToastController
import com.onemorethink.liquidglass.components.LocalGlassToast
import com.onemorethink.liquidglass.components.GlassToaster
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.components.GlassButton
import com.onemorethink.liquidglass.components.GlassButtonSize
import com.onemorethink.liquidglass.components.GlassCard
import com.onemorethink.liquidglass.controls.GlassCheckbox
import com.onemorethink.liquidglass.controls.GlassCheckboxShape
import com.onemorethink.liquidglass.controls.GlassCheckboxSize
import com.onemorethink.liquidglass.controls.GlassSwitch
import com.onemorethink.liquidglass.controls.GlassSwitchSize
import com.onemorethink.liquidglass.effects.GlassSweepHost
import com.onemorethink.liquidglass.engine.GlassBackdropHost
import com.onemorethink.liquidglass.engine.GlassBackdropState
import com.onemorethink.liquidglass.engine.GlassCohesionRegistry
import com.onemorethink.liquidglass.engine.GlassLayerBox
import com.onemorethink.liquidglass.engine.GlassLensContainer
import com.onemorethink.liquidglass.engine.GlassLensSlot
import com.onemorethink.liquidglass.engine.GlassMaterial
import com.onemorethink.liquidglass.engine.GlassOptics
import com.onemorethink.liquidglass.engine.GlassTempo
import com.onemorethink.liquidglass.engine.LocalGlassBackdrop
import com.onemorethink.liquidglass.engine.LocalGlassCohesion
import com.onemorethink.liquidglass.engine.LocalGlassIsDark
import com.onemorethink.liquidglass.engine.LocalGlassSurfaceColor
import com.onemorethink.liquidglass.engine.LocalGlassTempo
import com.onemorethink.liquidglass.engine.rememberGlassLensState
import com.wusper.eta.R
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.Help
import com.wusper.eta.data.Tab
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Exact 1:1 light and dark design tokens from `SiteTheme.kt` (`liquid-glass-kotlin` /
 * liquidglass.onemorethink.dev). ColorTheme overrides are disabled whenever Liquid Glass is active.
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
        foreground = Color(0xFF0B0B0C),
        muted = Color(0xFFF3F3F5),
        mutedForeground = Color(0xFF66666E),
        faint = Color(0xFF6E6E75),
        border = Color(0x14000000),
        borderStrong = Color(0x24000000),
        stage = Color(0xFFECECEE),
        code = Color(0xFFF6F6F7),
        surface = Color(0xFFFFFFFF),
        brand = Color(0xFF3291FF),
        brandSolid = Color(0xFF0A6CFF),
        ring = Color(0xFF2788F5),
        rail = Color(0x130A1428),
        node = Color(0x330A1428),
        well = Color(0x0E000000),
    )

    val Dark = LiquidGlassPalette(
        isDark = true,
        background = Color(0xFF08090A),
        foreground = Color(0xFFF4F4F5),
        muted = Color(0xFF131416),
        mutedForeground = Color(0xFF8E8F98),
        faint = Color(0xFF7C7D85),
        border = Color(0x13FFFFFF),
        borderStrong = Color(0x24FFFFFF),
        stage = Color(0xFF121315),
        code = Color(0xFF0D0E10),
        surface = Color(0xFF1C1D21),
        brand = Color(0xFF3291FF),
        brandSolid = Color(0xFF0A6CFF),
        ring = Color(0xFF3291FF),
        rail = Color(0x14DCE6FF),
        node = Color(0x3DDCE6FF),
        well = Color(0x12FFFFFF),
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
 * Provides exact `com.onemorethink.liquidglass` CompositionLocals (`LocalGlassIsDark`,
 * `LocalGlassSurfaceColor`, `LocalGlassTempo`) matching `LiquidGlassSiteTheme` in `SiteTheme.kt`.
 */
@Composable
fun LiquidGlassThemeHost(
    dark: Boolean,
    content: @Composable () -> Unit,
) {
    val palette = LiquidGlassPalettes.forTheme(dark)
    val tempo = if (Ink.reduceMotion) GlassTempo.Quick else GlassTempo.Default
    CompositionLocalProvider(
        LocalLiquidGlassPalette provides palette,
        LocalGlassIsDark provides dark,
        LocalGlassSurfaceColor provides palette.stage,
        LocalGlassTempo provides tempo,
        content = content,
    )
}

/**
 * Exact 1:1 architectural fine grid (`40dp` cells, `0.11f` black/white lines, smooth radial edge
 * fade) from `SiteTheme.kt` (`FineArchitecturalGrid`), tiled across the full viewport so every
 * clear & frosted glass rim visibly bends the grid lines behind it.
 */
@Composable
fun LiquidGlassArchitecturalCanvas(
    modifier: Modifier = Modifier,
    cellSizeDp: Float = 40f,
) {
    val palette = LocalLiquidGlassPalette.current
    val baseLineColor = if (palette.isDark) Color.White else Color.Black

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(palette.stage),
    ) {
        val cellPx = cellSizeDp * density
        if (cellPx <= 1f) return@Canvas
        val cols = max(13, ceil(size.width / cellPx).toInt() + 2)
        val rows = max(9, ceil(size.height / cellPx).toInt() + 2)
        val gridW = cols * cellPx
        val gridH = rows * cellPx
        val startX = (size.width - gridW) / 2f
        val startY = (size.height - gridH) / 2f
        val strokePx = 1f * density

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val nx = (c - (cols - 1) / 2f) / (cols / 2f)
                val ny = (r - (rows - 1) / 2f) / (rows / 2f)
                val dist = hypot(nx * 0.72f, ny * 0.55f)
                val fade = min(1f, max(0.32f, (1.15f - dist) / 0.55f))
                val lineColor = baseLineColor.copy(alpha = 0.095f * fade)
                val x0 = startX + c * cellPx
                val y0 = startY + r * cellPx
                drawLine(lineColor, Offset(x0, y0), Offset(x0 + cellPx, y0), strokeWidth = strokePx)
                drawLine(lineColor, Offset(x0, y0), Offset(x0, y0 + cellPx), strokeWidth = strokePx)
            }
        }
    }
}

/**
 * Root backdrop scene:
 * - When Liquid Glass is active: wraps content inside `GlassBackdropHost` backed by
 *   `LiquidGlassArchitecturalCanvas` so every `GlassCard`, `GlassButton`, `GlassInput`,
 *   `GlassTabs`, and `GlassDialog` samples a live GPU `GraphicsLayer` backdrop!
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
        GlassBackdropHost(
            modifier = Modifier.fillMaxSize(),
            surfaceColor = palette.stage,
            isDark = palette.isDark,
            staticBackdrop = true,
            backdrop = { LiquidGlassArchitecturalCanvas() },
            overlay = {
                CompositionLocalProvider(LocalGlassToast provides toastController) {
                    content()
                    if (toastController.items.isNotEmpty()) {
                        GlassToaster(
                            controller = toastController,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 94.dp),
                        )
                    }
                }
            },
        )
    }
}

/**
 * Live overlay host for `MainShell` pure-Compose pages (`Tabs` and `Settings`):
 * Records [pageContent] into a live GPU `GraphicsLayer` so the floating `LiquidGlassTopBar` and
 * floating `LiquidGlassDock` in [floatingChrome] refract and blur the actual scrolling arrival
 * cards & settings underneath them!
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
    liveState.surfaceColor = palette.stage
    liveState.isDark = palette.isDark

    val notifyScroll: () -> Unit = remember(liveState) {
        {
            liveState.frameTick += 1L
        }
    }
    LaunchedEffect(refreshKey, liveState) {
        liveState.frameTick++
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                liveState.originInRoot = coords.positionInRoot()
                liveState.sizePx = Size(coords.size.width.toFloat(), coords.size.height.toFloat())
            },
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawWithContent {
                    liveLayer.record {
                        this@drawWithContent.drawContext.density = safeDensity
                        this@drawWithContent.drawContent()
                    }
                    liveState.hasContent = true
                    drawLayer(liveLayer)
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
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 28.dp,
    tinted: Boolean = false,
    tintedColor: Color = LiquidGlassTokens.accentSolid,
    blur: Float = 3f,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    GlassCard(
        modifier = modifier,
        material = if (tinted) GlassMaterial.Tinted else GlassMaterial.Clear,
        tintedColor = tintedColor,
        blur = blur,
        cornerRadius = cornerRadius,
        optics = GlassOptics.Card,
        contentAlignment = contentAlignment,
        content = content,
    )
}

/**
 * Floating frosted chrome surface (`GlassOptics.Surface`, `blur = 10f`, `tint = 0.62f`) used for
 * floating toolbars, bottom dock shell, and floating map overlays.
 */
@Composable
fun LiquidGlassChromeSurface(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 999.dp,
    blur: Float = 10f,
    tint: Float = 0.62f,
    elevation: Dp = 18.dp,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    GlassLayerBox(
        modifier = modifier.shadow(
            elevation = elevation,
            shape = RoundedCornerShape(cornerRadius),
            ambientColor = Color.Black.copy(alpha = 0.10f),
            spotColor = Color.Black.copy(alpha = 0.14f),
            clip = false,
        ),
        material = GlassMaterial.Clear,
        tint = tint,
        blur = blur,
        cornerRadius = cornerRadius,
        swell = false,
        pull = false,
        isButton = false,
        optics = GlassOptics.Surface,
        contentAlignment = contentAlignment,
        content = content,
    )
}

/**
 * Floating Liquid Glass Top Bar styled strictly after `SiteHeader` (`SiteChrome.kt`) +
 * real `GlassLayerBox` (`GlassOptics.Surface`) & cohesive `GlassButton` icon pills (`COHESION`).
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
            tint = 0.62f,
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
                    material = if (model.widgetSizes) GlassMaterial.Tinted else GlassMaterial.Clear,
                    tintedColor = palette.brandSolid,
                    contentColor = if (model.widgetSizes) Color.White else palette.foreground,
                    size = GlassButtonSize.Sm,
                    tint = 0.35f,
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
                        material = GlassMaterial.Tinted,
                        tintedColor = palette.brandSolid,
                        contentColor = Color.White,
                        size = GlassButtonSize.Sm,
                        icon = {
                            Glyph(Glyphs.close, stringResource(R.string.cd_close), Color.White, 16.dp)
                        },
                    )
                } else {
                    GlassButton(
                        onClick = { model.openSettings() },
                        material = GlassMaterial.Clear,
                        contentColor = palette.foreground,
                        size = GlassButtonSize.Sm,
                        tint = 0.35f,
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
 * - Outer floating capsule rendered with `LiquidGlassChromeSurface` (`GlassOptics.Surface`) that
 *   refracts scrolling content underneath.
 * - Inner 5-tab bar powered directly by `GlassLensContainer` (exact engine of `GlassTabs`):
 *   tapping or dragging lifts a live magnifying, chromatically refracting AGSL glass lens across
 *   the 5 tabs (`+12% W`, `+35% H` swell, `magnify = 0.12`, `dispersion = 0.12`, arrival `GLOW`).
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

    val pillBg = if (isDark) Color(0xFF2E3036) else Color.White
    val selectedInk = if (isDark) Color.White else Color(0xFF0B0B0C)
    val unselectedInk = if (isDark) Color(0xFF9C9DA6) else Color(0xFF66666E)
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
            tint = 0.64f,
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
