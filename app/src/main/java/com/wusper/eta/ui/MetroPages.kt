package com.wusper.eta.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.components.GlassButton
import com.onemorethink.liquidglass.components.GlassButtonSize
import com.onemorethink.liquidglass.components.GlassTabOption
import com.onemorethink.liquidglass.components.GlassTabs
import com.onemorethink.liquidglass.components.GlassTabsSize
import com.onemorethink.liquidglass.engine.GlassStyles
import com.wusper.eta.R
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.ColorTheme
import com.wusper.eta.data.InterchangeCapsule
import com.wusper.eta.data.MetroBounds
import com.wusper.eta.data.MetroCity
import com.wusper.eta.data.MetroLabelBox
import com.wusper.eta.data.MetroLine
import com.wusper.eta.data.MetroLabelRequest
import com.wusper.eta.data.MetroNetwork
import com.wusper.eta.data.MetroRide
import com.wusper.eta.data.MetroStation
import com.wusper.eta.data.MetroStore
import com.wusper.eta.data.RailFocus
import com.wusper.eta.data.UiPrefs
import com.wusper.eta.data.computeInterchangeCapsule
import com.wusper.eta.data.filterMetroCities
import com.wusper.eta.data.isRasterImage
import com.wusper.eta.data.metroBounds
import com.wusper.eta.data.metroLineBadgeCode
import com.wusper.eta.data.metroSegmentPoints
import com.wusper.eta.data.placeMetroLabels
import com.wusper.eta.data.planMetro
import com.wusper.eta.data.resolveHkLineCode
import com.wusper.eta.data.simplifyMetroPolyline
import com.wusper.eta.data.uniformFit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.hypot

/**
 * Dedicated international transit-signage typeface (Barlow Semi Condensed, OFL) for crisp
 * condensed numerals, line badges, and English station names, falling back cleanly to
 * Android's system Noto Sans CJK with matched weights for Chinese station names.
 */
internal val MetroTransitFont: FontFamily by lazy {
    FontFamily(
        Font(R.font.metro_transit_regular, FontWeight.Normal),
        Font(R.font.metro_transit_medium, FontWeight.Medium),
        Font(R.font.metro_transit_semibold, FontWeight.SemiBold),
        Font(R.font.metro_transit_bold, FontWeight.Bold),
    )
}

/**
 * Unified surface & accent palette across Standard, Frameless, SimpleElder, Material (incl. Monet),
 * Liquid Glass, all 4 ColorThemes, High Contrast, Light/Dark, and Classic/Focus layouts.
 */
@Immutable
internal data class MetroUiPalette(
    val isDark: Boolean,
    val isGlass: Boolean,
    val isSpatial: Boolean,
    val surface: Color,
    val surfaceElevated: Color,
    val well: Color,
    val border: Color,
    val borderWidth: Dp,
    val fg: Color,
    val fgMuted: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val mapCanvas: Color,
    val mapLabel: Color,
    val mapHalo: Color,
    val stationFill: Color,
    val stationStroke: Color,
)

@Composable
internal fun rememberMetroUiPalette(spatial: Boolean = Ink.uiReorg): MetroUiPalette {
    val glass = LocalLiquidGlassPalette.current
    val spatialTheme = rememberSpatialTheme()
    val scheme = if (Ink.isMaterial) Ink.materialScheme else null
    val isGlass = Ink.isLiquidGlass
    val isDark = when {
        isGlass -> glass.isDark
        spatial -> spatialTheme.isDark
        else -> Ink.night
    }
    val isEditorial = Ink.isEditorialPaper
    val mapPair = remember(isDark, isGlass, isEditorial, Ink.colorTheme) {
        vectorMapCanvasColors(isDark, Ink.colorTheme, isGlass, isEditorial)
    }
    val borderWidth = when {
        Ink.highContrast -> 1.5.dp
        isGlass -> 0.85.dp
        else -> 0.9.dp
    }
    return remember(
        isDark,
        isGlass,
        spatial,
        glass,
        spatialTheme,
        scheme,
        Ink.colorTheme,
        Ink.designStyle,
        Ink.highContrast,
        mapPair,
    ) {
        when {
            isGlass -> MetroUiPalette(
                isDark = isDark,
                isGlass = true,
                isSpatial = spatial,
                surface = glass.surface,
                surfaceElevated = glass.surface,
                well = glass.well,
                border = if (Ink.highContrast) glass.foreground.copy(alpha = 0.72f) else glass.border,
                borderWidth = borderWidth,
                fg = glass.foreground,
                fgMuted = if (Ink.highContrast) glass.foreground.copy(alpha = 0.86f) else glass.mutedForeground,
                accent = glass.brandSolid,
                onAccent = Color.White,
                accentSoft = glass.brand.copy(alpha = if (isDark) 0.24f else 0.16f),
                mapCanvas = mapPair.canvas,
                mapLabel = mapPair.label,
                mapHalo = mapPair.halo,
                stationFill = mapPair.stationFill,
                stationStroke = mapPair.stationStroke,
            )
            spatial -> MetroUiPalette(
                isDark = spatialTheme.isDark,
                isGlass = false,
                isSpatial = true,
                surface = spatialTheme.cardBg,
                surfaceElevated = spatialTheme.chromeBg,
                well = spatialTheme.wellBg,
                border = if (Ink.highContrast) spatialTheme.ink.copy(alpha = 0.65f) else spatialTheme.hairline,
                borderWidth = borderWidth,
                fg = spatialTheme.ink,
                fgMuted = spatialTheme.inkSecondary,
                accent = spatialTheme.accent,
                onAccent = if (Ink.colorTheme == ColorTheme.Mono) Color.White else Ink.onAccent,
                accentSoft = spatialTheme.accentSoft,
                mapCanvas = mapPair.canvas,
                mapLabel = mapPair.label,
                mapHalo = mapPair.halo,
                stationFill = mapPair.stationFill,
                stationStroke = mapPair.stationStroke,
            )
            scheme != null -> MetroUiPalette(
                isDark = isDark,
                isGlass = false,
                isSpatial = false,
                surface = scheme.surfaceContainerLow,
                surfaceElevated = scheme.surfaceContainerHigh,
                well = scheme.surfaceContainerHighest,
                border = if (Ink.highContrast) scheme.onSurface else scheme.outlineVariant.copy(alpha = 0.65f),
                borderWidth = borderWidth,
                fg = scheme.onSurface,
                fgMuted = if (Ink.highContrast) scheme.onSurface.copy(alpha = 0.84f) else scheme.onSurfaceVariant,
                accent = scheme.primary,
                onAccent = scheme.onPrimary,
                accentSoft = scheme.primaryContainer,
                mapCanvas = mapPair.canvas,
                mapLabel = mapPair.label,
                mapHalo = mapPair.halo,
                stationFill = mapPair.stationFill,
                stationStroke = mapPair.stationStroke,
            )
            else -> {
                val safeBorder = Ink.line.takeIf { it != Color.Transparent }
                    ?: Ink.black.copy(alpha = if (isDark) 0.16f else 0.11f)
                MetroUiPalette(
                    isDark = isDark,
                    isGlass = false,
                    isSpatial = false,
                    surface = Ink.wash,
                    surfaceElevated = Ink.paper.copy(alpha = 0.96f),
                    well = Ink.surface,
                    border = if (Ink.highContrast) Ink.black else safeBorder,
                    borderWidth = borderWidth,
                    fg = Ink.black,
                    fgMuted = Ink.mute,
                    accent = Ink.accent,
                    onAccent = Ink.onAccent,
                    accentSoft = Ink.accentSoft,
                    mapCanvas = mapPair.canvas,
                    mapLabel = mapPair.label,
                    mapHalo = mapPair.halo,
                    stationFill = mapPair.stationFill,
                    stationStroke = mapPair.stationStroke,
                )
            }
        }
    }
}

private data class MapCanvasColors(
    val canvas: Color,
    val label: Color,
    val halo: Color,
    val stationFill: Color,
    val stationStroke: Color,
)

private fun vectorMapCanvasColors(
    isDark: Boolean,
    theme: ColorTheme,
    isGlass: Boolean,
    isEditorial: Boolean = false,
): MapCanvasColors = when {
    isEditorial && theme == ColorTheme.Mono -> if (isDark) {
        MapCanvasColors(Color(0xFF151412), Color(0xFFEFEAE0), Color(0xFF151412), Color(0xFF201E1B), Color(0xFFEFEAE0))
    } else {
        MapCanvasColors(Color(0xFFF7F3EB), Color(0xFF191714), Color(0xFFF7F3EB), Color(0xFFFDFBF6), Color(0xFF191714))
    }
    isGlass && isDark -> MapCanvasColors(Color(0xFF0C1017), Color(0xFFF3F6FC), Color(0xFF0C1017), Color(0xFF171D28), Color(0xFFE6ECF5))
    isGlass -> MapCanvasColors(Color(0xFFF7F6F2), Color(0xFF151922), Color(0xFFF7F6F2), Color(0xFFFFFFFF), Color(0xFF1C2331))
    isDark -> when (theme) {
        ColorTheme.YellowPurple -> MapCanvasColors(Color(0xFF140E21), Color(0xFFFBF6E6), Color(0xFF140E21), Color(0xFF211738), Color(0xFFF4DF9A))
        ColorTheme.GoogleAiEra -> MapCanvasColors(Color(0xFF090B10), Color(0xFFF1F5FB), Color(0xFF090B10), Color(0xFF151820), Color(0xFFE2E8F0))
        ColorTheme.DreamyVioletBlue -> MapCanvasColors(Color(0xFF101226), Color(0xFFEEF0FF), Color(0xFF101226), Color(0xFF1C2040), Color(0xFFD8DCFF))
        ColorTheme.Mono -> MapCanvasColors(Color(0xFF0E1117), Color(0xFFF2F4F8), Color(0xFF0E1117), Color(0xFF191E28), Color(0xFFE6EAF2))
    }
    else -> when (theme) {
        ColorTheme.YellowPurple -> MapCanvasColors(Color(0xFFFBF7EC), Color(0xFF26124A), Color(0xFFFBF7EC), Color(0xFFFFFFFF), Color(0xFF32185E))
        ColorTheme.GoogleAiEra -> MapCanvasColors(Color(0xFFF7F8FA), Color(0xFF181C24), Color(0xFFF7F8FA), Color(0xFFFFFFFF), Color(0xFF1F242E))
        ColorTheme.DreamyVioletBlue -> MapCanvasColors(Color(0xFFF4F5FC), Color(0xFF1E224A), Color(0xFFF4F5FC), Color(0xFFFFFFFF), Color(0xFF272A57))
        ColorTheme.Mono -> MapCanvasColors(Color(0xFFF8F7F4), Color(0xFF161920), Color(0xFFF8F7F4), Color(0xFFFFFFFF), Color(0xFF1C2029))
    }
}

