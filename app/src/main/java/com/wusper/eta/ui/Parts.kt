package com.wusper.eta.ui

import com.onemorethink.liquidglass.engine.GlassSwapText
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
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
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Button
import android.graphics.SweepGradient
import android.graphics.Matrix
import android.graphics.BlurMaskFilter
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.sp
import com.wusper.eta.R
import com.onemorethink.liquidglass.components.GlassButton
import com.onemorethink.liquidglass.components.GlassButtonSize
import com.onemorethink.liquidglass.components.GlassDialog
import com.onemorethink.liquidglass.components.GlassDialogAction
import com.onemorethink.liquidglass.components.GlassDialogActionVariant
import com.onemorethink.liquidglass.components.GlassIconPosition
import com.onemorethink.liquidglass.components.GlassInput
import com.onemorethink.liquidglass.components.GlassInputSize
import com.onemorethink.liquidglass.engine.GlassMaterial
import com.onemorethink.liquidglass.engine.GlassStyles
import com.onemorethink.liquidglass.engine.LocalGlassBackdrop
import com.wusper.eta.data.ColorTheme
import com.wusper.eta.data.ColorVisionMode
import com.wusper.eta.data.DesignStyle
import com.wusper.eta.data.LiquidBgMode
import com.wusper.eta.data.EtaSlot
import com.wusper.eta.data.EtaState
import com.wusper.eta.data.Help
import com.wusper.eta.data.UiPrefs
import com.wusper.eta.boot.InstantHomeView
import kotlinx.coroutines.delay

internal val PillShape = RoundedCornerShape(999.dp)
internal val CardShape8 = RoundedCornerShape(8.dp)
internal val CardShape16 = RoundedCornerShape(16.dp)
internal val CardShape18 = RoundedCornerShape(18.dp)
internal val CardShape20 = RoundedCornerShape(20.dp)
internal val FieldShape14 = RoundedCornerShape(14.dp)

object Ink {
    var night by mutableStateOf(false)
    var liquidDark by mutableStateOf(false)
    var textScale by mutableStateOf(1f)
    var highContrast by mutableStateOf(false)
    var reduceMotion by mutableStateOf(false)
    var boldText by mutableStateOf(false)
    var largeTouch by mutableStateOf(false)
    var voiceAnnounce by mutableStateOf(false)
    var hapticFeedback by mutableStateOf(true)
    var colorVisionMode by mutableStateOf(ColorVisionMode.Standard)
    var liquidBgMode by mutableStateOf(LiquidBgMode.Random)
    var liquidBgCustomVersion by mutableLongStateOf(0L)
    val sessionRandomBgIndex: Int get() = com.wusper.eta.boot.FastBoot.sessionRandomBgIndex
    var colorTheme by mutableStateOf(ColorTheme.Mono)
    var designStyle by mutableStateOf(DesignStyle.Standard)
    var uiReorg by mutableStateOf(false)
    var lang by mutableStateOf(UiPrefs.HANT)
    var materialScheme by mutableStateOf<ColorScheme?>(null)
    private val sans = FontFamily.SansSerif
    private val serif = FontFamily.Serif

    val isStandard: Boolean get() = designStyle == DesignStyle.Standard
    val isFrameless: Boolean get() = designStyle == DesignStyle.Frameless
    val isElder: Boolean get() = designStyle == DesignStyle.SimpleElder
    val isMaterial: Boolean get() = designStyle == DesignStyle.Material
    val isLiquidGlass: Boolean get() = designStyle == DesignStyle.LiquidGlass
    val isEditorialPaper: Boolean get() = designStyle == DesignStyle.EditorialPaper
    val effectiveScale: Float
        get() = if (designStyle == DesignStyle.SimpleElder) maxOf(textScale, 1.48f) else textScale
    val minTouchSize: Dp
        get() = if (largeTouch || isElder) 52.dp else 44.dp
    val displayFontFamily: FontFamily
        get() = if (isEditorialPaper) serif else sans

    private fun boostWeight(base: FontWeight, bold: Boolean): FontWeight {
        if (!bold) return base
        return when {
            base.weight < FontWeight.Medium.weight -> FontWeight.Medium
            base.weight < FontWeight.SemiBold.weight -> FontWeight.SemiBold
            base.weight < FontWeight.Bold.weight -> FontWeight.Bold
            else -> FontWeight.ExtraBold
        }
    }

