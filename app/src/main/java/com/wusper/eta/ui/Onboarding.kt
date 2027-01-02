package com.wusper.eta.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.components.GlassButton
import com.onemorethink.liquidglass.components.GlassButtonSize
import com.onemorethink.liquidglass.components.GlassIconPosition
import com.onemorethink.liquidglass.engine.GlassStyles
import com.onemorethink.liquidglass.popup.rememberGlassPopupOverlayController
import com.wusper.eta.R
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.ColorTheme
import com.wusper.eta.data.DesignStyle
import com.wusper.eta.data.LiquidBgMode
import com.wusper.eta.data.UiPrefs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun OnboardingWizard(model: AppModel) {
    val step = model.onboardingStep.coerceIn(0, 5)
    val popupOverlay = rememberGlassPopupOverlayController()

    val bgColor by animateColorAsState(
        targetValue = Ink.paper,
        animationSpec = tween(if (Ink.reduceMotion) 0 else 280),
        label = "obBg",
    )

    val wizardContent: @Composable () -> Unit = {
        GaiEnergyField()
        Box(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentAlignment = Alignment.TopCenter,
        ) {
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 18.dp),
        ) {
            // Top step progress header
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Ink.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Glyph(Glyphs.bus, null, Ink.onAccent, 16.dp)
                    }
                    Spacer(Modifier.width(9.dp))
                    BasicText("Wusper ETA", style = Ink.title)
                }
                Spacer(Modifier.weight(1f))
                StepDots(current = step, total = 6)
            }

            Spacer(Modifier.height(20.dp))

            AnimatedContent(
                targetState = step,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    if (Ink.reduceMotion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else if (Ink.isLiquidGlass) {
                        fadeIn(tween(200, easing = FastOutSlowInEasing)) togetherWith fadeOut(tween(140))
                    } else {
                        val forward = targetState >= initialState
                        val glide = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                        (fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(320, easing = glide)) { if (forward) it / 6 else -it / 6 })
                            .togetherWith(
                                fadeOut(tween(170)) +
                                    slideOutHorizontally(tween(240, easing = glide)) { if (forward) -it / 8 else it / 8 },
                            )
                    }
                },
                label = "onboardingStep",
            ) { page ->
                when (page) {
                    0 -> LanguageStep()
                    1 -> ThemeStep()
                    2 -> DesignStep()
                    3 -> LayoutStep()
                    4 -> BackgroundStep()
                    else -> CompletionStep()
                }
            }

            Spacer(Modifier.height(14.dp))

            // Bottom action bar
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (step > 0) {
                    WizardSecondaryButton(
                        label = stringResource(R.string.ob_back),
                        modifier = Modifier.weight(0.36f),
                    ) {
                        model.onboardingStep = (step - 1).coerceAtLeast(0)
                    }
                }
                WizardPrimaryButton(
                    label = stringResource(if (step < 5) R.string.ob_next else R.string.ob_start),
                    icon = if (step < 5) Glyphs.arrowRight else Glyphs.sparkle,
                    modifier = Modifier.weight(if (step > 0) 0.64f else 1f),
                ) {
                    if (step < 5) {
                        model.onboardingStep = step + 1
                    } else {
                        model.completeOnboarding()
                    }
                }
            }
        }
        }
    }

    if (Ink.isLiquidGlass) {
        LiquidGlassRootScene(Modifier.fillMaxSize(), popupController = popupOverlay) { wizardContent() }
    } else {
        Box(
            Modifier
                .fillMaxSize()
                .background(bgColor),
            contentAlignment = Alignment.TopCenter,
        ) { wizardContent() }
    }
    val hasGlassPopup = Ink.isLiquidGlass && popupOverlay.hasOpenPopups
    BackHandler(enabled = hasGlassPopup || step > 0) {
        if (hasGlassPopup) {
            popupOverlay.dismissTop()
        } else {
            model.onboardingStep = (step - 1).coerceAtLeast(0)
        }
    }
}

