package com.wusper.eta.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.components.GlassButton
import com.onemorethink.liquidglass.components.GlassButtonSize
import com.onemorethink.liquidglass.engine.GlassStyles
import com.wusper.eta.R
import com.wusper.eta.data.ColorTheme
import com.wusper.eta.data.EtaSlot
import com.wusper.eta.data.EtaState
import com.wusper.eta.data.Help

/**
 * Adaptive iOS 26 Spatial palette that harmonizes with Liquid Glass wallpapers when active
 * and renders refined translucent Apple-like depth surfaces across every other design style.
 */
@Immutable
internal data class SpatialTheme(
    val isDark: Boolean,
    val isGlass: Boolean,
    val canvas: Color,
    val cardBg: Color,
    val chromeBg: Color,
    val wellBg: Color,
    val rimLight: Color,
    val hairline: Color,
    val ink: Color,
    val inkSecondary: Color,
    val accent: Color,
    val accentSoft: Color,
    val liveGreen: Color,
)

@Composable
internal fun rememberSpatialTheme(): SpatialTheme {
    val isGlass = Ink.isLiquidGlass
    val glass = LocalLiquidGlassPalette.current
    val isDark = if (isGlass) glass.isDark else Ink.night
    return remember(isGlass, isDark, glass, Ink.colorTheme, Ink.highContrast) {
        if (isGlass) {
            SpatialTheme(
                isDark = glass.isDark,
                isGlass = true,
                canvas = Color.Transparent,
                cardBg = glass.surface,
                chromeBg = glass.surface,
                wellBg = glass.well,
                rimLight = glass.border,
                hairline = glass.rail,
                ink = glass.foreground,
                inkSecondary = glass.mutedForeground,
                accent = glass.brandSolid,
                accentSoft = glass.brand.copy(alpha = if (glass.isDark) 0.22f else 0.14f),
                liveGreen = glass.emerald,
            )
        } else if (isDark) {
            val useMono = Ink.colorTheme == ColorTheme.Mono
            val baseAccent = if (useMono) Color(0xFF0A84FF) else Ink.accent
            val baseCanvas = if (useMono) Color(0xFF0A0C12) else Ink.paper
            val baseCard = if (useMono) Color(0xD9161B26) else Ink.wash.copy(alpha = 0.92f)
            val baseChrome = if (useMono) Color(0xEB1A202E) else Ink.bar.copy(alpha = 0.95f)
            val baseInk = if (useMono) Color(0xFFF8FAFC) else Ink.black
            val baseSub = if (useMono) {
                if (Ink.highContrast) Color(0xFFE2E8F0) else Color(0xFFA7B3C7)
            } else {
                Ink.mute
            }
            val baseHair = if (Ink.highContrast) baseInk.copy(alpha = 0.65f) else if (useMono) Color(0x1EFFFFFF) else Ink.black.copy(alpha = 0.12f)
            SpatialTheme(
                isDark = true,
                isGlass = false,
                canvas = baseCanvas,
                cardBg = baseCard,
                chromeBg = baseChrome,
                wellBg = if (useMono) Color(0x24FFFFFF) else Ink.surface.copy(alpha = 0.85f),
                rimLight = if (Ink.highContrast) baseInk.copy(alpha = 0.72f) else if (useMono) Color(0x2EFFFFFF) else baseInk.copy(alpha = 0.16f),
                hairline = baseHair,
                ink = baseInk,
                inkSecondary = baseSub,
                accent = baseAccent,
                accentSoft = if (useMono) Color(0x2E0A84FF) else Ink.accentSoft,
                liveGreen = Color(0xFF34D399),
            )
        } else {
            val useMono = Ink.colorTheme == ColorTheme.Mono
            val baseAccent = if (useMono) Color(0xFF007AFF) else Ink.accent
            val baseCanvas = if (useMono) Color(0xFFF2F4F8) else Ink.paper
            val baseCard = if (useMono) Color(0xF2FFFFFF) else Ink.wash.copy(alpha = 0.96f)
            val baseChrome = if (useMono) Color(0xF5FFFFFF) else Ink.bar.copy(alpha = 0.96f)
            val baseInk = if (useMono) Color(0xFF0A0D14) else Ink.black
            val baseSub = if (useMono) {
                if (Ink.highContrast) Color(0xFF1F2937) else Color(0xFF596579)
            } else {
                Ink.mute
            }
            val baseHair = if (Ink.highContrast) baseInk.copy(alpha = 0.62f) else if (useMono) Color(0x160A0D14) else Ink.black.copy(alpha = 0.10f)
            SpatialTheme(
                isDark = false,
                isGlass = false,
                canvas = baseCanvas,
                cardBg = baseCard,
                chromeBg = baseChrome,
                wellBg = if (useMono) Color(0x120A0D14) else Ink.surface.copy(alpha = 0.86f),
                rimLight = if (Ink.highContrast) baseInk.copy(alpha = 0.55f) else if (useMono) Color(0xCCFFFFFF) else baseInk.copy(alpha = 0.12f),
                hairline = baseHair,
                ink = baseInk,
                inkSecondary = baseSub,
                accent = baseAccent,
                accentSoft = if (useMono) Color(0x1C007AFF) else Ink.accentSoft,
                liveGreen = Color(0xFF059669),
            )
        }
    }
}

