package com.wusper.eta.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.foundation.Image
import androidx.compose.ui.text.style.TextOverflow
import com.wusper.eta.data.ColorTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Text
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import android.os.Build

import android.Manifest
import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.onemorethink.liquidglass.engine.GlassStyles
import com.onemorethink.liquidglass.popup.rememberGlassPopupOverlayController
import com.wusper.eta.R
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.PlayUpdate
import com.wusper.eta.data.DesignStyle
import com.wusper.eta.data.Tab
import kotlin.math.abs
import kotlin.math.roundToInt

private data class CapsuleItem(val tab: Tab, val icon: ImageVector, val label: Int)

private val capsuleItems by lazy {
    listOf(
        CapsuleItem(Tab.Saved, Glyphs.saved, R.string.tab_saved),
        CapsuleItem(Tab.Bus, Glyphs.bus, R.string.tab_bus),
        CapsuleItem(Tab.Mtr, Glyphs.mtr, R.string.tab_mtr),
        CapsuleItem(Tab.Search, Glyphs.search, R.string.tab_search),
        CapsuleItem(Tab.Nav, Glyphs.nav, R.string.tab_nav),
    )
}

private enum class RootStage { Main, Detail, Stop, Rail }
private enum class MainBodyStage { Tabs, Settings, Map }

