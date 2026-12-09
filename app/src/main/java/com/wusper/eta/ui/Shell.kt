package com.wusper.eta.ui

import androidx.compose.ui.graphics.Color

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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.wusper.eta.R
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.DesignStyle
import com.wusper.eta.data.Tab
import kotlin.math.abs

private data class CapsuleItem(val tab: Tab, val icon: ImageVector, val label: Int)

private val capsuleItems = listOf(
    CapsuleItem(Tab.Saved, Glyphs.saved, R.string.tab_saved),
    CapsuleItem(Tab.Bus, Glyphs.bus, R.string.tab_bus),
    CapsuleItem(Tab.Mtr, Glyphs.mtr, R.string.tab_mtr),
    CapsuleItem(Tab.Search, Glyphs.search, R.string.tab_search),
    CapsuleItem(Tab.Nav, Glyphs.nav, R.string.tab_nav),
)

private enum class RootStage { Main, Detail, Rail }
private enum class MainBodyStage { Tabs, Settings, Map }

@Composable
fun Root(model: AppModel) {
    val dark = isSystemInDarkTheme()
    if (Ink.night != dark) Ink.night = dark
    val context = LocalContext.current
    SideEffect {
        val window = (context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    if (!model.onboardingDone) {
        OnboardingWizard(model)
        return
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) model.locateGranted()
    }
    LaunchedEffect(model.started, model.onboardingDone) {
        if (!model.started || !model.onboardingDone) return@LaunchedEffect
        if (model.permitted(context)) model.locateGranted() else permission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
    }
    val stage = when {
        model.detail != null -> RootStage.Detail
        model.rail != null -> RootStage.Rail
        else -> RootStage.Main
    }
    Box(Modifier.fillMaxSize().background(Ink.paper)) {
        GaiEnergyField()
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars),
        ) {
            AnimatedContent(
                targetState = stage,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    if (Ink.reduceMotion) {
                        EnterTransition.None togetherWith ExitTransition.None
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
                    RootStage.Detail -> RouteDetailPane(model, Modifier.fillMaxSize())
                    RootStage.Rail -> RailPane(model, Modifier.fillMaxSize())
                    RootStage.Main -> MainShell(model)
                }
            }
            Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars))
        }
        val help = model.help
        if (help != null) HelpSheet(help) { model.help = null }
    }
    BackHandler(enabled = model.help != null || model.detail != null || model.rail != null || model.widgetSizes || model.widgetPage || model.showSettings || model.showMap) {
        when {
            model.help != null -> model.help = null
            model.detail != null -> model.closeDetail()
            model.rail != null -> model.closeRail()
            model.widgetSizes -> model.widgetSizes = false
            model.widgetPage -> model.widgetPage = false
            model.showSettings -> model.closeSettings()
            model.showMap -> model.closeMap()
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
                MainBodyStage.Tabs -> SectionBody(model)
            }
        }
        AnimatedVisibility(
            visible = !model.showSettings,
            enter = if (Ink.reduceMotion) EnterTransition.None else expandVertically(tween(200)) + fadeIn(tween(180)),
            exit = if (Ink.reduceMotion) ExitTransition.None else shrinkVertically(tween(160)) + fadeOut(tween(120)),
        ) {
            if (Ink.designStyle == DesignStyle.Material) {
                MaterialNavBar(model.tab) { model.select(it) }
            } else {
                CapsuleBar(model.tab) { model.select(it) }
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
            Box(
                Modifier
                    .size(if (Ink.isElder) 34.dp else 30.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Ink.accent),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(Glyphs.bus, null, Ink.onAccent, if (Ink.isElder) 18.dp else 16.dp)
            }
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
private fun SectionBody(model: AppModel) {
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
    Row(
        Modifier
            .fillMaxWidth()
            .background(Ink.bar)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        capsuleItems.forEach { item ->
            val selected = item.tab == tab
            val source = remember(item.tab) { MutableInteractionSource() }
            val pressed by source.collectIsPressedAsState()
            val scale = rememberPressScale(pressed, 0.94f)
            Column(
                Modifier
                    .weight(1f)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clickable(source, indication = null) { onSelect(item.tab) }
                    .padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    Modifier
                        .width(56.dp)
                        .height(32.dp)
                        .clip(PillShape)
                        .background(if (selected) Ink.accentSoft else Ink.bar),
                    contentAlignment = Alignment.Center,
                ) {
                    Glyph(
                        item.icon,
                        stringResource(item.label),
                        if (selected) Ink.accent else Ink.mute,
                        20.dp,
                    )
                }
                Spacer(Modifier.height(4.dp))
                BasicText(
                    stringResource(item.label),
                    style = Ink.small.copy(
                        color = if (selected) Ink.black else Ink.mute,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                )
            }
        }
    }
}

@Composable
private fun CapsuleBar(tab: Tab, onSelect: (Tab) -> Unit) {
    val index = capsuleItems.indexOfFirst { it.tab == tab }.coerceAtLeast(0)
    val shift = remember { Animatable(index.toFloat()) }
    LaunchedEffect(index, Ink.reduceMotion) {
        if (Ink.reduceMotion) shift.snapTo(index.toFloat())
        else shift.animateTo(index.toFloat(), capsuleSpring)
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
                    val pressScale = rememberPressScale(pressed, 0.92f)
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
                            .clickable(source, indication = null) { onSelect(item.tab) },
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
        }
    }
}

private fun selectionCover(position: Float, index: Int): Float {
    val span = (1f - abs(position - index)).coerceIn(0f, 1f)
    return span * span * (3f - 2f * span)
}
