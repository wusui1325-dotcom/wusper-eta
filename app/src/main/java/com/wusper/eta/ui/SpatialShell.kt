package com.wusper.eta.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.components.GlassTabOption
import com.onemorethink.liquidglass.components.GlassTabs
import com.onemorethink.liquidglass.components.GlassTabsSize
import com.onemorethink.liquidglass.engine.GlassSwapText
import com.wusper.eta.R
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.Help
import com.wusper.eta.data.PlayUpdate
import com.wusper.eta.data.Tab
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

internal val SpatialTopOverlayClearance: Dp = 66.dp
internal val SpatialBottomOverlayClearance: Dp = 98.dp

private enum class SpatialBodyStage { Tabs, Search, Settings, Map }

private data class SpatialDockSlot(val tab: Tab, val icon: ImageVector, val labelRes: Int)

// Reordered spatial primary dock: Bus -> Rail -> Saved -> Nav (Search floats as its own detached iOS 26 orb!).
private val spatialPrimaryTabs = listOf(
    SpatialDockSlot(Tab.Bus, Glyphs.bus, R.string.tab_bus),
    SpatialDockSlot(Tab.Mtr, Glyphs.mtr, R.string.tab_mtr),
    SpatialDockSlot(Tab.Saved, Glyphs.saved, R.string.tab_saved),
    SpatialDockSlot(Tab.Nav, Glyphs.nav, R.string.tab_nav),
)

/**
 * Rebuilt Apple iOS 26 Spatial Main Shell:
 * - Top: Floating Dynamic Status & HK Clock Pill (left, tap to live-sync) + Circular Glass Utility Orbs (right).
 * - Center: Fluid HorizontalPager across the 4 core tabs + Spotlight Search overlay + Settings/Map stages.
 * - Bottom: Signature iOS 26 Asymmetric Dual-Island Dock — 4-slot floating glass capsule + detached floating Search orb.
 */
@Composable
internal fun SpatialMainShell(model: AppModel) {
    val theme = rememberSpatialTheme()
    var lastPrimaryTab by remember {
        mutableStateOf(if (model.tab == Tab.Search) Tab.Bus else model.tab)
    }
    LaunchedEffect(model.tab) {
        if (model.tab != Tab.Search) lastPrimaryTab = model.tab
    }

    val bodyStage = when {
        model.showSettings -> SpatialBodyStage.Settings
        model.showMap -> SpatialBodyStage.Map
        model.tab == Tab.Search -> SpatialBodyStage.Search
        else -> SpatialBodyStage.Tabs
    }

    val pagerState = rememberPagerState(
        initialPage = spatialPrimaryTabs.indexOfFirst { it.tab == lastPrimaryTab }.coerceAtLeast(0),
    ) { spatialPrimaryTabs.size }

    LaunchedEffect(model.tab) {
        val idx = spatialPrimaryTabs.indexOfFirst { it.tab == model.tab }
        if (idx >= 0 && (pagerState.settledPage != idx || pagerState.currentPage != idx || pagerState.targetPage != idx)) {
            if (Ink.reduceMotion) pagerState.scrollToPage(idx) else pagerState.animateScrollToPage(idx)
        }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collectLatest { page ->
            val next = spatialPrimaryTabs.getOrNull(page)?.tab ?: return@collectLatest
            if (model.tab != Tab.Search && model.tab != next) {
                model.select(next)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (!theme.isGlass && !Ink.isStandard) Modifier.background(theme.canvas) else Modifier),
    ) {
        AnimatedContent(
            targetState = bodyStage,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                if (Ink.reduceMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                }
            },
            label = "spatialMainBody",
        ) { stage ->
            when (stage) {
                SpatialBodyStage.Settings -> SettingsPane(model)
                SpatialBodyStage.Map -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(top = SpatialTopOverlayClearance)
                        .navigationBarsPadding(),
                ) {
                    MapPane(model)
                }
                SpatialBodyStage.Search -> SpatialSearchPane(model)
                SpatialBodyStage.Tabs -> HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 0,
                    userScrollEnabled = true,
                ) { page ->
                    when (spatialPrimaryTabs[page].tab) {
                        Tab.Bus -> SpatialBusHome(model)
                        Tab.Mtr -> SpatialMtrHome(model)
                        Tab.Saved -> SpatialSavedPane(model)
                        Tab.Nav -> SpatialNavPane(model)
                        Tab.Search -> SpatialSearchPane(model)
                    }
                }
            }
        }

        // Top Floating Chrome: Dynamic Live Status + HK Clock Pill (left) & Circular Glass Orbs (right)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
        ) {
            SpatialTopChrome(model)
            SpatialUpdateBanner()
            AnimatedVisibility(
                visible = model.widgetSizes,
                enter = if (Ink.reduceMotion) EnterTransition.None else expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
                exit = if (Ink.reduceMotion) ExitTransition.None else shrinkVertically(tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(140)),
            ) {
                WidgetSizeRow { model.widgetSizes = false }
            }
        }

        // Bottom Floating Asymmetric Dual-Island Dock (Main 4-Tab Capsule + Detached Search Orb)
        AnimatedVisibility(
            visible = !model.showSettings && !model.showMap,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = if (Ink.reduceMotion) EnterTransition.None else slideInVertically(tween(240)) { it } + fadeIn(tween(200)),
            exit = if (Ink.reduceMotion) ExitTransition.None else slideOutVertically(tween(180)) { it } + fadeOut(tween(140)),
        ) {
            SpatialDualIslandDock(
                activeTab = model.tab,
                lastPrimaryTab = lastPrimaryTab,
                onSelect = { model.select(it) },
                onToggleSearch = {
                    if (model.tab == Tab.Search) model.select(lastPrimaryTab) else model.select(Tab.Search)
                },
            )
        }
    }
}

