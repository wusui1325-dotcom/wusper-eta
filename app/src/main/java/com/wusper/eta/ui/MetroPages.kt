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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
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
import com.wusper.eta.R
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.MetroBounds
import com.wusper.eta.data.MetroCity
import com.wusper.eta.data.MetroLine
import com.wusper.eta.data.MetroNetwork
import com.wusper.eta.data.MetroRide
import com.wusper.eta.data.MetroStore
import com.wusper.eta.data.RailFocus
import com.wusper.eta.data.UiPrefs
import com.wusper.eta.data.filterMetroCities
import com.wusper.eta.data.isRasterImage
import com.wusper.eta.data.metroBounds
import com.wusper.eta.data.metroLabelUserSize
import com.wusper.eta.data.metroSegmentPoints
import com.wusper.eta.data.planMetro
import com.wusper.eta.data.resolveHkLineCode
import com.wusper.eta.data.uniformFit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.hypot

@Composable
fun MetroCityPane(model: AppModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lang = Ink.lang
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
    val navBottom = if (Ink.isLiquidGlass) WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp
    Column(modifier.fillMaxSize().background(if (Ink.isLiquidGlass || Ink.isStandard) Color.Transparent else Ink.paper)) {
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
                    size = GlassButtonSize.Md,
                    icon = { Glyph(Glyphs.back, stringResource(R.string.label_back), palette.foreground, 18.dp) },
                )
                MetroCitySearchField(
                    query = query,
                    onQueryChange = { query = it },
                    modifier = Modifier.weight(1f),
                    glass = true,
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
                InkButton(Glyphs.back, stringResource(R.string.label_back), label = stringResource(R.string.label_back)) {
                    model.closeRail()
                }
                MetroCitySearchField(
                    query = query,
                    onQueryChange = { query = it },
                    modifier = Modifier.weight(1f),
                    glass = false,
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
                    top = 6.dp,
                    bottom = if (Ink.isLiquidGlass) navBottom + 24.dp else 12.dp,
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
                    val shape = RoundedCornerShape(16.dp)
                    val rowContent: @Composable () -> Unit = {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(remember { MutableInteractionSource() }, indication = null) {
                                    model.openMetro(city.id, city.key, cityLabel)
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(if (Ink.isLiquidGlass) LocalLiquidGlassPalette.current.well else Ink.paper)
                                    .border(
                                        if (Ink.isLiquidGlass) 0.75.dp else Ink.lineWidth,
                                        if (Ink.isLiquidGlass) LocalLiquidGlassPalette.current.border else Ink.line,
                                        CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Glyph(Glyphs.city, null, Ink.black, 15.dp)
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    BasicText(
                                        cityLabel,
                                        style = Ink.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (!hasOfficial) {
                                        VectorOnlyBadge()
                                    }
                                }
                                if (sub.isNotBlank()) {
                                    BasicText(
                                        sub,
                                        style = Ink.meta,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                            Glyph(Glyphs.chevronRight, null, Ink.mute, 16.dp)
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
                                .background(Ink.wash)
                                .border(Ink.lineWidth, Ink.line, shape),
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
    glass: Boolean = Ink.isLiquidGlass,
) {
    val palette = LocalLiquidGlassPalette.current
    val fg = if (glass) palette.foreground else Ink.black
    val hintColor = if (glass) palette.mutedForeground else Ink.mute
    val fieldBody: @Composable () -> Unit = {
        Row(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph(Glyphs.search, null, hintColor, 16.dp)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    BasicText(
                        stringResource(R.string.metro_city_search_hint),
                        style = Ink.body.copy(color = hintColor, fontSize = (14.5f * Ink.effectiveScale).sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = Ink.body.copy(color = fg, fontSize = (14.5f * Ink.effectiveScale).sp),
                    cursorBrush = SolidColor(if (glass) palette.brand else Ink.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) {
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(remember { MutableInteractionSource() }, null) { onQueryChange("") },
                    contentAlignment = Alignment.Center,
                ) {
                    Glyph(Glyphs.clear, stringResource(R.string.metro_clear), hintColor, 16.dp)
                }
            }
        }
    }
    if (glass) {
        LiquidGlassChromeSurface(
            modifier = modifier.height(44.dp),
            cornerRadius = 999.dp,
            elevation = 14.dp,
            contentAlignment = Alignment.CenterStart,
        ) {
            fieldBody()
        }
    } else {
        val shape = RoundedCornerShape(999.dp)
        Box(
            modifier
                .clip(shape)
                .background(Ink.wash)
                .border(Ink.lineWidth, Ink.line, shape),
            contentAlignment = Alignment.CenterStart,
        ) {
            fieldBody()
        }
    }
}

@Composable
internal fun VectorOnlyBadge(modifier: Modifier = Modifier) {
    val accent = if (Ink.isLiquidGlass) LocalLiquidGlassPalette.current.brand else Ink.accent
    val bg = if (Ink.isLiquidGlass) accent.copy(alpha = 0.16f) else Ink.accentSoft
    Row(
        modifier
            .clip(PillShape)
            .background(bg)
            .border(0.6.dp, accent.copy(alpha = 0.28f), PillShape)
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Glyph(Glyphs.vectorMap, null, accent, 11.dp)
        BasicText(
            stringResource(R.string.metro_vector_only),
            style = Ink.meta.copy(
                color = accent,
                fontWeight = FontWeight.SemiBold,
                fontSize = (10.5f * Ink.effectiveScale).sp,
            ),
            maxLines = 1,
        )
    }
}

@Composable
fun MetroMapPane(model: AppModel, page: RailFocus.Metro, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lang = Ink.lang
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
    val darkMap = if (Ink.isLiquidGlass) Ink.liquidDark else Ink.night

    fun resetQuery() {
        start = null
        end = null
    }

    Column(modifier.fillMaxSize().background(if (Ink.isLiquidGlass || Ink.isStandard) Color.Transparent else Ink.paper)) {
        // Top Bar: Browse/Transfer buttons ONLY shown on Vector mode (never on raster maps!)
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
                    size = GlassButtonSize.Md,
                    icon = { Glyph(Glyphs.back, stringResource(R.string.label_back), palette.foreground, 18.dp) },
                )
                LiquidGlassChromeSurface(
                    modifier = Modifier.weight(1f).height(44.dp),
                    cornerRadius = 999.dp,
                    elevation = 14.dp,
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp),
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
                        if (officialIds != null && !hasOfficialPoster) VectorOnlyBadge()
                    }
                }
                if (showVector) {
                    GlassButton(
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
                        tint = if (planning) 0.72f else if (palette.isDark) 0.28f else 0.22f,
                        blur = 0f,
                        optics = LiquidGlassOpticalPresets.ControlPill,
                        contentColor = if (planning) Color.White else palette.foreground,
                        size = GlassButtonSize.Md,
                        icon = {
                            Glyph(
                                if (planning) Glyphs.locate else Glyphs.plan,
                                stringResource(if (planning) R.string.metro_browse else R.string.metro_plan),
                                if (planning) palette.brand else palette.foreground,
                                18.dp,
                            )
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
                InkButton(Glyphs.back, stringResource(R.string.label_back), label = stringResource(R.string.label_back)) {
                    model.closeRail()
                }
                Spacer(Modifier.width(8.dp))
                Glyph(Glyphs.city, null, Ink.black, 17.dp)
                Spacer(Modifier.width(6.dp))
                BasicText(
                    page.name,
                    style = Ink.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (officialIds != null && !hasOfficialPoster) {
                    VectorOnlyBadge()
                    Spacer(Modifier.width(6.dp))
                }
                if (showVector) {
                    InkButton(
                        Glyphs.locate,
                        stringResource(R.string.metro_browse),
                        selected = !planning,
                        label = stringResource(R.string.metro_browse),
                    ) {
                        planning = false
                        resetQuery()
                    }
                    Spacer(Modifier.width(6.dp))
                    InkButton(
                        Glyphs.plan,
                        stringResource(R.string.metro_plan),
                        selected = planning,
                        label = stringResource(R.string.metro_plan),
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

        Box(Modifier.weight(1f).fillMaxWidth().background(if (showVector && darkMap) Color(0xFF0E1014) else Color(0xFFF4F6F8))) {
            if (showVector) {
                if (info != null) {
                    InteractiveVectorMetro(
                        network = info,
                        lang = lang,
                        dark = darkMap,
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
                        bottomHintClearance = if (hasOfficialPoster && !hasBottomCard) 70.dp else 10.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    VectorLoadingPill(Modifier.align(Alignment.Center))
                }
                if (planning && info != null && !(start != null && end != null)) {
                    val startDisp = start?.let { findStationDisplayName(info, it, lang) }
                    MetroQueryBanner(
                        startName = startDisp,
                        onClear = { resetQuery() },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp, start = 14.dp, end = 64.dp),
                    )
                }
            } else {
                val art = poster
                if (art != null) {
                    PosterArt(art, Modifier.fillMaxSize())
                } else {
                    VectorLoadingPill(Modifier.align(Alignment.Center))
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

        if (hasBottomCard && info != null) {
            Hair()
            if (!planning && selectedLine != null) {
                val lineObj = info.lines.firstOrNull { it.id == selectedLine }
                if (lineObj != null) {
                    val hkCode = if (isHk) resolveHkLineCode(lineObj) else null
                    MetroLineCard(
                        line = lineObj,
                        lang = lang,
                        hkLineCode = hkCode,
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
                    onLine = { lineId ->
                        if (emphasis == lineId) {
                            emphasis = null
                        } else {
                            emphasis = lineId
                        }
                    },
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

@Composable
internal fun VectorLoadingPill(modifier: Modifier = Modifier) {
    val pillInner: @Composable () -> Unit = {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LivePulseDot(active = true, size = 6.dp, color = Ink.black)
            Spacer(Modifier.width(8.dp))
            BasicText(stringResource(R.string.map_loading), style = Ink.small)
        }
    }
    if (Ink.isLiquidGlass) {
        LiquidGlassChromeSurface(
            modifier = modifier,
            cornerRadius = 999.dp,
            elevation = 14.dp,
        ) { pillInner() }
    } else {
        Box(
            modifier
                .clip(PillShape)
                .background(Ink.wash)
                .border(Ink.lineWidth, Ink.line, PillShape),
        ) { pillInner() }
    }
}

@Composable
internal fun MapModeDock(
    vector: Boolean,
    onVectorChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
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
                .background(Ink.paper.copy(alpha = 0.95f))
                .border(Ink.lineWidth, Ink.line, dockShape)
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
) {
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
            Glyph(if (startName == null) Glyphs.locate else Glyphs.arrowRight, null, Ink.accent, 14.dp)
            BasicText(
                text,
                style = Ink.small.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (startName != null) {
                Box(
                    Modifier
                        .clip(PillShape)
                        .background(Ink.accentSoft)
                        .clickable(remember { MutableInteractionSource() }, null, onClick = onClear)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    BasicText(stringResource(R.string.metro_clear), style = Ink.meta.copy(color = Ink.accent))
                }
            }
        }
    }
    if (Ink.isLiquidGlass) {
        LiquidGlassChromeSurface(modifier = modifier, cornerRadius = 999.dp, elevation = 12.dp) {
            inner()
        }
    } else {
        Box(
            modifier
                .clip(PillShape)
                .background(Ink.paper.copy(alpha = 0.94f))
                .border(Ink.lineWidth, Ink.line, PillShape),
        ) {
            inner()
        }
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
    dark: Boolean,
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
    topControlsPadding: Dp = 12.dp,
    bottomHintClearance: Dp = 0.dp,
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

    val canvasBg = if (dark) Color(0xFF0E1014) else Color(0xFFF4F6F8)
    val labelFg = if (dark) Color(0xFFF2F4F8) else Color(0xFF0B0B0C)
    val labelOutline = if (dark) Color(0xFF0E1014) else Color(0xFFFFFFFF)
    val stationFill = if (dark) Color(0xFF1A1D24) else Color.White
    val stationStroke = if (dark) Color(0xFFE5E7EB) else Color(0xFF111111)
    val startColor = Color(0xFF16A34A)
    val endColor = Color(0xFFDC2626)

    // Pre-index unique stations and line polylines for O(1) rendering & fast hit-testing
    val uniqueStations = remember(network, lang) {
        val seen = HashSet<String>()
        buildList {
            for (line in network.lines) {
                for (st in line.stations) {
                    val x = st.x ?: continue
                    val y = st.y ?: continue
                    if (!seen.add(st.name)) continue
                    var hash = 0
                    for (ch in st.name) hash = (hash * 31 + ch.code) and 0x7fffffff
                    val text = st.names.pick(lang).ifBlank { st.name }
                    add(VectorLabel(st.name, x.toFloat(), y.toFloat(), st.transfer, hash, text))
                }
            }
        }
    }
    val linePolys = remember(network) {
        network.lines.mapNotNull { line ->
            val pts = if (line.path.size >= 2) {
                line.path
            } else {
                line.stations.mapNotNull { s ->
                    if (s.x == null || s.y == null) null else s.x to s.y
                }
            }
            if (pts.size < 2) null else VectorLinePoly(line, parseHex(line.color), pts)
        }
    }
    val routeSlices = remember(network, ride) {
        ride?.segments.orEmpty().mapNotNull { seg ->
            val line = network.lines.firstOrNull { it.id == seg.lineId } ?: return@mapNotNull null
            val pts = metroSegmentPoints(line, seg.path)
            if (pts.size < 2) null else parseHex(line.color) to pts
        }
    }
    // Cache measured text layouts per rounded font bucket so panning large cities stays smooth.
    val layoutCache = remember(network, lang, dark) { HashMap<Long, Pair<TextLayoutResult, TextLayoutResult>>() }

    val hitStationPx = with(density) { 26.dp.toPx() }
    val hitLinePx = with(density) { 18.dp.toPx() }
    val towardsWord = stringResource(R.string.metro_towards, "").trim()

    fun clampVectorPan(candidate: Offset, vw: Float, vh: Float, nextScale: Float): Offset {
        if (vw <= 0f || vh <= 0f) return Offset.Zero
        val fit = uniformFit(vw, vh, bounds.width, bounds.height)
        val baseOx = (vw - bounds.width * fit) / 2f
        val baseOy = (vh - bounds.height * fit) / 2f
        val scaledW = bounds.width * fit * nextScale
        val scaledH = bounds.height * fit * nextScale
        val marginX = vw * 0.25f
        val marginY = vh * 0.25f
        val cx = if (scaledW <= vw) {
            (vw - scaledW) / 2f - baseOx
        } else {
            candidate.x.coerceIn(vw - scaledW - marginX - baseOx, marginX - baseOx)
        }
        val cy = if (scaledH <= vh) {
            (vh - scaledH) / 2f - baseOy
        } else {
            candidate.y.coerceIn(vh - scaledH - marginY - baseOy, marginY - baseOy)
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
        val fit = uniformFit(vw, vh, bounds.width, bounds.height)
        val before = schematicPoint(pivot, vw, vh, bounds, scale, pan)
        scale = clamped
        val after = schematicPoint(pivot, vw, vh, bounds, scale, pan)
        pan = clampVectorPan(pan + Offset((after.x - before.x) * fit * scale, (after.y - before.y) * fit * scale), vw, vh, scale)
    }

    Box(modifier.onSizeChanged { viewport = it }) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(network, bounds, uniqueStations, linePolys) {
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
                        val fit = uniformFit(vw, vh, bounds.width, bounds.height)
                        if (pressed.size >= 2) {
                            pinch = true
                            val now = (pressed[0].position - pressed[1].position).getDistance()
                            if (span > 8f && now > 8f) {
                                val factor = (span / now).coerceIn(0.5f, 2f)
                                val mid = Offset(
                                    (pressed[0].position.x + pressed[1].position.x) / 2f,
                                    (pressed[0].position.y + pressed[1].position.y) / 2f,
                                )
                                val before = schematicPoint(mid, vw, vh, bounds, scale, pan)
                                scale = (scale * (1f / factor)).coerceIn(1f, 9f)
                                val after = schematicPoint(mid, vw, vh, bounds, scale, pan)
                                pan = clampVectorPan(
                                    pan + Offset((after.x - before.x) * fit * scale, (after.y - before.y) * fit * scale),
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
                        val fit = uniformFit(vw, vh, bounds.width, bounds.height)
                        val eff = (fit * scale).coerceAtLeast(0.001f)
                        val at = schematicPoint(lastPos, vw, vh, bounds, scale, pan)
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
            drawRect(canvasBg)
            val fit = uniformFit(size.width, size.height, bounds.width, bounds.height)
            val ox = (size.width - bounds.width * fit) / 2f + pan.x
            val oy = (size.height - bounds.height * fit) / 2f + pan.y
            fun at(x: Float, y: Float): Offset =
                Offset(ox + (x - bounds.minX) * fit * scale, oy + (y - bounds.minY) * fit * scale)

            val hasRoute = planning && routeSlices.isNotEmpty()
            val hasLineFocus = !planning && emphasisLineId != null

            // 1. Base network lines (dimmed if a line or route is focused)
            val baseStroke = (6f * fit * scale).coerceIn(2.4f, 12f)
            val dimStroke = (4f * fit * scale).coerceIn(1.8f, 8f)
            for (poly in linePolys) {
                if (hasLineFocus && poly.line.id == emphasisLineId) continue
                val dimmed = hasRoute || hasLineFocus
                val color = poly.color.copy(alpha = if (dimmed) 0.24f else 0.92f)
                val sw = if (dimmed) dimStroke else baseStroke
                val path = Path()
                poly.pts.forEachIndexed { i, (px, py) ->
                    val o = at(px.toFloat(), py.toFloat())
                    if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
                }
                drawPath(path, color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }

            // 2. Focused single line on top (matches tools/metro highlightLine)
            if (hasLineFocus) {
                val target = linePolys.firstOrNull { it.line.id == emphasisLineId }
                if (target != null) {
                    val path = Path()
                    target.pts.forEachIndexed { i, (px, py) ->
                        val o = at(px.toFloat(), py.toFloat())
                        if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
                    }
                    val hiW = (11f * fit * scale).coerceIn(5.5f, 20f)
                    drawPath(path, labelOutline.copy(alpha = 0.8f), style = Stroke(width = hiW + 4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(path, target.color, style = Stroke(width = hiW, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }

            // 3. Exact route segments on top in Transfer Query mode
            if (hasRoute) {
                val hiW = (10.5f * fit * scale).coerceIn(5.5f, 19f)
                for ((segColor, segPts) in routeSlices) {
                    val path = Path()
                    segPts.forEachIndexed { i, (px, py) ->
                        val o = at(px.toFloat(), py.toFloat())
                        if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
                    }
                    drawPath(path, labelOutline.copy(alpha = 0.85f), style = Stroke(width = hiW + 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(path, segColor, style = Stroke(width = hiW, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }

            // 4. Stations
            val routeStations = if (hasRoute) {
                ride?.segments.orEmpty().flatMap { it.path }.toHashSet()
            } else emptySet()
            val focusLineStations = if (hasLineFocus) {
                linePolys.firstOrNull { it.line.id == emphasisLineId }?.line?.stations?.map { it.name }?.toHashSet().orEmpty()
            } else emptySet()

            for (st in uniqueStations) {
                val isStart = planning && st.rawName == start
                val isEnd = planning && st.rawName == end
                val isPicked = !planning && st.rawName == pickedStation
                val onActivePath = (hasRoute && st.rawName in routeStations) || (hasLineFocus && st.rawName in focusLineStations)
                val dimmed = (hasRoute || hasLineFocus) && !isStart && !isEnd && !isPicked && !onActivePath

                val baseR = (if (st.transfer) 6.8f else 4.8f) * fit * scale
                val radius = when {
                    isStart || isEnd || isPicked -> maxOf(baseR * 1.45f, 9f)
                    onActivePath -> maxOf(baseR * 1.15f, 4.5f)
                    else -> baseR.coerceIn(2.6f, 10f)
                }
                val center = at(st.x, st.y)
                val alpha = if (dimmed) 0.30f else 1f
                val fillCol = when {
                    isStart -> startColor
                    isEnd -> endColor
                    isPicked -> if (dark) Color(0xFF60A5FA) else Color(0xFF0B0B0C)
                    else -> stationFill.copy(alpha = alpha)
                }
                val strokeCol = when {
                    isStart || isEnd || isPicked -> Color.White
                    else -> stationStroke.copy(alpha = alpha)
                }
                drawCircle(fillCol, radius, center)
                drawCircle(strokeCol, radius, center, style = Stroke(if (isStart || isEnd || isPicked) 2.6f else 1.5f))
            }

            // 5. Station labels (density-aware & cached layout results)
            val fontPx = (metroLabelUserSize(bounds.width, scale) * fit * scale).coerceIn(10f, 20f)
            val fontBucket = (fontPx * 2f).toInt()
            val showAllLabels = uniqueStations.size <= 140 || scale >= 1.65f
            val darkStyle = TextStyle(color = labelFg, fontSize = (fontBucket / 2f).toSp(), fontWeight = FontWeight.Bold)
            val haloStyle = TextStyle(
                color = labelOutline,
                fontSize = (fontBucket / 2f).toSp(),
                fontWeight = FontWeight.Bold,
                drawStyle = Stroke(width = 4f, join = StrokeJoin.Round),
            )
            val worldPerPx = 1f / (fit * scale).coerceAtLeast(0.001f)
            val baseOff = maxOf(5f, 7f * worldPerPx)

            for (st in uniqueStations) {
                val isSpecial = (planning && (st.rawName == start || st.rawName == end)) ||
                    (!planning && st.rawName == pickedStation) ||
                    (hasRoute && st.rawName in routeStations) ||
                    (hasLineFocus && st.rawName in focusLineStations)
                if (!showAllLabels && !st.transfer && !isSpecial) continue

                val origin = at(
                    st.x + baseOff * 0.6f + ((st.hash % 5) - 2) * worldPerPx * 0.8f,
                    st.y - baseOff * 0.45f + (((st.hash shr 3) % 5) - 2) * worldPerPx * 0.8f,
                )
                if (origin.x < -120f || origin.x > size.width + 20f || origin.y < -40f || origin.y > size.height + 40f) continue

                val cacheKey = (st.rawName.hashCode().toLong() shl 16) xor fontBucket.toLong()
                val pair = layoutCache.getOrPut(cacheKey) {
                    measurer.measure(st.label, haloStyle) to measurer.measure(st.label, darkStyle)
                }
                val dimmed = (hasRoute || hasLineFocus) && !isSpecial
                val labelAlpha = if (dimmed) 0.35f else 1f
                drawText(pair.first, topLeft = origin, alpha = labelAlpha)
                drawText(pair.second, topLeft = origin, alpha = labelAlpha)
            }

            // 6. Direction arrows on picked station (from tools/metro drawDirectionArrows)
            if (!planning && pickedStation != null) {
                val arrowLabelStyle = TextStyle(color = labelFg, fontSize = 11.5f.toSp(), fontWeight = FontWeight.ExtraBold)
                val arrowHaloStyle = TextStyle(
                    color = labelOutline,
                    fontSize = 11.5f.toSp(),
                    fontWeight = FontWeight.ExtraBold,
                    drawStyle = Stroke(width = 5f, join = StrokeJoin.Round),
                )
                for (line in network.lines) {
                    if (emphasisLineId != null && line.id != emphasisLineId) continue
                    val idx = line.stations.indexOfFirst { it.name == pickedStation }
                    if (idx < 0) continue
                    val st = line.stations[idx]
                    val sx = st.x?.toFloat() ?: continue
                    val sy = st.y?.toFloat() ?: continue
                    val lColor = parseHex(line.color)
                    val startTerm = line.stations.first()
                    val endTerm = line.stations.last()
                    val pFrom = at(sx, sy)

                    fun drawDirArrow(neighbor: com.wusper.eta.data.MetroStation, termName: String, side: Float) {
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
                        val arrowStart = 18f
                        val arrowLen = minOf(52f, maxOf(28f, len * 0.45f))
                        val a1 = Offset(pFrom.x + ux * arrowStart + px * 4f, pFrom.y + uy * arrowStart + py * 4f)
                        val a2 = Offset(pFrom.x + ux * (arrowStart + arrowLen) + px * 4f, pFrom.y + uy * (arrowStart + arrowLen) + py * 4f)
                        drawLine(labelOutline, a1, a2, strokeWidth = 7f, cap = StrokeCap.Round)
                        drawLine(lColor, a1, a2, strokeWidth = 4f, cap = StrokeCap.Round)
                        val head = 9f
                        val left = Offset(a2.x - ux * head - uy * head * 0.6f, a2.y - uy * head + ux * head * 0.6f)
                        val right = Offset(a2.x - ux * head + uy * head * 0.6f, a2.y - uy * head - ux * head * 0.6f)
                        val tri = Path().apply {
                            moveTo(a2.x, a2.y)
                            lineTo(left.x, left.y)
                            lineTo(right.x, right.y)
                            close()
                        }
                        drawPath(tri, lColor)
                        val caption = if (towardsWord.isNotEmpty()) "$towardsWord $termName" else termName
                        val l1 = measurer.measure(caption, arrowHaloStyle)
                        val l2 = measurer.measure(caption, arrowLabelStyle)
                        val tx = a2.x + px * (16f * side) - l2.size.width / 2f
                        val ty = a2.y + py * (16f * side) - l2.size.height / 2f
                        drawText(l1, topLeft = Offset(tx, ty))
                        drawText(l2, topLeft = Offset(tx, ty))
                    }

                    if (idx > 0) drawDirArrow(line.stations[idx - 1], startTerm.names.pick(lang), -1f)
                    if (idx < line.stations.lastIndex) drawDirArrow(line.stations[idx + 1], endTerm.names.pick(lang), 1f)
                }
            }

            // 7. Tap ripple
            tapFeedback?.let { hit ->
                val center = at(hit.x, hit.y)
                val t = ripple.value.coerceIn(0f, 1f)
                val fade = (1f - t).coerceIn(0f, 1f)
                drawCircle(labelFg.copy(alpha = 0.20f * fade), radius = 14f + 34f * t, center = center)
                drawCircle(labelFg.copy(alpha = 0.85f * fade), radius = 10f + 22f * t, center = center, style = Stroke(width = 3f))
            }
        }

        Column(
            Modifier.align(Alignment.TopEnd).padding(top = topControlsPadding, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.End,
        ) {
            InkButton(Glyphs.zoomIn, stringResource(R.string.cd_zoom_in), label = stringResource(R.string.cd_zoom_in)) {
                zoomAround(scale * 1.35f, Offset(viewport.width / 2f, viewport.height / 2f))
            }
            InkButton(Glyphs.zoomOut, stringResource(R.string.cd_zoom_out), label = stringResource(R.string.cd_zoom_out)) {
                zoomAround(scale / 1.35f, Offset(viewport.width / 2f, viewport.height / 2f))
            }
            if (scale > 1.01f || pan != Offset.Zero) {
                InkButton(Glyphs.center, stringResource(R.string.cd_center), label = stringResource(R.string.cd_center)) {
                    scale = 1f
                    pan = Offset.Zero
                }
            }
        }
        MapGestureHints(
            Modifier
                .align(Alignment.BottomStart)
                .padding(bottom = bottomHintClearance)
                .then(if (Ink.isLiquidGlass) Modifier.navigationBarsPadding() else Modifier),
        )
    }
}

private data class VectorLabel(
    val rawName: String,
    val x: Float,
    val y: Float,
    val transfer: Boolean,
    val hash: Int,
    val label: String,
)

private data class VectorLinePoly(
    val line: MetroLine,
    val color: Color,
    val pts: List<Pair<Double, Double>>,
)

private fun schematicPoint(point: Offset, viewW: Float, viewH: Float, bounds: MetroBounds, scale: Float, pan: Offset): Offset {
    val fit = uniformFit(viewW, viewH, bounds.width, bounds.height)
    val ox = (viewW - bounds.width * fit) / 2f + pan.x
    val oy = (viewH - bounds.height * fit) / 2f + pan.y
    return Offset(bounds.minX + (point.x - ox) / (fit * scale), bounds.minY + (point.y - oy) / (fit * scale))
}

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
            Modifier.align(Alignment.TopEnd).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.End,
        ) {
            InkButton(Glyphs.zoomIn, stringResource(R.string.cd_zoom_in), label = stringResource(R.string.cd_zoom_in)) {
                zoomAround(scale * 1.35f, Offset(viewport.width / 2f, viewport.height / 2f))
            }
            InkButton(Glyphs.zoomOut, stringResource(R.string.cd_zoom_out), label = stringResource(R.string.cd_zoom_out)) {
                zoomAround(scale / 1.35f, Offset(viewport.width / 2f, viewport.height / 2f))
            }
            if (scale > 1.01f || pan != Offset.Zero) {
                InkButton(Glyphs.center, stringResource(R.string.cd_center), label = stringResource(R.string.cd_center)) {
                    scale = 1f
                    pan = Offset.Zero
                }
            }
        }
        MapGestureHints(
            Modifier
                .align(Alignment.BottomStart)
                .then(if (Ink.isLiquidGlass) Modifier.navigationBarsPadding() else Modifier),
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
internal fun StationCard(
    network: MetroNetwork,
    lang: String,
    name: String,
    emphasis: String?,
    onLine: (String) -> Unit,
    onInspectLine: ((String) -> Unit)? = null,
    onOpenHkStation: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
) {
    val rows = network.lines.mapNotNull { line ->
        val index = line.stations.indexOfFirst { it.name == name }
        if (index < 0) null else line to index
    }
    val isTransfer = rows.any { (line, idx) -> line.stations[idx].transfer }
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (Ink.isLiquidGlass) Modifier.navigationBarsPadding() else Modifier)
            .heightIn(max = 260.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        val shown = rows.firstOrNull()?.let { (line, index) -> line.stations[index].names.pick(lang) } ?: name
        Row(verticalAlignment = Alignment.CenterVertically) {
            Glyph(Glyphs.mtr, null, Ink.black, 18.dp)
            Spacer(Modifier.width(8.dp))
            BasicText(shown, style = Ink.title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (isTransfer) {
                Spacer(Modifier.width(8.dp))
                Row(
                    Modifier
                        .clip(PillShape)
                        .background(Ink.accentSoft)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Glyph(Glyphs.transfer, null, Ink.accent, 11.dp)
                    BasicText(stringResource(R.string.metro_xfer_badge), style = Ink.meta.copy(color = Ink.accent))
                }
            }
            Spacer(Modifier.weight(1f))
            if (onClose != null) {
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .clickable(remember { MutableInteractionSource() }, null, onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Glyph(Glyphs.close, stringResource(R.string.label_back), Ink.mute, 16.dp)
                }
            }
        }
        if (onOpenHkStation != null) {
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier
                    .clip(PillShape)
                    .background(Ink.accent)
                    .clickable(remember { MutableInteractionSource() }, null, onClick = onOpenHkStation)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Glyph(Glyphs.exit, null, Ink.onAccent, 14.dp)
                BasicText(
                    stringResource(R.string.metro_live_station),
                    style = Ink.small.copy(color = Ink.onAccent, fontWeight = FontWeight.SemiBold),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        rows.forEach { (line, index) ->
            val title = line.names.pick(lang)
            val lineColor = parseHex(line.color)
            val shape = RoundedCornerShape(14.dp)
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
                        Box(Modifier.size(10.dp).clip(CircleShape).background(lineColor))
                        Spacer(Modifier.width(8.dp))
                        BasicText(
                            title,
                            style = when {
                                isHighlighted && Ink.isLiquidGlass -> Ink.arrivalRoute.copy(color = LocalLiquidGlassPalette.current.brand, fontSize = 16.sp)
                                isHighlighted -> Ink.title.copy(color = Ink.accent)
                                else -> Ink.title
                            },
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                        Glyph(Glyphs.chevronRight, null, Ink.mute, 14.dp)
                    }
                    Spacer(Modifier.height(4.dp))
                    val prev = line.stations.getOrNull(index - 1)
                    val next = line.stations.getOrNull(index + 1)
                    if (prev != null) {
                        BasicText(
                            "${stringResource(R.string.metro_towards, line.stations.first().names.pick(lang))} · ${stringResource(R.string.metro_next, prev.names.pick(lang))}",
                            style = Ink.meta,
                        )
                    } else {
                        BasicText(stringResource(R.string.metro_terminus_start), style = Ink.meta)
                    }
                    if (next != null) {
                        BasicText(
                            "${stringResource(R.string.metro_towards, line.stations.last().names.pick(lang))} · ${stringResource(R.string.metro_next, next.names.pick(lang))}",
                            style = Ink.meta,
                        )
                    } else {
                        BasicText(stringResource(R.string.metro_terminus_end), style = Ink.meta)
                    }
                }
            }
            if (Ink.isLiquidGlass) {
                LiquidGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    cornerRadius = 20.dp,
                ) { lineBody() }
            } else {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(shape)
                        .background(Ink.wash)
                        .border(if (isHighlighted) 1.5.dp else Ink.lineWidth, if (isHighlighted) lineColor else Ink.line, shape),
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
    onOpenHkLine: (() -> Unit)? = null,
    onClose: () -> Unit,
) {
    val lineColor = parseHex(line.color)
    val startTerm = line.stations.firstOrNull()?.names?.pick(lang).orEmpty()
    val endTerm = line.stations.lastOrNull()?.names?.pick(lang).orEmpty()
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (Ink.isLiquidGlass) Modifier.navigationBarsPadding() else Modifier)
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(lineColor))
            Spacer(Modifier.width(8.dp))
            BasicText(
                line.names.pick(lang),
                style = Ink.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            BasicText(stringResource(R.string.metro_total_stops, line.stations.size), style = Ink.meta)
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(remember { MutableInteractionSource() }, null, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(Glyphs.close, stringResource(R.string.label_back), Ink.mute, 16.dp)
            }
        }
        if (startTerm.isNotBlank() && endTerm.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BasicText(startTerm, style = Ink.meta)
                Glyph(Glyphs.bothWays, null, Ink.mute, 12.dp)
                BasicText(endTerm, style = Ink.meta)
                if (hkLineCode != null) {
                    Spacer(Modifier.width(4.dp))
                    BasicText(hkLineCode, style = Ink.meta.copy(color = lineColor, fontWeight = FontWeight.Bold))
                }
            }
        }
        if (onOpenHkLine != null) {
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier
                    .clip(PillShape)
                    .background(lineColor)
                    .clickable(remember { MutableInteractionSource() }, null, onClick = onOpenHkLine)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Glyph(Glyphs.mtr, null, Color.White, 14.dp)
                BasicText(
                    stringResource(R.string.metro_live_line),
                    style = Ink.small.copy(color = Color.White, fontWeight = FontWeight.SemiBold),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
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
                        .background(Ink.wash)
                        .border(0.75.dp, if (st.transfer) lineColor else Ink.line, shape)
                        .clickable(remember { MutableInteractionSource() }, null) { onStationClick(st.name) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    BasicText(
                        st.names.pick(lang),
                        style = Ink.small.copy(fontWeight = if (st.transfer) FontWeight.Bold else FontWeight.Medium),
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
) {
    val fromDisp = remember(network, fromName, lang) { findStationDisplayName(network, fromName, lang) }
    val toDisp = remember(network, toName, lang) { findStationDisplayName(network, toName, lang) }
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (Ink.isLiquidGlass) Modifier.navigationBarsPadding() else Modifier)
            .heightIn(max = 260.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                "$fromDisp → $toDisp",
                style = Ink.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Ink.wash)
                    .clickable(remember { MutableInteractionSource() }, null, onClick = onSwap),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(Glyphs.swap, stringResource(R.string.metro_swap), Ink.black, 15.dp)
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Ink.wash)
                    .clickable(remember { MutableInteractionSource() }, null, onClick = onClear),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(Glyphs.clear, stringResource(R.string.metro_clear), Ink.mute, 15.dp)
            }
        }
        Spacer(Modifier.height(4.dp))
        if (ride == null) {
            BasicText(stringResource(R.string.metro_route_fail), style = Ink.meta)
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Glyph(Glyphs.transfer, null, Ink.accent, 14.dp)
            Spacer(Modifier.width(6.dp))
            BasicText(
                "${stringResource(R.string.metro_xfer, ride.transfers)} · ${stringResource(R.string.metro_total_stops, ride.stops)}",
                style = Ink.meta.copy(color = Ink.accent, fontWeight = FontWeight.SemiBold),
            )
        }
        Spacer(Modifier.height(6.dp))
        ride.segments.forEach { seg ->
            val line = network.lines.firstOrNull { it.id == seg.lineId }
            val lineColor = parseHex(line?.color ?: "#5B7CFA")
            val title = line?.names?.pick(lang) ?: seg.lineName
            val shape = RoundedCornerShape(14.dp)
            val segBody: @Composable () -> Unit = {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(lineColor))
                        Spacer(Modifier.width(8.dp))
                        BasicText(title, style = Ink.title, maxLines = 1, modifier = Modifier.weight(1f))
                        BasicText(stringResource(R.string.metro_stops, (seg.path.size - 1).coerceAtLeast(1)), style = Ink.meta)
                    }
                    val segFrom = line?.stations?.firstOrNull { it.name == seg.from }?.names?.pick(lang) ?: seg.from
                    val segTo = line?.stations?.firstOrNull { it.name == seg.to }?.names?.pick(lang) ?: seg.to
                    BasicText("$segFrom → $segTo", style = Ink.body, maxLines = 2)
                    val pathText = seg.path.joinToString(" → ") { raw ->
                        line?.stations?.firstOrNull { it.name == raw }?.names?.pick(lang) ?: raw
                    }
                    BasicText(pathText, style = Ink.meta, modifier = Modifier.padding(top = 4.dp))
                }
            }
            if (Ink.isLiquidGlass) {
                LiquidGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    cornerRadius = 20.dp,
                ) { segBody() }
            } else {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(shape)
                        .background(Ink.wash)
                        .border(1.dp, lineColor.copy(alpha = 0.65f), shape),
                ) { segBody() }
            }
        }
    }
}