/** Authentic Hong Kong transit operator accent colors. */
internal fun spatialOperatorColor(co: String, fallback: Color): Color = when (co.uppercase()) {
    "KMB" -> Color(0xFFD92B2B)
    "CTB", "NWFB" -> Color(0xFFD88C00)
    "GMB" -> Color(0xFF0E9F6E)
    "LRT" -> Color(0xFFC59300)
    "MTR" -> Color(0xFFAF272F)
    "SZBUS" -> Color(0xFF008955)
    "GZBUS" -> Color(0xFFC82333)
    "SZM" -> Color(0xFF007D53)
    "GZM" -> Color(0xFFB91C2E)
    else -> fallback
}

/** Official Hong Kong MTR line colors for instant visual line recognition. */
internal fun spatialMtrLineColor(lineCode: String): Color {
    com.wusper.eta.data.mainlandMetroLineColorInt(lineCode)?.let { return Color(it) }
    return when (lineCode.uppercase()) {
    "TWL" -> Color(0xFFE2231A) // Tsuen Wan Line
    "ISL" -> Color(0xFF0071CE) // Island Line
    "KTL" -> Color(0xFF00AB4E) // Kwun Tong Line
    "TML" -> Color(0xFF9A3B26) // Tuen Ma Line
    "EAL" -> Color(0xFF53B7E8) // East Rail Line
    "TCL" -> Color(0xFFF7943E) // Tung Chung Line
    "AEL" -> Color(0xFF00888A) // Airport Express
    "SIL" -> Color(0xFFB5BE00) // South Island Line
    "TKL" -> Color(0xFF7D499D) // Tseung Kwan O Line
    "DRL" -> Color(0xFFF173AC) // Disneyland Resort Line
    "HSR" -> Color(0xFFD97706) // High Speed Rail (Vibrant Express)
    "LRT" -> Color(0xFFC59300) // Light Rail
    else -> when {
        lineCode.startsWith("SZM:", ignoreCase = true) -> Color(0xFF007D53)
        lineCode.startsWith("GZM:", ignoreCase = true) -> Color(0xFFB91C2E)
        else -> Color(0xFF007AFF)
    }
    }
}

internal val SpatialSquircle14 = RoundedCornerShape(14.dp)
internal val SpatialCard28 = RoundedCornerShape(28.dp)
internal val SpatialCard24 = RoundedCornerShape(24.dp)
internal val SpatialSheet32 = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)

/**
 * Focus Design overlapping 32dp top-rounded detail sheet:
 * - In Liquid Glass mode (`theme.isGlass`): renders a genuine AGSL refracting [LiquidGlassCard]
 *   with top-only 32dp corners (`cornersDp = floatArrayOf(32f, 32f, 0f, 0f)`), luminous specular
 *   top rim highlight, and a subtle readability veil so stop lists, ETAs, and exits remain crisp.
 * - In other styles: renders the elevated translucent Apple Maps sheet unchanged.
 */
@Composable
internal fun SpatialGlassSheet(
    modifier: Modifier = Modifier,
    floating: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val theme = rememberSpatialTheme()
    if (theme.isGlass) {
        if (floating) {
            LiquidGlassCard(
                modifier = modifier,
                cornerRadius = 26.dp,
                elevation = 8.dp,
                contentAlignment = Alignment.TopStart,
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    content = content,
                )
            }
            return
        }
        val topCorners = remember { floatArrayOf(32f, 32f, 0f, 0f) }
        val topRimBrush = remember(theme.isDark) {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (theme.isDark) 0.38f else 0.90f),
                    Color.White.copy(alpha = if (theme.isDark) 0.10f else 0.24f),
                    Color.Transparent,
                ),
            )
        }
        LiquidGlassCard(
            modifier = modifier,
            cornerRadius = 32.dp,
            cornersDp = topCorners,
            elevation = 20.dp,
            contentAlignment = Alignment.TopStart,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(SpatialSheet32)
                    .border(width = 0.95.dp, brush = topRimBrush, shape = SpatialSheet32),
                content = content,
            )
        }
        return
    }
    val sheetBg = if (theme.isDark) Color(0xF0121722) else Color(0xF5FFFFFF)
    Column(
        modifier = modifier
            .shadow(22.dp, SpatialSheet32, clip = false)
            .clip(SpatialSheet32)
            .background(sheetBg)
            .border(
                width = 0.9.dp,
                color = if (theme.isDark) Color.White.copy(alpha = 0.16f) else Color.White,
                shape = SpatialSheet32,
            ),
        content = content,
    )
}