@Composable
private fun StepDots(current: Int, total: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until total) {
            val active = i == current
            val passed = i < current
            Box(
                Modifier
                    .height(6.dp)
                    .width(if (active) 22.dp else 6.dp)
                    .clip(PillShape)
                    .background(
                        when {
                            active -> Ink.accent
                            passed -> Ink.accent.copy(alpha = 0.45f)
                            else -> Ink.mute.copy(alpha = 0.25f)
                        },
                    ),
            )
        }
    }
}

@Composable
private fun StepHeading(icon: ImageVector, stepTag: String, title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .clip(PillShape)
                .background(Ink.accentSoft)
                .padding(horizontal = 11.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph(icon, null, Ink.accent, 14.dp)
            Spacer(Modifier.width(6.dp))
            BasicText(
                stepTag,
                style = Ink.meta.copy(color = Ink.accent, fontWeight = FontWeight.SemiBold),
            )
        }
        Spacer(Modifier.height(14.dp))
        BasicText(
            title,
            style = Ink.display.copy(
                color = Ink.black,
                fontSize = 27.sp,
                lineHeight = 34.sp,
            ),
        )
        Spacer(Modifier.height(6.dp))
        BasicText(
            subtitle,
            style = Ink.body.copy(
                color = Ink.mute,
                lineHeight = 22.sp,
            ),
        )
    }
}

@Composable
private fun LanguageStep() {
    val context = LocalContext.current
    val current = UiPrefs.language(context)
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StepHeading(
            icon = Glyphs.language,
            stepTag = stringResource(R.string.ob_step_1_tag),
            title = stringResource(R.string.ob_lang_title),
            subtitle = stringResource(R.string.ob_lang_sub),
        )
        Spacer(Modifier.height(8.dp))
        WizardOptionCard(
            title = "繁體中文",
            subtitle = "香港及台灣通用繁體介面",
            selected = current == UiPrefs.HANT,
            leading = {
                LanguageBadge("繁", current == UiPrefs.HANT)
            },
        ) {
            if (current != UiPrefs.HANT) {
                UiPrefs.setLanguage(context, UiPrefs.HANT)
                com.wusper.eta.MainActivity.resetForLanguage(context)
                (context as? Activity)?.recreate()
            }
        }
        WizardOptionCard(
            title = "简体中文",
            subtitle = "简体中文界面",
            selected = current == UiPrefs.HANS,
            leading = {
                LanguageBadge("简", current == UiPrefs.HANS)
            },
        ) {
            if (current != UiPrefs.HANS) {
                UiPrefs.setLanguage(context, UiPrefs.HANS)
                com.wusper.eta.MainActivity.resetForLanguage(context)
                (context as? Activity)?.recreate()
            }
        }
        WizardOptionCard(
            title = "English",
            subtitle = "English interface for Hong Kong transit",
            selected = current == UiPrefs.EN,
            leading = {
                LanguageBadge("EN", current == UiPrefs.EN)
            },
        ) {
            if (current != UiPrefs.EN) {
                UiPrefs.setLanguage(context, UiPrefs.EN)
                com.wusper.eta.MainActivity.resetForLanguage(context)
                (context as? Activity)?.recreate()
            }
        }
    }
}