@Composable
private fun WusperMaterialTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = Ink.night
    val theme = Ink.colorTheme
    val style = Ink.designStyle
    val liquidDark = Ink.liquidDark
    val scheme = remember(dark, theme, style, liquidDark) {
    when {
        style == DesignStyle.LiquidGlass -> {
            val lgDark = liquidDark
            val lp = LiquidGlassPalettes.forTheme(lgDark)
            if (lgDark) {
                darkColorScheme(
                    primary = lp.brand,
                    onPrimary = Color.White,
                    background = lp.stage,
                    onBackground = lp.foreground,
                    surface = lp.surface,
                    onSurface = lp.foreground,
                    surfaceVariant = lp.muted,
                    onSurfaceVariant = lp.mutedForeground,
                    outlineVariant = lp.border,
                )
            } else {
                lightColorScheme(
                    primary = lp.brand,
                    onPrimary = Color.White,
                    background = lp.stage,
                    onBackground = lp.foreground,
                    surface = lp.surface,
                    onSurface = lp.foreground,
                    surfaceVariant = lp.muted,
                    onSurfaceVariant = lp.mutedForeground,
                    outlineVariant = lp.border,
                )
            }
        }
        style == DesignStyle.Material && theme == ColorTheme.Mono && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        theme == ColorTheme.YellowPurple -> if (dark) {
            darkColorScheme(
                primary = Color(0xFFFFD54F),
                onPrimary = Color(0xFF1A0F2E),
                primaryContainer = Color(0xFF382661),
                onPrimaryContainer = Color(0xFFFFF0B8),
                secondaryContainer = Color(0xFF2F2150),
                onSecondaryContainer = Color(0xFFFFE58F),
                background = Color(0xFF150E24),
                surface = Color(0xFF1C1330),
            )
        } else {
            lightColorScheme(
                primary = Color(0xFF5623A8),
                onPrimary = Color(0xFFFFF5CC),
                primaryContainer = Color(0xFFFFF0B8),
                onPrimaryContainer = Color(0xFF32185E),
                secondaryContainer = Color(0xFFF7E5AD),
                onSecondaryContainer = Color(0xFF32185E),
                background = Color(0xFFFFFDF5),
                surface = Color(0xFFFFF8DF),
            )
        }
        theme == ColorTheme.DreamyVioletBlue -> if (dark) {
            darkColorScheme(
                primary = Color(0xFF969FFF),
                onPrimary = Color(0xFF10132A),
                primaryContainer = Color(0xFF2A2F5C),
                onPrimaryContainer = Color(0xFFE6E8FF),
                secondaryContainer = Color(0xFF25294D),
                onSecondaryContainer = Color(0xFFD5DAFF),
                background = Color(0xFF111326),
                surface = Color(0xFF161933),
            )
        } else {
            lightColorScheme(
                primary = Color(0xFF5B66E0),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFFE2E5FF),
                onPrimaryContainer = Color(0xFF272A57),
                secondaryContainer = Color(0xFFDFE3FF),
                onSecondaryContainer = Color(0xFF272A57),
                background = Color(0xFFF7F6FF),
                surface = Color(0xFFF0F2FF),
            )
        }
        theme == ColorTheme.GoogleAiEra -> if (dark) {
            darkColorScheme(
                primary = Color(0xFFB8D2FF),
                onPrimary = Color(0xFF07152E),
                primaryContainer = Color(0xFF192967),
                onPrimaryContainer = Color(0xFFD9E0F2),
                secondaryContainer = Color(0xFF17181B),
                onSecondaryContainer = Color(0xFFF2F3F5),
                background = Color(0xFF000000),
                surface = Color(0xFF0E0F12),
            )
        } else {
            lightColorScheme(
                primary = Color(0xFF0A4B78),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFFDBF1FF),
                onPrimaryContainer = Color(0xFF07223A),
                secondaryContainer = Color(0xFFF1F3F6),
                onSecondaryContainer = Color(0xFF1F1F1F),
                background = Color(0xFFFFFFFF),
                surface = Color(0xFFF7F8FA),
            )
        }
        else -> if (dark) darkColorScheme() else lightColorScheme()
    }
    }
    SideEffect {
        Ink.materialScheme = if (style == DesignStyle.Material) scheme else null
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun Root(model: AppModel, onFirstFrameReady: (() -> Unit)? = null) {
    val dark = isSystemInDarkTheme()
    SideEffect {
        if (Ink.night != dark) Ink.night = dark
    }
    LiquidGlassThemeHost(dark = dark) {
        if (onFirstFrameReady != null) {
            val backdropReady = isLiquidBackdropReady()
            LaunchedEffect(backdropReady) {
                if (!backdropReady) return@LaunchedEffect
                androidx.compose.runtime.withFrameNanos { }
                if (Ink.isLiquidGlass) {
                    // Allow one extra frame for FrostedBackdropRecorder & GlassLayerBox to commit their first AGSL frame.
                    androidx.compose.runtime.withFrameNanos { }
                }
                onFirstFrameReady()
            }
        }
        if (Ink.isMaterial) {
            WusperMaterialTheme {
                RootInner(model, dark)
            }
        } else {
            SideEffect {
                if (Ink.materialScheme != null) Ink.materialScheme = null
            }
            val fg = if (Ink.isLiquidGlass) LocalLiquidGlassPalette.current.foreground else Ink.black
            CompositionLocalProvider(LocalContentColor provides fg) {
                RootInner(model, dark)
            }
        }
    }
}

@Composable
private fun RootInner(model: AppModel, dark: Boolean) {
    val context = LocalContext.current
    val barDark = if (Ink.isLiquidGlass) Ink.liquidDark else dark
    SideEffect {
        val window = (context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !barDark
            isAppearanceLightNavigationBars = !barDark
        }
    }
    if (!model.onboardingDone) {
        OnboardingWizard(model)
        return
    }

    LaunchedEffect(Unit) {
        delay(4_000L)
        PlayUpdate.check(context)
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) model.locateGranted()
    }
    LaunchedEffect(model.started, model.onboardingDone) {
        if (!model.started || !model.onboardingDone) return@LaunchedEffect
        // AppModel.start() already pulled location when permitted; only launch system prompt if missing.
        if (!model.permitted(context)) permission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
    }
    val stage = when {
        model.detail != null -> RootStage.Detail
        model.stopPage != null -> RootStage.Stop
        model.rail != null -> RootStage.Rail
        else -> RootStage.Main
    }
    val uiReorg = Ink.uiReorg
    val edgeToEdge = Ink.isLiquidGlass || uiReorg
    val popupOverlay = rememberGlassPopupOverlayController()
    LiquidGlassRootScene(Modifier.fillMaxSize(), popupController = popupOverlay) {
        GaiEnergyField()
        val rootColMod = if (edgeToEdge) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
        }
        Column(rootColMod) {
            if (!edgeToEdge) {
                UpdateBanner()
            }
            AnimatedContent(
                targetState = stage,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    // Liquid Glass: never scale/slide the root host — GraphicsLayer transforms
                    // desync GlassLayer positionInRoot vs the static frosted backdrop (detail bg bug).
                    if (Ink.reduceMotion || Ink.isLiquidGlass) {
                        if (Ink.isLiquidGlass && !Ink.reduceMotion) {
                            fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                        } else {
                            EnterTransition.None togetherWith ExitTransition.None
                        }
                    } else {
                        val enteringOverlay = targetState != RootStage.Main && initialState == RootStage.Main
                        val glide = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                        if (enteringOverlay) {
                            (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                slideInVertically(tween(300, easing = glide)) { it / 14 } +
                                scaleIn(tween(300, easing = glide), initialScale = 0.98f))
                                .togetherWith(
                                    fadeOut(tween(180)) + scaleOut(tween(240), targetScale = 0.985f),
                                )
                        } else {
                            (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                scaleIn(tween(260, easing = glide), initialScale = 0.985f))
                                .togetherWith(
                                    fadeOut(tween(170)) + slideOutVertically(tween(220, easing = glide)) { it / 16 },
                                )
                        }
                    }
                },
                label = "rootStage",
            ) { current ->
                when (current) {
                    RootStage.Detail -> if (uiReorg) SpatialRouteDetailPane(model, Modifier.fillMaxSize()) else RouteDetailPane(model, Modifier.fillMaxSize())
                    RootStage.Stop -> if (uiReorg) SpatialStopBoardPane(model) else BoardPane(model)
                    RootStage.Rail -> if (uiReorg) SpatialRailPane(model, Modifier.fillMaxSize()) else RailPane(model, Modifier.fillMaxSize())
                    RootStage.Main -> if (uiReorg) SpatialMainShell(model) else MainShell(model)
                }
            }
            if (!edgeToEdge) {
                Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars))
            }
        }
        val help = model.help
        if (help != null) HelpSheet(help) { model.help = null }
    }
    val hasGlassPopup = Ink.isLiquidGlass && popupOverlay.hasOpenPopups
    val spatialSearchOpen = uiReorg && model.tab == Tab.Search && !model.showSettings && !model.showMap
    BackHandler(enabled = hasGlassPopup || model.help != null || model.detail != null || model.stopPage != null || model.rail != null || model.widgetSizes || model.widgetPage || model.showSettings || model.showMap || spatialSearchOpen) {
        when {
            hasGlassPopup -> popupOverlay.dismissTop()
            model.help != null -> model.help = null
            model.detail != null -> model.closeDetail()
            model.stopPage != null -> model.closeStopPage()
            model.rail != null -> model.closeRail()
            model.widgetSizes -> model.widgetSizes = false
            model.widgetPage -> model.widgetPage = false
            model.showSettings && model.settingsSection != null -> model.settingsSection = null
            model.showSettings -> model.closeSettings()
            model.showMap -> model.closeMap()
            spatialSearchOpen -> model.select(Tab.Bus)
        }
    }
}