@Composable
private fun SpatialTopChrome(model: AppModel) {
    val theme = rememberSpatialTheme()
    val hkZone = remember { ZoneId.of("Asia/Hong_Kong") }
    val hkFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(5_000L)
            nowMs = System.currentTimeMillis()
        }
    }
    val clockText = remember(nowMs / 15_000L) {
        hkFmt.format(ZonedDateTime.now(hkZone))
    }
    val ageSec = if (model.lastUpdatedAt <= 0L) -1L else ((nowMs - model.lastUpdatedAt) / 1000L).coerceAtLeast(0L)
    val statusText = when {
        model.refreshing -> stringResource(R.string.live_syncing)
        ageSec < 0L || ageSec < 10L -> stringResource(R.string.live_now)
        ageSec < 60L -> stringResource(R.string.live_sec, ageSec.toInt())
        else -> stringResource(R.string.live_min, (ageSec / 60L).toInt().coerceAtLeast(1))
    }
    val spinAngle = if (model.refreshing && !Ink.reduceMotion) {
        val t = rememberInfiniteTransition(label = "spatialSyncSpin")
        t.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(820, easing = LinearEasing)),
            label = "spatialSpinAngle",
        )
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // Left: Dynamic Island–inspired floating Live Clock + Sync Status pill (tap to refresh)
            SpatialChromeCapsule(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .height(44.dp),
                cornerRadius = 999.dp,
                elevation = 14.dp,
            ) {
                Row(
                    modifier = Modifier
                        .clickable(remember { MutableInteractionSource() }, null) { model.refresh() }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LivePulseDot(active = !model.refreshing, size = 6.5.dp, color = theme.liveGreen)
                    Spacer(Modifier.width(7.dp))
                    BasicText(
                        text = clockText,
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Bold,
                            fontSize = (13.5f * Ink.effectiveScale).sp,
                            color = theme.ink,
                            fontFeatureSettings = "tnum",
                        ),
                        maxLines = 1,
                    )
                    Box(
                        Modifier
                            .padding(horizontal = 8.dp)
                            .width(1.dp)
                            .height(12.dp)
                            .background(theme.hairline),
                    )
                    if (theme.isGlass && !Ink.reduceMotion) {
                        GlassSwapText(
                            text = statusText,
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Medium,
                                fontSize = (12.5f * Ink.effectiveScale).sp,
                                color = theme.inkSecondary,
                            ),
                            color = theme.inkSecondary,
                        )
                    } else {
                        BasicText(
                            text = statusText,
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Medium,
                                fontSize = (12.5f * Ink.effectiveScale).sp,
                                color = theme.inkSecondary,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(7.dp))
                    Box(
                        Modifier.graphicsLayer { rotationZ = spinAngle?.value ?: 0f },
                    ) {
                        Glyph(Glyphs.refresh, stringResource(R.string.cd_refresh), theme.inkSecondary, 13.5.dp)
                    }
                }
            }

            Spacer(Modifier.width(10.dp))

            // Right: Circular Floating Glass Utility Orbs
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SpatialOrbButton(
                    icon = Glyphs.widget,
                    cd = stringResource(R.string.widget_add),
                    selected = model.widgetSizes,
                    size = 44.dp,
                    iconSize = 18.dp,
                ) { model.widgetSizes = !model.widgetSizes }

                if (model.started && !model.pinSupported) {
                    HelpMark { model.help = Help.WidgetPin }
                }

                when {
                    model.showSettings -> {
                        SpatialOrbButton(
                            icon = Glyphs.close,
                            cd = stringResource(R.string.cd_close),
                            selected = true,
                            size = 44.dp,
                            iconSize = 18.dp,
                        ) { model.closeSettings() }
                    }
                    model.showMap -> {
                        SpatialOrbButton(
                            icon = Glyphs.close,
                            cd = stringResource(R.string.cd_close),
                            selected = true,
                            size = 44.dp,
                            iconSize = 18.dp,
                        ) { model.closeMap() }
                    }
                    else -> {
                        SpatialOrbButton(
                            icon = Glyphs.settings,
                            cd = stringResource(R.string.settings),
                            selected = false,
                            size = 44.dp,
                            iconSize = 18.dp,
                        ) { model.openSettings() }
                    }
                }
            }
        }
    }
}