@Composable
fun MetroCityPane(model: AppModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lang = Ink.lang
    val ui = rememberMetroUiPalette(spatial = false)
    var cities by remember { mutableStateOf<List<MetroCity>>(emptyList()) }
    var officialIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val allowed = withContext(Dispatchers.IO) { MetroStore.officialCityIds(context) }
        val local = withContext(Dispatchers.IO) { MetroStore.bundledCities(context) }
        officialIds = allowed
        cities = local
    }
    val filtered = remember(cities, query) { filterMetroCities(cities, query) }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(modifier.fillMaxSize().background(if (Ink.isLiquidGlass || Ink.isStandard || Ink.isEditorialPaper) Color.Transparent else Ink.paper)) {
        if (Ink.isLiquidGlass) {
            val palette = LocalLiquidGlassPalette.current
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassButton(
                    onClick = { model.closeRail() },
                    tint = if (palette.isDark) 0.28f else 0.22f,
                    blur = 0f,
                    optics = LiquidGlassOpticalPresets.ControlPill,
                    contentColor = palette.foreground,
                    size = if (Ink.isElder) GlassButtonSize.Lg else GlassButtonSize.Md,
                    icon = { Glyph(Glyphs.back, stringResource(R.string.label_back), palette.foreground, if (Ink.isElder) 20.dp else 18.dp) },
                )
                MetroCitySearchField(
                    query = query,
                    onQueryChange = { query = it },
                    modifier = Modifier.weight(1f),
                    spatial = false,
                )
            }
        } else {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InkButton(
                    Glyphs.back,
                    stringResource(R.string.label_back),
                    label = if (Ink.isElder) "" else stringResource(R.string.label_back),
                ) {
                    model.closeRail()
                }
                MetroCitySearchField(
                    query = query,
                    onQueryChange = { query = it },
                    modifier = Modifier.weight(1f),
                    spatial = false,
                )
            }
            Hair()
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize()
                    .padding(horizontal = if (Ink.isLiquidGlass) 16.dp else 20.dp),
                contentPadding = PaddingValues(
                    top = 8.dp,
                    bottom = navBottom + if (Ink.isLiquidGlass) 24.dp else 16.dp,
                ),
            ) {
                if (cities.isNotEmpty() && filtered.isEmpty()) {
                    item(key = "city-empty") {
                        EmptyStateCard(Glyphs.search, stringResource(R.string.search_empty))
                    }
                }
                items(filtered, key = { it.id }, contentType = { "city" }) { city ->
                    val cityLabel = city.displayName(lang)
                    val hasOfficial = city.id in officialIds
                    val sub = buildString {
                        val alt = if (lang == UiPrefs.EN) city.name else city.nameEn
                        if (alt.isNotBlank() && !alt.equals(cityLabel, ignoreCase = true)) append(alt)
                        val py = city.pinyin.ifBlank { city.key }
                        if (py.isNotBlank() && !py.equals(alt, ignoreCase = true)) {
                            if (isNotEmpty()) append(" · ")
                            append(py)
                        }
                    }
                    val shape = RoundedCornerShape(if (Ink.isElder) 20.dp else 16.dp)
                    val rowContent: @Composable () -> Unit = {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(remember { MutableInteractionSource() }, indication = null) {
                                    model.openMetro(city.id, city.key, cityLabel)
                                }
                                .padding(horizontal = 14.dp, vertical = if (Ink.isElder) 15.dp else 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(if (Ink.isElder) 38.dp else 32.dp)
                                    .clip(CircleShape)
                                    .background(ui.well)
                                    .border(ui.borderWidth, ui.border, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Glyph(Glyphs.city, null, ui.accent, if (Ink.isElder) 18.dp else 15.dp)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    BasicText(
                                        cityLabel,
                                        style = Ink.title.copy(color = ui.fg),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (!hasOfficial) {
                                        VectorOnlyBadge(spatial = false)
                                    }
                                }
                                if (sub.isNotBlank()) {
                                    BasicText(
                                        sub,
                                        style = Ink.meta.copy(color = ui.fgMuted),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                            Glyph(Glyphs.chevronRight, null, ui.fgMuted, 16.dp)
                        }
                    }
                    if (Ink.isLiquidGlass) {
                        LiquidGlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            cornerRadius = 22.dp,
                            interactive = true,
                        ) { rowContent() }
                    } else {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(shape)
                                .background(ui.surface)
                                .border(ui.borderWidth, ui.border, shape),
                        ) { rowContent() }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MetroCitySearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    spatial: Boolean = Ink.uiReorg,
) {
    val ui = rememberMetroUiPalette(spatial = spatial)
    val minH = if (Ink.isElder) 52.dp else 44.dp
    val fieldBody: @Composable () -> Unit = {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = minH)
                .padding(horizontal = 14.dp, vertical = if (Ink.isElder) 10.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph(Glyphs.search, null, ui.fgMuted, if (Ink.isElder) 18.dp else 16.dp)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    BasicText(
                        stringResource(R.string.metro_city_search_hint),
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontSize = (14f * Ink.effectiveScale.coerceIn(1f, 1.38f)).sp,
                            color = ui.fgMuted,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = (14.5f * Ink.effectiveScale.coerceIn(1f, 1.38f)).sp,
                        color = ui.fg,
                    ),
                    cursorBrush = SolidColor(ui.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) {
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .size(if (Ink.isElder) 32.dp else 28.dp)
                        .clip(CircleShape)
                        .clickable(remember { MutableInteractionSource() }, null) { onQueryChange("") },
                    contentAlignment = Alignment.Center,
                ) {
                    Glyph(Glyphs.clear, stringResource(R.string.metro_clear), ui.fgMuted, if (Ink.isElder) 18.dp else 16.dp)
                }
            }
        }
    }
    when {
        ui.isGlass -> LiquidGlassChromeSurface(
            modifier = modifier.heightIn(min = minH),
            cornerRadius = 999.dp,
            elevation = 14.dp,
            contentAlignment = Alignment.CenterStart,
        ) { fieldBody() }
        spatial -> SpatialChromeCapsule(
            modifier = modifier.heightIn(min = minH),
            cornerRadius = 999.dp,
            elevation = 14.dp,
            contentAlignment = Alignment.CenterStart,
        ) { fieldBody() }
        else -> {
            val shape = RoundedCornerShape(999.dp)
            Box(
                modifier
                    .heightIn(min = minH)
                    .clip(shape)
                    .background(ui.surface)
                    .border(ui.borderWidth, ui.border, shape),
                contentAlignment = Alignment.CenterStart,
            ) { fieldBody() }
        }
    }
}

@Composable
internal fun VectorOnlyBadge(
    modifier: Modifier = Modifier,
    spatial: Boolean = Ink.uiReorg,
) {
    val ui = rememberMetroUiPalette(spatial = spatial)
    val scale = Ink.effectiveScale.coerceIn(1f, 1.25f)
    Row(
        modifier
            .clip(PillShape)
            .background(ui.accentSoft)
            .border(0.7.dp, ui.accent.copy(alpha = 0.30f), PillShape)
            .padding(horizontal = 7.dp, vertical = 2.5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Glyph(Glyphs.vectorMap, null, ui.accent, (11f * scale).dp)
        BasicText(
            stringResource(R.string.metro_vector_only),
            style = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold,
                fontSize = (10.5f * scale).sp,
                color = ui.accent,
            ),
            maxLines = 1,
        )
    }
}

@Composable
internal fun MetroPlanToggleGlassButton(
    planning: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalLiquidGlassPalette.current
    GlassButton(
        onClick = onClick,
        preset = if (planning) GlassStyles.Sapphire else null,
        tint = if (planning) 0.72f else if (palette.isDark) 0.28f else 0.22f,
        blur = 0f,
        optics = if (planning) GlassStyles.Sapphire.optics else LiquidGlassOpticalPresets.ControlPill,
        contentColor = if (planning) Color.White else palette.foreground,
        size = if (Ink.isElder) GlassButtonSize.Lg else GlassButtonSize.Md,
        icon = {
            Glyph(
                if (planning) Glyphs.locate else Glyphs.plan,
                stringResource(if (planning) R.string.metro_browse else R.string.metro_plan),
                if (planning) Color.White else palette.foreground,
                if (Ink.isElder) 20.dp else 18.dp,
            )
        },
    )
}

@Composable
fun MetroMapPane(model: AppModel, page: RailFocus.Metro, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lang = Ink.lang
    val ui = rememberMetroUiPalette(spatial = false)
    val isHk = page.id == "8100"
    var officialIds by remember { mutableStateOf(MetroStore.cachedOfficialCityIds()) }
    var network by remember(page.id) { mutableStateOf<MetroNetwork?>(null) }
    var poster by remember(page.id) { mutableStateOf<ImageBitmap?>(null) }
    var planning by remember(page.id, page.vector) { mutableStateOf(false) }
    var start by remember(page.id) { mutableStateOf<String?>(null) }
    var end by remember(page.id) { mutableStateOf<String?>(null) }
    var picked by remember(page.id) { mutableStateOf<String?>(null) }
    var emphasis by remember(page.id) { mutableStateOf<String?>(null) }
    var selectedLine by remember(page.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (officialIds == null) {
            officialIds = withContext(Dispatchers.IO) { MetroStore.officialCityIds(context) }
        }
    }
    val hasOfficialPoster = officialIds?.contains(page.id) == true
    val showVector = page.vector || (officialIds != null && !hasOfficialPoster)

    // Lazy offline seed load — never blocks app cold start or raster-only browsing.
    LaunchedEffect(page.id, page.key, showVector) {
        if (!showVector || network != null) return@LaunchedEffect
        val seed = withContext(Dispatchers.IO) { MetroStore.readSeed(context, page.id, page.key) }
        if (seed != null) network = seed
    }
    LaunchedEffect(page.id, page.key, hasOfficialPoster) {
        if (!hasOfficialPoster) return@LaunchedEffect
        val spec = withContext(Dispatchers.IO) { MetroStore.poster(context, page.id) } ?: return@LaunchedEffect
        val assetName = spec.asset
        if (assetName != null) {
            val bytes = withContext(Dispatchers.IO) {
                context.assets.open(assetName).use { it.readBytes() }
            }
            poster = decodePoster(bytes)
            return@LaunchedEffect
        }
        val url = spec.url ?: return@LaunchedEffect
        val now = System.currentTimeMillis()
        val cached = withContext(Dispatchers.IO) { MetroStore.readPoster(context, page.id, page.key, now) }
        if (cached != null) {
            poster = decodePoster(cached)
            return@LaunchedEffect
        }
        val fresh = withContext(Dispatchers.IO) { MetroStore.fetchPoster(url) }
        if (fresh != null) {
            withContext(Dispatchers.IO) { MetroStore.writePoster(context, page.id, page.key, fresh, System.currentTimeMillis()) }
            poster = decodePoster(fresh)
        }
    }
    val ride = remember(network, start, end, planning) {
        val net = network
        val from = start
        val to = end
        if (!planning || net == null || from == null || to == null) null else planMetro(net, from, to)
    }

    fun resetQuery() {
        start = null
        end = null
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(modifier.fillMaxSize().background(if (Ink.isLiquidGlass || Ink.isStandard || Ink.isEditorialPaper) Color.Transparent else Ink.paper)) {
        // Top Bar: Browse/Transfer toggle ONLY shown in Vector mode (never on raster maps)
        if (Ink.isLiquidGlass) {
            val palette = LocalLiquidGlassPalette.current
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassButton(
                    onClick = { model.closeRail() },
                    tint = if (palette.isDark) 0.28f else 0.22f,
                    blur = 0f,
                    optics = LiquidGlassOpticalPresets.ControlPill,
                    contentColor = palette.foreground,
                    size = if (Ink.isElder) GlassButtonSize.Lg else GlassButtonSize.Md,
                    icon = { Glyph(Glyphs.back, stringResource(R.string.label_back), palette.foreground, if (Ink.isElder) 20.dp else 18.dp) },
                )
                LiquidGlassChromeSurface(
                    modifier = Modifier.weight(1f).heightIn(min = if (Ink.isElder) 50.dp else 44.dp),
                    cornerRadius = 999.dp,
                    elevation = 14.dp,
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Glyph(Glyphs.city, null, palette.brand, 16.dp)
                        BasicText(
                            page.name,
                            style = Ink.title.copy(color = palette.foreground),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (officialIds != null && !hasOfficialPoster) VectorOnlyBadge(spatial = false)
                    }
                }
                if (showVector) {
                    MetroPlanToggleGlassButton(
                        planning = planning,
                        onClick = {
                            planning = !planning
                            if (planning) {
                                picked = null
                                selectedLine = null
                                emphasis = null
                            } else {
                                resetQuery()
                            }
                        },
                    )
                }
            }
        } else {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InkButton(
                    Glyphs.back,
                    stringResource(R.string.label_back),
                    label = if (Ink.isElder) "" else stringResource(R.string.label_back),
                ) {
                    model.closeRail()
                }
                Spacer(Modifier.width(8.dp))
                Glyph(Glyphs.city, null, ui.accent, 17.dp)
                Spacer(Modifier.width(6.dp))
                BasicText(
                    page.name,
                    style = Ink.title.copy(color = ui.fg),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (officialIds != null && !hasOfficialPoster) {
                    VectorOnlyBadge(spatial = false)
                    Spacer(Modifier.width(6.dp))
                }
                if (showVector) {
                    InkButton(
                        Glyphs.locate,
                        stringResource(R.string.metro_browse),
                        selected = !planning,
                        label = if (Ink.isElder) "" else stringResource(R.string.metro_browse),
                    ) {
                        planning = false
                        resetQuery()
                    }
                    Spacer(Modifier.width(6.dp))
                    InkButton(
                        Glyphs.plan,
                        stringResource(R.string.metro_plan),
                        selected = planning,
                        label = if (Ink.isElder) "" else stringResource(R.string.metro_plan),
                    ) {
                        planning = true
                        picked = null
                        selectedLine = null
                        emphasis = null
                    }
                }
            }
            Hair()
        }

        val info = network
        val hasBottomCard = showVector && info != null && (
            (!planning && (picked != null || selectedLine != null)) ||
                (planning && start != null && end != null)
            )
        val stageBg = if (showVector) ui.mapCanvas else if (ui.isDark) ui.mapCanvas else Color(0xFFF4F5F8)

        Box(Modifier.weight(1f).fillMaxWidth().background(stageBg)) {
            if (showVector) {
                if (info != null) {
                    InteractiveVectorMetro(
                        network = info,
                        lang = lang,
                        ui = ui,
                        planning = planning,
                        start = start,
                        end = end,
                        pickedStation = picked,
                        emphasisLineId = selectedLine ?: emphasis,
                        ride = ride,
                        onStation = { stName ->
                            if (!planning) {
                                picked = stName
                                selectedLine = null
                                emphasis = null
                            } else {
                                when {
                                    start == null -> start = stName
                                    end == null && stName != start -> end = stName
                                    else -> {
                                        start = stName
                                        end = null
                                    }
                                }
                            }
                        },
                        onLine = { lineId ->
                            if (!planning) {
                                picked = null
                                if (selectedLine == lineId) {
                                    selectedLine = null
                                    emphasis = null
                                } else {
                                    selectedLine = lineId
                                    emphasis = lineId
                                }
                            }
                        },
                        onClear = {
                            if (!planning) {
                                picked = null
                                selectedLine = null
                                emphasis = null
                            }
                        },
                        safeTopPadding = if (planning && !(start != null && end != null)) 64.dp else 16.dp,
                        safeBottomPadding = if (hasOfficialPoster && !hasBottomCard) navBottom + 86.dp else if (!hasBottomCard) navBottom + 36.dp else 16.dp,
                        topControlsPadding = 12.dp,
                        bottomHintClearance = if (hasOfficialPoster && !hasBottomCard) 76.dp else 10.dp,
                        useSpatialControls = false,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    VectorLoadingPill(Modifier.align(Alignment.Center), spatial = false)
                }
                if (planning && info != null && !(start != null && end != null)) {
                    val startDisp = start?.let { findStationDisplayName(info, it, lang) }
                    MetroQueryBanner(
                        startName = startDisp,
                        onClear = { resetQuery() },
                        spatial = false,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp, start = 14.dp, end = 68.dp),
                    )
                }
            } else {
                val art = poster
                if (art != null) {
                    PosterArt(art, Modifier.fillMaxSize())
                } else {
                    VectorLoadingPill(Modifier.align(Alignment.Center), spatial = false)
                }
            }

            if (hasOfficialPoster && !hasBottomCard) {
                MapModeDock(
                    vector = showVector,
                    onVectorChange = { next ->
                        planning = false
                        picked = null
                        selectedLine = null
                        emphasis = null
                        resetQuery()
                        model.showMetroVector(next)
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 14.dp),
                )
            }
        }

        if (hasBottomCard) {
            Box(Modifier.fillMaxWidth().height(0.75.dp).background(ui.border))
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(if (ui.isGlass) Color.Transparent else ui.surfaceElevated)
                    .then(if (ui.isGlass) Modifier.navigationBarsPadding() else Modifier),
            ) {
                if (!planning && selectedLine != null) {
                    val lineObj = info.lines.firstOrNull { it.id == selectedLine }
                    if (lineObj != null) {
                        val hkCode = if (isHk) resolveHkLineCode(lineObj) else null
                        MetroLineCard(
                            line = lineObj,
                            lang = lang,
                            hkLineCode = hkCode,
                            insideDeck = false,
                            onStationClick = { stName ->
                                picked = stName
                                selectedLine = null
                                emphasis = lineObj.id
                            },
                            onOpenHkLine = hkCode?.let { code ->
                                { model.openHeavyLine(code, lineObj.names.pick(lang)) }
                            },
                            onClose = {
                                selectedLine = null
                                emphasis = null
                            },
                        )
                    }
                } else if (!planning && picked != null) {
                    val stObj = info.lines.firstNotNullOfOrNull { l -> l.stations.firstOrNull { it.name == picked } }
                    val hkStation = if (isHk && stObj != null) {
                        model.heavyStationByName(stObj.names.hant, stObj.names.en)
                    } else null
                    StationCard(
                        network = info,
                        lang = lang,
                        name = picked!!,
                        emphasis = emphasis,
                        insideDeck = false,
                        onLine = { lineId -> emphasis = if (emphasis == lineId) null else lineId },
                        onInspectLine = { lineId ->
                            picked = null
                            selectedLine = lineId
                            emphasis = lineId
                        },
                        onOpenHkStation = hkStation?.let { st ->
                            { model.openRailStation("MTR", st.sta) }
                        },
                        onClose = {
                            picked = null
                            emphasis = null
                        },
                    )
                } else if (planning && start != null && end != null) {
                    RideCard(
                        network = info,
                        lang = lang,
                        fromName = start!!,
                        toName = end!!,
                        ride = ride,
                        insideDeck = false,
                        onSwap = {
                            val tmp = start
                            start = end
                            end = tmp
                        },
                        onClear = { resetQuery() },
                    )
                }
            }
        }
    }
}