@Composable
private fun LanguageBadge(code: String, selected: Boolean) {
    Box(
        Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Ink.accent else Ink.surface),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            code,
            style = Ink.title.copy(
                color = if (selected) Ink.onAccent else Ink.black,
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}

@Composable
private fun ThemeStep() {
    val context = LocalContext.current
    val current = Ink.colorTheme
    val enabled = !Ink.isLiquidGlass
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StepHeading(
            icon = Glyphs.palette,
            stepTag = stringResource(R.string.ob_step_2_tag),
            title = stringResource(R.string.ob_theme_title),
            subtitle = stringResource(R.string.ob_theme_sub),
        )
        if (!enabled) {
            LiquidGlassNotice(stringResource(R.string.theme_disabled_liquid_glass))
        }
        Spacer(Modifier.height(6.dp))
        WizardOptionCard(
            title = stringResource(R.string.theme_mono),
            subtitle = stringResource(R.string.theme_mono_sub),
            selected = enabled && current == ColorTheme.Mono,
            enabled = enabled,
            recommended = true,
            leading = { ThemeSwatch(Color(0xFFFFFFFF), Color(0xFF0A0A0B), Color(0xFF8E8E93)) },
        ) { if (enabled) UiPrefs.setColorTheme(context, ColorTheme.Mono) }

        WizardOptionCard(
            title = stringResource(R.string.theme_yellow_purple),
            subtitle = stringResource(R.string.theme_yellow_purple_sub),
            selected = enabled && current == ColorTheme.YellowPurple,
            enabled = enabled,
            leading = { ThemeSwatch(Color(0xFFFFF5D1), Color(0xFF5623A8), Color(0xFFF5B800)) },
        ) { if (enabled) UiPrefs.setColorTheme(context, ColorTheme.YellowPurple) }

        WizardOptionCard(
            title = stringResource(R.string.theme_google_ai_era),
            subtitle = stringResource(R.string.theme_google_ai_era_sub),
            selected = enabled && current == ColorTheme.GoogleAiEra,
            enabled = enabled,
            leading = { ThemeSwatch(Color(0xFFDBF1FF), Color(0xFF2B7FFF), Color(0xFF8296FF)) },
        ) { if (enabled) UiPrefs.setColorTheme(context, ColorTheme.GoogleAiEra) }

        WizardOptionCard(
            title = stringResource(R.string.theme_dreamy_violet_blue),
            subtitle = stringResource(R.string.theme_dreamy_violet_blue_sub),
            selected = enabled && current == ColorTheme.DreamyVioletBlue,
            enabled = enabled,
            leading = { ThemeSwatch(Color(0xFFEEF0FF), Color(0xFF5B66E0), Color(0xFFA7B0FF)) },
        ) { if (enabled) UiPrefs.setColorTheme(context, ColorTheme.DreamyVioletBlue) }

        Spacer(Modifier.height(4.dp))
        LiveMiniPreviewCard()
    }
}

@Composable
internal fun ThemeSwatch(c1: Color, c2: Color, c3: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy((-8).dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(c1).border(1.5.dp, Ink.paper, CircleShape))
        Box(Modifier.size(22.dp).clip(CircleShape).background(c2).border(1.5.dp, Ink.paper, CircleShape))
        Box(Modifier.size(22.dp).clip(CircleShape).background(c3).border(1.5.dp, Ink.paper, CircleShape))
    }
}

