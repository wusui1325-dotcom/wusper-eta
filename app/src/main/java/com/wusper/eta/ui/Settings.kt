package com.wusper.eta.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.onemorethink.liquidglass.components.GlassBadge
import com.onemorethink.liquidglass.components.GlassTabOption
import com.onemorethink.liquidglass.components.GlassTabs
import com.onemorethink.liquidglass.components.GlassTabsSize
import com.onemorethink.liquidglass.components.GlassToastType
import com.onemorethink.liquidglass.components.LocalGlassToast
import com.wusper.eta.MainActivity
import com.wusper.eta.R
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.ColorTheme
import com.wusper.eta.data.ColorVisionMode
import com.wusper.eta.data.DesignStyle
import com.wusper.eta.data.Help
import com.wusper.eta.data.LiquidBgMode
import com.wusper.eta.data.TransitHaptics
import com.wusper.eta.data.TransitSpeech
import com.wusper.eta.data.UiPrefs

private object SettingsRoute {
    const val APPEARANCE = "appearance"
    const val THEME_BG = "theme_bg"
    const val LANG = "lang"
    const val A11Y = "a11y"
    const val TOOLS = "tools"
}

@Composable
fun SettingsPane(model: AppModel) {
    val context = LocalContext.current
    LiquidGlassConfirmDialog(context)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) model.locateGranted()
    }
    if (model.widgetPage) {
        WidgetAdminPane(model)
        return
    }
    val isGlass = Ink.isLiquidGlass
    val floatingChrome = isGlass || Ink.uiReorg
    val statusTop = if (floatingChrome) WindowInsets.statusBars.asPaddingValues().calculateTopPadding() else 0.dp
    val navBottom = if (floatingChrome) WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp
    val topOverlayClearance = if (Ink.uiReorg) SpatialTopOverlayClearance else LiquidTopOverlayPadding
    val contentPadding = PaddingValues(
        start = if (floatingChrome) 16.dp else 20.dp,
        end = if (floatingChrome) 16.dp else 20.dp,
        top = if (floatingChrome) statusTop + topOverlayClearance + 4.dp else 12.dp,
        bottom = if (floatingChrome) navBottom + 28.dp else 32.dp,
    )

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        AnimatedContent(
            targetState = model.settingsSection,
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize(),
            transitionSpec = {
                when {
                    Ink.reduceMotion -> EnterTransition.None togetherWith ExitTransition.None
                    Ink.isLiquidGlass -> fadeIn(tween(170)) togetherWith fadeOut(tween(110))
                    else -> {
                        val enteringSub = targetState != null && initialState == null
                        val glide = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                        val offsetDiv = 7
                        if (enteringSub) {
                            (fadeIn(tween(210, easing = FastOutSlowInEasing)) +
                                slideInHorizontally(tween(270, easing = glide)) { it / offsetDiv })
                                .togetherWith(
                                    fadeOut(tween(140)) +
                                        slideOutHorizontally(tween(220, easing = glide)) { -it / (offsetDiv * 2) },
                                )
                        } else {
                            (fadeIn(tween(210, easing = FastOutSlowInEasing)) +
                                slideInHorizontally(tween(270, easing = glide)) { -it / offsetDiv })
                                .togetherWith(
                                    fadeOut(tween(140)) +
                                        slideOutHorizontally(tween(220, easing = glide)) { it / offsetDiv },
                                )
                        }
                    }
                }
            },
            label = "settingsSection",
        ) { section ->
            when (section) {
                null -> SettingsHubPage(
                    model = model,
                    context = context,
                    isGlass = isGlass,
                    contentPadding = contentPadding,
                )
                SettingsRoute.APPEARANCE -> AppearanceSubPage(
                    model = model,
                    context = context,
                    isGlass = isGlass,
                    contentPadding = contentPadding,
                )
                SettingsRoute.THEME_BG -> ThemeBgSubPage(
                    model = model,
                    context = context,
                    isGlass = isGlass,
                    contentPadding = contentPadding,
                )
                SettingsRoute.LANG -> LanguageSubPage(
                    model = model,
                    context = context,
                    isGlass = isGlass,
                    contentPadding = contentPadding,
                )
                SettingsRoute.A11Y -> AccessibilitySubPage(
                    model = model,
                    context = context,
                    isGlass = isGlass,
                    contentPadding = contentPadding,
                )
                SettingsRoute.TOOLS -> ToolsSubPage(
                    model = model,
                    context = context,
                    isGlass = isGlass,
                    contentPadding = contentPadding,
                    onRequestLocate = {
                        if (model.permitted(context)) model.locateGranted()
                        else permission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                        model.closeSettings()
                    },
                )
                else -> SettingsHubPage(
                    model = model,
                    context = context,
                    isGlass = isGlass,
                    contentPadding = contentPadding,
                )
            }
        }
    }
}