/**
 * Signature Apple iOS 26 Asymmetric Dual-Island Bottom Navigation:
 * - Left: 4-slot floating refracting glass dock (Bus / Rail / Saved / Nav)
 * - Right: Detached circular floating Search orb (58dp)
 */
@Composable
private fun SpatialDualIslandDock(
    activeTab: Tab,
    lastPrimaryTab: Tab,
    onSelect: (Tab) -> Unit,
    onToggleSearch: () -> Unit,
) {
    val theme = rememberSpatialTheme()
    val searchActive = activeTab == Tab.Search
    val highlightedPrimary = if (searchActive) lastPrimaryTab else activeTab

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 540.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Left Main 4-Slot Floating Capsule
            SpatialChromeCapsule(
                modifier = Modifier.weight(1f),
                cornerRadius = 999.dp,
                elevation = 20.dp,
            ) {
                if (theme.isGlass) {
                    val options = spatialPrimaryTabs.map { slot ->
                        val label = stringResource(slot.labelRes)
                        GlassTabOption(
                            value = slot.tab,
                            label = label,
                            icon = {
                                Glyph(
                                    slot.icon,
                                    label,
                                    LocalContentColor.current,
                                    if (Ink.isElder) 21.dp else 19.dp,
                                )
                            },
                        )
                    }
                    GlassTabs(
                        options = options,
                        value = if (searchActive) null else highlightedPrimary,
                        onValueChange = onSelect,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        size = GlassTabsSize.Dock,
                        highlightColor = if (theme.isDark) Color(0xFF343D4F) else Color.White,
                        selectedTextColor = if (theme.isDark) Color.White else Color(0xFF0A0D14),
                        unselectedTextColor = if (theme.isDark) Color(0xFFD0D8E6) else Color(0xFF394354),
                        equalWidth = true,
                    )
                } else {
                    SpatialClassicSlidingDock(
                        activeTab = if (searchActive) null else highlightedPrimary,
                        onSelect = onSelect,
                    )
                }
            }

            // Right Detached Circular Floating Search Orb (iOS 26 Spotlight trigger!)
            SpatialOrbButton(
                icon = if (searchActive) Glyphs.close else Glyphs.search,
                cd = stringResource(if (searchActive) R.string.cd_close else R.string.tab_search),
                selected = searchActive,
                size = 58.dp,
                iconSize = 22.dp,
                onClick = onToggleSearch,
            )
        }
    }
}

@Composable
private fun SpatialClassicSlidingDock(
    activeTab: Tab?,
    onSelect: (Tab) -> Unit,
) {
    val theme = rememberSpatialTheme()
    val selectedIdx = spatialPrimaryTabs.indexOfFirst { it.tab == activeTab }
    val animIdx by animateFloatAsState(
        targetValue = selectedIdx.coerceAtLeast(0).toFloat(),
        animationSpec = if (Ink.reduceMotion) tween(0) else spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "spatialDockPill",
    )
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .padding(horizontal = 5.dp, vertical = 5.dp),
    ) {
        val slotW = maxWidth / spatialPrimaryTabs.size
        val stepPx = with(LocalDensity.current) { slotW.toPx() }
        if (selectedIdx >= 0) {
            Box(
                Modifier
                    .graphicsLayer { translationX = animIdx * stepPx }
                    .width(slotW)
                    .fillMaxHeight()
                    .clip(PillShape)
                    .background(theme.accentSoft)
                    .border(0.75.dp, theme.accent.copy(alpha = 0.28f), PillShape),
            )
        }
        Row(Modifier.fillMaxSize()) {
            spatialPrimaryTabs.forEach { slot ->
                val selected = slot.tab == activeTab
                val fg = if (selected) theme.accent else theme.inkSecondary
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(PillShape)
                        .clickable(remember { MutableInteractionSource() }, null) { onSelect(slot.tab) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Glyph(slot.icon, stringResource(slot.labelRes), fg, if (Ink.isElder) 21.dp else 19.dp)
                    Spacer(Modifier.height(2.dp))
                    BasicText(
                        text = stringResource(slot.labelRes),
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = (10.5f * Ink.effectiveScale).sp,
                            color = fg,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SpatialUpdateBanner() {
    if (!PlayUpdate.showBanner) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = context as? android.app.Activity
    val theme = rememberSpatialTheme()
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        SpatialGlassDeck(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 20.dp,
            tinted = true,
            tintedColor = theme.accent,
            interactive = true,
            elevation = 8.dp,
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { activity?.let { PlayUpdate.openUpdate(it) } }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Glyph(Glyphs.sparkle, null, Color.White, 16.dp)
                Spacer(Modifier.width(8.dp))
                BasicText(
                    stringResource(R.string.update_available),
                    style = Ink.body.copy(color = Color.White, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f))
                        .clickable(remember { MutableInteractionSource() }, null) { PlayUpdate.dismiss() },
                    contentAlignment = Alignment.Center,
                ) {
                    Glyph(Glyphs.close, stringResource(R.string.update_dismiss), Color.White, 13.dp)
                }
            }
        }
    }
}