    private class Type(
        val night: Boolean,
        val contrast: Boolean,
        val scale: Float,
        val theme: ColorTheme,
        val style: DesignStyle,
        val bold: Boolean,
    ) {
        private val isGlass = style == DesignStyle.LiquidGlass
        private val isEditorial = style == DesignStyle.EditorialPaper
        private val isEditorialMono = isEditorial && theme == ColorTheme.Mono
        val paper: Color = when {
            isGlass -> LiquidGlassTokens.paper(night)
            isEditorialMono -> if (night) Color(0xFF151412) else Color(0xFFF7F3EB)
            else -> when (theme) {
                ColorTheme.Mono -> if (night) Color(0xFF0A0A0B) else Color(0xFFFFFFFF)
                ColorTheme.YellowPurple -> if (night) Color(0xFF150E24) else Color(0xFFFFFDF5)
                ColorTheme.GoogleAiEra -> if (night) Color(0xFF000000) else Color(0xFFFFFFFF)
                ColorTheme.DreamyVioletBlue -> if (night) Color(0xFF111326) else Color(0xFFF7F6FF)
            }
        }
        val black: Color = when {
            isGlass -> LiquidGlassTokens.text(night)
            isEditorialMono -> if (night) Color(0xFFEFEAE0) else Color(0xFF191714)
            else -> when (theme) {
                ColorTheme.Mono -> if (night) Color(0xFFFFFFFF) else Color(0xFF0A0A0B)
                ColorTheme.YellowPurple -> if (night) Color(0xFFFFD54F) else Color(0xFF32185E)
                ColorTheme.GoogleAiEra -> if (night) Color(0xFFF2F3F5) else Color(0xFF1F1F1F)
                ColorTheme.DreamyVioletBlue -> if (night) Color(0xFFE6E8FF) else Color(0xFF272A57)
            }
        }
        val accent: Color = when {
            isGlass -> LiquidGlassPalettes.forTheme(night).brand
            isEditorialMono -> if (night) Color(0xFFD87A6A) else Color(0xFFB83B2A)
            else -> when (theme) {
                ColorTheme.Mono -> black
                ColorTheme.YellowPurple -> if (night) Color(0xFFFFD54F) else Color(0xFF5623A8)
                ColorTheme.GoogleAiEra -> if (night) Color(0xFFB8D2FF) else Color(0xFF0A4B78)
                ColorTheme.DreamyVioletBlue -> if (night) Color(0xFF969FFF) else Color(0xFF5B66E0)
            }
        }
        val onAccent: Color = when {
            isGlass -> Color.White
            isEditorialMono -> if (night) Color(0xFF151412) else Color(0xFFFDFBF6)
            else -> when (theme) {
                ColorTheme.Mono -> paper
                ColorTheme.YellowPurple -> if (night) Color(0xFF1A0F2E) else Color(0xFFFFF5CC)
                ColorTheme.GoogleAiEra -> if (night) Color(0xFF07152E) else Color(0xFFFFFFFF)
                ColorTheme.DreamyVioletBlue -> if (night) Color(0xFF10132A) else Color(0xFFFFFFFF)
            }
        }
        val accentSoft: Color = when {
            isGlass -> LiquidGlassPalettes.forTheme(night).brand.copy(alpha = if (night) 0.24f else 0.16f)
            isEditorialMono -> if (night) Color(0xFF2B2420) else Color(0xFFECE2D4)
            else -> when (theme) {
                ColorTheme.Mono -> if (night) Color(0xFF222228) else Color(0xFFECECF1)
                ColorTheme.YellowPurple -> if (night) Color(0xFF382661) else Color(0xFFFFF0B8)
                ColorTheme.GoogleAiEra -> if (night) Color(0xFF192967) else Color(0xFFDBF1FF)
                ColorTheme.DreamyVioletBlue -> if (night) Color(0xFF2A2F5C) else Color(0xFFE2E5FF)
            }
        }
        val mute: Color = if (contrast || style == DesignStyle.SimpleElder) {
            black.copy(alpha = 0.82f)
        } else if (isGlass) {
            LiquidGlassTokens.textMuted(night)
        } else if (isEditorialMono) {
            if (night) Color(0xFFA8A092) else Color(0xFF635B4E)
        } else {
            when (theme) {
                ColorTheme.Mono -> if (night) Color(0xFF9A9AA1) else Color(0xFF6B6B72)
                ColorTheme.YellowPurple -> if (night) Color(0xFFBBA8DC) else Color(0xFF745B98)
                ColorTheme.GoogleAiEra -> if (night) Color(0xFF9CA3AF) else Color(0xFF5F6368)
                ColorTheme.DreamyVioletBlue -> if (night) Color(0xFF9CA3D4) else Color(0xFF686EA3)
            }
        }
        val line: Color = if (contrast) {
            black
        } else if (style == DesignStyle.Frameless || style == DesignStyle.Material) {
            Color.Transparent
        } else if (isGlass) {
            LiquidGlassTokens.rimMid(night)
        } else if (isEditorialMono) {
            if (night) Color(0xFF3A352E) else Color(0xFFD4C9B6)
        } else {
            when (theme) {
                ColorTheme.Mono -> if (night) Color(0xFF26262A) else Color(0xFFE5E5EA)
                ColorTheme.YellowPurple -> if (night) Color(0xFF352659) else Color(0xFFECDFB8)
                ColorTheme.GoogleAiEra -> if (night) Color(0x12FFFFFF) else Color(0x0D1F1F1F)
                ColorTheme.DreamyVioletBlue -> if (night) Color(0xFF292D52) else Color(0xFFDCDCF7)
            }
        }
        val wash: Color = when {
            isGlass -> LiquidGlassTokens.frostCenter(night)
            isEditorialMono -> if (night) Color(0xFF201E1B) else Color(0xFFFDFBF6)
            else -> when (theme) {
                ColorTheme.Mono -> if (night) Color(0xFF16161A) else if (style == DesignStyle.Frameless || style == DesignStyle.Material) Color(0xFFF3F3F7) else Color(0xFFF6F6F8)
                ColorTheme.YellowPurple -> if (night) Color(0xFF211738) else Color(0xFFFFF5D1)
                ColorTheme.GoogleAiEra -> if (night) Color(0xFF0E0F12) else Color(0xFFF7F8FA)
                ColorTheme.DreamyVioletBlue -> if (night) Color(0xFF1A1D38) else Color(0xFFEEF0FF)
            }
        }
        val surface: Color = when {
            isGlass -> LiquidGlassTokens.surfacePressed(night)
            isEditorialMono -> if (night) Color(0xFF2A2723) else Color(0xFFEAE2D3)
            else -> when (theme) {
                ColorTheme.Mono -> if (night) Color(0xFF212127) else Color(0xFFECECF1)
                ColorTheme.YellowPurple -> if (night) Color(0xFF2F2150) else Color(0xFFF7E5AD)
                ColorTheme.GoogleAiEra -> if (night) Color(0xFF17181B) else Color(0xFFF1F3F6)
                ColorTheme.DreamyVioletBlue -> if (night) Color(0xFF25294D) else Color(0xFFDFE3FF)
            }
        }
        val bar: Color = when {
            isGlass -> LiquidGlassTokens.bar(night)
            isEditorialMono -> if (night) Color(0xFF1A1815) else Color(0xFFF3ECE0)
            else -> when (theme) {
                ColorTheme.Mono -> if (night) Color(0xFF131316) else if (style == DesignStyle.Material) Color(0xFFF3F3F7) else Color(0xFFFFFFFF)
                ColorTheme.YellowPurple -> if (night) Color(0xFF1C1330) else Color(0xFFFFF8DF)
                ColorTheme.GoogleAiEra -> if (night) Color(0xFF0C0D0F) else Color(0xFFF4F6F9)
                ColorTheme.DreamyVioletBlue -> if (night) Color(0xFF161933) else Color(0xFFF0F2FF)
            }
        }
        val barInk: Color = when {
            isGlass -> LiquidGlassTokens.barInk(night)
            isEditorialMono -> if (night) Color(0xFFEFEAE0) else Color(0xFF191714)
            else -> when (theme) {
                ColorTheme.Mono -> if (night) Color(0xFFFFFFFF) else Color(0xFF0A0A0B)
                ColorTheme.YellowPurple -> if (night) Color(0xFFFFD54F) else Color(0xFF4A1F8A)
                ColorTheme.GoogleAiEra -> if (night) Color(0xFFB8D2FF) else Color(0xFF0A4B78)
                ColorTheme.DreamyVioletBlue -> if (night) Color(0xFFB5BCFF) else Color(0xFF474FA8)
            }
        }
        val s = if (style == DesignStyle.SimpleElder) maxOf(scale, 1.48f) else scale
        private val isGai = !isGlass && !isEditorial && theme == ColorTheme.GoogleAiEra
        private val headingFam = if (isEditorial) serif else sans
        private fun w(base: FontWeight): FontWeight = boostWeight(base, bold)
        val word = TextStyle(color = black, fontSize = (15f * (if (style == DesignStyle.SimpleElder) 1.25f else 1f)).sp, fontWeight = w(if (isGai) FontWeight.Medium else FontWeight.SemiBold), fontFamily = sans, letterSpacing = if (isGai) (-0.2).sp else 0.2.sp)
        val title = TextStyle(color = black, fontSize = (16f * (if (style == DesignStyle.SimpleElder) 1.30f else 1f)).sp, fontWeight = w(if (isGai) FontWeight.Normal else FontWeight.SemiBold), fontFamily = headingFam, letterSpacing = if (isEditorial) 0.1.sp else if (isGai) (-0.38).sp else (-0.2).sp)
        val body = TextStyle(color = black, fontSize = (15f * (if (style == DesignStyle.SimpleElder) 1.26f else 1f)).sp, fontWeight = w(FontWeight.Normal), fontFamily = sans)
        val display = TextStyle(color = black, fontSize = 28.sp, fontWeight = w(if (isGai) FontWeight.Normal else FontWeight.Bold), fontFamily = headingFam, letterSpacing = if (isEditorial) (-0.2).sp else if (isGai) (-0.75).sp else (-0.6).sp)
        val route = TextStyle(color = black, fontSize = (19f * (if (style == DesignStyle.SimpleElder) 1.25f else 1f)).sp, fontWeight = w(FontWeight.Bold), fontFamily = headingFam, fontFeatureSettings = "tnum", letterSpacing = (-0.3).sp)
        val minute = TextStyle(color = black, fontSize = (19f * (if (style == DesignStyle.SimpleElder) 1.25f else 1f)).sp, fontWeight = w(FontWeight.SemiBold), fontFamily = headingFam, fontFeatureSettings = "tnum")
        val arrivalRoute = TextStyle(color = black, fontSize = (24f * s).sp, fontWeight = w(FontWeight.Bold), fontFamily = headingFam, fontFeatureSettings = "tnum", letterSpacing = (-0.4).sp)
        val arrivalBound = TextStyle(color = black, fontSize = (16f * s).sp, fontWeight = w(if (style == DesignStyle.SimpleElder) FontWeight.SemiBold else FontWeight.Medium), fontFamily = sans)
        val stopLine = TextStyle(color = black, fontSize = (17f * s).sp, fontWeight = w(FontWeight.Normal), fontFamily = sans)
        val stopEta = TextStyle(color = black, fontSize = (17f * s).sp, fontWeight = w(FontWeight.SemiBold), fontFamily = headingFam, fontFeatureSettings = "tnum")
        val arrivalStop = TextStyle(color = mute, fontSize = (14f * s).sp, fontWeight = w(FontWeight.Normal), fontFamily = sans)
        val arrivalEta = TextStyle(color = black, fontSize = (23f * s).sp, fontWeight = w(FontWeight.Bold), fontFamily = headingFam, fontFeatureSettings = "tnum", letterSpacing = (-0.3).sp)
        val meta = TextStyle(color = mute, fontSize = (12f * (if (style == DesignStyle.SimpleElder) 1.28f else 1f)).sp, fontWeight = w(FontWeight.Medium), fontFamily = sans, fontFeatureSettings = "tnum")
        val small = TextStyle(color = black, fontSize = (12f * (if (style == DesignStyle.SimpleElder) 1.26f else 1f)).sp, fontWeight = w(FontWeight.Medium), fontFamily = sans)
        val detailTitle = TextStyle(color = black, fontSize = (18f * s).sp, fontWeight = w(FontWeight.Bold), fontFamily = headingFam, letterSpacing = (-0.2).sp)
        val detailStop = TextStyle(color = black, fontSize = (18f * s).sp, fontWeight = w(if (style == DesignStyle.SimpleElder) FontWeight.SemiBold else FontWeight.Medium), fontFamily = sans)
        val detailEta = TextStyle(color = black, fontSize = (18f * s).sp, fontWeight = w(FontWeight.Bold), fontFamily = headingFam, fontFeatureSettings = "tnum")
        val detailMeta = TextStyle(color = mute, fontSize = (14f * s).sp, fontWeight = w(FontWeight.Normal), fontFamily = sans)
        val toolLabel = TextStyle(color = black, fontSize = (11.5f * s).sp, fontWeight = w(FontWeight.Medium), fontFamily = sans)
        val toolLabelOn = TextStyle(color = onAccent, fontSize = (11.5f * s).sp, fontWeight = w(FontWeight.SemiBold), fontFamily = sans)
    }

