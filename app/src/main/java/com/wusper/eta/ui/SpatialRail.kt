package com.wusper.eta.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.components.GlassBadge
import com.onemorethink.liquidglass.components.GlassButton
import com.onemorethink.liquidglass.components.GlassButtonSize
import com.onemorethink.liquidglass.components.GlassTabOption
import com.onemorethink.liquidglass.components.GlassTabs
import com.onemorethink.liquidglass.components.GlassTabsSize
import com.wusper.eta.R
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.MetroCity
import com.wusper.eta.data.MetroNetwork
import com.wusper.eta.data.MetroStore
import com.wusper.eta.data.RailExit
import com.wusper.eta.data.RailFocus
import com.wusper.eta.data.TransitLocale
import com.wusper.eta.data.UiPrefs
import com.wusper.eta.data.atDestinationTerminus
import com.wusper.eta.data.filterMetroCities
import com.wusper.eta.data.planMetro
import com.wusper.eta.data.resolveHkLineCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Complete Focus (iOS 26 Spatial) coverage for all Rail & National Metro screens:
 * - [SpatialSystemMapPane]: Full-bleed interactive MTR / LRT raster map or MTR vector schematic.
 * - [SpatialStationPane]: Full-bleed Apple Maps station sheet with official line color pills,
 *   interactive Exit Filter strip (all 99 MTR stations!), and grouped serving routes.
 * - [SpatialMetroCityPane]: Back orb + fuzzy search bar + 41 localized cities with vector-only badges.
 * - [SpatialMetroMapPane]: Parallel official metro poster / interactive vector schematic.
 */
@Composable
internal fun SpatialRailPane(model: AppModel, modifier: Modifier = Modifier) {
    when (val page = model.rail) {
        is RailFocus.Map -> SpatialSystemMapPane(model, page.light, page.vector, modifier)
        is RailFocus.Station -> SpatialStationPane(model, page, modifier)
        RailFocus.Nation -> SpatialMetroCityPane(model, modifier)
        is RailFocus.Metro -> SpatialMetroMapPane(model, page, modifier)
        null -> Unit
    }
}

