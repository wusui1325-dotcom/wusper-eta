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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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
import com.wusper.eta.data.DesignStyle
import com.wusper.eta.data.Help
import com.wusper.eta.data.LiquidBgMode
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
        if (Ink.highContrast) add(stringResource(R.string.a11y_contrast))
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
                    subtitle = stringResource(R.string.settings_menu_tools_sub),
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
                subtitle = stringResource(R.string.settings_menu_appearance_sub),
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
                        subtitle = stringResource(R.string.layout_classic_sub),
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
                        label = focusLabel,
                        subtitle = stringResource(R.string.layout_focus_sub),
                        selected = Ink.uiReorg,
                        trailing = null,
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
                        subtitle = stringResource(R.string.design_standard_sub),
                        selected = Ink.designStyle == DesignStyle.Standard,
                        trailing = null,
                        grouped = isGlass,
                    ) { DesignGate.request(context, DesignStyle.Standard) }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.frameless,
                        label = stringResource(R.string.design_frameless),
                        subtitle = stringResource(R.string.design_frameless_sub),
                        selected = Ink.designStyle == DesignStyle.Frameless,
                        trailing = null,
                        grouped = isGlass,
                    ) { DesignGate.request(context, DesignStyle.Frameless) }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.elder,
                        label = stringResource(R.string.design_elder),
                        subtitle = stringResource(R.string.design_elder_sub),
                        selected = Ink.designStyle == DesignStyle.SimpleElder,
                        trailing = null,
                        grouped = isGlass,
                    ) { DesignGate.request(context, DesignStyle.SimpleElder) }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.material,
                        label = stringResource(R.string.design_material),
                        subtitle = stringResource(R.string.design_material_sub),
                        selected = Ink.designStyle == DesignStyle.Material,
                        trailing = null,
                        grouped = isGlass,
                    ) { DesignGate.request(context, DesignStyle.Material) }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.liquidGlass,
                        label = stringResource(R.string.design_liquid_glass),
                        subtitle = stringResource(R.string.design_liquid_glass_sub),
                        selected = Ink.designStyle == DesignStyle.LiquidGlass,
                        trailing = null,
                        grouped = isGlass,
                    ) { DesignGate.request(context, DesignStyle.LiquidGlass) }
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
                subtitle = stringResource(R.string.settings_menu_theme_bg_sub),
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
                        subtitle = stringResource(R.string.theme_mono_sub),
                        selected = themeEnabled && Ink.colorTheme == ColorTheme.Mono,
                        trailing = null,
                        enabled = themeEnabled,
                        grouped = isGlass,
                    ) { if (themeEnabled) UiPrefs.setColorTheme(context, ColorTheme.Mono) }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.palette,
                        label = stringResource(R.string.theme_yellow_purple),
                        subtitle = stringResource(R.string.theme_yellow_purple_sub),
                        selected = themeEnabled && Ink.colorTheme == ColorTheme.YellowPurple,
                        trailing = null,
                        enabled = themeEnabled,
                        grouped = isGlass,
                    ) { if (themeEnabled) UiPrefs.setColorTheme(context, ColorTheme.YellowPurple) }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.sparkle,
                        label = stringResource(R.string.theme_google_ai_era),
                        subtitle = stringResource(R.string.theme_google_ai_era_sub),
                        selected = themeEnabled && Ink.colorTheme == ColorTheme.GoogleAiEra,
                        trailing = null,
                        enabled = themeEnabled,
                        grouped = isGlass,
                    ) { if (themeEnabled) UiPrefs.setColorTheme(context, ColorTheme.GoogleAiEra) }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.palette,
                        label = stringResource(R.string.theme_dreamy_violet_blue),
                        subtitle = stringResource(R.string.theme_dreamy_violet_blue_sub),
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
                subtitle = stringResource(R.string.settings_menu_lang_sub),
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
                    LanguageChoice("繁體中文", "香港及台灣繁體介面與繁體站名", lang == UiPrefs.HANT) {
                        applyLanguage(context, UiPrefs.HANT)
                    }
                    LanguageChoice("简体中文", "简体中文界面与简体站名、全国地铁", lang == UiPrefs.HANS) {
                        applyLanguage(context, UiPrefs.HANS)
                    }
                    LanguageChoice("English", "English UI, stops, destinations & metro names", lang == UiPrefs.EN) {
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
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(if (isGlass) 14.dp else 10.dp),
    ) {
        item(key = "sub-header-a11y") {
            SettingsSubHeader(
                title = stringResource(R.string.settings_menu_a11y),
                subtitle = stringResource(R.string.settings_menu_a11y_sub),
                onBack = { model.settingsSection = null },
            )
        }

        item(key = "sub-a11y-list") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(Glyphs.a11y, stringResource(R.string.a11y)) { model.help = Help.A11y }
                SettingsGroupContainer(grouped = isGlass) {
                    StreamlinedRowButton(
                        icon = Glyphs.largeType,
                        label = stringResource(R.string.a11y_large),
                        selected = Ink.textScale > 1f,
                        trailing = null,
                        toggle = true,
                        grouped = isGlass,
                    ) { UiPrefs.setLargeText(context, Ink.textScale <= 1f) }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.contrast,
                        label = stringResource(R.string.a11y_contrast),
                        selected = Ink.highContrast,
                        trailing = null,
                        toggle = true,
                        grouped = isGlass,
                    ) { UiPrefs.setHighContrast(context, !Ink.highContrast) }
                    if (isGlass) SettingsInsetDivider()
                    StreamlinedRowButton(
                        icon = Glyphs.still,
                        label = stringResource(R.string.a11y_motion),
                        selected = Ink.reduceMotion,
                        trailing = null,
                        toggle = true,
                        grouped = isGlass,
                    ) { UiPrefs.setReduceMotion(context, !Ink.reduceMotion) }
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
                subtitle = stringResource(R.string.settings_menu_tools_sub),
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
    subtitle: String,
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
private fun LanguageChoice(label: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    StreamlinedRowButton(
        icon = Glyphs.language,
        label = label,
        subtitle = subtitle,
        selected = selected,
        trailing = null,
        onClick = onClick,
    )
}

private fun applyLanguage(context: Context, tag: String) {
    if (UiPrefs.language(context) == tag) return
    UiPrefs.setLanguage(context, tag)
    MainActivity.resetForLanguage(context, reopenSettingsSection = SettingsRoute.LANG)
    (context as? Activity)?.recreate()
}