    private var cached = Type(false, false, 1f, ColorTheme.Mono, DesignStyle.Standard, false)

    private fun type(): Type {
        val style = designStyle
        val mode = if (style == DesignStyle.LiquidGlass) liquidDark else night
        val contrast = highContrast
        val scale = textScale
        val theme = colorTheme
        val bold = boldText
        val current = cached
        if (current.night != mode || current.contrast != contrast || current.scale != scale || current.theme != theme || current.style != style || current.bold != bold) {
            cached = Type(mode, contrast, scale, theme, style, bold)
        }
        return cached
    }

    private val m3: ColorScheme? get() = if (designStyle == DesignStyle.Material) materialScheme else null
    val paper get() = m3?.background ?: type().paper
    val black get() = m3?.onBackground ?: type().black
    val accent get() = m3?.primary ?: type().accent
    val onAccent get() = m3?.onPrimary ?: type().onAccent
    val accentSoft get() = m3?.primaryContainer ?: type().accentSoft
    val mute get() = m3?.onSurfaceVariant ?: type().mute
    val line get() = m3?.outlineVariant ?: type().line
    val lineWidth: Dp
        get() = when {
            highContrast -> 1.75.dp
            designStyle == DesignStyle.Frameless -> 0.dp
            designStyle == DesignStyle.Material -> 0.dp
            designStyle == DesignStyle.SimpleElder -> 1.5.dp
            designStyle == DesignStyle.EditorialPaper -> 1.dp
            else -> 1.dp
        }
    private val CardShape24 = RoundedCornerShape(24.dp)
    val cardShape: RoundedCornerShape
        get() = if (!isLiquidGlass && !isEditorialPaper && colorTheme == ColorTheme.GoogleAiEra && designStyle != DesignStyle.SimpleElder) {
            CardShape24
        } else when (designStyle) {
            DesignStyle.LiquidGlass -> CardShape24
            DesignStyle.Frameless -> CardShape20
            DesignStyle.Material -> CardShape20
            DesignStyle.SimpleElder -> CardShape16
            DesignStyle.EditorialPaper -> CardShape8
            DesignStyle.Standard -> CardShape18
        }
    val wash get() = when {
        m3 != null -> m3!!.surfaceContainerLow
        designStyle == DesignStyle.Frameless -> Color.Transparent
        else -> type().wash
    }
    val surface get() = when {
        m3 != null -> m3!!.surfaceContainer
        designStyle == DesignStyle.Frameless -> type().wash
        else -> type().surface
    }
    val bar get() = m3?.surfaceContainer ?: type().bar
    val barInk get() = m3?.onSurfaceVariant ?: type().barInk
    val word get() = type().word
    val title get() = type().title
    val body get() = type().body
    val display get() = type().display
    val route get() = type().route
    val minute get() = type().minute
    val arrivalRoute get() = type().arrivalRoute
    val arrivalBound get() = type().arrivalBound
    val stopLine get() = type().stopLine
    val stopEta get() = type().stopEta
    val arrivalStop get() = type().arrivalStop
    val arrivalEta get() = type().arrivalEta
    val meta get() = type().meta
    val small get() = type().small
    val detailTitle get() = type().detailTitle
    val detailStop get() = type().detailStop
    val detailEta get() = type().detailEta
    val detailMeta get() = type().detailMeta
    val toolLabel get() = type().toolLabel
    val toolLabelOn get() = type().toolLabelOn
}

@Composable
internal fun rememberPressScale(pressed: Boolean, downScale: Float = 0.965f): Float {
    if (Ink.reduceMotion) return 1f
    val scale by animateFloatAsState(
        targetValue = if (pressed) downScale else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "pressScale",
    )
    return scale
}

@Composable
fun LivePulseDot(active: Boolean = true, size: Dp = 7.dp, color: Color = Ink.black) {
    if (!active || Ink.reduceMotion) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(color.copy(alpha = if (active) 1f else 0.35f)),
        )
        return
    }
    val infinite = rememberInfiniteTransition(label = "livePulse")
    val ringScale = infinite.animateFloat(
        initialValue = 1f,
        targetValue = 2.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ringScale",
    )
    val ringAlpha = infinite.animateFloat(
        initialValue = 0.55f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ringAlpha",
    )
    Box(Modifier.size(size * 2.2f), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = ringScale.value
                    scaleY = ringScale.value
                    alpha = ringAlpha.value
                }
                .clip(CircleShape)
                .background(color),
        )
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(color),
        )
    }
}