@Composable
private fun DesignStep() {
    val context = LocalContext.current
    LiquidGlassConfirmDialog(context)
    val current = Ink.designStyle
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        StepHeading(
            icon = Glyphs.design,
            stepTag = stringResource(R.string.ob_step_3_tag),
            title = stringResource(R.string.ob_design_title),
            subtitle = stringResource(R.string.ob_design_sub),
        )
        Spacer(Modifier.height(4.dp))
        WizardOptionCard(
            title = stringResource(R.string.design_standard),
            subtitle = stringResource(R.string.design_standard_sub),
            selected = current == DesignStyle.Standard,
            recommended = true,
            leading = { DesignIconBadge(Glyphs.design, current == DesignStyle.Standard) },
        ) { DesignGate.request(context, DesignStyle.Standard) }

        WizardOptionCard(
            title = stringResource(R.string.design_frameless),
            subtitle = stringResource(R.string.design_frameless_sub),
            selected = current == DesignStyle.Frameless,
            leading = { DesignIconBadge(Glyphs.frameless, current == DesignStyle.Frameless) },
        ) { DesignGate.request(context, DesignStyle.Frameless) }

        WizardOptionCard(
            title = stringResource(R.string.design_elder),
            subtitle = stringResource(R.string.design_elder_sub),
            selected = current == DesignStyle.SimpleElder,
            leading = { DesignIconBadge(Glyphs.elder, current == DesignStyle.SimpleElder) },
        ) { DesignGate.request(context, DesignStyle.SimpleElder) }

        WizardOptionCard(
            title = stringResource(R.string.design_material),
            subtitle = stringResource(R.string.design_material_sub),
            selected = current == DesignStyle.Material,
            leading = { DesignIconBadge(Glyphs.material, current == DesignStyle.Material) },
        ) { DesignGate.request(context, DesignStyle.Material) }

        WizardOptionCard(
            title = stringResource(R.string.design_liquid_glass),
            subtitle = stringResource(R.string.design_liquid_glass_sub),
            selected = current == DesignStyle.LiquidGlass,
            leading = { DesignIconBadge(Glyphs.liquidGlass, current == DesignStyle.LiquidGlass) },
        ) { DesignGate.request(context, DesignStyle.LiquidGlass) }

        WizardOptionCard(
            title = stringResource(R.string.design_editorial_paper),
            subtitle = stringResource(R.string.design_editorial_paper_sub),
            selected = current == DesignStyle.EditorialPaper,
            leading = { DesignIconBadge(Glyphs.editorialPaper, current == DesignStyle.EditorialPaper) },
        ) { DesignGate.request(context, DesignStyle.EditorialPaper) }

        Spacer(Modifier.height(2.dp))
        LiveMiniPreviewCard()
    }
}


@Composable
private fun LayoutStep() {
    val context = LocalContext.current
    val current = Ink.uiReorg
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StepHeading(
            icon = Glyphs.spatialLayout,
            stepTag = stringResource(R.string.ob_step_4_tag),
            title = stringResource(R.string.ob_layout_title),
            subtitle = stringResource(R.string.ob_layout_sub),
        )
        Spacer(Modifier.height(6.dp))
        WizardOptionCard(
            title = stringResource(R.string.layout_focus),
            subtitle = stringResource(R.string.layout_focus_sub),
            selected = current,
            recommended = true,
            leading = { DesignIconBadge(Glyphs.spatialLayout, current) },
        ) {
            if (!current) UiPrefs.setUiReorg(context, true)
        }
        WizardOptionCard(
            title = stringResource(R.string.layout_classic),
            subtitle = stringResource(R.string.layout_classic_sub),
            selected = !current,
            leading = { DesignIconBadge(Glyphs.design, !current) },
        ) {
            if (current) UiPrefs.setUiReorg(context, false)
        }
        Spacer(Modifier.height(4.dp))
        LiveMiniPreviewCard()
    }
}

@Composable
private fun BackgroundStep() {
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StepHeading(
            icon = Glyphs.photo,
            stepTag = stringResource(R.string.ob_step_5_tag),
            title = stringResource(R.string.ob_bg_title),
            subtitle = stringResource(R.string.ob_bg_sub),
        )
        Spacer(Modifier.height(4.dp))
        BackgroundImagePicker(context = context)
        Spacer(Modifier.height(4.dp))
        LiveMiniPreviewCard()
    }
}

@Composable
private fun DesignIconBadge(icon: ImageVector, selected: Boolean) {
    Box(
        Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Ink.accent else Ink.surface),
        contentAlignment = Alignment.Center,
    ) {
        Glyph(icon, null, if (selected) Ink.onAccent else Ink.black, 20.dp)
    }
}

