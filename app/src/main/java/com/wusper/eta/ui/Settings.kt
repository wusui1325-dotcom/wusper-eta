package com.wusper.eta.ui

import android.Manifest
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.onemorethink.liquidglass.components.GlassBadge
import com.onemorethink.liquidglass.components.GlassTabOption
import com.onemorethink.liquidglass.components.GlassTabs
import com.onemorethink.liquidglass.components.GlassTabsSize
import com.onemorethink.liquidglass.components.GlassToastType
import com.onemorethink.liquidglass.components.LocalGlassToast
import com.wusper.eta.R
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.ColorTheme
import com.wusper.eta.data.DesignStyle
import com.wusper.eta.data.Help
import com.wusper.eta.data.UiPrefs

@Composable
fun SettingsPane(model: AppModel) {
    val context = LocalContext.current
    LiquidGlassConfirmDialog(context)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) model.locateGranted()
    }
    val lang = UiPrefs.language(context)
    if (model.widgetPage) {
        WidgetAdminPane(model)
        return
    }
    val isGlass = Ink.isLiquidGlass
    val floatingChrome = isGlass || Ink.uiReorg
    val statusTop = if (floatingChrome) WindowInsets.statusBars.asPaddingValues().calculateTopPadding() else 0.dp
    val navBottom = if (floatingChrome) WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp
    val topOverlayClearance = if (Ink.uiReorg) SpatialTopOverlayClearance else LiquidTopOverlayPadding

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = if (floatingChrome) 16.dp else 20.dp,
                end = if (floatingChrome) 16.dp else 20.dp,
                top = if (floatingChrome) statusTop + topOverlayClearance + 4.dp else 12.dp,
                bottom = if (floatingChrome) navBottom + 28.dp else 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(if (isGlass) 12.dp else 8.dp),
        ) {
            item(key = "settings-header") {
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
                                    .height(68.dp),
                            )
                            GlassBadge(
                                text = if (Ink.uiReorg) "iOS 26 SPATIAL" else "LIQUID GLASS",
                                color = palette.brandSolid,
                                speed = 0f,
                                width = 128.dp,
                                height = 22.dp,
                            )
                        }
                    }
                } else {
                    Image(
                        painter = painterResource(R.drawable.ic_logo_lockup),
                        contentDescription = "Wusper ETA",
                        contentScale = ContentScale.Fit,
                        colorFilter = ColorFilter.tint(Ink.black),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(84.dp),
                    )
                }
            }

            // Experimental Features Section (UI Layout Reorg — iOS 26 Spatial Redesign)
            item(key = "settings-experimental") {
                val toast = LocalGlassToast.current
                val expLabel = stringResource(R.string.exp_ui_reorg)
                val badgeLabel = stringResource(R.string.exp_badge)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 2.dp),
                    ) {
                        SectionHead(Glyphs.labs, stringResource(R.string.exp_section), null)
                        if (isGlass) {
                            GlassBadge(
                                text = badgeLabel,
                                color = LocalLiquidGlassPalette.current.brandSolid,
                                speed = 0f,
                                width = 56.dp,
                                height = 20.dp,
                            )
                        } else {
                            StreamlinedPill(badgeLabel, inverted = true)
                        }
                    }
                    SettingsGroupContainer(grouped = isGlass) {
                        StreamlinedRowButton(
                            icon = Glyphs.spatialLayout,
                            label = expLabel,
                            subtitle = stringResource(R.string.exp_ui_reorg_sub),
                            selected = Ink.uiReorg,
                            trailing = null,
                            toggle = true,
                            grouped = isGlass,
                        ) {
                            val next = !Ink.uiReorg
                            UiPrefs.setUiReorg(context, next)
                            if (isGlass) {
                                toast?.show(
                                    title = expLabel,
                                    type = if (next) GlassToastType.Success else GlassToastType.Info,
                                    durationMs = 1500L,
                                    gather = false,
                                )
                            }
                        }
                    }
                }
            }

            if (!isGlass) {
                item(key = "div-exp") { SettingsSectionBreak() }
            }

            // Color Theme Section (disabled when Liquid Glass is active)
            item(key = "settings-theme") {
                val themeEnabled = !isGlass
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
                item(key = "div-1") { SettingsSectionBreak() }
            }

            // Design Style Section
            item(key = "settings-design") {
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
                            subtitle = stringResource(R.string.design_liquid_glass_sub),
                            selected = Ink.designStyle == DesignStyle.LiquidGlass,
                            trailing = null,
                            grouped = isGlass,
                        ) { DesignGate.request(context, DesignStyle.LiquidGlass) }
                    }
                }
            }

            if (!isGlass) {
                item(key = "div-2") { SettingsSectionBreak() }
            }

            // Background Image Section
            item(key = "settings-bg") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(Glyphs.photo, stringResource(R.string.bg_section), null)
                    BackgroundImagePicker(context = context)
                }
            }

            if (!isGlass) {
                item(key = "div-3") { SettingsSectionBreak() }
            }

            // Language Section
            item(key = "settings-lang") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(Glyphs.language, stringResource(R.string.language), null)
                    if (isGlass) {
                        val toast = LocalGlassToast.current
                        val langOptions = remember {
                            listOf(
                                GlassTabOption(UiPrefs.HANT, "繁體中文"),
                                GlassTabOption(UiPrefs.HANS, "簡体中文"),
                                GlassTabOption(UiPrefs.EN, "English"),
                            )
                        }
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
                                                durationMs = 1600L,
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
                        LanguageChoice("繁體中文", lang == UiPrefs.HANT) { applyLanguage(context, UiPrefs.HANT) }
                        LanguageChoice("簡体中文", lang == UiPrefs.HANS) { applyLanguage(context, UiPrefs.HANS) }
                        LanguageChoice("English", lang == UiPrefs.EN) { applyLanguage(context, UiPrefs.EN) }
                    }
                }
            }

            if (!isGlass) {
                item(key = "div-4") { SettingsSectionBreak() }
            }

            // Accessibility Section
            item(key = "settings-a11y") {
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

            if (!isGlass) {
                item(key = "div-5") { SettingsSectionBreak() }
            }

            // Location & Map Actions
            item(key = "settings-map-actions") {
                SettingsGroupContainer(grouped = isGlass) {
                    StreamlinedRowButton(
                        icon = Glyphs.locate,
                        label = stringResource(R.string.label_locate),
                        grouped = isGlass,
                    ) {
                        if (model.permitted(context)) model.locateGranted() else permission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                        model.closeSettings()
                    }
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
                item(key = "div-6") { SettingsSectionBreak() }
            }

            // Widgets & Onboarding Replay
            item(key = "settings-misc-actions") {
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
}

@Composable
private fun SettingsGroupContainer(
    grouped: Boolean,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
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
        Spacer(Modifier.height(6.dp))
        Hair()
        Spacer(Modifier.height(4.dp))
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

private fun applyLanguage(context: android.content.Context, tag: String) {
    if (UiPrefs.language(context) == tag) return
    UiPrefs.setLanguage(context, tag)
    (context as? Activity)?.recreate()
}