@Composable
private fun SettingsHubPage(
    model: AppModel,
    context: Context,
    isGlass: Boolean,
    contentPadding: PaddingValues,
) {
    val lang = UiPrefs.language(context)
    val layoutLabel = stringResource(if (Ink.uiReorg) R.string.layout_focus else R.string.layout_classic)
    val designLabel = when (Ink.designStyle) {
        DesignStyle.Standard -> stringResource(R.string.design_standard)
        DesignStyle.Frameless -> stringResource(R.string.design_frameless)
        DesignStyle.SimpleElder -> stringResource(R.string.design_elder)
        DesignStyle.Material -> stringResource(R.string.design_material)
        DesignStyle.LiquidGlass -> stringResource(R.string.design_liquid_glass)
        DesignStyle.EditorialPaper -> stringResource(R.string.design_editorial_paper)
    }
    val themeLabel = if (isGlass) {
        stringResource(R.string.design_liquid_glass)
    } else when (Ink.colorTheme) {
        ColorTheme.Mono -> stringResource(R.string.theme_mono)
        ColorTheme.YellowPurple -> stringResource(R.string.theme_yellow_purple)
        ColorTheme.GoogleAiEra -> stringResource(R.string.theme_google_ai_era)
        ColorTheme.DreamyVioletBlue -> stringResource(R.string.theme_dreamy_violet_blue)
    }
    val bgLabel = when (Ink.liquidBgMode) {
        LiquidBgMode.Random -> stringResource(R.string.bg_random)
        LiquidBgMode.Crystal -> stringResource(R.string.bg_crystal)
        LiquidBgMode.Obsidian -> stringResource(R.string.bg_obsidian)
        LiquidBgMode.Custom -> stringResource(R.string.bg_custom)
        LiquidBgMode.None -> stringResource(R.string.bg_none)
    }
    val langLabel = when (lang) {
        UiPrefs.HANS -> "简体中文"
        UiPrefs.EN -> "English"
        else -> "繁體中文"
    }
    val a11yActive = buildList {
        if (Ink.textScale > 1f) add(stringResource(R.string.a11y_large))
        if (Ink.boldText) add(stringResource(R.string.a11y_bold))
        if (Ink.highContrast) add(stringResource(R.string.a11y_contrast))
        if (Ink.colorVisionMode == ColorVisionMode.RedGreen) add(stringResource(R.string.a11y_cv_red_green))
        if (Ink.colorVisionMode == ColorVisionMode.BlueYellow) add(stringResource(R.string.a11y_cv_blue_yellow))
        if (Ink.voiceAnnounce) add(stringResource(R.string.a11y_voice))
        if (Ink.largeTouch) add(stringResource(R.string.a11y_large_touch))
        if (Ink.reduceMotion) add(stringResource(R.string.a11y_motion))
    }
    val a11ySummary = if (a11yActive.isEmpty()) stringResource(R.string.settings_a11y_default) else a11yActive.joinToString(" · ")

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(if (isGlass) 14.dp else 12.dp),
    ) {
        item(key = "hub-header") {
            if (isGlass) {
                val palette = LocalLiquidGlassPalette.current
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 28.dp,
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_logo_lockup),
                            contentDescription = "Wusper ETA",
                            contentScale = ContentScale.Fit,
                            colorFilter = ColorFilter.tint(palette.foreground),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp),
                        )
                        GlassBadge(
                            text = "$layoutLabel · LIQUID GLASS",
                            color = palette.brandSolid,
                            speed = 0f,
                            width = 184.dp,
                            height = 22.dp,
                        )
                    }
                }
            } else if (Ink.uiReorg) {
                SpatialMasthead(
                    title = stringResource(R.string.settings),
                    eyebrow = "Wusper ETA · $layoutLabel",
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_logo_lockup),
                        contentDescription = "Wusper ETA",
                        contentScale = ContentScale.Fit,
                        colorFilter = ColorFilter.tint(Ink.black),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(72.dp),
                    )
                    StreamlinedPill("$layoutLabel · $designLabel", icon = Glyphs.spatialLayout)
                }
            }
        }

        // Primary Menu Group: Interface Logic, Appearance, Theme & Background, Language
        item(key = "hub-group-primary") {
            SettingsGroupContainer(grouped = isGlass) {
                StreamlinedRowButton(
                    icon = Glyphs.spatialLayout,
                    label = stringResource(R.string.settings_menu_appearance),
                    subtitle = "$layoutLabel · $designLabel",
                    grouped = isGlass,
                ) { model.settingsSection = SettingsRoute.APPEARANCE }
                if (isGlass) SettingsInsetDivider()
                StreamlinedRowButton(
                    icon = Glyphs.palette,
                    label = stringResource(R.string.settings_menu_theme_bg),
                    subtitle = "$themeLabel · $bgLabel",
                    grouped = isGlass,
                ) { model.settingsSection = SettingsRoute.THEME_BG }
                if (isGlass) SettingsInsetDivider()
                StreamlinedRowButton(
                    icon = Glyphs.language,
                    label = stringResource(R.string.settings_menu_lang),
                    subtitle = langLabel,
                    grouped = isGlass,
                ) { model.settingsSection = SettingsRoute.LANG }
            }
        }

        // Secondary Menu Group: Accessibility & Tools
        item(key = "hub-group-secondary") {
            SettingsGroupContainer(grouped = isGlass) {
                StreamlinedRowButton(
                    icon = Glyphs.a11y,
                    label = stringResource(R.string.settings_menu_a11y),
                    subtitle = a11ySummary,
                    grouped = isGlass,
                ) { model.settingsSection = SettingsRoute.A11Y }
                if (isGlass) SettingsInsetDivider()
                StreamlinedRowButton(
                    icon = Glyphs.widget,
                    label = stringResource(R.string.settings_menu_tools),
                    grouped = isGlass,
                ) { model.settingsSection = SettingsRoute.TOOLS }
            }
        }
    }
}