@Composable
private fun MainShell(model: AppModel) {
    val bodyStage = when {
        model.showSettings -> MainBodyStage.Settings
        model.showMap -> MainBodyStage.Map
        else -> MainBodyStage.Tabs
    }
    if (Ink.isLiquidGlass) {
        if (bodyStage == MainBodyStage.Map) {
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize()) {
                    LiquidGlassTopBar(model)
                    UpdateBanner()
                    AnimatedVisibility(
                        visible = model.widgetSizes,
                        enter = if (Ink.reduceMotion) EnterTransition.None else expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
                        exit = if (Ink.reduceMotion) ExitTransition.None else shrinkVertically(tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(140)),
                    ) {
                        WidgetSizeRow { model.widgetSizes = false }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        MapPane(model)
                    }
                }
                LiquidGlassDock(
                    tab = model.tab,
                    onSelect = { model.select(it) },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
            return
        }
        Box(Modifier.fillMaxSize()) {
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
                label = "mainBodyGlass",
            ) { current ->
                when (current) {
                    MainBodyStage.Settings -> SettingsPane(model)
                    MainBodyStage.Tabs -> SectionBody(model)
                    MainBodyStage.Map -> MapPane(model)
                }
            }
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(),
            ) {
                LiquidGlassTopBar(model)
                UpdateBanner()
                AnimatedVisibility(
                    visible = model.widgetSizes,
                    enter = if (Ink.reduceMotion) EnterTransition.None else expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
                    exit = if (Ink.reduceMotion) ExitTransition.None else shrinkVertically(tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(140)),
                ) {
                    WidgetSizeRow { model.widgetSizes = false }
                }
            }
            AnimatedVisibility(
                visible = !model.showSettings,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = if (Ink.reduceMotion) EnterTransition.None else slideInVertically(tween(240)) { it } + fadeIn(tween(200)),
                exit = if (Ink.reduceMotion) ExitTransition.None else slideOutVertically(tween(180)) { it } + fadeOut(tween(140)),
            ) {
                LiquidGlassDock(tab = model.tab, onSelect = { model.select(it) })
            }
        }
        return
    }
    val streamTabs = remember { Tab.entries.toList() }
    val streamPagerState = rememberPagerState(
        initialPage = model.tab.ordinal.coerceIn(0, streamTabs.lastIndex),
    ) { streamTabs.size }
    val streamNav = Ink.isStandard
    // Capsule drag suppresses pager→tab sync so intermediate pages do not cancel programmatic scrolls.
    var capsuleDragging by remember { mutableStateOf(false) }
    if (streamNav) {
        LaunchedEffect(model.tab, capsuleDragging) {
            if (capsuleDragging) return@LaunchedEffect
            val target = model.tab.ordinal.coerceIn(0, streamTabs.lastIndex)
            // Do not early-return on isScrollInProgress — that dropped taps and left the pager stuck.
            // Interrupt any in-flight scroll and go to the selected tab.
            if (
                streamPagerState.settledPage != target ||
                streamPagerState.currentPage != target ||
                streamPagerState.targetPage != target
            ) {
                if (Ink.reduceMotion) streamPagerState.scrollToPage(target)
                else streamPagerState.animateScrollToPage(target)
            }
        }
        LaunchedEffect(streamPagerState) {
            // settledPage only advances when a scroll finishes, so intermediate pages during
            // animateScrollToPage do not rewrite model.tab and cancel the animation mid-flight.
            snapshotFlow { streamPagerState.settledPage to capsuleDragging }.collectLatest { (page, dragging) ->
                if (dragging) return@collectLatest
                val next = streamTabs.getOrNull(page) ?: return@collectLatest
                if (model.tab != next) model.select(next)
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(model)
        AnimatedVisibility(
            visible = model.widgetSizes,
            enter = if (Ink.reduceMotion) EnterTransition.None else expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
            exit = if (Ink.reduceMotion) ExitTransition.None else shrinkVertically(tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(140)),
        ) {
            WidgetSizeRow { model.widgetSizes = false }
        }
        AnimatedContent(
            targetState = bodyStage,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                if (Ink.reduceMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (fadeIn(tween(200)) + scaleIn(tween(240), initialScale = 0.985f))
                        .togetherWith(fadeOut(tween(150)))
                }
            },
            label = "mainBody",
        ) { current ->
            when (current) {
                MainBodyStage.Settings -> SettingsPane(model)
                MainBodyStage.Map -> MapPane(model)
                MainBodyStage.Tabs -> SectionBody(
                    model = model,
                    streamPagerState = if (streamNav) streamPagerState else null,
                    streamTabs = streamTabs,
                )
            }
        }
        AnimatedVisibility(
            visible = !model.showSettings,
            enter = if (Ink.reduceMotion) EnterTransition.None else expandVertically(tween(200)) + fadeIn(tween(180)),
            exit = if (Ink.reduceMotion) ExitTransition.None else shrinkVertically(tween(160)) + fadeOut(tween(120)),
        ) {
            when (Ink.designStyle) {
                DesignStyle.Material -> MaterialNavBar(model.tab) { model.select(it) }
                DesignStyle.Frameless -> FramelessBar(model.tab) { model.select(it) }
                DesignStyle.EditorialPaper -> EditorialNavBar(model.tab) { model.select(it) }
                DesignStyle.Standard -> CapsuleBar(
                    tab = model.tab,
                    onSelect = { model.select(it) },
                    pagerState = streamPagerState,
                    dragFollowEnabled = true,
                    onDragActiveChange = { capsuleDragging = it },
                )
                else -> CapsuleBar(tab = model.tab, onSelect = { model.select(it) })
            }
        }
    }
}