/**
 * Primary iOS 26 Spatial Deck container:
 * - In Liquid Glass mode: renders true AGSL refracting [LiquidGlassCard] sampling the pre-blurred frosted backdrop.
 * - In other styles: renders a lush elevated translucent card with crisp specular rim highlight.
 */
@Composable
internal fun SpatialGlassDeck(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 28.dp,
    interactive: Boolean = false,
    tinted: Boolean = false,
    tintedColor: Color? = null,
    elevation: Dp = 10.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val theme = rememberSpatialTheme()
    if (theme.isGlass) {
        LiquidGlassCard(
            modifier = modifier,
            cornerRadius = cornerRadius,
            tinted = tinted,
            tintedColor = tintedColor ?: theme.accent,
            elevation = elevation,
            interactive = interactive,
            content = content,
        )
        return
    }
    val shape = RoundedCornerShape(cornerRadius)
    val bg = if (tinted) (tintedColor ?: theme.accent) else theme.cardBg
    val borderBrush = Brush.verticalGradient(
        colors = listOf(
            if (theme.isDark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.92f),
            theme.hairline,
        ),
    )
    Box(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = if (theme.isDark) 0.34f else 0.10f),
                spotColor = Color.Black.copy(alpha = if (theme.isDark) 0.40f else 0.12f),
                clip = false,
            )
            .clip(shape)
            .background(bg)
            .border(0.85.dp, borderBrush, shape),
        content = content,
    )
}

/**
 * Floating iOS 26 pill chrome surface for top dynamic status pill, bottom floating dock, and map overlays.
 */
@Composable
internal fun SpatialChromeCapsule(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 999.dp,
    elevation: Dp = 16.dp,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    val theme = rememberSpatialTheme()
    if (theme.isGlass) {
        LiquidGlassChromeSurface(
            modifier = modifier,
            cornerRadius = cornerRadius,
            elevation = elevation,
            contentAlignment = contentAlignment,
            content = content,
        )
        return
    }
    val shape = RoundedCornerShape(cornerRadius)
    val borderBrush = Brush.verticalGradient(
        colors = listOf(
            if (theme.isDark) Color.White.copy(alpha = 0.26f) else Color.White,
            theme.hairline,
        ),
    )
    Box(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = if (theme.isDark) 0.42f else 0.14f),
                spotColor = Color.Black.copy(alpha = if (theme.isDark) 0.48f else 0.16f),
                clip = false,
            )
            .clip(shape)
            .background(theme.chromeBg)
            .border(0.9.dp, borderBrush, shape),
        contentAlignment = contentAlignment,
        content = content,
    )
}

/**
 * Circular iOS 26 floating glass orb button used for top utilities, detached search orb,
 * map controls, and compact inline flip/bookmark actions.
 */
@Composable
internal fun SpatialOrbButton(
    icon: ImageVector,
    cd: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    size: Dp = 44.dp,
    iconSize: Dp = 19.dp,
    inScrollList: Boolean = false,
    onClick: () -> Unit,
) {
    val theme = rememberSpatialTheme()
    if (theme.isGlass) {
        val fg = if (selected) Color.White else theme.ink
        val btnSize = when {
            size >= 52.dp -> GlassButtonSize.Lg
            size >= 40.dp -> GlassButtonSize.Md
            else -> GlassButtonSize.Sm
        }
        GlassButton(
            onClick = onClick,
            preset = if (selected) GlassStyles.Sapphire else null,
            tint = if (selected) 0.62f else (if (theme.isDark) 0.30f else 0.24f),
            blur = 0f,
            optics = if (selected) GlassStyles.Sapphire.optics else LiquidGlassOpticalPresets.ControlPill,
            contentColor = fg,
            size = btnSize,
            pull = !inScrollList,
            cohesionEnabled = !inScrollList,
            modifier = modifier,
            icon = { Glyph(icon, cd, fg, iconSize) },
        )
        return
    }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = rememberPressScale(pressed, 0.90f)
    val bg = when {
        selected -> theme.accent
        pressed -> theme.wellBg
        else -> theme.chromeBg
    }
    val fg = if (selected) {
        if (Ink.colorTheme == ColorTheme.Mono) Color.White else Ink.onAccent
    } else {
        theme.ink
    }
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (inScrollList) 2.dp else 12.dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = if (theme.isDark) 0.36f else 0.12f),
                spotColor = Color.Black.copy(alpha = if (theme.isDark) 0.42f else 0.14f),
                clip = false,
            )
            .clip(CircleShape)
            .background(bg)
            .border(
                width = 0.85.dp,
                color = if (selected) fg.copy(alpha = 0.32f) else theme.rimLight,
                shape = CircleShape,
            )
            .semantics {
                contentDescription = cd
                role = Role.Button
            }
            .clickable(source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Glyph(icon, null, fg, iconSize)
    }
}