@Composable
private fun AppearanceSubPage(
    model: AppModel,
    context: Context,
    isGlass: Boolean,
    contentPadding: PaddingValues,
) {
    val toast = LocalGlassToast.current
    val classicLabel = stringResource(R.string.layout_classic)
    val focusLabel = stringResource(R.string.layout_focus)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(if (isGlass) 14.dp else 10.dp),
    ) {
        item(key = "sub-header-appearance") {
            SettingsSubHeader(
                title = stringResource(R.string.settings_menu_appearance),
                onBack = { model.settingsSection = null },
            )
        }

        // Formal Interface Logic Section: 經典 (Classic) vs 焦點 (Focus)
        item(key = "sub-layout-logic") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(Glyphs.spatialLayout, stringResource(R.string.layout_section), null)
                SettingsGroupContainer(grouped = isGlass) {
                    StreamlinedRowButton(
                        icon = Glyphs.design,
                        label = classicLabel,
                        selected = !Ink.uiReorg,
                        trailing = null,
                        grouped = isGlass,
                    ) {
                        if (Ink.uiReorg) {
                            UiPrefs.setUiReorg(context, false)
                            if (isGlass) {
                                toast?.show(
                                    title = classicLabel,
                                    type = GlassToastType.Info,
                                    durationMs = 1400L,
                                    gather = false,
                                )
                            }
                        }
                    }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.spatialLayout,
                        label = "$focusLabel · ${stringResource(R.string.recommended)}",
                        selected = Ink.uiReorg,
                        grouped = isGlass,
                    ) {
                        if (!Ink.uiReorg) {
                            UiPrefs.setUiReorg(context, true)
                            if (isGlass) {
                                toast?.show(
                                    title = focusLabel,
                                    type = GlassToastType.Success,
                                    durationMs = 1400L,
                                    gather = false,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!isGlass) {
            item(key = "div-appearance") { SettingsSectionBreak() }
        }

        // Design Style Section
        item(key = "sub-design-style") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(Glyphs.design, stringResource(R.string.design_section), null)
                SettingsGroupContainer(grouped = isGlass) {
                    StreamlinedRowButton(
                        icon = Glyphs.design,
                        label = stringResource(R.string.design_standard),
                        selected = Ink.designStyle == DesignStyle.Standard,
                        trailing = null,
                        grouped = isGlass,
                    ) { DesignGate.request(context, DesignStyle.Standard) }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.frameless,
                        label = stringResource(R.string.design_frameless),
                        selected = Ink.designStyle == DesignStyle.Frameless,
                        trailing = null,
                        grouped = isGlass,
                    ) { DesignGate.request(context, DesignStyle.Frameless) }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.elder,
                        label = stringResource(R.string.design_elder),
                        selected = Ink.designStyle == DesignStyle.SimpleElder,
                        trailing = null,
                        grouped = isGlass,
                    ) { DesignGate.request(context, DesignStyle.SimpleElder) }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.material,
                        label = stringResource(R.string.design_material),
                        selected = Ink.designStyle == DesignStyle.Material,
                        trailing = null,
                        grouped = isGlass,
                    ) { DesignGate.request(context, DesignStyle.Material) }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.liquidGlass,
                        label = stringResource(R.string.design_liquid_glass),
                        selected = Ink.designStyle == DesignStyle.LiquidGlass,
                        trailing = null,
                        grouped = isGlass,
                    ) { DesignGate.request(context, DesignStyle.LiquidGlass) }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.editorialPaper,
                        label = stringResource(R.string.design_editorial_paper),
                        selected = Ink.designStyle == DesignStyle.EditorialPaper,
                        trailing = null,
                        grouped = isGlass,
                    ) { DesignGate.request(context, DesignStyle.EditorialPaper) }
                }
            }
        }

        item(key = "sub-editorial-preview") {
            val selectedEditorial = Ink.designStyle == DesignStyle.EditorialPaper
            val shape = RoundedCornerShape(if (isGlass) 22.dp else 14.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(136.dp)
                    .clip(shape)
                    .border(
                        width = if (selectedEditorial) 1.5.dp else 0.85.dp,
                        color = if (selectedEditorial) Ink.accent else Ink.line,
                        shape = shape,
                    )
                    .clickable {
                        TransitHaptics.confirm(context, Ink.hapticFeedback)
                        DesignGate.request(context, DesignStyle.EditorialPaper)
                    },
            ) {
                Image(
                    painter = painterResource(R.drawable.illu_editorial_preview),
                    contentDescription = stringResource(R.string.design_editorial_paper),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.08f),
                                    Color.Black.copy(alpha = 0.68f),
                                ),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    BasicText(
                        text = stringResource(R.string.design_editorial_paper),
                        style = Ink.title.copy(
                            color = Color.White,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    BasicText(
                        text = stringResource(R.string.design_editorial_paper_sub),
                        style = Ink.meta.copy(color = Color.White.copy(alpha = 0.88f)),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeBgSubPage(
    model: AppModel,
    context: Context,
    isGlass: Boolean,
    contentPadding: PaddingValues,
) {
    val themeEnabled = !isGlass
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(if (isGlass) 14.dp else 10.dp),
    ) {
        item(key = "sub-header-theme") {
            SettingsSubHeader(
                title = stringResource(R.string.settings_menu_theme_bg),
                onBack = { model.settingsSection = null },
            )
        }

        item(key = "sub-theme") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(Glyphs.palette, stringResource(R.string.theme_section), null)
                if (!themeEnabled) {
                    LiquidGlassNotice(stringResource(R.string.theme_disabled_liquid_glass))
                }
                SettingsGroupContainer(grouped = isGlass) {
                    StreamlinedRowButton(
                        icon = Glyphs.palette,
                        label = stringResource(R.string.theme_mono),
                        selected = themeEnabled && Ink.colorTheme == ColorTheme.Mono,
                        trailing = null,
                        enabled = themeEnabled,
                        grouped = isGlass,
                    ) { if (themeEnabled) UiPrefs.setColorTheme(context, ColorTheme.Mono) }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.palette,
                        label = stringResource(R.string.theme_yellow_purple),
                        selected = themeEnabled && Ink.colorTheme == ColorTheme.YellowPurple,
                        trailing = null,
                        enabled = themeEnabled,
                        grouped = isGlass,
                    ) { if (themeEnabled) UiPrefs.setColorTheme(context, ColorTheme.YellowPurple) }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.sparkle,
                        label = stringResource(R.string.theme_google_ai_era),
                        selected = themeEnabled && Ink.colorTheme == ColorTheme.GoogleAiEra,
                        trailing = null,
                        enabled = themeEnabled,
                        grouped = isGlass,
                    ) { if (themeEnabled) UiPrefs.setColorTheme(context, ColorTheme.GoogleAiEra) }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.palette,
                        label = stringResource(R.string.theme_dreamy_violet_blue),
                        selected = themeEnabled && Ink.colorTheme == ColorTheme.DreamyVioletBlue,
                        trailing = null,
                        enabled = themeEnabled,
                        grouped = isGlass,
                    ) { if (themeEnabled) UiPrefs.setColorTheme(context, ColorTheme.DreamyVioletBlue) }
                }
            }
        }

        if (!isGlass) {
            item(key = "div-theme-bg") { SettingsSectionBreak() }
        }

        item(key = "sub-bg") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(Glyphs.photo, stringResource(R.string.bg_section), null)
                BackgroundImagePicker(context = context)
            }
        }
    }
}