@Composable
internal fun VectorLoadingPill(
    modifier: Modifier = Modifier,
    spatial: Boolean = Ink.uiReorg,
) {
    val ui = rememberMetroUiPalette(spatial = spatial)
    val pillInner: @Composable () -> Unit = {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LivePulseDot(active = true, size = 6.dp, color = ui.accent)
            Spacer(Modifier.width(8.dp))
            BasicText(
                stringResource(R.string.map_loading),
                style = Ink.small.copy(color = ui.fg),
            )
        }
    }
    when {
        ui.isGlass -> LiquidGlassChromeSurface(modifier = modifier, cornerRadius = 999.dp, elevation = 14.dp) {
            pillInner()
        }
        spatial -> SpatialChromeCapsule(modifier = modifier, cornerRadius = 999.dp, elevation = 14.dp) {
            pillInner()
        }
        else -> Box(
            modifier
                .clip(PillShape)
                .background(ui.surfaceElevated)
                .border(ui.borderWidth, ui.border, PillShape),
        ) { pillInner() }
    }
}

@Composable
internal fun MetroNoticePill(
    text: String,
    modifier: Modifier = Modifier,
    spatial: Boolean = Ink.uiReorg,
) {
    val ui = rememberMetroUiPalette(spatial = spatial)
    val inner: @Composable () -> Unit = {
        Row(
            Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Glyph(Glyphs.info, null, ui.fgMuted, 12.dp)
            BasicText(
                text,
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Medium,
                    fontSize = (11.5f * Ink.effectiveScale.coerceIn(1f, 1.3f)).sp,
                    color = ui.fgMuted,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    when {
        ui.isGlass -> LiquidGlassChromeSurface(modifier = modifier, cornerRadius = 999.dp, elevation = 10.dp) {
            inner()
        }
        spatial -> SpatialChromeCapsule(modifier = modifier, cornerRadius = 999.dp, elevation = 10.dp) {
            inner()
        }
        else -> Box(
            modifier
                .clip(PillShape)
                .background(ui.surfaceElevated)
                .border(ui.borderWidth, ui.border, PillShape),
        ) { inner() }
    }
}

@Composable
internal fun MapModeDock(
    vector: Boolean,
    onVectorChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ui = rememberMetroUiPalette(spatial = false)
    val rasterLabel = stringResource(R.string.rail_map_raster)
    val vectorLabel = stringResource(R.string.rail_map_vector)
    if (Ink.isLiquidGlass) {
        val palette = LocalLiquidGlassPalette.current
        LiquidGlassChromeSurface(
            modifier = modifier,
            cornerRadius = 999.dp,
            tint = if (palette.isDark) 0.56f else 0.52f,
            elevation = 16.dp,
        ) {
            GlassTabs(
                options = listOf(
                    GlassTabOption(
                        value = false,
                        label = rasterLabel,
                        icon = { Glyph(Glyphs.map, null, LocalContentColor.current, 15.dp) },
                    ),
                    GlassTabOption(
                        value = true,
                        label = vectorLabel,
                        icon = { Glyph(Glyphs.vectorMap, null, LocalContentColor.current, 15.dp) },
                    ),
                ),
                value = vector,
                onValueChange = onVectorChange,
                size = GlassTabsSize.Md,
                modifier = Modifier.padding(2.dp),
            )
        }
    } else {
        val dockShape = RoundedCornerShape(999.dp)
        Row(
            modifier
                .clip(dockShape)
                .background(ui.surfaceElevated)
                .border(ui.borderWidth, ui.border, dockShape)
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            InkButton(Glyphs.map, rasterLabel, selected = !vector, label = rasterLabel) {
                onVectorChange(false)
            }
            InkButton(Glyphs.vectorMap, vectorLabel, selected = vector, label = vectorLabel) {
                onVectorChange(true)
            }
        }
    }
}

@Composable
internal fun MetroQueryBanner(
    startName: String?,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    spatial: Boolean = Ink.uiReorg,
) {
    val ui = rememberMetroUiPalette(spatial = spatial)
    val text = if (startName == null) {
        stringResource(R.string.metro_pick_start)
    } else {
        stringResource(R.string.metro_pick_end, startName)
    }
    val inner: @Composable () -> Unit = {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Glyph(if (startName == null) Glyphs.locate else Glyphs.arrowRight, null, ui.accent, 14.dp)
            BasicText(
                text,
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = (12.5f * Ink.effectiveScale.coerceIn(1f, 1.3f)).sp,
                    color = ui.fg,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (startName != null) {
                Box(
                    Modifier
                        .clip(PillShape)
                        .background(ui.accentSoft)
                        .clickable(remember { MutableInteractionSource() }, null, onClick = onClear)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    BasicText(
                        stringResource(R.string.metro_clear),
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (11.5f * Ink.effectiveScale.coerceIn(1f, 1.25f)).sp,
                            color = ui.accent,
                        ),
                    )
                }
            }
        }
    }
    when {
        ui.isGlass -> LiquidGlassChromeSurface(modifier = modifier, cornerRadius = 999.dp, elevation = 12.dp) {
            inner()
        }
        spatial -> SpatialChromeCapsule(modifier = modifier, cornerRadius = 999.dp, elevation = 12.dp) {
            inner()
        }
        else -> Box(
            modifier
                .clip(PillShape)
                .background(ui.surfaceElevated)
                .border(ui.borderWidth, ui.border, PillShape),
        ) { inner() }
    }
}

internal fun findStationDisplayName(network: MetroNetwork, rawName: String, lang: String): String {
    for (line in network.lines) {
        val st = line.stations.firstOrNull { it.name == rawName }
        if (st != null) return st.names.pick(lang).ifBlank { rawName }
    }
    return rawName
}

@Composable
internal fun InteractiveVectorMetro(
    network: MetroNetwork,
    lang: String,
    ui: MetroUiPalette,
    planning: Boolean,
    start: String?,
    end: String?,
    pickedStation: String?,
    emphasisLineId: String?,
    ride: MetroRide?,
    onStation: (String) -> Unit,
    onLine: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    safeTopPadding: Dp = 16.dp,
    safeBottomPadding: Dp = 24.dp,
    safeSidePadding: Dp = 16.dp,
    topControlsPadding: Dp = 12.dp,
    bottomHintClearance: Dp = 0.dp,
    useSpatialControls: Boolean = ui.isSpatial,
) {
    val bounds = remember(network) { metroBounds(network) } ?: return
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    var scale by remember(network.id, network.key) { mutableFloatStateOf(1f) }
    var pan by remember(network.id, network.key) { mutableStateOf(Offset.Zero) }
    var viewport by remember(network.id, network.key) { mutableStateOf(IntSize.Zero) }
    var tapFeedback by remember(network.id, network.key) { mutableStateOf<Offset?>(null) }
    val ripple = remember(network.id, network.key) { Animatable(0f) }

    val onStationNow by rememberUpdatedState(onStation)
    val onLineNow by rememberUpdatedState(onLine)
    val onClearNow by rememberUpdatedState(onClear)
    val planningNow by rememberUpdatedState(planning)

    LaunchedEffect(tapFeedback) {
        if (tapFeedback != null) {
            if (Ink.reduceMotion) {
                ripple.snapTo(0.5f)
                delay(200)
            } else {
                ripple.snapTo(0f)
                ripple.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
            }
            tapFeedback = null
        }
    }

    val safeTopPx = with(density) { safeTopPadding.toPx() }
    val safeBottomPx = with(density) { safeBottomPadding.toPx() }
    val safeSidePx = with(density) { safeSidePadding.toPx() }
    val hitStationPx = with(density) { (if (Ink.isElder) 30.dp else 26.dp).toPx() }
    val hitLinePx = with(density) { (if (Ink.isElder) 22.dp else 18.dp).toPx() }
    val towardsWord = stringResource(R.string.metro_towards, "").trim()

    val cvMode = Ink.colorVisionMode
    val boldBoost = Ink.boldText
    val startColor = accessibleTransitColor(Color(0xFF16A34A), cvMode)
    val endColor = accessibleTransitColor(Color(0xFFDC2626), cvMode)

    // Pre-clean all polylines with international schematic simplification (removes Amap zigzags & collinear noise)
    val linePolys = remember(network, cvMode) {
        network.lines.mapNotNull { line ->
            val rawPts = if (line.path.size >= 2) {
                line.path
            } else {
                line.stations.mapNotNull { s ->
                    if (s.x == null || s.y == null) null else s.x to s.y
                }
            }
            val clean = simplifyMetroPolyline(rawPts)
            if (clean.size < 2) null
            else VectorLinePoly(
                line = line,
                rawColorHex = line.color.ifBlank { "#5B7CFA" },
                color = accessibleTransitColor(parseHex(line.color), cvMode),
                pts = clean,
            )
        }.sortedByDescending { it.pts.size } // Draw longer trunk corridors first, short express lines cleanly above
    }

    // Pre-index unique stations with terminus flags, bilingual secondary labels, primary line color,
    // track unit vectors, and parallel-corridor interchange capsule geometry.
    val uniqueStations = remember(network, lang, linePolys) {
        val terminusSet = HashSet<String>()
        val trackDirMap = HashMap<String, ArrayList<Pair<Float, Float>>>()
        val stationColorMap = HashMap<String, Color>()
        val stationLinePaths = HashMap<String, ArrayList<Pair<String, List<Pair<Double, Double>>>>>()

        for (poly in linePolys) {
            val line = poly.line
            val sts = line.stations
            if (sts.isNotEmpty()) {
                terminusSet.add(sts.first().name)
                terminusSet.add(sts.last().name)
            }
            sts.forEachIndexed { idx, st ->
                stationColorMap.putIfAbsent(st.name, poly.color)
                stationLinePaths.getOrPut(st.name) { ArrayList(3) }.add(poly.rawColorHex to poly.pts)
                val sx = st.x ?: return@forEachIndexed
                val sy = st.y ?: return@forEachIndexed
                val dirs = trackDirMap.getOrPut(st.name) { ArrayList(4) }
                for (nbIdx in intArrayOf(idx - 1, idx + 1)) {
                    val nb = sts.getOrNull(nbIdx) ?: continue
                    val nx = nb.x ?: continue
                    val ny = nb.y ?: continue
                    val dx = (nx - sx).toFloat()
                    val dy = (ny - sy).toFloat()
                    val len = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                    if (len > 0.01f && dirs.size < 6) {
                        dirs.add((dx / len) to (dy / len))
                    }
                }
            }
        }

        val seen = HashSet<String>()
        buildList {
            for (poly in linePolys) {
                for (st in poly.line.stations) {
                    val x = st.x ?: continue
                    val y = st.y ?: continue
                    if (!seen.add(st.name)) continue
                    val primary = st.names.pick(lang).ifBlank { st.name }
                    val secondaryRaw = when (lang) {
                        UiPrefs.EN -> st.names.hant.ifBlank { st.names.zh }
                        else -> st.names.en
                    }.trim()
                    val secondary = if (secondaryRaw.isNotEmpty() && !secondaryRaw.equals(primary, ignoreCase = true)) {
                        secondaryRaw
                    } else ""
                    val passing = stationLinePaths[st.name].orEmpty()
                    val distinctColors = passing.map { it.first.lowercase() }.distinct().size
                    val isInterchange = st.transfer || distinctColors >= 2
                    val capsule = if (isInterchange && distinctColors >= 2) {
                        computeInterchangeCapsule(x, y, passing)
                    } else null
                    add(
                        VectorLabel(
                            rawName = st.name,
                            x = x.toFloat(),
                            y = y.toFloat(),
                            transfer = isInterchange,
                            terminus = st.name in terminusSet,
                            primaryColor = stationColorMap[st.name] ?: Color(0xFF5B7CFA),
                            trackDirs = trackDirMap[st.name].orEmpty(),
                            label = primary,
                            secondaryLabel = secondary,
                            capsule = capsule,
                        ),
                    )
                }
            }
        }
    }

    // Deduplicated international terminus line-number badges placed cleanly outward along track tangents
    val terminusBadges = remember(network, lang, linePolys) {
        val seen = HashSet<String>()
        buildList {
            for (poly in linePolys) {
                val sts = poly.line.stations
                if (sts.size < 2) continue
                val code = metroLineBadgeCode(poly.line, lang)
                if (code.isBlank()) continue
                val endpoints = listOf(
                    sts.first() to sts[1],
                    sts.last() to sts[sts.lastIndex - 1],
                )
                for ((term, neighbor) in endpoints) {
                    val tx = term.x ?: continue
                    val ty = term.y ?: continue
                    val nx = neighbor.x ?: continue
                    val ny = neighbor.y ?: continue
                    val dedupeKey = "${term.name}|$code|${poly.rawColorHex.lowercase()}"
                    if (!seen.add(dedupeKey)) continue
                    val dx = (tx - nx).toFloat()
                    val dy = (ty - ny).toFloat()
                    val len = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                    val ux = if (len > 0.01f) dx / len else 1f
                    val uy = if (len > 0.01f) dy / len else 0f
                    add(
                        TerminusBadge(
                            lineId = poly.line.id,
                            stationRawName = term.name,
                            x = tx.toFloat(),
                            y = ty.toFloat(),
                            outX = ux,
                            outY = uy,
                            code = code,
                            color = poly.color,
                        ),
                    )
                }
            }
        }
    }

    val routeSlices = remember(network, ride, cvMode) {
        ride?.segments.orEmpty().mapNotNull { seg ->
            val line = network.lines.firstOrNull { it.id == seg.lineId } ?: return@mapNotNull null
            val pts = simplifyMetroPolyline(metroSegmentPoints(line, seg.path))
            if (pts.size < 2) null else accessibleTransitColor(parseHex(line.color), cvMode) to pts
        }
    }

    // Collision-free typography layout cache keyed by (text, fontSpTenths, tier)
    val elderBoost = Ink.effectiveScale.coerceIn(1f, 1.38f)
    val layoutCache = remember(network, lang, elderBoost, boldBoost, density.density) {
        HashMap<Triple<String, Int, Int>, TextLayoutResult>()
    }
    val badgeLayoutCache = remember(network, lang, elderBoost, density.density) {
        HashMap<Pair<String, Boolean>, TextLayoutResult>()
    }

    fun safeFrame(vw: Float, vh: Float): SafeMapFrame {
        val usableW = (vw - safeSidePx * 2f).coerceAtLeast(120f)
        val usableH = (vh - safeTopPx - safeBottomPx).coerceAtLeast(120f)
        val fit = uniformFit(usableW, usableH, bounds.width, bounds.height)
        val baseOx = safeSidePx + (usableW - bounds.width * fit) / 2f
        val baseOy = safeTopPx + (usableH - bounds.height * fit) / 2f
        return SafeMapFrame(fit, baseOx, baseOy)
    }

    fun worldAtScreen(point: Offset, vw: Float, vh: Float, s: Float, p: Offset): Offset {
        val f = safeFrame(vw, vh)
        val eff = (f.fit * s).coerceAtLeast(0.0001f)
        return Offset(
            bounds.minX + (point.x - (f.baseOx + p.x)) / eff,
            bounds.minY + (point.y - (f.baseOy + p.y)) / eff,
        )
    }

    fun clampVectorPan(candidate: Offset, vw: Float, vh: Float, nextScale: Float): Offset {
        if (vw <= 0f || vh <= 0f) return Offset.Zero
        val f = safeFrame(vw, vh)
        val scaledW = bounds.width * f.fit * nextScale
        val scaledH = bounds.height * f.fit * nextScale
        val usableW = (vw - safeSidePx * 2f).coerceAtLeast(120f)
        val usableH = (vh - safeTopPx - safeBottomPx).coerceAtLeast(120f)
        val marginX = vw * 0.28f
        val marginY = vh * 0.28f
        val cx = if (scaledW <= usableW) {
            (usableW - scaledW) / 2f + safeSidePx - f.baseOx
        } else {
            candidate.x.coerceIn(vw - safeSidePx - scaledW - marginX - f.baseOx, safeSidePx + marginX - f.baseOx)
        }
        val cy = if (scaledH <= usableH) {
            (usableH - scaledH) / 2f + safeTopPx - f.baseOy
        } else {
            candidate.y.coerceIn(vh - safeBottomPx - scaledH - marginY - f.baseOy, safeTopPx + marginY - f.baseOy)
        }
        return Offset(cx, cy)
    }

    fun zoomAround(targetScale: Float, pivot: Offset) {
        val vw = viewport.width.toFloat()
        val vh = viewport.height.toFloat()
        val clamped = targetScale.coerceIn(1f, 9f)
        if (vw <= 0f || vh <= 0f) {
            scale = clamped
            if (clamped == 1f) pan = Offset.Zero
            return
        }
        val f = safeFrame(vw, vh)
        val before = worldAtScreen(pivot, vw, vh, scale, pan)
        scale = clamped
        val after = worldAtScreen(pivot, vw, vh, scale, pan)
        pan = clampVectorPan(pan + Offset((after.x - before.x) * f.fit * scale, (after.y - before.y) * f.fit * scale), vw, vh, scale)
    }

    Box(modifier.onSizeChanged { viewport = it }) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(network, bounds, uniqueStations, linePolys, safeTopPx, safeBottomPx, safeSidePx) {
                awaitEachGesture {
                    val slop = viewConfiguration.touchSlop
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var moved = false
                    var pinch = false
                    var previous = down.position
                    var lastPos = down.position
                    var span = 0f
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) {
                            event.changes.firstOrNull()?.let { lastPos = it.position }
                            break
                        }
                        val vw = size.width.toFloat()
                        val vh = size.height.toFloat()
                        val f = safeFrame(vw, vh)
                        if (pressed.size >= 2) {
                            pinch = true
                            val now = (pressed[0].position - pressed[1].position).getDistance()
                            if (span > 8f && now > 8f) {
                                val factor = (span / now).coerceIn(0.5f, 2f)
                                val mid = Offset(
                                    (pressed[0].position.x + pressed[1].position.x) / 2f,
                                    (pressed[0].position.y + pressed[1].position.y) / 2f,
                                )
                                val before = worldAtScreen(mid, vw, vh, scale, pan)
                                scale = (scale * (1f / factor)).coerceIn(1f, 9f)
                                val after = worldAtScreen(mid, vw, vh, scale, pan)
                                pan = clampVectorPan(
                                    pan + Offset((after.x - before.x) * f.fit * scale, (after.y - before.y) * f.fit * scale),
                                    vw, vh, scale,
                                )
                            }
                            span = now
                        } else {
                            val point = pressed[0].position
                            lastPos = point
                            val delta = point - previous
                            if ((point - down.position).getDistance() > slop) moved = true
                            if (moved && !pinch) {
                                pan = clampVectorPan(pan + delta, vw, vh, scale)
                            }
                            previous = point
                            span = 0f
                        }
                        event.changes.forEach { it.consume() }
                    }
                    if (!moved && !pinch) {
                        val vw = size.width.toFloat()
                        val vh = size.height.toFloat()
                        val f = safeFrame(vw, vh)
                        val eff = (f.fit * scale).coerceAtLeast(0.0001f)
                        val at = worldAtScreen(lastPos, vw, vh, scale, pan)
                        val stRadius = hitStationPx / eff
                        val hitSt = uniqueStations.minByOrNull { hypot((it.x - at.x).toDouble(), (it.y - at.y).toDouble()) }
                        val hitStDist = hitSt?.let { hypot((it.x - at.x).toDouble(), (it.y - at.y).toDouble()) } ?: Double.MAX_VALUE
                        if (hitSt != null && hitStDist <= stRadius) {
                            tapFeedback = Offset(hitSt.x, hitSt.y)
                            onStationNow(hitSt.rawName)
                        } else if (!planningNow) {
                            val lnRadius = hitLinePx / eff
                            var best = Double.MAX_VALUE
                            var chosenLine: String? = null
                            for (poly in linePolys) {
                                val pts = poly.pts
                                for (i in 0 until pts.lastIndex) {
                                    val d = vectorSegmentDist(
                                        at,
                                        pts[i].first.toFloat(),
                                        pts[i].second.toFloat(),
                                        pts[i + 1].first.toFloat(),
                                        pts[i + 1].second.toFloat(),
                                    )
                                    if (d < best) {
                                        best = d
                                        chosenLine = poly.line.id
                                    }
                                }
                            }
                            if (chosenLine != null && best <= lnRadius) {
                                tapFeedback = at
                                onLineNow(chosenLine)
                            } else {
                                onClearNow()
                            }
                        }
                    }
                }
            },
        ) {
            drawRect(ui.mapCanvas)
            val f = safeFrame(size.width, size.height)
            val ox = f.baseOx + pan.x
            val oy = f.baseOy + pan.y
            val eff = f.fit * scale
            fun at(x: Float, y: Float): Offset =
                Offset(ox + (x - bounds.minX) * eff, oy + (y - bounds.minY) * eff)

            // 0. Subtle Swiss/MTR cartographic drafting grid in world space
            val gridWorldStep = 180f
            val gridScreenStep = gridWorldStep * eff
            if (gridScreenStep >= 28f) {
                val gridColor = ui.mapLabel.copy(alpha = if (ui.isDark) 0.045f else 0.032f)
                val gridStroke = 0.75.dp.toPx()
                val startWx = kotlin.math.floor(((0f - ox) / eff + bounds.minX) / gridWorldStep) * gridWorldStep
                val endWx = ((size.width - ox) / eff + bounds.minX) + gridWorldStep
                var gx = startWx
                while (gx <= endWx) {
                    val sx = ox + (gx - bounds.minX) * eff
                    if (sx in -2f..(size.width + 2f)) {
                        drawLine(gridColor, Offset(sx, 0f), Offset(sx, size.height), strokeWidth = gridStroke)
                    }
                    gx += gridWorldStep
                }
                val startWy = kotlin.math.floor(((0f - oy) / eff + bounds.minY) / gridWorldStep) * gridWorldStep
                val endWy = ((size.height - oy) / eff + bounds.minY) + gridWorldStep
                var gy = startWy
                while (gy <= endWy) {
                    val sy = oy + (gy - bounds.minY) * eff
                    if (sy in -2f..(size.height + 2f)) {
                        drawLine(gridColor, Offset(0f, sy), Offset(size.width, sy), strokeWidth = gridStroke)
                    }
                    gy += gridWorldStep
                }
            }

            // Proportional parallel-safe ribbon width: keeps a crisp daylight channel between
            // parallel corridors (~14-20 world units apart) at every zoom level.
            val worldRibbonPx = (7.2f * eff).coerceIn(2.15.dp.toPx(), 6.2.dp.toPx())
            val dimStrokePx = (worldRibbonPx * 0.66f).coerceIn(1.7.dp.toPx(), 4.0.dp.toPx())
            val focusStrokePx = (worldRibbonPx * 1.42f).coerceIn(4.4.dp.toPx(), 9.0.dp.toPx())
            val bridgeCasingPx = (worldRibbonPx * 0.44f).coerceIn(1.2.dp.toPx(), 2.8.dp.toPx())
            val focusCasingPx = (focusStrokePx * 0.46f).coerceIn(2.6.dp.toPx(), 4.4.dp.toPx())
            val filletPx = (worldRibbonPx * 2.55f).coerceIn(5.dp.toPx(), 18.dp.toPx())

            val hasRoute = planning && routeSlices.isNotEmpty()
            val hasLineFocus = !planning && emphasisLineId != null

            // 1. Base network lines with smooth tangent arc fillets + subtle overpass bridge casings
            for (poly in linePolys) {
                if (hasLineFocus && poly.line.id == emphasisLineId) continue
                val dimmed = hasRoute || hasLineFocus
                val color = poly.color.copy(alpha = if (dimmed) 0.18f else 0.96f)
                val sw = if (dimmed) dimStrokePx else worldRibbonPx
                val path = buildFilletedCanvasPath(poly.pts, ox, oy, bounds.minX, bounds.minY, eff, filletPx)
                if (!dimmed) {
                    drawPath(
                        path = path,
                        color = ui.mapCanvas,
                        style = Stroke(width = sw + bridgeCasingPx, cap = StrokeCap.Butt, join = StrokeJoin.Round),
                    )
                }
                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }

            // 2. Focused single line on top with elevated international overpass casing
            if (hasLineFocus) {
                val target = linePolys.firstOrNull { it.line.id == emphasisLineId }
                if (target != null) {
                    val path = buildFilletedCanvasPath(target.pts, ox, oy, bounds.minX, bounds.minY, eff, filletPx * 1.15f)
                    drawPath(
                        path = path,
                        color = ui.mapHalo.copy(alpha = 0.94f),
                        style = Stroke(width = focusStrokePx + focusCasingPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                    drawPath(
                        path = path,
                        color = target.color,
                        style = Stroke(width = focusStrokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }

            // 3. Exact planned transfer route segments on top with filleted smooth corners
            if (hasRoute) {
                for ((segColor, segPts) in routeSlices) {
                    val path = buildFilletedCanvasPath(segPts, ox, oy, bounds.minX, bounds.minY, eff, filletPx * 1.15f)
                    drawPath(
                        path = path,
                        color = ui.mapHalo.copy(alpha = 0.95f),
                        style = Stroke(width = focusStrokePx + focusCasingPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                    drawPath(
                        path = path,
                        color = segColor,
                        style = Stroke(width = focusStrokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }

            // 4. International Station Symbols (Ringed Stops, MTR/Tube Interchange Capsules & Concentric Hubs)
            val routeStations = if (hasRoute) {
                ride?.segments.orEmpty().flatMap { it.path }.toHashSet()
            } else emptySet()
            val focusLineStations = if (hasLineFocus) {
                linePolys.firstOrNull { it.line.id == emphasisLineId }?.line?.stations?.map { it.name }?.toHashSet().orEmpty()
            } else emptySet()

            val regRadiusPx = (worldRibbonPx * 0.68f).coerceIn(2.4.dp.toPx(), 4.9.dp.toPx())
            val xferRadiusPx = (worldRibbonPx * 1.02f).coerceIn(3.9.dp.toPx(), 6.8.dp.toPx())
            val markerRadiusPx = (worldRibbonPx * 1.38f).coerceIn(6.2.dp.toPx(), 9.2.dp.toPx())
            val regStrokePx = (worldRibbonPx * 0.34f).coerceIn(1.35.dp.toPx(), 2.2.dp.toPx())
            val xferStrokePx = (worldRibbonPx * 0.44f).coerceIn(1.85.dp.toPx(), 2.8.dp.toPx())
            val markerStrokePx = 2.4.dp.toPx()

            val dotObstacles = ArrayList<Triple<Float, Float, Float>>(uniqueStations.size)
            val labelRequests = ArrayList<MetroLabelRequest>(uniqueStations.size)
            val reservedBoxes = ArrayList<MetroLabelBox>(terminusBadges.size)

            // 4-Tier Cartographic Transit Typography (Barlow Semi Condensed + CJK fallback)
            val zoomTextDelta = (scale - 1f).coerceIn(0f, 3.2f)
            val specialSp = ((11.8f + zoomTextDelta * 0.85f) * elderBoost).coerceIn(11.8f, 16.5f)
            val termSp = ((11.0f + zoomTextDelta * 0.80f) * elderBoost).coerceIn(11.0f, 15.6f)
            val xferSp = ((10.4f + zoomTextDelta * 0.78f) * elderBoost).coerceIn(10.4f, 15.0f)
            val regSp = ((9.2f + zoomTextDelta * 0.70f) * elderBoost).coerceIn(9.2f, 13.6f)
            val subSp = ((7.8f + zoomTextDelta * 0.42f) * elderBoost).coerceIn(7.8f, 10.2f)

            val showBilingualSub = scale >= 2.15f
            val subGapPx = 1.dp.toPx()

            fun tierFillColor(tier: Int): Color = when (tier) {
                0, 1, 2 -> ui.mapLabel
                3 -> ui.mapLabel.copy(alpha = if (Ink.highContrast) 1f else 0.90f)
                else -> ui.mapLabel.copy(alpha = if (Ink.highContrast) 0.92f else 0.68f)
            }

            fun tierHaloPx(tier: Int): Float = when (tier) {
                0, 1 -> 2.4.dp.toPx()
                2 -> 2.1.dp.toPx()
                3 -> 1.8.dp.toPx()
                else -> 1.5.dp.toPx()
            }

            fun measuredTierLayout(text: String, tier: Int, spFloat: Float): TextLayoutResult {
                val bucket = (spFloat * 10f).toInt()
                val key = Triple(text, bucket, tier)
                return layoutCache.getOrPut(key) {
                    val baseWeight = when (tier) {
                        0, 1 -> FontWeight.Bold
                        2 -> FontWeight.SemiBold
                        3 -> FontWeight.Normal
                        else -> FontWeight.Normal // tier 4 = bilingual subtitle
                    }
                    val resolvedWeight = if (boldBoost) {
                        when (baseWeight) {
                            FontWeight.Normal -> FontWeight.Medium
                            FontWeight.Medium -> FontWeight.SemiBold
                            else -> FontWeight.Bold
                        }
                    } else baseWeight
                    val tracking = when (tier) {
                        0, 1 -> (-0.12).sp
                        2 -> 0.0.sp
                        3 -> 0.04.sp
                        else -> 0.12.sp
                    }
                    measurer.measure(
                        text = text,
                        style = TextStyle(
                            color = ui.mapLabel,
                            fontSize = (bucket / 10f).sp,
                            fontWeight = resolvedWeight,
                            fontFamily = MetroTransitFont,
                            letterSpacing = tracking,
                            fontFeatureSettings = "tnum",
                            drawStyle = Fill,
                        ),
                    )
                }
            }

            val badgeSp = ((8.6f + zoomTextDelta * 0.48f) * elderBoost).coerceIn(8.6f, 11.4f)
            fun measuredBadgeText(code: String, darkInk: Boolean): TextLayoutResult {
                return badgeLayoutCache.getOrPut(code to darkInk) {
                    measurer.measure(
                        text = code,
                        style = TextStyle(
                            color = if (darkInk) Color(0xFF181B22) else Color.White,
                            fontSize = badgeSp.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = MetroTransitFont,
                            letterSpacing = (-0.2).sp,
                            fontFeatureSettings = "tnum",
                            drawStyle = Fill,
                        ),
                    )
                }
            }

            for (st in uniqueStations) {
                val isStart = planning && st.rawName == start
                val isEnd = planning && st.rawName == end
                val isPicked = !planning && st.rawName == pickedStation
                val isSpecial = isStart || isEnd || isPicked
                val onActivePath = (hasRoute && st.rawName in routeStations) || (hasLineFocus && st.rawName in focusLineStations)
                val dimmed = (hasRoute || hasLineFocus) && !isSpecial && !onActivePath

                val radius = when {
                    isSpecial -> markerRadiusPx
                    st.transfer -> xferRadiusPx
                    onActivePath -> regRadiusPx * 1.18f
                    else -> regRadiusPx
                }
                val center = at(st.x, st.y)
                val alpha = if (dimmed) 0.22f else 1f
                if (center.x > -48f && center.x < size.width + 48f && center.y > -48f && center.y < size.height + 48f) {
                    dotObstacles.add(Triple(center.x, center.y, radius))
                }

                when {
                    isStart -> {
                        drawCircle(startColor.copy(alpha = 0.22f), radius + 4.dp.toPx(), center)
                        drawCircle(startColor, radius, center)
                        drawCircle(Color.White, radius, center, style = Stroke(markerStrokePx))
                        drawCircle(Color.White, radius * 0.34f, center)
                    }
                    isEnd -> {
                        drawCircle(endColor.copy(alpha = 0.22f), radius + 4.dp.toPx(), center)
                        drawCircle(endColor, radius, center)
                        drawCircle(Color.White, radius, center, style = Stroke(markerStrokePx))
                        drawCircle(Color.White, radius * 0.34f, center)
                    }
                    isPicked -> {
                        drawCircle(ui.accent.copy(alpha = 0.22f), radius + 4.dp.toPx(), center)
                        drawCircle(ui.accent, radius, center)
                        drawCircle(Color.White, radius, center, style = Stroke(markerStrokePx))
                        drawCircle(Color.White, radius * 0.34f, center)
                    }
                    st.transfer && st.capsule != null && !dimmed -> {
                        // Authentic MTR / London Tube elongated interchange capsule spanning parallel corridors
                        val p1 = at(st.capsule.x1, st.capsule.y1)
                        val p2 = at(st.capsule.x2, st.capsule.y2)
                        val capOuterW = (xferRadiusPx * 2.05f).coerceIn(8.5.dp.toPx(), 14.5.dp.toPx())
                        val capInnerW = (capOuterW - xferStrokePx * 2f).coerceAtLeast(3.dp.toPx())
                        drawLine(ui.mapCanvas, p1, p2, strokeWidth = capOuterW + 2.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(ui.stationStroke, p1, p2, strokeWidth = capOuterW, cap = StrokeCap.Round)
                        drawLine(ui.stationFill, p1, p2, strokeWidth = capInnerW, cap = StrokeCap.Round)
                        // Register both ends of the capsule as obstacles for labels
                        dotObstacles.add(Triple(p1.x, p1.y, capOuterW * 0.55f))
                        dotObstacles.add(Triple(p2.x, p2.y, capOuterW * 0.55f))
                    }
                    st.transfer -> {
                        // Iconic concentric international interchange hub
                        if (!dimmed) {
                            drawCircle(ui.mapCanvas, radius + 1.4.dp.toPx(), center)
                        }
                        drawCircle(ui.stationFill.copy(alpha = alpha), radius, center)
                        drawCircle(ui.stationStroke.copy(alpha = alpha), radius, center, style = Stroke(xferStrokePx))
                        drawCircle(ui.stationStroke.copy(alpha = alpha * 0.85f), radius * 0.28f, center)
                    }
                    else -> {
                        val ringCol = if (onActivePath || !dimmed) st.primaryColor.copy(alpha = alpha) else ui.stationStroke.copy(alpha = alpha)
                        drawCircle(ui.stationFill.copy(alpha = alpha), radius, center)
                        drawCircle(ringCol, radius, center, style = Stroke(regStrokePx))
                    }
                }

                // Collect visible candidates inside viewport for collision-free label placement
                if (center.x < -80f || center.x > size.width + 80f || center.y < -80f || center.y > size.height + 80f) continue
                val priority = when {
                    isSpecial -> 0
                    onActivePath -> 1
                    st.terminus -> 2
                    st.transfer -> 3
                    else -> 4
                }
                if (dimmed && priority > 1) continue
                val tier = when {
                    isSpecial -> 0
                    st.terminus -> 1
                    st.transfer || onActivePath -> 2
                    else -> 3
                }
                val tierSp = when (tier) {
                    0 -> specialSp
                    1 -> termSp
                    2 -> xferSp
                    else -> regSp
                }
                val fillLayout = measuredTierLayout(st.label, tier, tierSp)
                val includeSub = showBilingualSub && tier <= 2 && st.secondaryLabel.isNotEmpty()
                val subLayout = if (includeSub) measuredTierLayout(st.secondaryLabel, 4, subSp) else null
                val boxW = maxOf(fillLayout.size.width, subLayout?.size?.width ?: 0).toFloat()
                val boxH = fillLayout.size.height.toFloat() + if (subLayout != null) (subGapPx + subLayout.size.height) else 0f
                val extraDotR = if (st.capsule != null && !dimmed) (st.capsule.span * eff * 0.5f).coerceAtMost(12.dp.toPx()) else 0f
                labelRequests.add(
                    MetroLabelRequest(
                        id = st.rawName,
                        cx = center.x,
                        cy = center.y,
                        dotRadius = radius + extraDotR,
                        width = boxW,
                        height = boxH,
                        priority = priority,
                        trackDirs = st.trackDirs,
                    ),
                )
            }

            // 5. International Terminus Line Badges (placed cleanly outward from line ends)
            val safeL = 8.dp.toPx()
            val safeR = (size.width - 8.dp.toPx()).coerceAtLeast(safeL + 24f)
            val safeT = (safeTopPx - 6.dp.toPx()).coerceAtLeast(4.dp.toPx())
            val safeB = (size.height - (if (bottomHintClearance > 0.dp) bottomHintClearance.toPx() + 8.dp.toPx() else 12.dp.toPx())).coerceAtLeast(safeT + 24f)

            val badgePadX = 5.5.dp.toPx()
            val badgePadY = 2.dp.toPx()
            val badgeGapPx = 6.dp.toPx()
            val badgeCorner = CornerRadius(5.dp.toPx(), 5.dp.toPx())
            for (badge in terminusBadges) {
                val dimmed = (hasRoute && badge.stationRawName !in routeStations) ||
                    (hasLineFocus && badge.lineId != emphasisLineId)
                if (dimmed) continue
                val center = at(badge.x, badge.y)
                if (center.x < safeL - 20f || center.x > safeR + 20f || center.y < safeT - 20f || center.y > safeB + 20f) continue
                val useDarkInk = badge.color.luminance() > 0.48f
                val txtLayout = measuredBadgeText(badge.code, useDarkInk)
                val bw = (txtLayout.size.width + badgePadX * 2f).coerceAtLeast(18.dp.toPx())
                val bh = (txtLayout.size.height + badgePadY * 2f).coerceAtLeast(15.dp.toPx())
                val bx = center.x + badge.outX * (xferRadiusPx + badgeGapPx + bw * 0.5f) - bw * 0.5f
                val by = center.y + badge.outY * (xferRadiusPx + badgeGapPx + bh * 0.5f) - bh * 0.5f
                val box = MetroLabelBox(bx, by, bx + bw, by + bh)
                if (box.left < safeL || box.right > safeR || box.top < safeT || box.bottom > safeB) continue
                if (reservedBoxes.any { box.intersects(it, 2.dp.toPx(), 2.dp.toPx()) }) continue
                reservedBoxes.add(box)
                // Crisp outer canvas halo + solid official line badge
                drawRoundRect(
                    color = ui.mapCanvas,
                    topLeft = Offset(bx - 1.5.dp.toPx(), by - 1.5.dp.toPx()),
                    size = Size(bw + 3.dp.toPx(), bh + 3.dp.toPx()),
                    cornerRadius = CornerRadius(6.5.dp.toPx(), 6.5.dp.toPx()),
                )
                drawRoundRect(
                    color = badge.color,
                    topLeft = Offset(bx, by),
                    size = Size(bw, bh),
                    cornerRadius = badgeCorner,
                )
                drawText(
                    textLayoutResult = txtLayout,
                    topLeft = Offset(
                        bx + (bw - txtLayout.size.width) / 2f,
                        by + (bh - txtLayout.size.height) / 2f,
                    ),
                    drawStyle = Fill,
                )
            }

            // 6. Collision-free 8-direction transit label placement inside safe bounds
            val stationById = uniqueStations.associateBy { it.rawName }
            val placements = placeMetroLabels(
                requests = labelRequests,
                safeLeft = safeL,
                safeTop = safeT,
                safeRight = safeR,
                safeBottom = safeB,
                gapPx = 4.5.dp.toPx(),
                padX = 3.5.dp.toPx(),
                padY = 2.dp.toPx(),
                dotObstacles = dotObstacles,
                reservedBoxes = reservedBoxes,
            )
            for (pl in placements) {
                val st = stationById[pl.id] ?: continue
                val isSpecial = (planning && (st.rawName == start || st.rawName == end)) ||
                    (!planning && st.rawName == pickedStation)
                val onActivePath = (hasRoute && st.rawName in routeStations) || (hasLineFocus && st.rawName in focusLineStations)
                val tier = when {
                    isSpecial -> 0
                    st.terminus -> 1
                    st.transfer || onActivePath -> 2
                    else -> 3
                }
                val tierSp = when (tier) {
                    0 -> specialSp
                    1 -> termSp
                    2 -> xferSp
                    else -> regSp
                }
                val layout = measuredTierLayout(st.label, tier, tierSp)
                val topLeft = Offset(pl.left, pl.top)
                // Always pass explicit Stroke for halo and explicit Fill for foreground so Compose's
                // AndroidTextPaint resets Paint.Style.STROKE back to Paint.Style.FILL cleanly.
                drawText(
                    textLayoutResult = layout,
                    color = ui.mapHalo,
                    topLeft = topLeft,
                    drawStyle = Stroke(width = tierHaloPx(tier), join = StrokeJoin.Round, miter = 2f),
                )
                drawText(
                    textLayoutResult = layout,
                    color = tierFillColor(tier),
                    topLeft = topLeft,
                    drawStyle = Fill,
                )

                if (showBilingualSub && tier <= 2 && st.secondaryLabel.isNotEmpty()) {
                    val subLayout = measuredTierLayout(st.secondaryLabel, 4, subSp)
                    val subTop = Offset(pl.left, pl.top + layout.size.height + subGapPx)
                    drawText(
                        textLayoutResult = subLayout,
                        color = ui.mapHalo,
                        topLeft = subTop,
                        drawStyle = Stroke(width = tierHaloPx(4), join = StrokeJoin.Round, miter = 2f),
                    )
                    drawText(
                        textLayoutResult = subLayout,
                        color = tierFillColor(4),
                        topLeft = subTop,
                        drawStyle = Fill,
                    )
                }
            }

            // 7. Direction arrow pills on picked station (Barlow Semi Condensed transit signage style)
            if (!planning && pickedStation != null) {
                val arrowLabelStyle = TextStyle(
                    color = ui.mapLabel,
                    fontSize = (10.5f * elderBoost).coerceIn(10.5f, 13.5f).sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = MetroTransitFont,
                    letterSpacing = (-0.1).sp,
                )
                val arrowStartPx = markerRadiusPx + 5.dp.toPx()
                val arrowMinPx = 24.dp.toPx()
                val arrowMaxPx = 44.dp.toPx()
                val arrowHeadPx = 7.5.dp.toPx()
                val arrowStrokePx = 3.dp.toPx()
                val pillPadX = 7.dp.toPx()
                val pillPadY = 3.dp.toPx()
                val pillBorderPx = 1.25.dp.toPx()
                val pillCorner = CornerRadius(999f, 999f)

                for (poly in linePolys) {
                    val line = poly.line
                    if (emphasisLineId != null && line.id != emphasisLineId) continue
                    val idx = line.stations.indexOfFirst { it.name == pickedStation }
                    if (idx < 0) continue
                    val st = line.stations[idx]
                    val sx = st.x?.toFloat() ?: continue
                    val sy = st.y?.toFloat() ?: continue
                    val lColor = poly.color
                    val startTerm = line.stations.first()
                    val endTerm = line.stations.last()
                    val pFrom = at(sx, sy)

                    fun drawDirArrow(neighbor: MetroStation, termName: String, side: Float) {
                        val nx = neighbor.x?.toFloat() ?: return
                        val ny = neighbor.y?.toFloat() ?: return
                        val pTo = at(nx, ny)
                        val dx = pTo.x - pFrom.x
                        val dy = pTo.y - pFrom.y
                        val len = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
                        val ux = dx / len
                        val uy = dy / len
                        val px = -uy
                        val py = ux
                        val arrowLen = (len * 0.42f).coerceIn(arrowMinPx, arrowMaxPx)
                        val offsetSide = 3.dp.toPx() * side
                        val a1 = Offset(pFrom.x + ux * arrowStartPx + px * offsetSide, pFrom.y + uy * arrowStartPx + py * offsetSide)
                        val a2 = Offset(pFrom.x + ux * (arrowStartPx + arrowLen) + px * offsetSide, pFrom.y + uy * (arrowStartPx + arrowLen) + py * offsetSide)
                        drawLine(ui.mapHalo, a1, a2, strokeWidth = arrowStrokePx + 3.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(lColor, a1, a2, strokeWidth = arrowStrokePx, cap = StrokeCap.Round)
                        val left = Offset(a2.x - ux * arrowHeadPx - uy * arrowHeadPx * 0.62f, a2.y - uy * arrowHeadPx + ux * arrowHeadPx * 0.62f)
                        val right = Offset(a2.x - ux * arrowHeadPx + uy * arrowHeadPx * 0.62f, a2.y - uy * arrowHeadPx - ux * arrowHeadPx * 0.62f)
                        val tri = Path().apply {
                            moveTo(a2.x, a2.y)
                            lineTo(left.x, left.y)
                            lineTo(right.x, right.y)
                            close()
                        }
                        drawPath(tri, lColor)

                        val caption = if (towardsWord.isNotEmpty()) "$towardsWord $termName" else termName
                        val layout = measurer.measure(caption, arrowLabelStyle)
                        val pw = layout.size.width + pillPadX * 2f
                        val ph = layout.size.height + pillPadY * 2f
                        val cx = a2.x + ux * (pw * 0.45f + 6.dp.toPx()) + px * (10.dp.toPx() * side)
                        val cy = a2.y + uy * (ph * 0.55f + 4.dp.toPx()) + py * (10.dp.toPx() * side)
                        val rx = (cx - pw / 2f).coerceIn(8.dp.toPx(), (size.width - pw - 8.dp.toPx()).coerceAtLeast(8.dp.toPx()))
                        val ry = (cy - ph / 2f).coerceIn(safeTopPx, (size.height - ph - 8.dp.toPx()).coerceAtLeast(safeTopPx))
                        drawRoundRect(ui.mapCanvas.copy(alpha = 0.96f), Offset(rx, ry), Size(pw, ph), pillCorner)
                        drawRoundRect(lColor.copy(alpha = 0.88f), Offset(rx, ry), Size(pw, ph), pillCorner, style = Stroke(pillBorderPx))
                        drawText(layout, topLeft = Offset(rx + pillPadX, ry + pillPadY), drawStyle = Fill)
                    }

                    if (idx > 0) drawDirArrow(line.stations[idx - 1], startTerm.names.pick(lang), -1f)
                    if (idx < line.stations.lastIndex) drawDirArrow(line.stations[idx + 1], endTerm.names.pick(lang), 1f)
                }
            }

            // 8. Subtle tap ripple
            tapFeedback?.let { hit ->
                val center = at(hit.x, hit.y)
                val t = ripple.value.coerceIn(0f, 1f)
                val fade = (1f - t).coerceIn(0f, 1f)
                drawCircle(ui.accent.copy(alpha = 0.20f * fade), radius = (10.dp.toPx() + 24.dp.toPx() * t), center = center)
                drawCircle(ui.accent.copy(alpha = 0.82f * fade), radius = (7.dp.toPx() + 16.dp.toPx() * t), center = center, style = Stroke(width = 1.8.dp.toPx()))
            }
        }

        // Compact icon-only floating zoom controls (zero collision with banners or stations)
        val orbSize = if (Ink.isElder || Ink.largeTouch) 48.dp else 42.dp
        Column(
            Modifier.align(Alignment.TopEnd).padding(top = topControlsPadding, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.End,
        ) {
            if (useSpatialControls) {
                SpatialOrbButton(Glyphs.zoomIn, stringResource(R.string.cd_zoom_in), size = orbSize, iconSize = 18.dp) {
                    zoomAround(scale * 1.35f, Offset(viewport.width / 2f, viewport.height / 2f))
                }
                SpatialOrbButton(Glyphs.zoomOut, stringResource(R.string.cd_zoom_out), size = orbSize, iconSize = 18.dp) {
                    zoomAround(scale / 1.35f, Offset(viewport.width / 2f, viewport.height / 2f))
                }
                if (scale > 1.01f || pan != Offset.Zero) {
                    SpatialOrbButton(Glyphs.center, stringResource(R.string.cd_center), size = orbSize, iconSize = 18.dp) {
                        scale = 1f
                        pan = Offset.Zero
                    }
                }
            } else {
                InkButton(Glyphs.zoomIn, stringResource(R.string.cd_zoom_in), label = "") {
                    zoomAround(scale * 1.35f, Offset(viewport.width / 2f, viewport.height / 2f))
                }
                InkButton(Glyphs.zoomOut, stringResource(R.string.cd_zoom_out), label = "") {
                    zoomAround(scale / 1.35f, Offset(viewport.width / 2f, viewport.height / 2f))
                }
                if (scale > 1.01f || pan != Offset.Zero) {
                    InkButton(Glyphs.center, stringResource(R.string.cd_center), label = "") {
                        scale = 1f
                        pan = Offset.Zero
                    }
                }
            }
        }
        MapGestureHints(
            Modifier
                .align(Alignment.BottomStart)
                .padding(bottom = bottomHintClearance)
                .then(if (ui.isGlass || ui.isSpatial) Modifier.navigationBarsPadding() else Modifier),
        )
    }
}

/**
 * Builds a Compose [Path] with smooth tangent quadratic arc fillets at every corner bend,
 * conforming to international Beck / Hong Kong MTR / London Underground schematic curve norms.
 */
private fun buildFilletedCanvasPath(
    pts: List<Pair<Double, Double>>,
    ox: Float,
    oy: Float,
    minX: Float,
    minY: Float,
    eff: Float,
    filletRadiusPx: Float,
): Path {
    val path = Path()
    if (pts.size < 2) return path
    fun sx(x: Double): Float = ox + (x.toFloat() - minX) * eff
    fun sy(y: Double): Float = oy + (y.toFloat() - minY) * eff

    path.moveTo(sx(pts[0].first), sy(pts[0].second))
    for (i in 1 until pts.lastIndex) {
        val px = sx(pts[i - 1].first)
        val py = sy(pts[i - 1].second)
        val cx = sx(pts[i].first)
        val cy = sy(pts[i].second)
        val nx = sx(pts[i + 1].first)
        val ny = sy(pts[i + 1].second)
        val v1x = px - cx
        val v1y = py - cy
        val v2x = nx - cx
        val v2y = ny - cy
        val l1 = hypot(v1x.toDouble(), v1y.toDouble()).toFloat()
        val l2 = hypot(v2x.toDouble(), v2y.toDouble()).toFloat()
        if (l1 > 1.5f && l2 > 1.5f) {
            val dot = (v1x * v2x + v1y * v2y) / (l1 * l2)
            if (dot > -0.995f && dot < 0.985f) {
                val r = minOf(filletRadiusPx, l1 * 0.42f, l2 * 0.42f)
                val inX = cx + (v1x / l1) * r
                val inY = cy + (v1y / l1) * r
                val outX = cx + (v2x / l2) * r
                val outY = cy + (v2y / l2) * r
                path.lineTo(inX, inY)
                path.quadraticTo(cx, cy, outX, outY)
                continue
            }
        }
        path.lineTo(cx, cy)
    }
    val last = pts.last()
    path.lineTo(sx(last.first), sy(last.second))
    return path
}

private data class SafeMapFrame(val fit: Float, val baseOx: Float, val baseOy: Float)

private data class VectorLabel(
    val rawName: String,
    val x: Float,
    val y: Float,
    val transfer: Boolean,
    val terminus: Boolean,
    val primaryColor: Color,
    val trackDirs: List<Pair<Float, Float>>,
    val label: String,
    val secondaryLabel: String,
    val capsule: InterchangeCapsule?,
)

private data class VectorLinePoly(
    val line: MetroLine,
    val rawColorHex: String,
    val color: Color,
    val pts: List<Pair<Double, Double>>,
)

private data class TerminusBadge(
    val lineId: String,
    val stationRawName: String,
    val x: Float,
    val y: Float,
    val outX: Float,
    val outY: Float,
    val code: String,
    val color: Color,
)

private fun vectorSegmentDist(point: Offset, x1: Float, y1: Float, x2: Float, y2: Float): Double {
    val dx = x2 - x1
    val dy = y2 - y1
    val len = dx * dx + dy * dy
    if (len <= 0.001f) return hypot((point.x - x1).toDouble(), (point.y - y1).toDouble())
    val t = (((point.x - x1) * dx + (point.y - y1) * dy) / len).coerceIn(0f, 1f)
    val px = x1 + dx * t
    val py = y1 + dy * t
    return hypot((point.x - px).toDouble(), (point.y - py).toDouble())
}

private fun parseHex(raw: String): Color {
    val hex = raw.trim().removePrefix("#")
    val body = when (hex.length) {
        3 -> hex.map { "$it$it" }.joinToString("")
        6 -> hex
        8 -> hex
        else -> return Color(0xFF5B7CFA)
    }
    val value = body.toLongOrNull(16) ?: return Color(0xFF5B7CFA)
    return if (body.length == 8) Color(value) else Color(0xFF000000 or value)
}

@Composable
internal fun PosterArt(image: ImageBitmap, modifier: Modifier) {
    var scale by remember(image) { mutableFloatStateOf(1f) }
    var pan by remember(image) { mutableStateOf(Offset.Zero) }
    var viewport by remember(image) { mutableStateOf(IntSize.Zero) }

    fun zoomAround(targetScale: Float, pivot: Offset) {
        val vw = viewport.width.toFloat()
        val vh = viewport.height.toFloat()
        val clamped = targetScale.coerceIn(1f, 8f)
        if (vw <= 0f || vh <= 0f) {
            scale = clamped
            if (clamped == 1f) pan = Offset.Zero
            return
        }
        val fit = uniformFit(vw, vh, image.width.toFloat(), image.height.toFloat())
        val before = posterPoint(pivot, vw, vh, image.width, image.height, scale, pan)
        scale = clamped
        val after = posterPoint(pivot, vw, vh, image.width, image.height, scale, pan)
        val shifted = pan + Offset((after.x - before.x) * fit * scale, (after.y - before.y) * fit * scale)
        pan = clampMapPan(shifted, vw, vh, image.width, image.height, scale)
    }

    Box(modifier.onSizeChanged { viewport = it }) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(image) {
                awaitEachGesture {
                    val slop = viewConfiguration.touchSlop
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var moved = false
                    var pinch = false
                    var previous = down.position
                    var span = 0f
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        val vw = size.width.toFloat()
                        val vh = size.height.toFloat()
                        val fit = uniformFit(vw, vh, image.width.toFloat(), image.height.toFloat())
                        if (pressed.size >= 2) {
                            pinch = true
                            val now = (pressed[0].position - pressed[1].position).getDistance()
                            if (span > 8f && now > 8f) {
                                val factor = (span / now).coerceIn(0.5f, 2f)
                                val mid = Offset(
                                    (pressed[0].position.x + pressed[1].position.x) / 2f,
                                    (pressed[0].position.y + pressed[1].position.y) / 2f,
                                )
                                val before = posterPoint(mid, vw, vh, image.width, image.height, scale, pan)
                                scale = (scale * (1f / factor)).coerceIn(1f, 8f)
                                val after = posterPoint(mid, vw, vh, image.width, image.height, scale, pan)
                                pan = clampMapPan(
                                    pan + Offset((after.x - before.x) * fit * scale, (after.y - before.y) * fit * scale),
                                    vw, vh, image.width, image.height, scale,
                                )
                            }
                            span = now
                        } else {
                            val point = pressed[0].position
                            val delta = point - previous
                            if ((point - down.position).getDistance() > slop) moved = true
                            if (moved && !pinch) {
                                pan = clampMapPan(pan + delta, vw, vh, image.width, image.height, scale)
                            }
                            previous = point
                            span = 0f
                        }
                        event.changes.forEach { it.consume() }
                    }
                }
            },
        ) {
            val fit = uniformFit(size.width, size.height, image.width.toFloat(), image.height.toFloat())
            val ox = (size.width - image.width * fit) / 2f + pan.x
            val oy = (size.height - image.height * fit) / 2f + pan.y
            withTransform({
                translate(left = ox, top = oy)
                scale(fit * scale, fit * scale, pivot = Offset.Zero)
            }) {
                drawImage(image)
            }
        }
        Column(
            Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.End,
        ) {
            InkButton(Glyphs.zoomIn, stringResource(R.string.cd_zoom_in), label = "") {
                zoomAround(scale * 1.35f, Offset(viewport.width / 2f, viewport.height / 2f))
            }
            InkButton(Glyphs.zoomOut, stringResource(R.string.cd_zoom_out), label = "") {
                zoomAround(scale / 1.35f, Offset(viewport.width / 2f, viewport.height / 2f))
            }
            if (scale > 1.01f || pan != Offset.Zero) {
                InkButton(Glyphs.center, stringResource(R.string.cd_center), label = "") {
                    scale = 1f
                    pan = Offset.Zero
                }
            }
        }
        MapGestureHints(
            Modifier
                .align(Alignment.BottomStart)
                .then(if (Ink.isLiquidGlass || Ink.uiReorg) Modifier.navigationBarsPadding() else Modifier),
        )
    }
}

private fun posterPoint(point: Offset, viewW: Float, viewH: Float, imgW: Int, imgH: Int, scale: Float, pan: Offset): Offset {
    val fit = uniformFit(viewW, viewH, imgW.toFloat(), imgH.toFloat())
    val ox = (viewW - imgW * fit) / 2f + pan.x
    val oy = (viewH - imgH * fit) / 2f + pan.y
    return Offset((point.x - ox) / (fit * scale), (point.y - oy) / (fit * scale))
}

internal fun decodePoster(bytes: ByteArray): ImageBitmap? {
    if (!isRasterImage(bytes)) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > 3200 || bounds.outHeight / sample > 3200) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
    return bitmap.asImageBitmap()
}

@Composable
private fun MetroLineCodePill(
    code: String,
    color: Color,
    scale: Float,
    modifier: Modifier = Modifier,
) {
    val safeColor = accessibleTransitColor(color)
    val inkColor = if (safeColor.luminance() > 0.48f) Color(0xFF181B22) else Color.White
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier
            .clip(shape)
            .background(safeColor)
            .padding(horizontal = 7.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            code,
            style = TextStyle(
                fontFamily = MetroTransitFont,
                fontWeight = FontWeight.Bold,
                fontSize = (11.5f * scale.coerceAtMost(1.25f)).sp,
                color = inkColor,
                letterSpacing = 0.2.sp,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
        )
    }
}

@Composable
internal fun StationCard(
    network: MetroNetwork,
    lang: String,
    name: String,
    emphasis: String?,
    onLine: (String) -> Unit,
    insideDeck: Boolean = false,
    onInspectLine: ((String) -> Unit)? = null,
    onOpenHkStation: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
) {
    val ui = rememberMetroUiPalette(spatial = insideDeck)
    val scale = Ink.effectiveScale.coerceIn(1f, 1.38f)
    val rows = network.lines.mapNotNull { line ->
        val index = line.stations.indexOfFirst { it.name == name }
        if (index < 0) null else line to index
    }
    val isTransfer = rows.any { (line, idx) -> line.stations[idx].transfer }
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = if (Ink.isElder) 320.dp else 264.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (insideDeck) 16.dp else 20.dp, vertical = 12.dp),
    ) {
        val shown = rows.firstOrNull()?.let { (line, index) -> line.stations[index].names.pick(lang) } ?: name
        Row(verticalAlignment = Alignment.CenterVertically) {
            Glyph(Glyphs.mtr, null, ui.fg, 18.dp)
            Spacer(Modifier.width(8.dp))
            BasicText(
                shown,
                style = TextStyle(
                    fontFamily = MetroTransitFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = (17f * scale).sp,
                    color = ui.fg,
                    letterSpacing = (-0.1).sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (isTransfer) {
                Spacer(Modifier.width(8.dp))
                Row(
                    Modifier
                        .clip(PillShape)
                        .background(ui.accentSoft)
                        .padding(horizontal = 8.dp, vertical = 2.5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Glyph(Glyphs.transfer, null, ui.accent, 11.dp)
                    BasicText(
                        stringResource(R.string.metro_xfer_badge),
                        style = TextStyle(
                            fontFamily = MetroTransitFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (10.5f * scale.coerceAtMost(1.25f)).sp,
                            color = ui.accent,
                        ),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            if (onClose != null) {
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(ui.well)
                        .clickable(remember { MutableInteractionSource() }, null, onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Glyph(Glyphs.close, stringResource(R.string.label_back), ui.fgMuted, 15.dp)
                }
            }
        }
        if (onOpenHkStation != null) {
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier
                    .clip(PillShape)
                    .background(ui.accent)
                    .clickable(remember { MutableInteractionSource() }, null, onClick = onOpenHkStation)
                    .padding(horizontal = 13.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Glyph(Glyphs.exit, null, ui.onAccent, 14.dp)
                BasicText(
                    stringResource(R.string.metro_live_station),
                    style = TextStyle(
                        fontFamily = MetroTransitFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = (12.5f * scale).sp,
                        color = ui.onAccent,
                    ),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        rows.forEach { (line, index) ->
            val title = line.names.pick(lang)
            val lineColor = accessibleTransitColor(parseHex(line.color))
            val badgeCode = metroLineBadgeCode(line, lang)
            val shape = RoundedCornerShape(16.dp)
            val isHighlighted = emphasis == line.id
            val lineBody: @Composable () -> Unit = {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable(remember { MutableInteractionSource() }, indication = null) {
                            if (onInspectLine != null) onInspectLine(line.id) else onLine(line.id)
                        }
                        .padding(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MetroLineCodePill(code = badgeCode, color = lineColor, scale = scale)
                        Spacer(Modifier.width(8.dp))
                        BasicText(
                            title,
                            style = TextStyle(
                                fontFamily = MetroTransitFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = (15f * scale).sp,
                                color = if (isHighlighted) ui.accent else ui.fg,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Glyph(Glyphs.chevronRight, null, ui.fgMuted, 14.dp)
                    }
                    Spacer(Modifier.height(4.dp))
                    val prev = line.stations.getOrNull(index - 1)
                    val next = line.stations.getOrNull(index + 1)
                    val metaStyle = TextStyle(
                        fontFamily = MetroTransitFont,
                        fontWeight = FontWeight.Medium,
                        fontSize = (12f * scale).sp,
                        color = ui.fgMuted,
                    )
                    if (prev != null) {
                        BasicText(
                            "${stringResource(R.string.metro_towards, line.stations.first().names.pick(lang))} · ${stringResource(R.string.metro_next, prev.names.pick(lang))}",
                            style = metaStyle,
                        )
                    } else {
                        BasicText(stringResource(R.string.metro_terminus_start), style = metaStyle)
                    }
                    if (next != null) {
                        BasicText(
                            "${stringResource(R.string.metro_towards, line.stations.last().names.pick(lang))} · ${stringResource(R.string.metro_next, next.names.pick(lang))}",
                            style = metaStyle,
                        )
                    } else {
                        BasicText(stringResource(R.string.metro_terminus_end), style = metaStyle)
                    }
                }
            }
            if (ui.isGlass && !insideDeck) {
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    cornerRadius = 18.dp,
                ) { lineBody() }
            } else {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(shape)
                        .background(if (insideDeck) ui.well else ui.surface)
                        .border(if (isHighlighted) 1.5.dp else ui.borderWidth, if (isHighlighted) lineColor else ui.border, shape),
                ) { lineBody() }
            }
        }
    }
}

@Composable
internal fun MetroLineCard(
    line: MetroLine,
    lang: String,
    hkLineCode: String?,
    onStationClick: (String) -> Unit,
    onClose: () -> Unit,
    insideDeck: Boolean = false,
    onOpenHkLine: (() -> Unit)? = null,
) {
    val ui = rememberMetroUiPalette(spatial = insideDeck)
    val scale = Ink.effectiveScale.coerceIn(1f, 1.38f)
    val lineColor = accessibleTransitColor(parseHex(line.color))
    val badgeCode = hkLineCode ?: metroLineBadgeCode(line, lang)
    val startTerm = line.stations.firstOrNull()?.names?.pick(lang).orEmpty()
    val endTerm = line.stations.lastOrNull()?.names?.pick(lang).orEmpty()
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = if (insideDeck) 16.dp else 20.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MetroLineCodePill(code = badgeCode, color = lineColor, scale = scale)
            Spacer(Modifier.width(8.dp))
            BasicText(
                line.names.pick(lang),
                style = TextStyle(
                    fontFamily = MetroTransitFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = (16f * scale).sp,
                    color = ui.fg,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            BasicText(
                stringResource(R.string.metro_total_stops, line.stations.size),
                style = TextStyle(
                    fontFamily = MetroTransitFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = (12f * scale.coerceAtMost(1.25f)).sp,
                    color = ui.fgMuted,
                    fontFeatureSettings = "tnum",
                ),
            )
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(ui.well)
                    .clickable(remember { MutableInteractionSource() }, null, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(Glyphs.close, stringResource(R.string.label_back), ui.fgMuted, 15.dp)
            }
        }
        if (startTerm.isNotBlank() && endTerm.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            val termStyle = TextStyle(
                fontFamily = MetroTransitFont,
                fontWeight = FontWeight.Medium,
                fontSize = (12f * scale).sp,
                color = ui.fgMuted,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BasicText(startTerm, style = termStyle)
                Glyph(Glyphs.bothWays, null, ui.fgMuted, 12.dp)
                BasicText(endTerm, style = termStyle)
            }
        }
        if (onOpenHkLine != null) {
            Spacer(Modifier.height(8.dp))
            val onLineColor = if (lineColor.luminance() > 0.48f) Color(0xFF181B22) else Color.White
            Row(
                Modifier
                    .clip(PillShape)
                    .background(lineColor)
                    .clickable(remember { MutableInteractionSource() }, null, onClick = onOpenHkLine)
                    .padding(horizontal = 13.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Glyph(Glyphs.mtr, null, onLineColor, 14.dp)
                BasicText(
                    stringResource(R.string.metro_live_line),
                    style = TextStyle(
                        fontFamily = MetroTransitFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = (12.5f * scale).sp,
                        color = onLineColor,
                    ),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            line.stations.forEach { st ->
                val shape = RoundedCornerShape(999.dp)
                Box(
                    Modifier
                        .clip(shape)
                        .background(if (insideDeck) ui.well else ui.surface)
                        .border(if (st.transfer) 1.dp else ui.borderWidth, if (st.transfer) lineColor else ui.border, shape)
                        .clickable(remember { MutableInteractionSource() }, null) { onStationClick(st.name) }
                        .padding(horizontal = 11.dp, vertical = if (Ink.isElder) 8.dp else 6.dp),
                ) {
                    BasicText(
                        st.names.pick(lang),
                        style = TextStyle(
                            fontFamily = MetroTransitFont,
                            fontWeight = if (st.transfer) FontWeight.Bold else FontWeight.Medium,
                            fontSize = (12.5f * scale).sp,
                            color = ui.fg,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun RideCard(
    network: MetroNetwork,
    lang: String,
    fromName: String,
    toName: String,
    ride: MetroRide?,
    onSwap: () -> Unit,
    onClear: () -> Unit,
    insideDeck: Boolean = false,
) {
    val ui = rememberMetroUiPalette(spatial = insideDeck)
    val scale = Ink.effectiveScale.coerceIn(1f, 1.38f)
    val fromDisp = remember(network, fromName, lang) { findStationDisplayName(network, fromName, lang) }
    val toDisp = remember(network, toName, lang) { findStationDisplayName(network, toName, lang) }
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = if (Ink.isElder) 320.dp else 264.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (insideDeck) 16.dp else 20.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                "$fromDisp → $toDisp",
                style = TextStyle(
                    fontFamily = MetroTransitFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = (16f * scale).sp,
                    color = ui.fg,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(ui.well)
                    .clickable(remember { MutableInteractionSource() }, null, onClick = onSwap),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(Glyphs.swap, stringResource(R.string.metro_swap), ui.fg, 15.dp)
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(ui.well)
                    .clickable(remember { MutableInteractionSource() }, null, onClick = onClear),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(Glyphs.clear, stringResource(R.string.metro_clear), ui.fgMuted, 15.dp)
            }
        }
        Spacer(Modifier.height(4.dp))
        if (ride == null) {
            BasicText(
                stringResource(R.string.metro_route_fail),
                style = TextStyle(fontFamily = MetroTransitFont, fontSize = (13f * scale).sp, color = ui.fgMuted),
            )
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Glyph(Glyphs.transfer, null, ui.accent, 14.dp)
            Spacer(Modifier.width(6.dp))
            BasicText(
                "${stringResource(R.string.metro_xfer, ride.transfers)} · ${stringResource(R.string.metro_total_stops, ride.stops)}",
                style = TextStyle(
                    fontFamily = MetroTransitFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = (12.5f * scale).sp,
                    color = ui.accent,
                    fontFeatureSettings = "tnum",
                ),
            )
        }
        Spacer(Modifier.height(8.dp))
        ride.segments.forEach { seg ->
            val line = network.lines.firstOrNull { it.id == seg.lineId }
            val lineColor = accessibleTransitColor(parseHex(line?.color ?: "#5B7CFA"))
            val title = line?.names?.pick(lang) ?: seg.lineName
            val badgeCode = line?.let { metroLineBadgeCode(it, lang) }
            val shape = RoundedCornerShape(16.dp)
            val segBody: @Composable () -> Unit = {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        Modifier
                            .width(4.dp)
                            .height(46.dp)
                            .clip(PillShape)
                            .background(lineColor),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (badgeCode != null) {
                                MetroLineCodePill(code = badgeCode, color = lineColor, scale = scale)
                                Spacer(Modifier.width(7.dp))
                            }
                            BasicText(
                                title,
                                style = TextStyle(
                                    fontFamily = MetroTransitFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (15f * scale).sp,
                                    color = ui.fg,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(6.dp))
                            BasicText(
                                stringResource(R.string.metro_stops, (seg.path.size - 1).coerceAtLeast(1)),
                                style = TextStyle(
                                    fontFamily = MetroTransitFont,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = (12f * scale).sp,
                                    color = ui.fgMuted,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        }
                        val segFrom = line?.stations?.firstOrNull { it.name == seg.from }?.names?.pick(lang) ?: seg.from
                        val segTo = line?.stations?.firstOrNull { it.name == seg.to }?.names?.pick(lang) ?: seg.to
                        BasicText(
                            "$segFrom → $segTo",
                            style = TextStyle(
                                fontFamily = MetroTransitFont,
                                fontWeight = FontWeight.Medium,
                                fontSize = (13.5f * scale).sp,
                                color = ui.fg,
                            ),
                            maxLines = 2,
                        )
                        val pathText = seg.path.joinToString(" → ") { raw ->
                            line?.stations?.firstOrNull { it.name == raw }?.names?.pick(lang) ?: raw
                        }
                        BasicText(
                            pathText,
                            style = TextStyle(
                                fontFamily = MetroTransitFont,
                                fontSize = (11.5f * scale).sp,
                                color = ui.fgMuted,
                            ),
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
            if (ui.isGlass && !insideDeck) {
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    cornerRadius = 18.dp,
                ) { segBody() }
            } else {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(shape)
                        .background(if (insideDeck) ui.well else ui.surface)
                        .border(1.dp, lineColor.copy(alpha = 0.55f), shape),
                ) { segBody() }
            }
        }
    }
}