@Composable
private fun TopBar(model: AppModel) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_logo_mark),
                contentDescription = "Wusper ETA",
                contentScale = ContentScale.Fit,
                colorFilter = ColorFilter.tint(Ink.black),
                modifier = Modifier.size(if (Ink.isElder) 32.dp else 28.dp),
            )
            Spacer(Modifier.width(9.dp))
            BasicText("Wusper ETA", style = Ink.title)
            Spacer(Modifier.weight(1f))
            InkButton(
                Glyphs.widget,
                stringResource(R.string.widget_add),
                selected = model.widgetSizes,
                label = stringResource(R.string.widget_add),
            ) { model.widgetSizes = !model.widgetSizes }
            if (model.started && !model.pinSupported) {
                Spacer(Modifier.width(4.dp))
                HelpMark { model.help = com.wusper.eta.data.Help.WidgetPin }
            }
            Spacer(Modifier.width(6.dp))
            if (model.showSettings) {
                InkButton(Glyphs.close, stringResource(R.string.cd_close), label = stringResource(R.string.cd_close)) {
                    model.closeSettings()
                }
            } else {
                InkButton(Glyphs.settings, stringResource(R.string.settings), label = stringResource(R.string.settings)) {
                    model.openSettings()
                }
            }
        }
        Hair()
    }
}