@Composable
private fun LanguageSubPage(
    model: AppModel,
    context: Context,
    isGlass: Boolean,
    contentPadding: PaddingValues,
) {
    val lang = UiPrefs.language(context)
    val toast = LocalGlassToast.current
    val langOptions = remember {
        listOf(
            GlassTabOption(UiPrefs.HANT, "繁體中文"),
            GlassTabOption(UiPrefs.HANS, "简体中文"),
            GlassTabOption(UiPrefs.EN, "English"),
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(if (isGlass) 14.dp else 10.dp),
    ) {
        item(key = "sub-header-lang") {
            SettingsSubHeader(
                title = stringResource(R.string.settings_menu_lang),
                onBack = { model.settingsSection = null },
            )
        }

        item(key = "sub-lang-picker") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel(Glyphs.language, stringResource(R.string.language), null)
                if (isGlass) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 2.dp), contentAlignment = Alignment.Center) {
                        LiquidGlassChromeSurface(
                            cornerRadius = 999.dp,
                            elevation = 10.dp,
                        ) {
                            GlassTabs(
                                options = langOptions,
                                value = lang,
                                onValueChange = { selected ->
                                    if (selected != lang) {
                                        toast?.show(
                                            title = langOptions.first { it.value == selected }.label,
                                            type = GlassToastType.Success,
                                            durationMs = 1500L,
                                            gather = false,
                                        )
                                        applyLanguage(context, selected)
                                    }
                                },
                                size = GlassTabsSize.Lg,
                            )
                        }
                    }
                } else {
                    LanguageChoice("繁體中文", lang == UiPrefs.HANT) {
                        applyLanguage(context, UiPrefs.HANT)
                    }
                    LanguageChoice("简体中文", lang == UiPrefs.HANS) {
                        applyLanguage(context, UiPrefs.HANS)
                    }
                    LanguageChoice("English", lang == UiPrefs.EN) {
                        applyLanguage(context, UiPrefs.EN)
                    }
                }
            }
        }

        item(key = "sub-lang-note") {
            val noteText = stringResource(R.string.settings_lang_note)
            if (isGlass) {
                val palette = LocalLiquidGlassPalette.current
                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Glyph(Glyphs.info, null, palette.brand, 16.dp)
                        Spacer(Modifier.width(10.dp))
                        BasicText(
                            noteText,
                            style = Ink.meta.copy(color = palette.mutedForeground),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Ink.wash)
                        .border(Ink.lineWidth, Ink.line, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Glyph(Glyphs.info, null, Ink.accent, 16.dp)
                    Spacer(Modifier.width(10.dp))
                    BasicText(
                        noteText,
                        style = Ink.meta,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun AccessibilitySubPage(
    model: AppModel,
    context: Context,
    isGlass: Boolean,
    contentPadding: PaddingValues,
) {
    val sampleSpeech = stringResource(R.string.a11y_voice_sample)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(if (isGlass) 14.dp else 12.dp),
    ) {
        item(key = "sub-header-a11y") {
            SettingsSubHeader(
                title = stringResource(R.string.settings_menu_a11y),
                onBack = { model.settingsSection = null },
            )
        }

        item(key = "sub-a11y-banner") {
            val shape = RoundedCornerShape(if (isGlass) 24.dp else 14.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .clip(shape)
                    .border(
                        width = if (Ink.highContrast) 1.5.dp else 0.85.dp,
                        color = if (isGlass) LocalLiquidGlassPalette.current.border else Ink.line,
                        shape = shape,
                    )
                    .semantics(mergeDescendants = true) { heading() },
            ) {
                Image(
                    painter = painterResource(R.drawable.illu_a11y_banner),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.08f),
                                    Color.Black.copy(alpha = 0.72f),
                                ),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    BasicText(
                        text = stringResource(R.string.a11y_banner_title),
                        style = Ink.title.copy(color = Color.White, fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    BasicText(
                        text = stringResource(R.string.a11y_banner_sub),
                        style = Ink.meta.copy(color = Color.White.copy(alpha = 0.90f)),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        item(key = "sub-a11y-vision") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(Glyphs.a11y, stringResource(R.string.a11y_group_vision)) { model.help = Help.A11y }
                SettingsGroupContainer(grouped = isGlass) {
                    StreamlinedRowButton(
                        icon = Glyphs.largeType,
                        label = stringResource(R.string.a11y_large),
                        selected = Ink.textScale > 1f,
                        trailing = null,
                        toggle = true,
                        grouped = isGlass,
                    ) {
                        TransitHaptics.confirm(context, Ink.hapticFeedback)
                        UiPrefs.setLargeText(context, Ink.textScale <= 1f)
                    }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.boldType,
                        label = stringResource(R.string.a11y_bold),
                        selected = Ink.boldText,
                        trailing = null,
                        toggle = true,
                        grouped = isGlass,
                    ) {
                        TransitHaptics.confirm(context, Ink.hapticFeedback)
                        UiPrefs.setBoldText(context, !Ink.boldText)
                    }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.contrast,
                        label = stringResource(R.string.a11y_contrast),
                        selected = Ink.highContrast,
                        trailing = null,
                        toggle = true,
                        grouped = isGlass,
                    ) {
                        TransitHaptics.confirm(context, Ink.hapticFeedback)
                        UiPrefs.setHighContrast(context, !Ink.highContrast)
                    }
                }
            }
        }

        item(key = "sub-a11y-color-vision") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(Glyphs.colorVision, stringResource(R.string.a11y_color_vision), null)
                SettingsGroupContainer(grouped = isGlass) {
                    StreamlinedRowButton(
                        icon = Glyphs.colorVision,
                        label = stringResource(R.string.a11y_cv_standard),
                        selected = Ink.colorVisionMode == ColorVisionMode.Standard,
                        trailing = null,
                        grouped = isGlass,
                    ) {
                        TransitHaptics.confirm(context, Ink.hapticFeedback)
                        UiPrefs.setColorVisionMode(context, ColorVisionMode.Standard)
                    }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.colorVision,
                        label = stringResource(R.string.a11y_cv_red_green),
                        selected = Ink.colorVisionMode == ColorVisionMode.RedGreen,
                        trailing = null,
                        grouped = isGlass,
                    ) {
                        TransitHaptics.confirm(context, Ink.hapticFeedback)
                        UiPrefs.setColorVisionMode(context, ColorVisionMode.RedGreen)
                    }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.colorVision,
                        label = stringResource(R.string.a11y_cv_blue_yellow),
                        selected = Ink.colorVisionMode == ColorVisionMode.BlueYellow,
                        trailing = null,
                        grouped = isGlass,
                    ) {
                        TransitHaptics.confirm(context, Ink.hapticFeedback)
                        UiPrefs.setColorVisionMode(context, ColorVisionMode.BlueYellow)
                    }
                }
            }
        }

        item(key = "sub-a11y-audio") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(Glyphs.voice, stringResource(R.string.a11y_group_audio), null)
                SettingsGroupContainer(grouped = isGlass) {
                    StreamlinedRowButton(
                        icon = Glyphs.voice,
                        label = stringResource(R.string.a11y_voice),
                        selected = Ink.voiceAnnounce,
                        trailing = null,
                        toggle = true,
                        grouped = isGlass,
                    ) {
                        val next = !Ink.voiceAnnounce
                        TransitHaptics.confirm(context, Ink.hapticFeedback)
                        UiPrefs.setVoiceAnnounce(context, next)
                        if (next) TransitSpeech.speak(context, sampleSpeech, Ink.lang)
                        else TransitSpeech.stop()
                    }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.go,
                        label = stringResource(R.string.a11y_voice_test),
                        selected = false,
                        trailing = null,
                        grouped = isGlass,
                    ) {
                        TransitHaptics.confirm(context, Ink.hapticFeedback)
                        TransitSpeech.speak(context, sampleSpeech, Ink.lang)
                    }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.haptic,
                        label = stringResource(R.string.a11y_haptic),
                        selected = Ink.hapticFeedback,
                        trailing = null,
                        toggle = true,
                        grouped = isGlass,
                    ) {
                        val next = !Ink.hapticFeedback
                        UiPrefs.setHapticFeedback(context, next)
                        if (next) TransitHaptics.strong(context, true)
                    }
                }
            }
        }

        item(key = "sub-a11y-motor") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(Glyphs.touchTarget, stringResource(R.string.a11y_group_motor), null)
                SettingsGroupContainer(grouped = isGlass) {
                    StreamlinedRowButton(
                        icon = Glyphs.touchTarget,
                        label = stringResource(R.string.a11y_large_touch),
                        selected = Ink.largeTouch,
                        trailing = null,
                        toggle = true,
                        grouped = isGlass,
                    ) {
                        TransitHaptics.confirm(context, Ink.hapticFeedback)
                        UiPrefs.setLargeTouch(context, !Ink.largeTouch)
                    }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.still,
                        label = stringResource(R.string.a11y_motion),
                        selected = Ink.reduceMotion,
                        trailing = null,
                        toggle = true,
                        grouped = isGlass,
                    ) {
                        TransitHaptics.confirm(context, Ink.hapticFeedback)
                        UiPrefs.setReduceMotion(context, !Ink.reduceMotion)
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolsSubPage(
    model: AppModel,
    context: Context,
    isGlass: Boolean,
    contentPadding: PaddingValues,
    onRequestLocate: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(if (isGlass) 14.dp else 10.dp),
    ) {
        item(key = "sub-header-tools") {
            SettingsSubHeader(
                title = stringResource(R.string.settings_menu_tools),
                onBack = { model.settingsSection = null },
            )
        }

        item(key = "sub-tools-location") {
            SettingsGroupContainer(grouped = isGlass) {
                StreamlinedRowButton(
                    icon = Glyphs.locate,
                    label = stringResource(R.string.label_locate),
                    grouped = isGlass,
                    onClick = onRequestLocate,
                )
                if (isGlass) SettingsInsetDivider()
                StreamlinedRowButton(
                    icon = Glyphs.map,
                    label = stringResource(R.string.label_map),
                    grouped = isGlass,
                ) {
                    model.closeSettings()
                    model.openMap()
                }
            }
        }

        if (!isGlass) {
            item(key = "div-tools") { SettingsSectionBreak() }
        }

        item(key = "sub-tools-misc") {
            SettingsGroupContainer(grouped = isGlass) {
                StreamlinedRowButton(
                    icon = Glyphs.widget,
                    label = stringResource(R.string.widget_section),
                    grouped = isGlass,
                ) {
                    model.widgetPage = true
                }
                if (isGlass) SettingsInsetDivider()
                StreamlinedRowButton(
                    icon = Glyphs.replay,
                    label = stringResource(R.string.ob_replay),
                    grouped = isGlass,
                ) {
                    model.reopenOnboarding()
                }
            }
        }
    }
}