@Composable
private fun LiveMiniPreviewCard() {
    val rowInner: @Composable () -> Unit = {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .clip(PillShape)
                    .background(Ink.accent)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Glyph(Glyphs.bus, null, Ink.onAccent, 14.dp)
                Spacer(Modifier.width(5.dp))
                BasicText(
                    "101",
                    style = Ink.route.copy(color = Ink.onAccent, fontSize = (15.5f * Ink.effectiveScale).sp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                BasicText(
                    stringResource(R.string.ob_preview_dest),
                    style = Ink.arrivalBound,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                BasicText(
                    stringResource(R.string.ob_preview_stop),
                    style = Ink.arrivalStop,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(8.dp))
            BasicText(
                "2′",
                style = Ink.arrivalEta.copy(color = Ink.accent),
            )
        }
    }
    if (Ink.isLiquidGlass) {
        LiquidGlassCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 24.dp,
        ) { rowInner() }
    } else {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(Ink.cardShape)
                .background(Ink.wash)
                .border(Ink.lineWidth, Ink.line, Ink.cardShape),
        ) { rowInner() }
    }
}

@Composable
private fun CompletionStep() {
    val context = LocalContext.current
    val pop = remember { Animatable(if (Ink.reduceMotion) 1f else 0.65f) }
    LaunchedEffect(Unit) {
        if (!Ink.reduceMotion) {
            pop.animateTo(1f, spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessLow))
        }
    }
    val orbit = if (Ink.reduceMotion) {
        0f
    } else {
        val inf = rememberInfiniteTransition(label = "obOrbit")
        inf.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart),
            label = "angle",
        ).value
    }

    val accent = Ink.accent
    val accentSoft = Ink.accentSoft
    val onAccent = Ink.onAccent

    val langLabel = when (UiPrefs.language(context)) {
        UiPrefs.HANS -> "简体中文"
        UiPrefs.EN -> "English"
        else -> "繁體中文"
    }
    val themeLabel = if (Ink.isLiquidGlass) {
        stringResource(R.string.design_liquid_glass)
    } else when (Ink.colorTheme) {
        ColorTheme.Mono -> stringResource(R.string.theme_mono)
        ColorTheme.YellowPurple -> stringResource(R.string.theme_yellow_purple)
        ColorTheme.GoogleAiEra -> stringResource(R.string.theme_google_ai_era)
        ColorTheme.DreamyVioletBlue -> stringResource(R.string.theme_dreamy_violet_blue)
    }
    val designLabel = when (Ink.designStyle) {
        DesignStyle.Standard -> stringResource(R.string.design_standard)
        DesignStyle.Frameless -> stringResource(R.string.design_frameless)
        DesignStyle.SimpleElder -> stringResource(R.string.design_elder)
        DesignStyle.Material -> stringResource(R.string.design_material)
        DesignStyle.LiquidGlass -> stringResource(R.string.design_liquid_glass)
        DesignStyle.EditorialPaper -> stringResource(R.string.design_editorial_paper)
    }
    val layoutLabel = stringResource(if (Ink.uiReorg) R.string.layout_focus else R.string.layout_classic)
    val bgLabel = when (Ink.liquidBgMode) {
        LiquidBgMode.Random -> stringResource(R.string.bg_random)
        LiquidBgMode.Crystal -> stringResource(R.string.bg_crystal)
        LiquidBgMode.Obsidian -> stringResource(R.string.bg_obsidian)
        LiquidBgMode.Custom -> stringResource(R.string.bg_custom)
        LiquidBgMode.None -> stringResource(R.string.bg_none)
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // Exquisite animated celebration emblem
        Box(
            Modifier
                .size(168.dp)
                .graphicsLayer {
                    scaleX = pop.value
                    scaleY = pop.value
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val rOuter = size.minDimension * 0.46f
                val rMid = size.minDimension * 0.35f

                // Soft radiant aura
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accentSoft.copy(alpha = 0.9f), accentSoft.copy(alpha = 0f)),
                        center = Offset(cx, cy),
                        radius = size.minDimension * 0.5f,
                    ),
                    radius = size.minDimension * 0.5f,
                    center = Offset(cx, cy),
                )

                // Concentric precision rings
                drawCircle(
                    color = accent.copy(alpha = 0.16f),
                    radius = rOuter,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.dp.toPx()),
                )
                drawCircle(
                    color = accent.copy(alpha = 0.28f),
                    radius = rMid,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.5.dp.toPx()),
                )

                // Orbital celebration dots
                val count = 6
                for (i in 0 until count) {
                    val deg = orbit + i * (360f / count)
                    val rad = Math.toRadians(deg.toDouble())
                    val ringR = if (i % 2 == 0) rOuter else rMid
                    val px = cx + (ringR * cos(rad)).toFloat()
                    val py = cy + (ringR * sin(rad)).toFloat()
                    drawCircle(
                        color = if (i % 2 == 0) accent else accent.copy(alpha = 0.55f),
                        radius = if (i % 2 == 0) 4.2.dp.toPx() else 2.8.dp.toPx(),
                        center = Offset(px, py),
                    )
                }
            }

            Box(
                Modifier
                    .size(78.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(Glyphs.check, null, onAccent, 38.dp)
            }
        }

        Spacer(Modifier.height(22.dp))

        Row(
            Modifier
                .clip(PillShape)
                .background(Ink.accentSoft)
                .padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph(Glyphs.sparkle, null, Ink.accent, 14.dp)
            Spacer(Modifier.width(6.dp))
            BasicText(
                stringResource(R.string.ob_done_badge),
                style = Ink.meta.copy(color = Ink.accent, fontWeight = FontWeight.SemiBold),
            )
        }

        Spacer(Modifier.height(14.dp))

        BasicText(
            stringResource(R.string.ob_done_title),
            style = Ink.display.copy(fontSize = 28.sp, textAlign = TextAlign.Center, lineHeight = 36.sp),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(10.dp))

        BasicText(
            stringResource(R.string.ob_done_encourage),
            style = Ink.body.copy(
                color = Ink.mute,
                textAlign = TextAlign.Center,
                lineHeight = 24.sp,
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        )

        Spacer(Modifier.height(24.dp))

        // Chosen setup summary card
        val summaryContent: @Composable () -> Unit = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SummaryRow(Glyphs.language, stringResource(R.string.language), langLabel)
                SummaryRow(Glyphs.palette, stringResource(R.string.theme_section), themeLabel)
                SummaryRow(Glyphs.design, stringResource(R.string.design_section), designLabel)
                SummaryRow(Glyphs.spatialLayout, stringResource(R.string.layout_section), layoutLabel)
                SummaryRow(Glyphs.photo, stringResource(R.string.bg_section), bgLabel)
            }
        }
        if (Ink.isLiquidGlass) {
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 24.dp,
            ) { summaryContent() }
        } else {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(Ink.cardShape)
                    .background(Ink.wash)
                    .border(Ink.lineWidth, Ink.line, Ink.cardShape),
            ) { summaryContent() }
        }
    }
}