/**
 * Rounded iOS 26 route squircle with subtle top highlight rim and operator/line color coding.
 */
@Composable
internal fun SpatialRouteSquircle(
    code: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    large: Boolean = false,
) {
    val shape = RoundedCornerShape(if (large) 16.dp else 12.dp)
    val hPad = if (large) 13.dp else 10.dp
    val vPad = if (large) 7.dp else 5.dp
    val fontSize = ((if (large) 19f else 15.5f) * Ink.effectiveScale).sp
    Row(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        accentColor,
                        accentColor.copy(alpha = 0.86f),
                    ),
                ),
            )
            .border(0.85.dp, Color.White.copy(alpha = 0.34f), shape)
            .padding(horizontal = hPad, vertical = vPad),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Glyph(icon, null, Color.White, if (large) 17.dp else 13.5.dp)
            Spacer(Modifier.width(5.dp))
        }
        BasicText(
            text = code,
            style = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Bold,
                fontSize = fontSize,
                letterSpacing = (-0.3).sp,
                color = Color.White,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Editorial iOS 26 Large Display Masthead replacing traditional flat toolbars.
 */
@Composable
internal fun SpatialMasthead(
    title: String,
    eyebrow: String? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val theme = rememberSpatialTheme()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 14.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(Modifier.weight(1f)) {
            if (!eyebrow.isNullOrBlank()) {
                BasicText(
                    text = eyebrow,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = (12f * Ink.effectiveScale).sp,
                        letterSpacing = 0.4.sp,
                        color = theme.inkSecondary,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
            }
            BasicText(
                text = title,
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = (30f * Ink.effectiveScale).sp,
                    letterSpacing = (-0.9).sp,
                    lineHeight = (34f * Ink.effectiveScale).sp,
                    color = theme.ink,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                content = trailing,
            )
        }
    }
}

/**
 * Whisper-thin inset divider matching Apple iOS 26 inset-grouped decks.
 */
@Composable
internal fun SpatialInsetHairline(startIndent: Dp = 16.dp) {
    val theme = rememberSpatialTheme()
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = startIndent, end = 16.dp)
            .height(0.65.dp)
            .background(theme.hairline),
    )
}

/**
 * Section eyebrow label above grouped station/content decks.
 */