@Composable
private fun SpatialSystemMapPane(model: AppModel, light: Boolean, vector: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val theme = rememberSpatialTheme()
    val ui = rememberMetroUiPalette(spatial = true)
    val lang = Ink.lang
    val mtrLabel = stringResource(R.string.rail_mtr)
    val lrtLabel = stringResource(R.string.rail_lrt)
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val orbSize = if (Ink.isElder) 48.dp else 44.dp
    val orbIconSize = if (Ink.isElder) 20.dp else 18.dp
    var hkNet by remember { mutableStateOf<MetroNetwork?>(null) }
    var planning by remember(vector) { mutableStateOf(false) }
    var start by remember(vector) { mutableStateOf<String?>(null) }
    var end by remember(vector) { mutableStateOf<String?>(null) }
    var picked by remember(vector) { mutableStateOf<String?>(null) }
    var emphasis by remember(vector) { mutableStateOf<String?>(null) }
    var selectedLine by remember(vector) { mutableStateOf<String?>(null) }

    LaunchedEffect(vector) {
        if (!vector || hkNet != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) { MetroStore.readSeed(context, "8100", "xianggang") }
        if (loaded != null) hkNet = loaded
    }

    val ride = remember(hkNet, start, end, planning) {
        val net = hkNet
        val from = start
        val to = end
        if (!planning || net == null || from == null || to == null) null else planMetro(net, from, to)
    }
    fun resetQuery() {
        start = null
        end = null
    }
    val info = hkNet
    val hasBottomCard = vector && info != null && (
        (!planning && (picked != null || selectedLine != null)) ||
            (planning && start != null && end != null)
        )
    val stageBg = if (vector) ui.mapCanvas else if (theme.isDark) theme.canvas else Color(0xFFF4F5F8)

    Box(modifier.fillMaxSize().background(stageBg)) {
        if (vector) {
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
                    safeTopPadding = statusTop + if (planning && !(start != null && end != null)) 116.dp else 68.dp,
                    safeBottomPadding = navBottom + if (!hasBottomCard) 132.dp else 16.dp,
                    topControlsPadding = statusTop + 68.dp,
                    bottomHintClearance = if (!hasBottomCard) 122.dp else 10.dp,
                    useSpatialControls = true,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                VectorLoadingPill(Modifier.align(Alignment.Center), spatial = true)
            }
            if (planning && info != null && !(start != null && end != null)) {
                val startDisp = start?.let { findStationDisplayName(info, it, lang) }
                MetroQueryBanner(
                    startName = startDisp,
                    onClear = { resetQuery() },
                    spatial = true,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 64.dp, start = 16.dp, end = 68.dp),
                )
            }
        } else {
            OfficialArt(
                asset = if (light) "lrt_system_map.png" else "mtr_system_map.png",
                sheet = if (light) "lrt" else "mtr",
                onStation = { id -> model.openRailStation(if (light) "LRT" else "MTR", id) },
                onLine = { line ->
                    if (light) {
                        model.openLightRoute(line.code, line.dir, TransitLocale.script(line.dest), line.stop)
                    } else {
                        val label = TransitLocale.mtrLineName(line.code, line.name.ifBlank { line.code })
                        model.openHeavyLine(line.code, label)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Top Floating Chrome (Back Orb + Title Capsule + Browse/Plan Orb ONLY on Vector mode)
        Row(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SpatialOrbButton(
                icon = Glyphs.back,
                cd = stringResource(R.string.label_back),
                size = orbSize,
                iconSize = orbIconSize,
            ) { model.closeRail() }

            SpatialChromeCapsule(
                modifier = Modifier.weight(1f).heightIn(min = if (Ink.isElder) 50.dp else 44.dp),
                cornerRadius = 999.dp,
                elevation = 16.dp,
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(if (!vector && light) spatialMtrLineColor("LRT") else Color(0xFFAF272F)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Glyph(if (!vector && light) Glyphs.lightRail else Glyphs.mtr, null, Color.White, 14.dp)
                    }
                    Spacer(Modifier.width(9.dp))
                    BasicText(
                        if (!vector && light) lrtLabel else mtrLabel,
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Bold,
                            fontSize = (15f * Ink.effectiveScale.coerceIn(1f, 1.32f)).sp,
                            color = theme.ink,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }

            if (vector) {
                SpatialOrbButton(
                    icon = if (planning) Glyphs.locate else Glyphs.plan,
                    cd = stringResource(if (planning) R.string.metro_browse else R.string.metro_plan),
                    selected = planning,
                    size = orbSize,
                    iconSize = orbIconSize,
                ) {
                    planning = !planning
                    if (planning) {
                        picked = null
                        selectedLine = null
                        emphasis = null
                    } else {
                        resetQuery()
                    }
                }
            }
        }

        // Bottom Floating Switchers (hidden when detail/route sheet is open)
        if (!hasBottomCard) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!vector) {
                    SpatialChromeCapsule(
                        cornerRadius = 999.dp,
                        elevation = 18.dp,
                    ) {
                        if (theme.isGlass) {
                            GlassTabs(
                                options = listOf(
                                    GlassTabOption(
                                        value = false,
                                        label = mtrLabel,
                                        icon = { Glyph(Glyphs.mtr, null, LocalContentColor.current, 15.dp) },
                                    ),
                                    GlassTabOption(
                                        value = true,
                                        label = lrtLabel,
                                        icon = { Glyph(Glyphs.lightRail, null, LocalContentColor.current, 15.dp) },
                                    ),
                                ),
                                value = light,
                                onValueChange = { model.showRailMap(it, vector = false) },
                                size = GlassTabsSize.Md,
                                modifier = Modifier.padding(3.dp),
                            )
                        } else {
                            Row(
                                Modifier.padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SpatialSegmentPill(Glyphs.mtr, mtrLabel, selected = !light) { model.showRailMap(false, vector = false) }
                                SpatialSegmentPill(Glyphs.lightRail, lrtLabel, selected = light) { model.showRailMap(true, vector = false) }
                            }
                        }
                    }
                } else {
                    MetroNoticePill(stringResource(R.string.metro_vector_hk_only), spatial = true)
                }

                SpatialMapModeDock(
                    vector = vector,
                    onVectorChange = { next ->
                        planning = false
                        picked = null
                        selectedLine = null
                        emphasis = null
                        resetQuery()
                        model.showRailMap(light = if (next) false else light, vector = next)
                    },
                )
            }
        }

        if (hasBottomCard) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                SpatialGlassDeck(modifier = Modifier.fillMaxWidth(), cornerRadius = 26.dp, elevation = 16.dp) {
                    if (!planning && selectedLine != null) {
                        val lineObj = info.lines.firstOrNull { it.id == selectedLine }
                        if (lineObj != null) {
                            val hkCode = resolveHkLineCode(lineObj)
                            MetroLineCard(
                                line = lineObj,
                                lang = lang,
                                hkLineCode = hkCode,
                                insideDeck = true,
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
                        val hkStation = if (stObj != null) model.heavyStationByName(stObj.names.hant, stObj.names.en) else null
                        StationCard(
                            network = info,
                            lang = lang,
                            name = picked!!,
                            emphasis = emphasis,
                            insideDeck = true,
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
                            insideDeck = true,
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
}

/**
 * Rebuilt iOS 26 Spatial MTR / Light Rail Station Detail Page:
 * - Full-bleed edge-to-edge top map behind floating circular Back orb + Station capsule.
 * - Overlapping 32dp rounded spatial sheet with grabber, official colored line badges,
 *   interactive Exit Filter strip (All / A / B / C...) with bold exit markers & landmarks,
 *   and grouped serving line/route rows!
 */
@Composable
private fun SpatialStationPane(model: AppModel, page: RailFocus.Station, modifier: Modifier) {
    val theme = rememberSpatialTheme()
    val glassPalette = LocalLiquidGlassPalette.current
    val lang = Ink.lang
    val heavy = if (page.kind == "LRT") null else model.heavyStation(page.id)
    val stop = if (page.kind == "LRT") model.lightStop(page.id) else null
    val name = heavy?.name ?: stop?.name ?: page.id
    val secondary = heavy?.secondaryName
        ?: (if (lang == UiPrefs.EN) stop?.nameTc else stop?.nameEn).orEmpty()
    val lat = heavy?.lat ?: stop?.lat ?: 0.0
    val lng = heavy?.lng ?: stop?.lng ?: 0.0
    val heavyStation = page.kind != "LRT"
    val metroBrandCo = when {
        page.id.startsWith("SZM:", ignoreCase = true) -> "SZM"
        page.id.startsWith("GZM:", ignoreCase = true) -> "GZM"
        else -> ""
    }
    val exits = model.exitsOf(if (heavyStation) page.id else "")
    var selectedExitGroup by remember(page.id) { mutableStateOf<String?>(null) }
    var mapExpanded by remember(page.id) { mutableStateOf(false) }

    val primaryAccent = when {
        heavy != null && heavy.lines.isNotEmpty() -> spatialMtrLineColor(heavy.lines.first())
        !heavyStation -> spatialMtrLineColor("LRT")
        else -> theme.accent
    }

    val exitGroups = remember(exits) {
        exits.map { e -> e.exit.firstOrNull()?.uppercaseChar()?.toString() ?: e.exit }.distinct()
    }
    val visibleExits = remember(exits, selectedExitGroup) {
        val g = selectedExitGroup
        if (g == null) exits else exits.filter { it.exit.startsWith(g, ignoreCase = true) }
    }

    val hasCoords = lat != 0.0 && lng != 0.0
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .then(if (!theme.isGlass && !Ink.isStandard && !Ink.isEditorialPaper) Modifier.background(theme.canvas) else Modifier),
    ) {
        val targetMapHeight = when {
            !hasCoords -> 0.dp
            theme.isGlass && mapExpanded -> (maxHeight * 0.44f).coerceIn(220.dp, 360.dp)
            theme.isGlass -> (maxHeight * 0.25f).coerceIn(156.dp, 232.dp)
            mapExpanded -> (maxHeight * 0.56f).coerceIn(280.dp, 460.dp)
            else -> (maxHeight * 0.36f).coerceIn(190.dp, 310.dp)
        }
        val mapHeight by animateDpAsState(
            targetValue = targetMapHeight,
            animationSpec = if (Ink.reduceMotion) tween(0) else spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
            label = "spStationMapH",
        )
        val sheetOverlap = 26.dp

        val headerRow: @Composable (Modifier) -> Unit = { rowMod ->
            Row(
                modifier = rowMod,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SpatialOrbButton(
                    icon = Glyphs.back,
                    cd = stringResource(R.string.label_back),
                    size = 44.dp,
                    iconSize = 18.dp,
                ) { model.closeRail() }

                SpatialChromeCapsule(
                    modifier = Modifier.weight(1f),
                    cornerRadius = 999.dp,
                    elevation = 16.dp,
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(primaryAccent)
                                .then(
                                    if (theme.isGlass) {
                                        Modifier.border(0.75.dp, Color.White.copy(alpha = 0.36f), CircleShape)
                                    } else {
                                        Modifier
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Glyph(if (heavyStation) Glyphs.mtr else Glyphs.lightRail, null, Color.White, 15.dp)
                        }
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            BasicText(
                                name,
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (15.5f * Ink.effectiveScale).sp,
                                    color = theme.ink,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (metroBrandCo.isNotBlank()) {
                                OperatorMark(metroBrandCo, theme.inkSecondary, 10.dp)
                            } else if (secondary.isNotBlank() && !secondary.equals(name, ignoreCase = true)) {
                                BasicText(
                                    secondary,
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = (11.5f * Ink.effectiveScale).sp,
                                        color = theme.inkSecondary,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                if (hasCoords) {
                    SpatialOrbButton(
                        icon = if (mapExpanded) Glyphs.toBottom else Glyphs.map,
                        cd = stringResource(if (mapExpanded) R.string.spatial_map_collapse else R.string.spatial_map_expand),
                        selected = mapExpanded,
                        size = 44.dp,
                        iconSize = 18.dp,
                    ) { mapExpanded = !mapExpanded }
                }
            }
        }

        val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val stationList: @Composable (Boolean) -> Unit = { includeGlassMap ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxSize()
                        .padding(horizontal = if (theme.isGlass) 14.dp else 16.dp),
                    contentPadding = PaddingValues(
                        top = if (theme.isGlass) statusTop + 68.dp else 4.dp,
                        bottom = navBottom + 28.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(if (theme.isGlass) 10.dp else 0.dp),
                ) {
                    if (includeGlassMap && hasCoords) {
                        item(key = "sp-sta-glass-map") {
                            val mapShape = RoundedCornerShape(28.dp)
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(mapHeight)
                                    .shadow(
                                        14.dp,
                                        mapShape,
                                        ambientColor = Color.Black.copy(alpha = if (theme.isDark) 0.42f else 0.14f),
                                        spotColor = Color.Black.copy(alpha = if (theme.isDark) 0.42f else 0.14f),
                                    )
                                    .clip(mapShape)
                                    .border(
                                        1.dp,
                                        Brush.linearGradient(
                                            colors = listOf(
                                                Color.White.copy(alpha = if (glassPalette.isDark) 0.36f else 0.88f),
                                                glassPalette.border,
                                                Color.White.copy(alpha = if (glassPalette.isDark) 0.14f else 0.44f),
                                            ),
                                        ),
                                        mapShape,
                                    ),
                            ) {
                                StationMap(lat, lng, name, Modifier.fillMaxSize())
                                LiquidGlassChromeSurface(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
                                        .clickable(remember { MutableInteractionSource() }, null) {
                                            mapExpanded = !mapExpanded
                                        },
                                    cornerRadius = 999.dp,
                                    elevation = 8.dp,
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Glyph(
                                            if (mapExpanded) Glyphs.toBottom else Glyphs.map,
                                            null,
                                            theme.ink,
                                            13.dp,
                                        )
                                        BasicText(
                                            stringResource(if (mapExpanded) R.string.spatial_map_collapse else R.string.spatial_map_expand),
                                            style = TextStyle(
                                                fontFamily = FontFamily.SansSerif,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = (11.5f * Ink.effectiveScale).sp,
                                                color = theme.ink,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Station Title + Official Line Color Pills (Standalone top-level LiquidGlassCard in glass mode)
                    item(key = "sp-sta-hero") {
                        if (theme.isGlass) {
                            val heroShape = RoundedCornerShape(28.dp)
                            val stationHeroRes = if (glassPalette.isDark) {
                                R.drawable.bg_station_hero_obsidian
                            } else {
                                R.drawable.bg_station_hero_crystal
                            }
                            LiquidGlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                cornerRadius = 28.dp,
                                elevation = 10.dp,
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(heroShape),
                                ) {
                                    Image(
                                        painter = painterResource(stationHeroRes),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .matchParentSize()
                                            .alpha(if (glassPalette.isDark) 0.34f else 0.28f),
                                    )
                                    Box(
                                        Modifier
                                            .matchParentSize()
                                            .background(
                                                Brush.horizontalGradient(
                                                    colors = listOf(
                                                        primaryAccent.copy(alpha = if (glassPalette.isDark) 0.24f else 0.14f),
                                                        Color.Transparent,
                                                    ),
                                                ),
                                            ),
                                    )
                                    Column(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 16.dp),
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                BasicText(
                                                    name,
                                                    style = TextStyle(
                                                        fontFamily = FontFamily.SansSerif,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = (24f * Ink.effectiveScale).sp,
                                                        letterSpacing = (-0.5).sp,
                                                        color = theme.ink,
                                                    ),
                                                )
                                                if (secondary.isNotBlank() && !secondary.equals(name, ignoreCase = true)) {
                                                    Spacer(Modifier.height(2.dp))
                                                    BasicText(
                                                        secondary,
                                                        style = TextStyle(
                                                            fontFamily = FontFamily.SansSerif,
                                                            fontWeight = FontWeight.Medium,
                                                            fontSize = (12.5f * Ink.effectiveScale).sp,
                                                            color = theme.inkSecondary,
                                                        ),
                                                    )
                                                }
                                            }
                                            if (exits.isNotEmpty()) {
                                                val exitBadge = stringResource(R.string.spatial_exits_count, exits.size)
                                                Box(
                                                    Modifier
                                                        .clip(PillShape)
                                                        .background(primaryAccent.copy(alpha = if (glassPalette.isDark) 0.32f else 0.16f))
                                                        .border(0.75.dp, primaryAccent.copy(alpha = 0.45f), PillShape)
                                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                                ) {
                                                    BasicText(
                                                        exitBadge,
                                                        style = TextStyle(
                                                            fontFamily = FontFamily.SansSerif,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = (12f * Ink.effectiveScale).sp,
                                                            color = if (glassPalette.isDark) Color.White else primaryAccent,
                                                            fontFeatureSettings = "tnum",
                                                        ),
                                                        maxLines = 1,
                                                        softWrap = false,
                                                    )
                                                }
                                            } else if (heavy != null && heavy.lines.isNotEmpty()) {
                                                Box(
                                                    Modifier
                                                        .clip(PillShape)
                                                        .background(primaryAccent.copy(alpha = if (glassPalette.isDark) 0.32f else 0.16f))
                                                        .border(0.75.dp, primaryAccent.copy(alpha = 0.45f), PillShape)
                                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                                ) {
                                                    BasicText(
                                                        stringResource(R.string.spatial_nearby_count, heavy.lines.size),
                                                        style = TextStyle(
                                                            fontFamily = FontFamily.SansSerif,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = (11.5f * Ink.effectiveScale).sp,
                                                            color = if (glassPalette.isDark) Color.White else primaryAccent,
                                                            fontFeatureSettings = "tnum",
                                                        ),
                                                        maxLines = 1,
                                                        softWrap = false,
                                                    )
                                                }
                                            }
                                        }

                                        if (heavy != null && heavy.lines.isNotEmpty()) {
                                            Spacer(Modifier.height(12.dp))
                                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                items(heavy.lines.zip(heavy.lineNames), key = { "pill-${it.first}" }) { (code, label) ->
                                                    val lineColor = spatialMtrLineColor(code)
                                                    Row(
                                                        Modifier
                                                            .clip(PillShape)
                                                            .background(
                                                                Brush.linearGradient(
                                                                    colors = listOf(
                                                                        lineColor.copy(alpha = 0.94f),
                                                                        lineColor.copy(alpha = 0.78f),
                                                                    ),
                                                                ),
                                                            )
                                                            .border(0.85.dp, Color.White.copy(alpha = 0.44f), PillShape)
                                                            .clickable(remember { MutableInteractionSource() }, null) {
                                                                model.openHeavyLine(code, label)
                                                            }
                                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                    ) {
                                                        Glyph(Glyphs.mtr, null, Color.White, 13.5.dp)
                                                        Spacer(Modifier.width(5.dp))
                                                        BasicText(
                                                            label,
                                                            style = TextStyle(
                                                                fontFamily = FontFamily.SansSerif,
                                                                fontWeight = FontWeight.Bold,
                                                                fontSize = (12.5f * Ink.effectiveScale).sp,
                                                                color = Color.White,
                                                            ),
                                                        )
                                                        Spacer(Modifier.width(4.dp))
                                                        Glyph(Glyphs.chevronRight, null, Color.White.copy(alpha = 0.88f), 12.dp)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        BasicText(
                                            name,
                                            style = TextStyle(
                                                fontFamily = Ink.displayFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = (24f * Ink.effectiveScale).sp,
                                                letterSpacing = (-0.6).sp,
                                                color = theme.ink,
                                            ),
                                        )
                                        if (secondary.isNotBlank() && !secondary.equals(name, ignoreCase = true)) {
                                            BasicText(
                                                secondary,
                                                style = TextStyle(
                                                    fontFamily = FontFamily.SansSerif,
                                                    fontWeight = FontWeight.Medium,
                                                    fontSize = (13f * Ink.effectiveScale).sp,
                                                    color = theme.inkSecondary,
                                                ),
                                            )
                                        }
                                    }
                                    if (exits.isNotEmpty()) {
                                        Box(
                                            Modifier
                                                .clip(PillShape)
                                                .background(primaryAccent.copy(alpha = 0.16f))
                                                .border(0.7.dp, primaryAccent.copy(alpha = 0.30f), PillShape)
                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                        ) {
                                            BasicText(
                                                stringResource(R.string.spatial_exits_count, exits.size),
                                                style = TextStyle(
                                                    fontFamily = FontFamily.SansSerif,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = (12f * Ink.effectiveScale).sp,
                                                    color = primaryAccent,
                                                    fontFeatureSettings = "tnum",
                                                ),
                                            )
                                        }
                                    }
                                }

                                if (heavy != null && heavy.lines.isNotEmpty()) {
                                    Spacer(Modifier.height(10.dp))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(heavy.lines.zip(heavy.lineNames), key = { "pill-${it.first}" }) { (code, label) ->
                                            val lineColor = spatialMtrLineColor(code)
                                            Row(
                                                Modifier
                                                    .clip(PillShape)
                                                    .background(lineColor)
                                                    .border(0.75.dp, Color.White.copy(alpha = 0.32f), PillShape)
                                                    .clickable(remember { MutableInteractionSource() }, null) {
                                                        model.openHeavyLine(code, label)
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Glyph(Glyphs.mtr, null, Color.White, 13.5.dp)
                                                Spacer(Modifier.width(5.dp))
                                                BasicText(
                                                    label,
                                                    style = TextStyle(
                                                        fontFamily = FontFamily.SansSerif,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = (12.5f * Ink.effectiveScale).sp,
                                                        color = Color.White,
                                                    ),
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Glyph(Glyphs.chevronRight, null, Color.White.copy(alpha = 0.85f), 12.dp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Station Exits Section with Interactive A/B/C... Filter Strip
                    if (exits.isNotEmpty()) {
                        item(key = "sp-exits-head") {
                            SpatialSectionEyebrow(
                                icon = Glyphs.exit,
                                title = stringResource(R.string.rail_exit),
                                badge = stringResource(R.string.spatial_exits_count, exits.size),
                            )
                        }
                        if (exitGroups.size > 1) {
                            item(key = "sp-exits-filter") {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    contentPadding = PaddingValues(bottom = 4.dp),
                                ) {
                                    item(key = "ex-all") {
                                        SpatialExitFilterPill(
                                            label = stringResource(R.string.spatial_exits_all),
                                            selected = selectedExitGroup == null,
                                            accent = primaryAccent,
                                        ) { selectedExitGroup = null }
                                    }
                                    items(exitGroups, key = { "ex-g-$it" }) { grp ->
                                        SpatialExitFilterPill(
                                            label = grp,
                                            selected = selectedExitGroup == grp,
                                            accent = primaryAccent,
                                        ) { selectedExitGroup = if (selectedExitGroup == grp) null else grp }
                                    }
                                }
                            }
                        }
                        item(key = "sp-exits-deck") {
                            val exitChunks = if (theme.isGlass && visibleExits.size > 6) visibleExits.chunked(6) else listOf(visibleExits)
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                exitChunks.forEach { chunk ->
                                    SpatialDeckColumn(cornerRadius = 26.dp) {
                                        chunk.forEachIndexed { idx, exit ->
                                            if (idx > 0) SpatialInsetHairline(startIndent = 64.dp)
                                            SpatialExitRow(exit = exit, accent = primaryAccent, lang = lang)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Serving Heavy Rail Lines Deck
                    if (heavy != null && heavy.lines.isNotEmpty()) {
                        item(key = "sp-lines-head") {
                            SpatialSectionEyebrow(
                                icon = Glyphs.mtr,
                                title = stringResource(R.string.spatial_serving_lines),
                                badge = "${heavy.lines.size}",
                            )
                        }
                        item(key = "sp-lines-deck") {
                            SpatialDeckColumn(cornerRadius = 26.dp) {
                                heavy.lines.zip(heavy.lineNames).forEachIndexed { idx, (code, label) ->
                                    if (idx > 0) SpatialInsetHairline(startIndent = 30.dp)
                                    val lc = spatialMtrLineColor(code)
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable(remember { MutableInteractionSource() }, null) {
                                                model.openHeavyLine(code, label)
                                            }
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            Modifier
                                                .width(5.dp)
                                                .height(30.dp)
                                                .clip(PillShape)
                                                .background(lc)
                                                .then(
                                                    if (theme.isGlass) {
                                                        Modifier.border(0.6.dp, Color.White.copy(alpha = 0.42f), PillShape)
                                                    } else {
                                                        Modifier
                                                    },
                                                ),
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            BasicText(
                                                label,
                                                style = TextStyle(
                                                    fontFamily = Ink.displayFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = (15.5f * Ink.effectiveScale).sp,
                                                    color = theme.ink,
                                                ),
                                            )
                                            val displayCode = code.substringAfter(":", code)
                                            BasicText(
                                                displayCode,
                                                style = TextStyle(
                                                    fontFamily = FontFamily.SansSerif,
                                                    fontWeight = FontWeight.Medium,
                                                    fontSize = (11.5f * Ink.effectiveScale).sp,
                                                    color = theme.inkSecondary,
                                                ),
                                            )
                                        }
                                        if (theme.isGlass) {
                                            Box(
                                                Modifier
                                                    .size(28.dp)
                                                    .clip(CircleShape)
                                                    .background(lc.copy(alpha = if (glassPalette.isDark) 0.22f else 0.14f))
                                                    .border(0.7.dp, Color.White.copy(alpha = if (glassPalette.isDark) 0.22f else 0.56f), CircleShape),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Glyph(Glyphs.chevronRight, null, lc, 15.dp)
                                            }
                                        } else {
                                            Glyph(Glyphs.chevronRight, null, theme.inkSecondary, 16.dp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Serving Light Rail Routes Deck
                    if (stop != null) {
                        val routes = stop.routes.groupBy { it.route }.map { (_, visits) ->
                            visits.firstOrNull { !atDestinationTerminus(stop.nameTc, it.destTc) } ?: visits.first()
                        }
                        if (routes.isNotEmpty()) {
                            item(key = "sp-lrt-head") {
                                SpatialSectionEyebrow(
                                    icon = Glyphs.lightRail,
                                    title = stringResource(R.string.spatial_serving_lines),
                                    badge = "${routes.size}",
                                )
                            }
                            item(key = "sp-lrt-deck") {
                                SpatialDeckColumn(cornerRadius = 26.dp) {
                                    routes.forEachIndexed { idx, visit ->
                                        if (idx > 0) SpatialInsetHairline(startIndent = 72.dp)
                                        val destText = visit.dest(lang)
                                        val bound = if (destText.isBlank()) "" else stringResource(R.string.bound_to, destText)
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .clickable(remember { MutableInteractionSource() }, null) {
                                                    model.openLightRoute(visit.route, visit.dir, destText, stop.id)
                                                }
                                                .padding(horizontal = 16.dp, vertical = 13.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            SpatialRouteSquircle(
                                                code = visit.route,
                                                accentColor = spatialMtrLineColor("LRT"),
                                                icon = Glyphs.lightRail,
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            BasicText(
                                                bound.ifBlank { visit.route },
                                                style = TextStyle(
                                                    fontFamily = FontFamily.SansSerif,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = (15f * Ink.effectiveScale).sp,
                                                    color = theme.ink,
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Glyph(Glyphs.chevronRight, null, theme.inkSecondary, 16.dp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (theme.isGlass) {
            // ZERO GLASS-IN-GLASS: Unified LazyColumn over live wallpaper + Floating Top Header
            stationList(true)
            headerRow(
                Modifier
                    .align(Alignment.TopCenter)
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )
        } else {
            // 1. Full-Bleed Station Map behind Status Bar
            if (hasCoords) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(mapHeight)
                        .align(Alignment.TopCenter),
                ) {
                    StationMap(lat, lng, name, Modifier.fillMaxSize())
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(100.dp)
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Black.copy(alpha = 0.28f), Color.Transparent),
                                ),
                            ),
                    )
                }
            }

            // 2. Top Floating Overlay (Back Orb · Station Pill · Expand/Collapse Map Orb)
            headerRow(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )

            // 3. Overlapping Elevated Apple Maps Sheet
            val sheetTopPad = if (hasCoords) {
                (mapHeight - sheetOverlap).coerceAtLeast(156.dp)
            } else {
                WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + SpatialTopOverlayClearance
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = sheetTopPad),
            ) {
                SpatialGlassSheet(
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // Sheet Grabber
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clickable(remember { MutableInteractionSource() }, null) {
                                if (hasCoords) mapExpanded = !mapExpanded
                            }
                            .padding(top = 10.dp, bottom = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .width(40.dp)
                                .height(4.5.dp)
                                .clip(PillShape)
                                .background(theme.inkSecondary.copy(alpha = 0.34f)),
                        )
                    }

                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        stationList(false)
                    }
                }
            }
        }
    }
}

@Composable
private fun SpatialExitFilterPill(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val theme = rememberSpatialTheme()
    val glassPalette = LocalLiquidGlassPalette.current
    if (theme.isGlass) {
        if (selected) {
            Box(
                Modifier
                    .clip(PillShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(accent.copy(alpha = 0.96f), accent.copy(alpha = 0.78f)),
                        ),
                    )
                    .border(0.85.dp, Color.White.copy(alpha = 0.48f), PillShape)
                    .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    label,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Bold,
                        fontSize = (13f * Ink.effectiveScale).sp,
                        color = Color.White,
                    ),
                )
            }
        } else {
            GlassButton(
                onClick = onClick,
                text = label,
                tint = if (glassPalette.isDark) 0.28f else 0.22f,
                blur = 0f,
                optics = LiquidGlassOpticalPresets.ControlPill,
                contentColor = theme.ink,
                size = GlassButtonSize.Sm,
            )
        }
        return
    }
    val bg = if (selected) accent else theme.wellBg
    val fg = if (selected) Color.White else theme.ink
    Box(
        Modifier
            .clip(PillShape)
            .background(bg)
            .border(
                0.75.dp,
                if (selected) Color.White.copy(alpha = 0.42f) else theme.hairline,
                PillShape,
            )
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            label,
            style = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = (13f * Ink.effectiveScale).sp,
                color = fg,
            ),
        )
    }
}

@Composable
private fun SpatialExitRow(exit: RailExit, accent: Color, lang: String) {
    val theme = rememberSpatialTheme()
    val places = remember(exit, lang) { exit.localizedPlaces(lang) }
    val exitBg = Color(0xFFF5B400) // Authentic Hong Kong MTR exit sign amber-gold
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier
                .widthIn(min = 38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(exitBg)
                .border(0.75.dp, Color.White.copy(alpha = 0.40f), RoundedCornerShape(11.dp))
                .padding(horizontal = 9.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                exit.exit,
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = (14f * Ink.effectiveScale).sp,
                    color = Color(0xFF14171F),
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            BasicText(
                stringResource(R.string.spatial_exit_prefix, exit.exit),
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = (14f * Ink.effectiveScale).sp,
                    color = accent,
                ),
            )
            places.forEach { place ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(4.5.dp)
                            .clip(CircleShape)
                            .background(theme.inkSecondary.copy(alpha = 0.55f)),
                    )
                    Spacer(Modifier.width(7.dp))
                    BasicText(
                        place,
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Normal,
                            fontSize = (13.5f * Ink.effectiveScale).sp,
                            lineHeight = (18f * Ink.effectiveScale).sp,
                            color = theme.ink,
                        ),
                    )
                }
            }
        }
    }
}

/**
 * Rebuilt iOS 26 National Metro City Selector:
 * - Floating top bar: Left Back orb + Right fuzzy search box (SC/TC/EN, pinyin, initials, fuzzy).
 * - All 41 bundled cities with clear vector-only badge next to cities without official posters.
 */
@Composable
private fun SpatialMetroCityPane(model: AppModel, modifier: Modifier) {
    val context = LocalContext.current
    val theme = rememberSpatialTheme()
    val lang = Ink.lang
    val scale = Ink.effectiveScale.coerceIn(1f, 1.32f)
    val orbSize = if (Ink.isElder) 48.dp else 44.dp
    val orbIconSize = if (Ink.isElder) 20.dp else 18.dp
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
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(
        modifier
            .fillMaxSize()
            .then(if (!theme.isGlass && !Ink.isStandard && !Ink.isEditorialPaper) Modifier.background(theme.canvas) else Modifier),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(
                top = statusTop + if (Ink.isElder) 76.dp else 68.dp,
                bottom = navBottom + 28.dp,
            ),
        ) {
            item(key = "sp-city-head") {
                SpatialMasthead(
                    title = stringResource(R.string.rail_nation),
                    eyebrow = if (cities.isNotEmpty()) stringResource(R.string.spatial_cities_count, filtered.size) else null,
                )
            }
            if (cities.isNotEmpty() && filtered.isEmpty()) {
                item(key = "sp-city-empty") {
                    EmptyStateCard(Glyphs.search, stringResource(R.string.search_empty))
                }
            }
            items(filtered, key = { it.id }, contentType = { "city" }) { city ->
                val title = city.displayName(lang)
                val hasOfficial = city.id in officialIds
                val sub = buildString {
                    val alt = if (lang == UiPrefs.EN) city.name else city.nameEn
                    if (alt.isNotBlank() && !alt.equals(title, ignoreCase = true)) append(alt)
                    val py = city.pinyin.ifBlank { city.key }
                    if (py.isNotBlank() && !py.equals(alt, ignoreCase = true)) {
                        if (isNotEmpty()) append(" · ")
                        append(py)
                    }
                }
                SpatialGlassDeck(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    cornerRadius = 24.dp,
                    interactive = true,
                    elevation = 8.dp,
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(remember { MutableInteractionSource() }, null) {
                                model.openMetro(city.id, city.key, title)
                            }
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(theme.accentSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Glyph(Glyphs.city, null, theme.accent, 17.dp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                BasicText(
                                    title,
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = (15.5f * scale).sp,
                                        color = theme.ink,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (!hasOfficial) {
                                    VectorOnlyBadge(spatial = true)
                                }
                            }
                            if (sub.isNotBlank()) {
                                BasicText(
                                    sub,
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontSize = (12f * scale).sp,
                                        color = theme.inkSecondary,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                        Glyph(Glyphs.chevronRight, null, theme.inkSecondary, 16.dp)
                    }
                }
            }
        }

        // Floating Top Bar: Left Back Orb + Right Search Field
        Row(
            Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SpatialOrbButton(
                icon = Glyphs.back,
                cd = stringResource(R.string.label_back),
                size = orbSize,
                iconSize = orbIconSize,
            ) { model.closeRail() }

            MetroCitySearchField(
                query = query,
                onQueryChange = { query = it },
                modifier = Modifier.weight(1f),
                spatial = true,
            )
        }
    }
}

@Composable
private fun SpatialMetroMapPane(model: AppModel, page: RailFocus.Metro, modifier: Modifier) {
    val context = LocalContext.current
    val theme = rememberSpatialTheme()
    val ui = rememberMetroUiPalette(spatial = true)
    val lang = Ink.lang
    val isHk = page.id == "8100"
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val orbSize = if (Ink.isElder) 48.dp else 44.dp
    val orbIconSize = if (Ink.isElder) 20.dp else 18.dp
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

    // Lazy offline seed load — never blocks app cold start.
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
    val info = network
    val hasBottomCard = showVector && info != null && (
        (!planning && (picked != null || selectedLine != null)) ||
            (planning && start != null && end != null)
        )
    val stageBg = if (showVector) ui.mapCanvas else if (theme.isDark) theme.canvas else Color(0xFFF4F5F8)

    Box(modifier.fillMaxSize().background(stageBg)) {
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
                    safeTopPadding = statusTop + if (planning && !(start != null && end != null)) 116.dp else 68.dp,
                    safeBottomPadding = navBottom + if (hasOfficialPoster && !hasBottomCard) 86.dp else if (!hasBottomCard) 36.dp else 16.dp,
                    topControlsPadding = statusTop + 68.dp,
                    bottomHintClearance = if (hasOfficialPoster && !hasBottomCard) 76.dp else 10.dp,
                    useSpatialControls = true,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                VectorLoadingPill(Modifier.align(Alignment.Center), spatial = true)
            }
            if (planning && info != null && !(start != null && end != null)) {
                val startDisp = start?.let { findStationDisplayName(info, it, lang) }
                MetroQueryBanner(
                    startName = startDisp,
                    onClear = { resetQuery() },
                    spatial = true,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 64.dp, start = 16.dp, end = 68.dp),
                )
            }
        } else {
            val art = poster
            if (art != null) {
                PosterArt(art, Modifier.fillMaxSize())
            } else {
                VectorLoadingPill(Modifier.align(Alignment.Center), spatial = true)
            }
        }

        // Top Floating Chrome (Back + City Title Capsule + Browse/Plan Switch ONLY in Vector mode)
        Row(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SpatialOrbButton(
                icon = Glyphs.back,
                cd = stringResource(R.string.label_back),
                size = orbSize,
                iconSize = orbIconSize,
            ) { model.closeRail() }

            SpatialChromeCapsule(
                modifier = Modifier.weight(1f).heightIn(min = if (Ink.isElder) 50.dp else 44.dp),
                cornerRadius = 999.dp,
                elevation = 16.dp,
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Glyph(Glyphs.city, null, theme.accent, 17.dp)
                    BasicText(
                        page.name,
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Bold,
                            fontSize = (15f * Ink.effectiveScale.coerceIn(1f, 1.32f)).sp,
                            color = theme.ink,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (officialIds != null && !hasOfficialPoster) {
                        VectorOnlyBadge(spatial = true)
                    }
                }
            }

            if (showVector) {
                SpatialOrbButton(
                    icon = if (planning) Glyphs.locate else Glyphs.plan,
                    cd = stringResource(if (planning) R.string.metro_browse else R.string.metro_plan),
                    selected = planning,
                    size = orbSize,
                    iconSize = orbIconSize,
                ) {
                    planning = !planning
                    if (planning) {
                        picked = null
                        selectedLine = null
                        emphasis = null
                    } else {
                        resetQuery()
                    }
                }
            }
        }

        if (hasOfficialPoster && !hasBottomCard) {
            SpatialMapModeDock(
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

        if (hasBottomCard) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                SpatialGlassDeck(modifier = Modifier.fillMaxWidth(), cornerRadius = 26.dp, elevation = 16.dp) {
                    if (!planning && selectedLine != null) {
                        val lineObj = info.lines.firstOrNull { it.id == selectedLine }
                        if (lineObj != null) {
                            val hkCode = if (isHk) resolveHkLineCode(lineObj) else null
                            MetroLineCard(
                                line = lineObj,
                                lang = lang,
                                hkLineCode = hkCode,
                                insideDeck = true,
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
                            insideDeck = true,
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
                            insideDeck = true,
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
}

@Composable
private fun SpatialMapModeDock(
    vector: Boolean,
    onVectorChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = rememberSpatialTheme()
    val rasterLabel = stringResource(R.string.rail_map_raster)
    val vectorLabel = stringResource(R.string.rail_map_vector)
    SpatialChromeCapsule(
        modifier = modifier,
        cornerRadius = 999.dp,
        elevation = 18.dp,
    ) {
        if (theme.isGlass) {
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
                modifier = Modifier.padding(3.dp),
            )
        } else {
            Row(
                Modifier.padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SpatialSegmentPill(Glyphs.map, rasterLabel, selected = !vector) { onVectorChange(false) }
                SpatialSegmentPill(Glyphs.vectorMap, vectorLabel, selected = vector) { onVectorChange(true) }
            }
        }
    }
}

@Composable
private fun SpatialSegmentPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val ui = rememberMetroUiPalette(spatial = true)
    val bg = if (selected) ui.accent else Color.Transparent
    val fg = if (selected) ui.onAccent else ui.fg
    Row(
        Modifier
            .clip(PillShape)
            .background(bg)
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(icon, null, fg, 15.dp)
        Spacer(Modifier.width(6.dp))
        BasicText(
            label,
            style = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = (13f * Ink.effectiveScale.coerceIn(1f, 1.25f)).sp,
                color = fg,
            ),
            maxLines = 1,
        )
    }
}