@Composable
private fun SummaryRow(icon: ImageVector, label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Glyph(icon, null, Ink.accent, 16.dp)
        Spacer(Modifier.width(10.dp))
        BasicText(label, style = Ink.meta)
        Spacer(Modifier.weight(1f))
        BasicText(value, style = Ink.body.copy(fontWeight = FontWeight.SemiBold))
    }
}


@Composable
private fun RecommendTag(glass: Boolean) {
    val bg = if (glass) {
        LocalLiquidGlassPalette.current.brandSolid.copy(alpha = 0.22f)
    } else {
        Ink.accentSoft
    }
    val fg = if (glass) {
        LocalLiquidGlassPalette.current.foreground
    } else {
        Ink.accent
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .border(
                width = if (glass) 0.75.dp else Ink.lineWidth,
                color = if (glass) fg.copy(alpha = 0.28f) else Ink.accent.copy(alpha = 0.35f),
                shape = RoundedCornerShape(999.dp),
            )
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        BasicText(
            stringResource(R.string.recommended),
            style = Ink.small.copy(
                color = fg,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
            ),
        )
    }
}

@Composable
private fun WizardOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean = true,
    recommended: Boolean = false,
    leading: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = rememberPressScale(pressed && enabled, 0.975f)
    if (Ink.isLiquidGlass) {
        val palette = LocalLiquidGlassPalette.current
        LiquidGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else 0.44f),
            cornerRadius = 22.dp,
            interactive = enabled,
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .clickable(source, indication = null, enabled = enabled, onClick = onClick),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    leading()
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BasicText(
                                title,
                                style = Ink.title.copy(
                                    color = palette.foreground,
                                    fontWeight = if (selected && enabled) FontWeight.Bold else FontWeight.SemiBold,
                                ),
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (recommended) {
                                Spacer(Modifier.width(8.dp))
                                RecommendTag(glass = true)
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        BasicText(
                            subtitle,
                            style = Ink.meta.copy(
                                color = palette.mutedForeground,
                                fontSize = 13.sp,
                            ),
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                LiquidGlassCapBadge(
                    selected = selected,
                    enabled = enabled,
                    onCheckedChange = { if (enabled) onClick() },
                )
            }
        }
        return
    }
    val bg by animateColorAsState(
        targetValue = if (selected) Ink.accentSoft else Ink.wash,
        animationSpec = tween(if (Ink.reduceMotion) 0 else 180),
        label = "optBg",
    )
    val borderCol by animateColorAsState(
        targetValue = if (selected) Ink.accent else Ink.line,
        animationSpec = tween(if (Ink.reduceMotion) 0 else 180),
        label = "optBorder",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(Ink.cardShape)
            .background(bg)
            .border(if (selected) 2.dp else Ink.lineWidth, borderCol, Ink.cardShape)
            .clickable(source, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    title,
                    style = Ink.title.copy(
                        color = if (selected) Ink.black else Ink.black,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    ),
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (recommended) {
                    Spacer(Modifier.width(8.dp))
                    RecommendTag(glass = false)
                }
            }
            Spacer(Modifier.height(3.dp))
            BasicText(
                subtitle,
                style = Ink.meta.copy(fontSize = 13.sp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (selected) Ink.accent else Ink.paper)
                .border(if (selected) 0.dp else 1.5.dp, if (selected) Color.Transparent else Ink.mute.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Glyph(Glyphs.check, null, Ink.onAccent, 14.dp)
            }
        }
    }
}