@Composable
internal fun SpatialSectionEyebrow(
    icon: ImageVector,
    title: String,
    badge: String? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val theme = rememberSpatialTheme()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 4.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(icon, null, theme.inkSecondary, 14.dp)
        Spacer(Modifier.width(6.dp))
        BasicText(
            text = title,
            style = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold,
                fontSize = (13f * Ink.effectiveScale).sp,
                letterSpacing = (-0.1).sp,
                color = theme.inkSecondary,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (!badge.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .clip(PillShape)
                    .background(theme.wellBg)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                BasicText(
                    text = badge,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Medium,
                        fontSize = (11f * Ink.effectiveScale).sp,
                        color = theme.inkSecondary,
                        fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        if (trailing != null) trailing()
    }
}

/**
 * Precision tabular-nums ETA readout for Spatial rows & Bento tiles.
 */
@Composable
internal fun SpatialEtaReadout(
    state: EtaState,
    etas: List<EtaSlot>,
    accentColor: Color,
    large: Boolean = false,
    onHelp: ((Help) -> Unit)? = null,
) {
    val theme = rememberSpatialTheme()
    val noneLabel = stringResource(R.string.none)
    val unitLabel = stringResource(R.string.spatial_minutes_unit)
    val arrivingLabel = stringResource(R.string.spatial_arriving_now)
    when (state) {
        EtaState.Loading -> ShimmerBox(
            width = if (large) 76.dp else 50.dp,
            height = if (large) 38.dp else 24.dp,
            radius = 10.dp,
        )
        EtaState.Failed -> BasicText(
            "–",
            style = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Bold,
                fontSize = (if (large) 30f else 20f).sp,
                color = theme.inkSecondary,
            ),
        )
        EtaState.Ready -> {
            val mins = etas.mapNotNull { it.minutes }
            val scheduled = etas.any { it.scheduled && it.minutes != null }
            if (mins.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .clip(PillShape)
                            .background(theme.wellBg)
                            .border(0.6.dp, theme.hairline, PillShape)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    ) {
                        BasicText(
                            noneLabel,
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Medium,
                                fontSize = (11.5f * Ink.effectiveScale).sp,
                                color = theme.inkSecondary,
                            ),
                        )
                    }
                    if (onHelp != null && !Ink.isElder) {
                        Spacer(Modifier.width(4.dp))
                        HelpMark { onHelp(Help.None) }
                    }
                }
                return
            }
            val primary = mins[0]
            val secondary = mins.getOrNull(1)
            val tertiary = mins.getOrNull(2)
            if (large) {
                Column(horizontalAlignment = Alignment.End) {
                    if (primary <= 1) {
                        Row(
                            Modifier
                                .clip(PillShape)
                                .background(accentColor)
                                .border(0.75.dp, Color.White.copy(alpha = 0.36f), PillShape)
                                .padding(horizontal = 13.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LivePulseDot(active = true, size = 6.dp, color = Color.White)
                            Spacer(Modifier.width(6.dp))
                            AnimatedEtaText(
                                text = if (primary == 0) arrivingLabel else "${primary}′",
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (20f * Ink.effectiveScale).sp,
                                    color = Color.White,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        }
                    } else {
                        Row(verticalAlignment = Alignment.Bottom) {
                            AnimatedEtaText(
                                text = "$primary",
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (40f * Ink.effectiveScale).sp,
                                    letterSpacing = (-1.6).sp,
                                    color = theme.ink,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                            Spacer(Modifier.width(3.dp))
                            BasicText(
                                unitLabel,
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = (13f * Ink.effectiveScale).sp,
                                    color = theme.inkSecondary,
                                ),
                                modifier = Modifier.padding(bottom = 7.dp),
                            )
                        }
                    }
                    if (secondary != null) {
                        Spacer(Modifier.height(4.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SpatialMiniEtaPill("${secondary}′")
                            if (tertiary != null) {
                                SpatialMiniEtaPill("${tertiary}′")
                            }
                        }
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.End) {
                        if (primary <= 1) {
                            Row(
                                Modifier
                                    .clip(PillShape)
                                    .background(accentColor)
                                    .border(0.6.dp, Color.White.copy(alpha = 0.34f), PillShape)
                                    .padding(horizontal = 9.dp, vertical = 3.5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                LivePulseDot(active = true, size = 5.dp, color = Color.White)
                                Spacer(Modifier.width(4.dp))
                                AnimatedEtaText(
                                    text = "${primary}′",
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = (16f * Ink.effectiveScale).sp,
                                        color = Color.White,
                                        fontFeatureSettings = "tnum",
                                    ),
                                )
                            }
                        } else {
                            AnimatedEtaText(
                                text = "${primary}′",
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (22f * Ink.effectiveScale).sp,
                                    letterSpacing = (-0.6).sp,
                                    color = theme.ink,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        }
                        if (secondary != null) {
                            val sub = if (tertiary != null) "${secondary}′ · ${tertiary}′" else "${secondary}′"
                            BasicText(
                                text = sub,
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = (11.5f * Ink.effectiveScale).sp,
                                    color = theme.inkSecondary,
                                    fontFeatureSettings = "tnum",
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                    if (scheduled && onHelp != null && !Ink.isElder) {
                        Spacer(Modifier.width(5.dp))
                        HelpMark { onHelp(Help.Scheduled) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpatialMiniEtaPill(text: String) {
    val theme = rememberSpatialTheme()
    Box(
        Modifier
            .clip(PillShape)
            .background(theme.wellBg)
            .border(0.6.dp, theme.hairline, PillShape)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold,
                fontSize = (11.5f * Ink.effectiveScale).sp,
                color = theme.inkSecondary,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
        )
    }
}

/**
 * Helper wrapper for grouping rows cleanly inside one [SpatialGlassDeck] with automatic inset dividers.
 */
@Composable
internal fun SpatialDeckColumn(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 28.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    SpatialGlassDeck(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = cornerRadius,
        interactive = false,
        elevation = 10.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content,
        )
    }
}