@Composable
private fun SectionBody(
    model: AppModel,
    streamPagerState: PagerState? = null,
    streamTabs: List<Tab> = Tab.entries.toList(),
) {
    if (Ink.isLiquidGlass) {
        // Live finger-follow page swipe synced with GlassTabs dock.
        val tabs = remember { Tab.entries.toList() }
        val pagerState = rememberPagerState(initialPage = model.tab.ordinal.coerceIn(0, tabs.lastIndex)) { tabs.size }
        LaunchedEffect(model.tab) {
            val target = model.tab.ordinal.coerceIn(0, tabs.lastIndex)
            // Same fix as classic streamline: never drop a tab tap while a scroll is in progress,
            // and do not let intermediate currentPage values rewrite model.tab mid-animation.
            if (
                pagerState.settledPage != target ||
                pagerState.currentPage != target ||
                pagerState.targetPage != target
            ) {
                if (Ink.reduceMotion) pagerState.scrollToPage(target) else pagerState.animateScrollToPage(target)
            }
        }
        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.settledPage }.collectLatest { page ->
                val next = tabs.getOrNull(page) ?: return@collectLatest
                if (model.tab != next) {
                    // Keep select() side-effects (ETA refresh) when the user swipes.
                    model.select(next)
                }
            }
        }
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 0,
            userScrollEnabled = true,
        ) { page ->
            when (tabs[page]) {
                Tab.Saved -> SavedPane(model)
                Tab.Bus -> BusHome(model)
                Tab.Mtr -> MtrHome(model)
                Tab.Search -> SearchPane(model)
                Tab.Nav -> NavPane(model)
            }
        }
        return
    }
    if (Ink.isStandard && streamPagerState != null) {
        // Classic Streamline: pages track the capsule in real time (drag + tap).
        HorizontalPager(
            state = streamPagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 0,
            userScrollEnabled = true,
        ) { page ->
            when (streamTabs[page]) {
                Tab.Saved -> SavedPane(model)
                Tab.Bus -> BusHome(model)
                Tab.Mtr -> MtrHome(model)
                Tab.Search -> SearchPane(model)
                Tab.Nav -> NavPane(model)
            }
        }
        return
    }
    AnimatedContent(
        targetState = model.tab,
        transitionSpec = {
            if (Ink.reduceMotion) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                val forward = targetState.ordinal >= initialState.ordinal
                val glide = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                val travel = 44
                (fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(tween(320, easing = glide)) { if (forward) travel else -travel })
                    .togetherWith(
                        fadeOut(tween(160, easing = FastOutSlowInEasing)) +
                            slideOutHorizontally(tween(240, easing = glide)) { if (forward) -travel / 2 else travel / 2 },
                    )
            }
        },
        label = "section",
    ) { tab ->
        when (tab) {
            Tab.Saved -> SavedPane(model)
            Tab.Bus -> BusHome(model)
            Tab.Mtr -> MtrHome(model)
            Tab.Search -> SearchPane(model)
            Tab.Nav -> NavPane(model)
        }
    }
}