@Composable
private fun SettingsSubHeader(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
) {
    val backCd = stringResource(R.string.label_back)
    val theme = rememberSpatialTheme()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (Ink.uiReorg || Ink.isLiquidGlass) {
            SpatialOrbButton(
                icon = Glyphs.back,
                cd = backCd,
                size = 40.dp,
                iconSize = 18.dp,
                inScrollList = true,
                onClick = onBack,
            )
        } else {
            InkButton(
                icon = Glyphs.back,
                cd = backCd,
                label = backCd,
                onClick = onBack,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            BasicText(
                title,
                style = Ink.title.copy(
                    fontWeight = FontWeight.Bold,
                    color = if (Ink.isLiquidGlass || Ink.uiReorg) theme.ink else Ink.black,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                BasicText(
                    subtitle,
                    style = Ink.meta.copy(
                        color = if (Ink.isLiquidGlass || Ink.uiReorg) theme.inkSecondary else Ink.mute,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SettingsGroupContainer(
    grouped: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (grouped) {
        LiquidGlassGroupedSection(content = content)
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

@Composable
private fun SettingsInsetDivider() {
    Box(Modifier.fillMaxWidth().padding(start = 60.dp, end = 14.dp)) {
        Hair()
    }
}

@Composable
private fun SettingsSectionBreak() {
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(4.dp))
        Hair()
        Spacer(Modifier.height(2.dp))
    }
}

@Composable
private fun SectionLabel(icon: ImageVector, label: String, onHelp: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 2.dp)) {
        SectionHead(icon, label, null)
        if (onHelp != null) {
            Spacer(Modifier.width(6.dp))
            HelpMark(onHelp)
        }
    }
}

@Composable
private fun LanguageChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    StreamlinedRowButton(
        icon = Glyphs.language,
        label = label,
        selected = selected,
        trailing = null,
        onClick = onClick,
    )
}

private fun applyLanguage(context: Context, tag: String) {
    if (UiPrefs.language(context) == tag) return
    UiPrefs.setLanguage(context, tag)
    MainActivity.resetForLanguage(context, forceHome = true)
    (context as? Activity)?.recreate()
}