@Composable
private fun WizardPrimaryButton(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    if (Ink.isLiquidGlass) {
        GlassButton(
            onClick = onClick,
            text = label,
            preset = GlassStyles.Sapphire,
            tint = 0.62f,
            blur = 0f,
            contentColor = Color.White,
            size = GlassButtonSize.Lg,
            icon = { Glyph(icon, null, Color.White, 18.dp) },
            iconPosition = GlassIconPosition.End,
            modifier = modifier.height(54.dp),
        )
        return
    }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = rememberPressScale(pressed, 0.96f)
    Row(
        modifier
            .height(54.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(PillShape)
            .background(Ink.accent)
            .clickable(source, indication = null, onClick = onClick)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            label,
            style = Ink.title.copy(color = Ink.onAccent, fontWeight = FontWeight.Bold),
        )
        Spacer(Modifier.width(8.dp))
        Glyph(icon, null, Ink.onAccent, 18.dp)
    }
}

@Composable
private fun WizardSecondaryButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    if (Ink.isLiquidGlass) {
        val palette = LocalLiquidGlassPalette.current
        GlassButton(
            onClick = onClick,
            text = label,
            tint = if (palette.isDark) 0.28f else 0.22f,
            blur = 0f,
            optics = LiquidGlassOpticalPresets.ControlPill,
            contentColor = palette.foreground,
            size = GlassButtonSize.Lg,
            modifier = modifier.height(54.dp),
        )
        return
    }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = rememberPressScale(pressed, 0.96f)
    Box(
        modifier
            .height(54.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(PillShape)
            .background(Ink.wash)
            .border(Ink.lineWidth, Ink.line, PillShape)
            .clickable(source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = Ink.title.copy(color = Ink.black))
    }
}