private val capsuleSpring = spring<Float>(
    dampingRatio = 0.82f,
    stiffness = Spring.StiffnessMediumLow,
    visibilityThreshold = 0.001f,
)

@Composable
private fun MaterialNavBar(tab: Tab, onSelect: (Tab) -> Unit) {
    NavigationBar {
        capsuleItems.forEach { item ->
            val selected = item.tab == tab
            NavigationBarItem(
                selected = selected,
                onClick = { onSelect(item.tab) },
                icon = { Icon(item.icon, contentDescription = stringResource(item.label), modifier = Modifier.size(22.dp)) },
                label = { Text(stringResource(item.label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        }
    }
}

@Composable
private fun FramelessBar(tab: Tab, onSelect: (Tab) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Ink.paper)) {
        Hair()
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            capsuleItems.forEach { item ->
                val selected = item.tab == tab
                val color = if (selected) Ink.black else Ink.mute
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelect(item.tab) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Glyph(item.icon, stringResource(item.label), color, 20.dp)
                    Spacer(Modifier.height(2.dp))
                    BasicText(
                        stringResource(item.label),
                        style = Ink.small.copy(
                            color = color,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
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
private fun EditorialNavBar(tab: Tab, onSelect: (Tab) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Ink.bar)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.line))
        Spacer(Modifier.height(2.dp))
        Box(Modifier.fillMaxWidth().height(0.6.dp).background(Ink.line.copy(alpha = 0.65f)))
        Row(
            Modifier
                .fillMaxWidth()
                .height(if (Ink.largeTouch || Ink.isElder) 64.dp else 58.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            capsuleItems.forEach { item ->
                val selected = item.tab == tab
                val fg = if (selected) Ink.accent else Ink.mute
                val labelText = stringResource(item.label)
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelect(item.tab) },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Glyph(item.icon, labelText, fg, if (selected) 20.dp else 18.dp)
                        Spacer(Modifier.height(3.dp))
                        BasicText(
                            labelText,
                            style = Ink.small.copy(
                                color = if (selected) Ink.black else Ink.mute,
                                fontFamily = if (selected) Ink.displayFontFamily else Ink.small.fontFamily,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (selected) {
                        Box(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth(0.56f)
                                .height(2.2.dp)
                                .background(Ink.accent),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CapsuleBar(
    tab: Tab,
    onSelect: (Tab) -> Unit,
    pagerState: PagerState? = null,
    dragFollowEnabled: Boolean = false,
    onDragActiveChange: ((Boolean) -> Unit)? = null,
) {
    val index = capsuleItems.indexOfFirst { it.tab == tab }.coerceAtLeast(0)
    val shift = remember { Animatable(index.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val dragScrollMutex = remember { Mutex() }
    val lastIndex = (capsuleItems.size - 1).coerceAtLeast(0)

    if (pagerState != null) {
        val pagePos = pagerState.currentPage + pagerState.currentPageOffsetFraction
        LaunchedEffect(pagePos, dragging) {
            if (dragging) return@LaunchedEffect
            shift.snapTo(pagePos.coerceIn(0f, lastIndex.toFloat()))
        }
    } else {
        LaunchedEffect(index, Ink.reduceMotion) {
            if (Ink.reduceMotion) shift.snapTo(index.toFloat())
            else shift.animateTo(index.toFloat(), capsuleSpring)
        }
    }

    val barHeight = if (Ink.isElder) 76.dp else 68.dp
    val pillHeight = if (Ink.isElder) 64.dp else 58.dp
    val iconSize = if (Ink.isElder) 22.dp else 19.dp
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp),
    ) {
        val barWidth = if (maxWidth > 720.dp) 640.dp else maxWidth
        val itemWidth = barWidth / capsuleItems.size
        val isGai = Ink.colorTheme == com.wusper.eta.data.ColorTheme.GoogleAiEra
        Box(
            Modifier
                .width(barWidth)
                .height(barHeight)
                .align(Alignment.Center)
                .gaiFlowingHalo(enabled = isGai, cornerRadius = 999.dp)
                .clip(PillShape)
                .background(if (isGai) (if (Ink.night) Color(0xEB111318) else Color(0xF5FFFFFF)) else Ink.bar)
                .border(Ink.lineWidth, Ink.line, PillShape),
        ) {
            val density = LocalDensity.current
            val inset = 5.dp
            val pillWidth = itemWidth - inset * 2
            val step = with(density) { itemWidth.toPx() }
            val insetPx = with(density) { inset.toPx() }
            val topPx = with(density) { ((barHeight - pillHeight) / 2).toPx() }
            val liftPx = with(density) { 1.5.dp.toPx() }

            fun settleToNearest() {
                val nearest = shift.value.roundToInt().coerceIn(0, lastIndex)
                scope.launch {
                    if (pagerState != null) {
                        if (Ink.reduceMotion) {
                            shift.snapTo(nearest.toFloat())
                            pagerState.scrollToPage(nearest)
                        } else {
                            // Animate pill and page together toward the nearest tab.
                            launch { shift.animateTo(nearest.toFloat(), capsuleSpring) }
                            pagerState.animateScrollToPage(nearest)
                        }
                    } else if (Ink.reduceMotion) {
                        shift.snapTo(nearest.toFloat())
                    } else {
                        shift.animateTo(nearest.toFloat(), capsuleSpring)
                    }
                    onSelect(capsuleItems[nearest].tab)
                    dragging = false
                    onDragActiveChange?.invoke(false)
                }
            }

            Box(
                Modifier
                    .graphicsLayer {
                        translationX = shift.value * step + insetPx
                        translationY = topPx
                    }
                    .width(pillWidth)
                    .height(pillHeight)
                    .clip(PillShape)
                    .background(if (isGai) Ink.accentSoft else Ink.accent),
            )
            Row(Modifier.fillMaxSize()) {
                capsuleItems.forEachIndexed { i, item ->
                    val cover = selectionCover(shift.value, i)
                    val source = remember(item.tab) { MutableInteractionSource() }
                    val pressed by source.collectIsPressedAsState()
                    val pressScale = rememberPressScale(pressed && !dragging, 0.92f)
                    val activeInk = if (isGai) (if (Ink.night) Color(0xFFD9E0F2) else Color(0xFF07223A)) else Ink.onAccent
                    val idleInk = if (isGai) Ink.mute else Ink.barInk
                    val color = lerp(idleInk, activeInk, cover)
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .graphicsLayer {
                                scaleX = pressScale
                                scaleY = pressScale
                                translationY = if (Ink.reduceMotion) 0f else -liftPx * cover
                            }
                            .clickable(source, indication = null, enabled = !dragging) { onSelect(item.tab) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Glyph(item.icon, stringResource(item.label), color, iconSize)
                        Spacer(Modifier.height(2.dp))
                        BasicText(
                            stringResource(item.label),
                            style = Ink.small.copy(color = color),
                        )
                    }
                }
            }
            // Drawn above the clickable tab row so horizontal drag receives pointers immediately.
            // Covers only the currently selected capsule; other tabs keep their normal taps.
            if (dragFollowEnabled && pagerState != null) {
                Box(
                    Modifier
                        .graphicsLayer {
                            translationX = shift.value * step + insetPx
                            translationY = topPx
                        }
                        .width(pillWidth)
                        .height(pillHeight)
                        .pointerInput(step, lastIndex, pagerState) {
                            var dragPos = 0f
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    dragPos = shift.value
                                    dragging = true
                                    onDragActiveChange?.invoke(true)
                                },
                                onDragCancel = { settleToNearest() },
                                onDragEnd = { settleToNearest() },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    dragPos = (dragPos + dragAmount / step)
                                        .coerceIn(0f, lastIndex.toFloat())
                                    val next = dragPos
                                    // Serialize scrollToPage so concurrent drag events cannot race the pager.
                                    scope.launch {
                                        dragScrollMutex.withLock {
                                            shift.snapTo(next)
                                            val (page, offset) = capsuleDragPageOffset(next, lastIndex)
                                            pagerState.scrollToPage(page, offset)
                                        }
                                    }
                                },
                            )
                        },
                )
            }
        }
    }
}

private fun selectionCover(position: Float, index: Int): Float {
    val span = (1f - abs(position - index)).coerceIn(0f, 1f)
    return span * span * (3f - 2f * span)
}

@Composable
private fun UpdateBanner() {
    if (!PlayUpdate.showBanner) return
    val context = LocalContext.current
    val activity = context as? Activity
    if (Ink.isLiquidGlass) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                preset = GlassStyles.Sapphire,
                elevation = 10.dp,
                interactive = true,
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { activity?.let { PlayUpdate.openUpdate(it) } }
                        .padding(horizontal = 14.dp, vertical = if (Ink.isElder) 12.dp else 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        stringResource(R.string.update_available),
                        style = Ink.body.copy(color = Color.White, fontWeight = FontWeight.Medium),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.22f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                            .clickable(remember { MutableInteractionSource() }, null) { PlayUpdate.dismiss() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Glyph(Glyphs.close, stringResource(R.string.update_dismiss), Color.White, 14.dp)
                    }
                }
            }
        }
        return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .background(Ink.accent)
            .clickable {
                activity?.let { PlayUpdate.openUpdate(it) }
            }
            .padding(horizontal = 14.dp, vertical = if (Ink.isElder) 14.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            stringResource(R.string.update_available),
            style = Ink.body.copy(color = Ink.onAccent),
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(Ink.onAccent.copy(alpha = 0.18f))
                .clickable { PlayUpdate.dismiss() }
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Glyph(Glyphs.close, stringResource(R.string.update_dismiss), Ink.onAccent, 14.dp)
        }
    }
}