@Composable
fun ShimmerBox(width: Dp, height: Dp, radius: Dp = 8.dp, modifier: Modifier = Modifier) {
    val isDark = if (Ink.isLiquidGlass) Ink.liquidDark else Ink.night
    val base = Ink.surface
    val highlight = Ink.paper.copy(alpha = if (isDark) 0.14f else 0.75f)
    if (Ink.reduceMotion) {
        Box(modifier.width(width).height(height).clip(RoundedCornerShape(radius)).background(base))
        return
    }
    val infinite = rememberInfiniteTransition(label = "shimmer")
    val shift = infinite.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerShift",
    )
    val shimmerColors = remember(base, highlight) { listOf(base, highlight, base) }
    Box(
        modifier
            .width(width)
            .height(height)
            .clip(RoundedCornerShape(radius))
            .drawBehind {
                val x = shift.value * 180f
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = shimmerColors,
                        startX = x,
                        endX = x + 160f,
                    ),
                )
            },
    )
}

@Composable
fun LiveStatusBar(
    lastUpdatedAt: Long,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    embedded: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(5_000L)
            nowMs = System.currentTimeMillis()
        }
    }
    val ageSec = if (lastUpdatedAt <= 0L) -1L else ((nowMs - lastUpdatedAt) / 1000L).coerceAtLeast(0L)
    val statusText = when {
        refreshing -> stringResource(R.string.live_syncing)
        ageSec < 0L || ageSec < 10L -> stringResource(R.string.live_now)
        ageSec < 60L -> stringResource(R.string.live_sec, ageSec.toInt())
        else -> stringResource(R.string.live_min, (ageSec / 60L).toInt().coerceAtLeast(1))
    }
    val spinAngle = if (refreshing && !Ink.reduceMotion) {
        val spinTransition = rememberInfiniteTransition(label = "refreshSpin")
        spinTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(800, easing = LinearEasing)),
            label = "spinAngle",
        )
    } else {
        null
    }
    Row(
        modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.weight(1f))
        }
        if (Ink.isLiquidGlass) {
            val palette = LocalLiquidGlassPalette.current
            val pillInner: @Composable () -> Unit = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LivePulseDot(active = !refreshing, size = 6.dp, color = palette.brand)
                    Spacer(Modifier.width(6.dp))
                    if (Ink.reduceMotion) {
                        BasicText(statusText, style = Ink.meta.copy(color = palette.foreground))
                    } else {
                        GlassSwapText(
                            text = statusText,
                            style = Ink.meta.copy(color = palette.foreground),
                            color = palette.foreground,
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier.graphicsLayer {
                            rotationZ = spinAngle?.value ?: 0f
                        },
                    ) {
                        Glyph(Glyphs.refresh, stringResource(R.string.cd_refresh), palette.foreground, 13.dp)
                    }
                }
            }
            GlassButton(
                onClick = onRefresh,
                tint = if (palette.isDark) 0.28f else 0.22f,
                blur = 0f,
                optics = LiquidGlassOpticalPresets.ControlPill,
                contentColor = palette.foreground,
                size = GlassButtonSize.Sm,
                pull = false,
                cohesionEnabled = false,
            ) {
                pillInner()
            }
        } else {
            val source = remember { MutableInteractionSource() }
            val pressed by source.collectIsPressedAsState()
            val scale = rememberPressScale(pressed, 0.94f)
            val pillMod = Modifier
                .clip(PillShape)
                .background(Ink.wash)
                .border(Ink.lineWidth, Ink.line, PillShape)
            Row(
                Modifier
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .then(pillMod)
                    .clickable(source, indication = null, onClick = onRefresh)
                    .padding(horizontal = 11.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LivePulseDot(active = !refreshing, size = 6.dp, color = Ink.black)
                Spacer(Modifier.width(5.dp))
                BasicText(statusText, style = Ink.meta)
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier.graphicsLayer {
                        rotationZ = spinAngle?.value ?: 0f
                    },
                ) {
                    Glyph(Glyphs.refresh, stringResource(R.string.cd_refresh), Ink.black, 13.dp)
                }
            }
        }
    }
}

@Composable
fun AnimatedEtaText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    if (Ink.reduceMotion) {
        BasicText(text, style = style, modifier = modifier, maxLines = 1, softWrap = false)
        return
    }
    if (Ink.isLiquidGlass) {
        GlassSwapText(
            text = text,
            modifier = modifier,
            style = style,
            color = style.color,
        )
        return
    }
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            (slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(180)))
                .togetherWith(
                    slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { -it / 2 } + fadeOut(tween(140)),
                )
        },
        modifier = modifier,
        label = "etaDigit",
    ) { value ->
        BasicText(value, style = style, maxLines = 1, softWrap = false)
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    if (Ink.isLiquidGlass) {
        val palette = LocalLiquidGlassPalette.current
        Box(modifier.fillMaxWidth().padding(vertical = 20.dp)) {
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 28.dp,
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(palette.well),
                        contentAlignment = Alignment.Center,
                    ) {
                        Glyph(icon, null, palette.foreground, 22.dp)
                    }
                    Spacer(Modifier.height(14.dp))
                    BasicText(title, style = Ink.title.copy(color = palette.foreground, textAlign = TextAlign.Center))
                    if (!subtitle.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        BasicText(subtitle, style = Ink.meta.copy(color = palette.mutedForeground, textAlign = TextAlign.Center))
                    }
                }
            }
        }
        return
    }
    val cardMod = Modifier
        .clip(CardShape20)
        .background(Ink.wash)
        .border(Ink.lineWidth, Ink.line, CardShape20)
    val iconWellMod = Modifier
        .clip(CircleShape)
        .background(Ink.paper)
        .border(Ink.lineWidth, Ink.line, CircleShape)
    Column(
        modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp)
            .then(cardMod)
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(50.dp)
                .then(iconWellMod),
            contentAlignment = Alignment.Center,
        ) {
            Glyph(icon, null, Ink.black, 22.dp)
        }
        Spacer(Modifier.height(14.dp))
        BasicText(title, style = Ink.title.copy(textAlign = TextAlign.Center))
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            BasicText(subtitle, style = Ink.meta.copy(textAlign = TextAlign.Center))
        }
    }
}

@Composable
fun MapGestureHints(modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = rememberPressScale(pressed)
    val hintTitle = stringResource(R.string.map_hint_title)
    val hintTap = stringResource(R.string.map_hint_tap)
    val hintPinch = stringResource(R.string.map_hint_pinch)
    val hintDrag = stringResource(R.string.map_hint_drag)
    if (Ink.isLiquidGlass) {
        val palette = LocalLiquidGlassPalette.current
        Box(modifier.padding(12.dp)) {
            LiquidGlassChromeSurface(
                modifier = Modifier.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
                cornerRadius = 18.dp,
                elevation = 12.dp,
                contentAlignment = Alignment.TopStart,
            ) {
                Column(
                    Modifier
                        .clickable(source, indication = null) { expanded = !expanded }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Glyph(Glyphs.info, null, palette.foreground, 14.dp)
                        Spacer(Modifier.width(5.dp))
                        BasicText(hintTitle, style = Ink.small.copy(color = palette.foreground))
                    }
                    AnimatedVisibility(
                        visible = expanded,
                        enter = if (Ink.reduceMotion) EnterTransition.None else expandVertically(tween(220)) + fadeIn(tween(180)),
                        exit = if (Ink.reduceMotion) ExitTransition.None else shrinkVertically(tween(180)) + fadeOut(tween(140)),
                    ) {
                        Column {
                            Spacer(Modifier.height(4.dp))
                            BasicText(hintTap, style = Ink.meta.copy(color = palette.mutedForeground))
                            BasicText(hintPinch, style = Ink.meta.copy(color = palette.mutedForeground), modifier = Modifier.padding(top = 2.dp))
                            BasicText(hintDrag, style = Ink.meta.copy(color = palette.mutedForeground), modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                }
            }
        }
        return
    }
    Column(
        modifier
            .padding(12.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CardShape16)
            .background(Ink.paper.copy(alpha = 0.94f))
            .border(Ink.lineWidth, Ink.line, CardShape16)
            .clickable(source, indication = null) { expanded = !expanded }
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Glyph(Glyphs.info, null, Ink.black, 14.dp)
            Spacer(Modifier.width(5.dp))
            BasicText(hintTitle, style = Ink.small)
        }
        AnimatedVisibility(
            visible = expanded,
            enter = if (Ink.reduceMotion) EnterTransition.None else expandVertically(tween(220)) + fadeIn(tween(180)),
            exit = if (Ink.reduceMotion) ExitTransition.None else shrinkVertically(tween(180)) + fadeOut(tween(140)),
        ) {
            Column {
                Spacer(Modifier.height(4.dp))
                BasicText(hintTap, style = Ink.meta)
                BasicText(hintPinch, style = Ink.meta, modifier = Modifier.padding(top = 2.dp))
                BasicText(hintDrag, style = Ink.meta, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

@Composable
fun Glyph(icon: ImageVector, cd: String?, tint: Color, size: Dp = 20.dp) {
    Image(
        imageVector = icon,
        contentDescription = cd,
        modifier = Modifier.size(size),
        colorFilter = ColorFilter.tint(tint),
    )
}

@Composable
fun InkButton(
    icon: ImageVector,
    cd: String,
    selected: Boolean = false,
    label: String? = null,
    onClick: () -> Unit,
) {
    val text = label ?: cd
    if (Ink.isLiquidGlass) {
        val palette = LocalLiquidGlassPalette.current
        val fg = if (selected) Color.White else palette.foreground
        GlassButton(
            onClick = onClick,
            text = text.ifEmpty { null },
            preset = if (selected) GlassStyles.Sapphire else null,
            tint = if (selected) 0.62f else (if (palette.isDark) 0.28f else 0.22f),
            blur = 0f,
            optics = if (selected) GlassStyles.Sapphire.optics else LiquidGlassOpticalPresets.ControlPill,
            contentColor = fg,
            size = if (Ink.isElder) GlassButtonSize.Md else GlassButtonSize.Sm,
            icon = { Glyph(icon, cd, fg, 15.dp) },
            iconPosition = GlassIconPosition.Start,
        )
        return
    }
    if (Ink.isMaterial) {
        val pad = PaddingValues(horizontal = if (text.isEmpty()) 10.dp else 14.dp, vertical = 6.dp)
        if (selected) {
            Button(onClick = onClick, contentPadding = pad, modifier = Modifier.heightIn(min = 36.dp)) {
                Icon(icon, cd, modifier = Modifier.size(16.dp))
                if (text.isNotEmpty()) {
                    Spacer(Modifier.width(6.dp))
                    Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            FilledTonalButton(onClick = onClick, contentPadding = pad, modifier = Modifier.heightIn(min = 36.dp)) {
                Icon(icon, cd, modifier = Modifier.size(16.dp))
                if (text.isNotEmpty()) {
                    Spacer(Modifier.width(6.dp))
                    Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        return
    }
    if (Ink.isFrameless) {
        val source = remember { MutableInteractionSource() }
        val pressed by source.collectIsPressedAsState()
        val on = selected || pressed
        val fg = if (on) Ink.paper else Ink.black
        Row(
            modifier = Modifier
                .heightIn(min = 38.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(if (on) Ink.black else Color.Transparent)
                .clickable(interactionSource = source, indication = null, onClick = onClick)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph(icon, cd, fg, 17.dp)
            if (text.isNotEmpty()) {
                Spacer(Modifier.width(4.dp))
                BasicText(text, style = Ink.small.copy(color = fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        return
    }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val on = selected || pressed
    val scale = rememberPressScale(pressed, 0.95f)
    val bg by animateColorAsState(
        targetValue = if (on) Ink.black else Ink.wash,
        animationSpec = tween(if (Ink.reduceMotion) 0 else 150),
        label = "btnBg",
    )
    val fg by animateColorAsState(
        targetValue = if (on) Ink.paper else Ink.black,
        animationSpec = tween(if (Ink.reduceMotion) 0 else 150),
        label = "btnFg",
    )
    val strokeColor by animateColorAsState(
        targetValue = if (on) Ink.black else Ink.line,
        animationSpec = tween(if (Ink.reduceMotion) 0 else 150),
        label = "btnStroke",
    )
    Row(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .heightIn(min = 36.dp)
            .clip(PillShape)
            .background(bg)
            .border(Ink.lineWidth, strokeColor, PillShape)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(icon, cd, fg, 16.dp)
        if (text.isNotEmpty()) {
            Spacer(Modifier.width(5.dp))
            BasicText(text, style = Ink.small.copy(color = fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun StreamlinedRowButton(
    icon: ImageVector,
    label: String,
    selected: Boolean = false,
    trailing: ImageVector? = Glyphs.chevronRight,
    subtitle: String? = null,
    enabled: Boolean = true,
    toggle: Boolean = false,
    grouped: Boolean = false,
    onClick: () -> Unit,
) {
    if (Ink.isLiquidGlass) {
        val palette = LocalLiquidGlassPalette.current
        val source = remember { MutableInteractionSource() }
        val pressed by source.collectIsPressedAsState()
        val activeChoice = selected && enabled && trailing == null
        val iconBg = if (activeChoice) palette.brand.copy(alpha = if (palette.isDark) 0.22f else 0.14f) else palette.well
        val iconTint = if (activeChoice) palette.brand else palette.foreground
        val rowContent: @Composable () -> Unit = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .then(
                        if (grouped && pressed && enabled) {
                            Modifier.background(palette.well)
                        } else {
                            Modifier
                        },
                    )
                    .then(
                        if (trailing != null) {
                            Modifier.clickable(
                                interactionSource = source,
                                indication = null,
                                enabled = enabled,
                                onClick = onClick,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .then(
                            if (trailing == null) {
                                Modifier.clickable(
                                    interactionSource = source,
                                    indication = null,
                                    enabled = enabled,
                                    onClick = onClick,
                                )
                            } else {
                                Modifier
                            },
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(iconBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Glyph(icon, null, iconTint, 16.dp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        BasicText(
                            label,
                            style = Ink.body.copy(
                                color = palette.foreground,
                                fontWeight = if (activeChoice) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Spacer(Modifier.height(2.dp))
                            BasicText(
                                subtitle,
                                style = Ink.meta.copy(color = palette.mutedForeground),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                when {
                    trailing == null && toggle -> {
                        LiquidGlassToggleSwitch(
                            checked = selected,
                            enabled = enabled,
                            onCheckedChange = { if (enabled) onClick() },
                        )
                    }
                    trailing == null -> {
                        LiquidGlassCapBadge(
                            selected = selected,
                            enabled = enabled,
                            onCheckedChange = { if (enabled) onClick() },
                        )
                    }
                    else -> {
                        Box(
                            Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(palette.well),
                            contentAlignment = Alignment.Center,
                        ) {
                            Glyph(if (selected && enabled) Glyphs.check else trailing, null, palette.foreground, 15.dp)
                        }
                    }
                }
            }
        }
        if (grouped) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = if (enabled) 1f else 0.44f },
            ) {
                rowContent()
            }
        } else {
            LiquidGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = if (enabled) 1f else 0.44f
                    },
                cornerRadius = 22.dp,
                interactive = true,
            ) {
                rowContent()
            }
        }
        return
    }
    if (Ink.isMaterial) {
        val cs = MaterialTheme.colorScheme
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(16.dp),
            color = if (selected) cs.primaryContainer else cs.surfaceContainerLow,
            contentColor = if (selected) cs.onPrimaryContainer else cs.onSurface,
            tonalElevation = if (selected) 3.dp else 1.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!subtitle.isNullOrBlank()) {
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                val endIcon = if (selected) Glyphs.check else trailing
                if (endIcon != null) {
                    Spacer(Modifier.width(8.dp))
                    Icon(endIcon, null, modifier = Modifier.size(18.dp))
                }
            }
        }
        return
    }
    if (Ink.isFrameless) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
                    .clickable(onClick = onClick)
                    .padding(horizontal = 4.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Glyph(icon, null, if (selected) Ink.accent else Ink.black, 18.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    BasicText(label, style = Ink.body.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!subtitle.isNullOrBlank()) {
                        BasicText(subtitle, style = Ink.meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                val endIcon = if (selected) Glyphs.check else trailing
                if (endIcon != null) {
                    Spacer(Modifier.width(8.dp))
                    Glyph(endIcon, null, if (selected) Ink.accent else Ink.mute, 16.dp)
                }
            }
            Hair()
        }
        return
    }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val on = selected || pressed
    val scale = rememberPressScale(pressed, 0.98f)
    val bg by animateColorAsState(
        targetValue = if (on) Ink.black else Ink.wash,
        animationSpec = tween(if (Ink.reduceMotion) 0 else 150),
        label = "rowBg",
    )
    val fg by animateColorAsState(
        targetValue = if (on) Ink.paper else Ink.black,
        animationSpec = tween(if (Ink.reduceMotion) 0 else 150),
        label = "rowFg",
    )
    val subFg = if (on) Ink.paper.copy(alpha = 0.72f) else Ink.mute
    val strokeColor by animateColorAsState(
        targetValue = if (on) Ink.black else Ink.line,
        animationSpec = tween(if (Ink.reduceMotion) 0 else 150),
        label = "rowStroke",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .heightIn(min = 48.dp)
            .clip(CardShape16)
            .background(bg)
            .border(Ink.lineWidth, strokeColor, CardShape16)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(if (on) Ink.paper.copy(alpha = 0.16f) else Ink.paper),
            contentAlignment = Alignment.Center,
        ) {
            Glyph(icon, null, fg, 16.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            BasicText(label, style = Ink.body.copy(color = fg, fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                BasicText(subtitle, style = Ink.meta.copy(color = subFg), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val endIcon = if (selected) Glyphs.check else trailing
        if (endIcon != null) {
            Spacer(Modifier.width(8.dp))
            Glyph(endIcon, null, if (on) fg else Ink.mute, 16.dp)
        }
    }
}

@Composable
fun StreamlinedPill(
    text: String,
    icon: ImageVector? = null,
    inverted: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (Ink.isLiquidGlass) {
        val palette = LocalLiquidGlassPalette.current
        val bg = if (inverted) palette.brandSolid.copy(alpha = 0.86f) else palette.well
        val rim = if (inverted) Color.White.copy(alpha = 0.36f) else palette.border
        val fg = if (inverted) Color.White else palette.foreground
        Row(
            modifier
                .clip(PillShape)
                .background(bg)
                .border(0.75.dp, rim, PillShape)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Glyph(icon, null, fg, 13.dp)
                Spacer(Modifier.width(4.dp))
            }
            BasicText(text, style = Ink.small.copy(color = fg, fontWeight = FontWeight.SemiBold), maxLines = 1)
        }
        return
    }
    if (Ink.isMaterial) {
        val cs = MaterialTheme.colorScheme
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(8.dp),
            color = if (inverted) cs.primary else cs.secondaryContainer,
            contentColor = if (inverted) cs.onPrimary else cs.onSecondaryContainer,
        ) {
            Row(Modifier.padding(horizontal = 9.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(icon, null, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
        return
    }
    if (Ink.isFrameless) {
        Row(modifier.padding(horizontal = 2.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Glyph(icon, null, Ink.mute, 13.dp)
                Spacer(Modifier.width(3.dp))
            }
            BasicText(text, style = Ink.meta.copy(color = if (inverted) Ink.black else Ink.mute, fontWeight = FontWeight.Medium), maxLines = 1)
        }
        return
    }
    val bg = if (inverted) Ink.black else Ink.wash
    val fg = if (inverted) Ink.paper else Ink.black
    val borderColor = if (inverted) Ink.black else Ink.line
    Row(
        modifier
            .clip(PillShape)
            .background(bg)
            .border(Ink.lineWidth, borderColor, PillShape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Glyph(icon, null, fg, 13.dp)
            Spacer(Modifier.width(4.dp))
        }
        BasicText(text, style = Ink.small.copy(color = fg, fontWeight = FontWeight.SemiBold), maxLines = 1)
    }
}

@Composable
fun HelpMark(onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = rememberPressScale(pressed, 0.88f)
    val bg = if (Ink.isLiquidGlass) LocalLiquidGlassPalette.current.well else Ink.wash
    val stroke = if (Ink.isLiquidGlass) LocalLiquidGlassPalette.current.border else Ink.line
    val strokeW = if (Ink.isLiquidGlass) 0.75.dp else Ink.lineWidth
    val fg = if (Ink.isLiquidGlass) LocalLiquidGlassPalette.current.foreground else Ink.mute
    Box(
        modifier = Modifier
            .size(18.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(bg)
            .border(strokeW, stroke, CircleShape)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText("?", style = TextStyle(color = fg, fontSize = 10.sp, fontWeight = FontWeight.Bold))
    }
}

@Composable
fun SectionHead(icon: ImageVector, name: String, help: Help? = null, onHelp: (Help) -> Unit = {}) {
    if (Ink.isLiquidGlass) {
        val palette = LocalLiquidGlassPalette.current
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(palette.surface)
                    .border(1.dp, palette.border, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(icon, null, palette.foreground, 14.dp)
            }
            Spacer(Modifier.width(8.dp))
            BasicText(
                text = name,
                style = Ink.title.copy(
                    color = palette.foreground,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                ),
            )
            if (help != null) {
                Spacer(Modifier.width(6.dp))
                HelpMark { onHelp(help) }
            }
        }
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(Ink.wash)
                .border(Ink.lineWidth, Ink.line, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Glyph(icon, null, Ink.black, 14.dp)
        }
        Spacer(Modifier.width(8.dp))
        BasicText(name, style = Ink.title)
        if (help != null) {
            Spacer(Modifier.width(6.dp))
            HelpMark { onHelp(help) }
        }
    }
}

@Composable
fun Hair() {
    if (Ink.isLiquidGlass) {
        val palette = LocalLiquidGlassPalette.current
        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.rail))
        return
    }
    if (Ink.lineWidth > 0.dp) {
        Box(Modifier.fillMaxWidth().height(Ink.lineWidth).background(Ink.line))
    }
}

@Composable
fun Rule() {
    Box(Modifier.fillMaxWidth().height(Ink.lineWidth).background(Ink.black))
}

@Composable
fun HkClock() {
    fun now() = InstantHomeView.formatHkClock(System.currentTimeMillis())
    var text by remember { mutableStateOf(now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            text = now()
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Glyph(Glyphs.clock, null, Ink.mute, 13.dp)
        Spacer(Modifier.width(4.dp))
        BasicText(text, style = Ink.meta)
    }
}

@Composable
fun FieldLine(value: String, hint: String, onValue: (String) -> Unit) {
    if (Ink.isLiquidGlass) {
        val palette = LocalLiquidGlassPalette.current
        val frostedBackdrop = LocalLiquidFrostedBackdrop.current ?: LocalGlassBackdrop.current
        CompositionLocalProvider(LocalGlassBackdrop provides frostedBackdrop) {
            GlassInput(
                value = value,
                onValueChange = onValue,
                placeholder = hint,
                size = GlassInputSize.Lg,
                maxWidth = Dp.Unspecified,
                tint = if (palette.isDark) 0.38f else 0.44f,
                blur = 0f,
                optics = LiquidGlassOpticalPresets.Field,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        return
    }
    if (Ink.isMaterial) {
        OutlinedTextField(
            value = value,
            onValueChange = onValue,
            placeholder = { Text(hint) },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }
    if (Ink.isFrameless) {
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) BasicText(hint, style = Ink.meta)
                BasicTextField(
                    value = value,
                    onValueChange = onValue,
                    textStyle = Ink.body,
                    singleLine = true,
                    cursorBrush = SolidColor(Ink.black),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.black))
        }
        return
    }
    val isGai = Ink.colorTheme == ColorTheme.GoogleAiEra
    val shape = if (isGai) RoundedCornerShape(22.dp) else FieldShape14
    val bg = if (isGai) (if (Ink.night) Color(0xFF111318) else Color(0xFFFFFFFF)) else Ink.wash
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (isGai) 50.dp else 44.dp)
            .gaiFlowingHalo(enabled = isGai, cornerRadius = 22.dp)
            .clip(shape)
            .background(bg)
            .border(Ink.lineWidth, Ink.line, shape)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) BasicText(hint, style = Ink.meta)
            BasicTextField(
                value = value,
                onValueChange = onValue,
                textStyle = Ink.body,
                singleLine = true,
                cursorBrush = SolidColor(Ink.black),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun MinutesRow(state: EtaState, etas: List<EtaSlot>, onHelp: (Help) -> Unit) {
    when (state) {
        EtaState.Loading -> ShimmerBox(width = 56.dp, height = 22.dp, radius = 8.dp)
        EtaState.Failed -> BasicText("–", style = Ink.minute)
        EtaState.Ready -> {
            val shown = etas.take(3)
            if (shown.isEmpty() || shown.all { it.minutes == null }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StreamlinedPill(stringResource(R.string.none))
                    Spacer(Modifier.width(4.dp))
                    HelpMark { onHelp(Help.None) }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    shown.forEach { slot ->
                        if (slot.minutes == null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                BasicText(stringResource(R.string.none), style = Ink.small)
                                Spacer(Modifier.width(2.dp))
                                HelpMark { onHelp(Help.None) }
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AnimatedEtaText("${slot.minutes}′", style = Ink.minute)
                                if (slot.scheduled) {
                                    Spacer(Modifier.width(2.dp))
                                    HelpMark { onHelp(Help.Scheduled) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HelpSheet(topic: Help, onClose: () -> Unit) {
    val title = stringResource(
        when (topic) {
            Help.Nearby -> R.string.help_nearby_t
            Help.Gmb -> R.string.help_gmb_t
            Help.Scheduled -> R.string.help_sched_t
            Help.None -> R.string.help_none_t
            Help.MtrSide -> R.string.help_side_t
            Help.Service -> R.string.help_svc_t
            Help.Minutes -> R.string.help_min_t
            Help.Mock -> R.string.help_mock_t
            Help.Schematic -> R.string.help_map_t
            Help.MtrGeo -> R.string.help_geo_t
            Help.A11y -> R.string.help_a11y_t
            Help.WidgetAuto -> R.string.help_widget_auto_t
            Help.WidgetPin -> R.string.help_widget_pin_t
        },
    )
    val body = stringResource(
        when (topic) {
            Help.Nearby -> R.string.help_nearby_b
            Help.Gmb -> R.string.help_gmb_b
            Help.Scheduled -> R.string.help_sched_b
            Help.None -> R.string.help_none_b
            Help.MtrSide -> R.string.help_side_b
            Help.Service -> R.string.help_svc_b
            Help.Minutes -> R.string.help_min_b
            Help.Mock -> R.string.help_mock_b
            Help.Schematic -> R.string.help_map_b
            Help.MtrGeo -> R.string.help_geo_b
            Help.A11y -> R.string.help_a11y_b
            Help.WidgetAuto -> R.string.help_widget_auto_b
            Help.WidgetPin -> R.string.help_widget_pin_b
        },
    )
    if (Ink.isLiquidGlass) {
        val palette = LocalLiquidGlassPalette.current
        GlassDialog(
            open = true,
            onDismissRequest = onClose,
            title = title,
            description = body,
            inline = true,
            icon = { Glyph(Glyphs.info, null, palette.brand, 22.dp) },
            actions = listOf(
                GlassDialogAction(
                    label = stringResource(R.string.cd_close),
                    variant = GlassDialogActionVariant.Solid,
                    onClick = onClose,
                ),
            ),
        )
        return
    }
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val progress = remember(topic) { Animatable(if (Ink.reduceMotion) 1f else 0f) }
    LaunchedEffect(topic) {
        if (Ink.reduceMotion) progress.snapTo(1f)
        else progress.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow))
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x73000000).copy(alpha = 0.45f * progress.value))
            .clickable(remember { MutableInteractionSource() }, null) { onClose() },
    ) {
        val dialogMod = Modifier
            .clip(sheetShape)
            .background(Ink.paper)
            .border(Ink.lineWidth, Ink.line, sheetShape)
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .graphicsLayer {
                    translationY = (1f - progress.value) * 240f
                    alpha = progress.value.coerceIn(0f, 1f)
                }
                .then(dialogMod)
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .clickable(remember { MutableInteractionSource() }, null) {},
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(PillShape)
                    .background(Ink.line),
            )
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Glyph(Glyphs.info, null, Ink.black, 18.dp)
                Spacer(Modifier.width(8.dp))
                BasicText(title, style = Ink.title, modifier = Modifier.weight(1f))
                InkButton(Glyphs.close, stringResource(R.string.cd_close), label = stringResource(R.string.cd_close), onClick = onClose)
            }
            Spacer(Modifier.height(12.dp))
            BasicText(body, style = Ink.body)
            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * Google AI Era Workspace — 7-color high-chroma hue-shifted energy spectrum.
 * #2B7FFF -> #3CC8FF -> #32D583 -> #FEC802 -> #FC4C4E -> #FE649D -> #8296FF
 */
private val GaiSpectrumColors = intArrayOf(
    0xFF2B7FFF.toInt(),
    0xFF3CC8FF.toInt(),
    0xFF32D583.toInt(),
    0xFFFEC802.toInt(),
    0xFFFC4C4E.toInt(),
    0xFFFE649D.toInt(),
    0xFF8296FF.toInt(),
    0xFF2B7FFF.toInt(),
)

private val GaiSpectrumPositions = floatArrayOf(
    0f,
    65f / 360f,
    120f / 360f,
    175f / 360f,
    228f / 360f,
    272f / 360f,
    318f / 360f,
    1f,
)

/**
 * Dual-layer feathered 7-color flowing conic halo matching `.gai-composer-shell`
 * (outer vivid blur 28dp + inner tight soft luminance hug 10dp, zero hard 2px border).
 */
@Composable
fun Modifier.gaiFlowingHalo(
    enabled: Boolean = !Ink.isLiquidGlass && Ink.colorTheme == ColorTheme.GoogleAiEra,
    cornerRadius: Dp = 999.dp,
    intensity: Float = 1f,
): Modifier {
    if (!enabled || Ink.isLiquidGlass) return this
    val dark = Ink.night
    val reduce = Ink.reduceMotion
    val angle = if (reduce) {
        null
    } else {
        val transition = rememberInfiniteTransition(label = "gai_halo")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 9000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "gai_angle",
        )
    }
    val cache = remember {
        object {
            var w = -1f
            var h = -1f
            var dark = false
            var intensity = -1f
            var shader: SweepGradient? = null
            val matrix = Matrix()
            val outerPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            val innerPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        }
    }
    return this.drawBehind {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@drawBehind
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(cornerRadius.toPx(), h / 2f)
        if (cache.shader == null || cache.w != w || cache.h != h || cache.dark != dark || cache.intensity != intensity) {
            cache.w = w
            cache.h = h
            cache.dark = dark
            cache.intensity = intensity
            val outerBlur = (if (dark) 28.dp else 24.dp).toPx()
            val innerBlur = 10.dp.toPx()
            val outerAlpha = ((if (dark) 0.56f else 0.42f) * intensity).coerceIn(0f, 1f)
            val innerAlpha = ((if (dark) 0.42f else 0.30f) * intensity).coerceIn(0f, 1f)
            val s = SweepGradient(cx, cy, GaiSpectrumColors, GaiSpectrumPositions)
            cache.shader = s
            cache.outerPaint.shader = s
            cache.outerPaint.alpha = (outerAlpha * 255).toInt()
            cache.outerPaint.maskFilter = BlurMaskFilter(outerBlur, BlurMaskFilter.Blur.NORMAL)
            cache.innerPaint.shader = s
            cache.innerPaint.alpha = (innerAlpha * 255).toInt()
            cache.innerPaint.maskFilter = BlurMaskFilter(innerBlur, BlurMaskFilter.Blur.NORMAL)
        }
        val shader = cache.shader ?: return@drawBehind
        cache.matrix.setRotate(angle?.value ?: 0f, cx, cy)
        shader.setLocalMatrix(cache.matrix)

        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            val padX = 4.dp.toPx()
            val padTop = 4.dp.toPx()
            val padBottom = 8.dp.toPx()
            native.drawRoundRect(
                -padX, -padTop, w + padX, h + padBottom,
                r + padX, r + padX, cache.outerPaint,
            )

            val inset = 2.dp.toPx()
            native.drawRoundRect(
                -inset, -inset, w + inset, h + inset,
                r + inset, r + inset, cache.innerPaint,
            )
        }
    }
}

/**
 * 3-Lobe Living Background Energy Field for Google AI Era Design (`02-energy-halo.css`),
 * drifting gently behind the pure matte #FFFFFF / #000000 canvas.
 */
@Composable
fun GaiEnergyField(modifier: Modifier = Modifier) {
    if (Ink.isLiquidGlass || Ink.colorTheme != ColorTheme.GoogleAiEra) return
    val dark = Ink.night
    val reduce = Ink.reduceMotion
    val drifts = if (reduce) {
        null
    } else {
        val t = rememberInfiniteTransition(label = "gai_lobes")
        Triple(
            t.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(11000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "lobe_a",
            ),
            t.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(13000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "lobe_b",
            ),
            t.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(15000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "lobe_c",
            ),
        )
    }

    val blueCore = if (dark) Color(0x5C32B9FF) else Color(0x663CC8FF)
    val blueMid = if (dark) Color(0x362B7FFF) else Color(0x3B2B7FFF)
    val violetCore = if (dark) Color(0x528291FF) else Color(0x5E8296FF)
    val violetMid = if (dark) Color(0x38FE5F95) else Color(0x33FE649D)
    val warmCore = if (dark) Color(0x452ED57D) else Color(0x4A32D583)
    val warmMid = if (dark) Color(0x2EFEC414) else Color(0x33FEC802)

    androidx.compose.foundation.Canvas(modifier.fillMaxSize()) {
        val driftA = drifts?.first?.value ?: 0f
        val driftB = drifts?.second?.value ?: 0f
        val driftC = drifts?.third?.value ?: 0f
        val w = size.width
        val h = size.height
        val rBlue = w * 0.72f
        val rViolet = w * 0.68f
        val rWarm = w * 0.58f

        val cBlue = androidx.compose.ui.geometry.Offset(
            w * (0.20f + 0.14f * driftA),
            h * (0.94f - 0.05f * driftA),
        )
        drawCircle(
            brush = Brush.radialGradient(
                0f to blueCore,
                0.48f to blueMid,
                0.76f to Color.Transparent,
                center = cBlue,
                radius = rBlue,
            ),
            radius = rBlue,
            center = cBlue,
        )

        val cViolet = androidx.compose.ui.geometry.Offset(
            w * (0.82f - 0.16f * driftB),
            h * (0.92f - 0.06f * driftB),
        )
        drawCircle(
            brush = Brush.radialGradient(
                0f to violetCore,
                0.52f to violetMid,
                0.76f to Color.Transparent,
                center = cViolet,
                radius = rViolet,
            ),
            radius = rViolet,
            center = cViolet,
        )

        val cWarm = androidx.compose.ui.geometry.Offset(
            w * (0.48f + 0.09f * driftC),
            h * (0.98f - 0.07f * driftC),
        )
        drawCircle(
            brush = Brush.radialGradient(
                0f to warmCore,
                0.48f to warmMid,
                0.74f to Color.Transparent,
                center = cWarm,
                radius = rWarm,
            ),
            radius = rWarm,
            center = cWarm,
        )
    }
}
