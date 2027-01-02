package com.wusper.eta.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.components.LocalGlassToast
import com.wusper.eta.R
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.DetailStop
import com.wusper.eta.data.EtaSlot
import com.wusper.eta.data.RouteFocus
import com.wusper.eta.data.TransitHaptics
import com.wusper.eta.data.TransitSpeech
import com.wusper.eta.data.boardingFare
import com.wusper.eta.data.detailStopKey
import com.wusper.eta.data.haversineMeters
import com.wusper.eta.data.nearestStop
import kotlinx.coroutines.launch

/**
 * Rebuilt Apple Maps / iOS 26 Focus Route Detail Page (Bus & Rail):
 * - In Liquid Glass mode (`theme.isGlass`):
 *   - Strict zero glass-in-glass architecture matching [SpatialBusHome]: the live wallpaper
 *     breathes directly behind a unified full-bleed scrolling column.
 *   - Top floating Back orb + Route/Operator/Fare glass capsule + Flip orb.
 *   - Optical-bezel framed live map card with floating glass expand/collapse pill.
 *   - Standalone Focus Hero [LiquidGlassCard] layered with bespoke architectural frosted-glass
 *     caustic artwork (`bg_glass_detail_crystal` / `bg_glass_detail_obsidian`), live nearest-stop
 *     countdown, upcoming departure chips, optional Voice ETA readout, and clean non-nested controls.
 *   - Chunked standalone [LiquidGlassCard] stop timeline decks (max 6 stops per card so AGSL
 *     stays razor-sharp with wallpaper breathing between decks) and inline translucent expanded wells.
 *   - Floating Bottom 5-Action Liquid Glass optical dock.
 * - In all other styles (including Editorial Paper): elevated full-bleed map + overlapping sheet.
 */
@Composable
internal fun SpatialRouteDetailPane(model: AppModel, modifier: Modifier = Modifier) {
    val focus = model.detail ?: return
    val context = LocalContext.current
    val theme = rememberSpatialTheme()
    val toast = LocalGlassToast.current
    val expanded = remember(focus.favId) { mutableStateMapOf<String, Boolean>() }
    var showCodes by remember(focus.favId) { mutableStateOf(false) }
    var mapExpanded by remember(focus.favId) { mutableStateOf(false) }
    var flipTurns by remember(focus.favId) { mutableIntStateOf(0) }
    val flipRot by animateFloatAsState(
        targetValue = if (Ink.reduceMotion) 0f else flipTurns * 180f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        label = "spDetailFlip",
    )
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val accent = when (focus) {
        is RouteFocus.Mtr -> spatialMtrLineColor(focus.code)
        is RouteFocus.Bus -> spatialOperatorColor(focus.route.co, theme.accent)
    }
    val routeLabel = when (focus) {
        is RouteFocus.Bus -> focus.route.route
        is RouteFocus.Mtr -> focus.name
    }
    val busCo = (focus as? RouteFocus.Bus)?.route?.co.orEmpty()
    val metroBrandCo = when {
        focus is RouteFocus.Mtr && focus.code.startsWith("SZM:", ignoreCase = true) -> "SZM"
        focus is RouteFocus.Mtr && focus.code.startsWith("GZM:", ignoreCase = true) -> "GZM"
        else -> ""
    }
    val rawDest = when (focus) {
        is RouteFocus.Bus -> focus.route.dest
        is RouteFocus.Mtr -> ""
    }
    val destLabel = when (focus) {
        is RouteFocus.Bus -> if (focus.route.dest.isNotBlank()) stringResource(R.string.bound_to, focus.route.dest) else ""
        is RouteFocus.Mtr -> stringResource(if (focus.side == "down") R.string.down else R.string.up)
    }
    val nearest = remember(model.detailStops, model.lat, model.lng) {
        nearestStop(model.detailStops, model.lat, model.lng)
    }
    val focusStop = remember(model.detailStops, focus.focusStopId, nearest) {
        model.detailStops.firstOrNull { it.id == focus.focusStopId } ?: nearest ?: model.detailStops.firstOrNull()
    }
    val nearestFare = nearest?.let { boardingFare(model.detailFares[detailStopKey(it.seq, it.id)], busCo) }
    val focusNextEta = focusStop?.let { model.detailNext[it.id] }
    val focusTimes = focusStop?.let { model.detailTimes[it.id] }.orEmpty()
    val noneText = stringResource(R.string.none)

    val chunkSize = 6
    val glassItemIndexForStop: (Int) -> Int = { stopIdx ->
        // Item 0 = Map card, Item 1 = Focus Hero card, Item 2+ = chunked stop decks
        2 + (stopIdx.coerceAtLeast(0) / chunkSize)
    }

    LaunchedEffect(focus.favId, focus.focusStopId, model.detailReady, theme.isGlass) {
        if (!model.detailReady || model.detailStops.isEmpty() || focus.focusStopId.isBlank()) return@LaunchedEffect
        val idx = model.detailStops.indexOfFirst { it.id == focus.focusStopId }
        if (idx >= 0) {
            val targetItem = if (theme.isGlass) glassItemIndexForStop(idx) else idx
            if (Ink.reduceMotion) listState.scrollToItem(targetItem) else listState.animateScrollToItem(targetItem)
        }
    }

    fun jump(index: Int) {
        if (model.detailStops.isEmpty()) return
        val at = index.coerceIn(0, model.detailStops.lastIndex)
        val targetItem = if (theme.isGlass) glassItemIndexForStop(at) else at
        scope.launch {
            if (Ink.reduceMotion) listState.scrollToItem(targetItem) else listState.animateScrollToItem(targetItem)
        }
    }

    val flipLabel = stringResource(R.string.tool_flip)
    val nearLabel = stringResource(R.string.tool_near)
    val onNearAction = {
        TransitHaptics.confirm(context, Ink.hapticFeedback)
        val hereLat = model.lat
        val hereLng = model.lng
        val idx = model.detailStops.indices.minByOrNull { i ->
            val s = model.detailStops[i]
            if (s.lat == 0.0 || s.lng == 0.0 || hereLat == 0.0) Double.MAX_VALUE
            else haversineMeters(hereLat, hereLng, s.lat, s.lng)
        } ?: 0
        jump(idx)
        toast?.show(title = nearLabel, durationMs = 1400L, gather = false)
    }

    val speakFocusEta: () -> Unit = {
        val stopName = focusStop?.name.orEmpty()
        val mins = focusTimes.mapNotNull { it.minutes }.ifEmpty {
            listOfNotNull(focusNextEta?.minutes)
        }
        val scheduled = focusNextEta?.scheduled == true
        val announcement = TransitSpeech.formatEtaAnnouncement(
            routeLabel = routeLabel,
            stopName = stopName,
            dest = rawDest.ifBlank { destLabel },
            minutes = mins,
            scheduled = scheduled,
            langTag = Ink.lang,
        )
        TransitHaptics.confirm(context, Ink.hapticFeedback)
        TransitSpeech.speak(context, announcement, Ink.lang)
    }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .then(if (!theme.isGlass && !Ink.isStandard && !Ink.isEditorialPaper) Modifier.background(theme.canvas) else Modifier),
    ) {
        val targetMapH = if (theme.isGlass) {
            if (mapExpanded) {
                (maxHeight * 0.44f).coerceIn(228.dp, 368.dp)
            } else {
                (maxHeight * 0.25f).coerceIn(168.dp, 232.dp)
            }
        } else {
            if (mapExpanded) {
                (maxHeight * 0.60f).coerceIn(280.dp, 480.dp)
            } else {
                (maxHeight * 0.40f).coerceIn(210.dp, 340.dp)
            }
        }
        val mapHeight by animateDpAsState(
            targetValue = targetMapH,
            animationSpec = if (Ink.reduceMotion) tween(0) else spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
            label = "spMapH",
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
                    iconSize = 19.dp,
                ) {
                    TransitHaptics.confirm(context, Ink.hapticFeedback)
                    model.closeDetail()
                }

                SpatialChromeCapsule(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    cornerRadius = 999.dp,
                    elevation = 16.dp,
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SpatialRouteSquircle(code = routeLabel, accentColor = accent)
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            BasicText(
                                text = destLabel.ifBlank { routeLabel },
                                style = TextStyle(
                                    fontFamily = Ink.displayFontFamily,
                                    fontWeight = if (Ink.boldText) FontWeight.Bold else FontWeight.SemiBold,
                                    fontSize = (13.5f * Ink.effectiveScale).sp,
                                    color = theme.ink,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val markCo = busCo.ifBlank { metroBrandCo }
                            if (markCo.isNotBlank() && markCo != "LRT" && markCo != "MTR") {
                                OperatorMark(markCo, theme.inkSecondary, 10.dp)
                            }
                        }
                        if (nearestFare != null) {
                            Spacer(Modifier.width(6.dp))
                            Box(
                                Modifier
                                    .clip(PillShape)
                                    .background(accent.copy(alpha = if (theme.isDark) 0.28f else 0.16f))
                                    .border(0.7.dp, accent.copy(alpha = 0.42f), PillShape)
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                BasicText(
                                    nearestFare,
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = (11.5f * Ink.effectiveScale).sp,
                                        color = if (theme.isDark) Color.White else accent,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }

                SpatialOrbButton(
                    icon = Glyphs.bothWays,
                    cd = flipLabel,
                    size = 44.dp,
                    iconSize = 18.dp,
                    modifier = Modifier.graphicsLayer { rotationZ = flipRot },
                ) {
                    TransitHaptics.confirm(context, Ink.hapticFeedback)
                    flipTurns += 1
                    model.switchDetailDirection()
                    toast?.show(title = flipLabel, durationMs = 1400L, gather = false)
                }
            }
        }

        val toolsCapsule: @Composable (Modifier) -> Unit = { barMod ->
            Box(
                modifier = barMod,
                contentAlignment = Alignment.Center,
            ) {
                SpatialChromeCapsule(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .height(if (Ink.largeTouch || Ink.isElder) 66.dp else 60.dp),
                    cornerRadius = 999.dp,
                    elevation = 18.dp,
                ) {
                    Row(
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        SpatialDetailToolPill(Glyphs.bothWays, flipLabel, false, Modifier.weight(1f)) {
                            TransitHaptics.confirm(context, Ink.hapticFeedback)
                            flipTurns += 1
                            model.switchDetailDirection()
                            toast?.show(title = flipLabel, durationMs = 1400L, gather = false)
                        }
                        SpatialDetailToolPill(Glyphs.toTop, stringResource(R.string.tool_top), false, Modifier.weight(1f)) {
                            TransitHaptics.confirm(context, Ink.hapticFeedback)
                            jump(0)
                        }
                        SpatialDetailToolPill(Glyphs.locate, nearLabel, false, Modifier.weight(1f)) {
                            onNearAction()
                        }
                        SpatialDetailToolPill(Glyphs.toBottom, stringResource(R.string.tool_end), false, Modifier.weight(1f)) {
                            TransitHaptics.confirm(context, Ink.hapticFeedback)
                            jump(model.detailStops.lastIndex)
                        }
                        SpatialDetailToolPill(Glyphs.codes, stringResource(R.string.tool_code), showCodes, Modifier.weight(1f)) {
                            TransitHaptics.confirm(context, Ink.hapticFeedback)
                            showCodes = !showCodes
                        }
                    }
                }
            }
        }

        if (theme.isGlass) {
            // ZERO GLASS-IN-GLASS: Full-bleed unified LazyColumn directly over live wallpaper,
            // with floating top header capsule and bottom 5-action dock.
            val mapShape = RoundedCornerShape(28.dp)
            val mapRimBrush = remember(theme.isDark) {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (theme.isDark) 0.40f else 0.94f),
                        Color.White.copy(alpha = if (theme.isDark) 0.14f else 0.44f),
                    ),
                )
            }
            val stopChunks = remember(model.detailStops) {
                model.detailStops.withIndex().chunked(chunkSize)
            }

            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 14.dp,
                        end = 14.dp,
                        top = statusTop + 68.dp,
                        bottom = navBottom + 88.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // 1. Optical-Bezel Framed Live Route Map
                    item(key = "sp-glass-map", contentType = "map") {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(mapHeight)
                                .shadow(14.dp, mapShape, clip = false)
                                .clip(mapShape)
                                .border(1.dp, mapRimBrush, mapShape),
                        ) {
                            GoogleRouteMap(
                                stops = model.detailStops,
                                hereLat = model.lat,
                                hereLng = model.lng,
                                focusStopId = focus.focusStopId,
                                pathPoints = model.detailPathPoints,
                                onStop = { key ->
                                    val idx = model.detailStops.indexOfFirst { "${it.seq}|${it.id}" == key }
                                    if (idx >= 0) jump(idx)
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                            // Single-layer Liquid Glass map expand/collapse control over map
                            LiquidGlassChromeSurface(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(10.dp)
                                    .semantics { role = Role.Button }
                                    .clickable(remember { MutableInteractionSource() }, null) {
                                        TransitHaptics.confirm(context, Ink.hapticFeedback)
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
                                        12.5.dp,
                                    )
                                    BasicText(
                                        stringResource(if (mapExpanded) R.string.spatial_map_collapse else R.string.spatial_map_expand),
                                        style = TextStyle(
                                            fontFamily = FontFamily.SansSerif,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = (11f * Ink.effectiveScale).sp,
                                            color = theme.ink,
                                        ),
                                    )
                                }
                            }
                        }
                    }

                    // 2. Standalone Focus Hero LiquidGlassCard (zero nested glass!)
                    item(key = "sp-glass-hero", contentType = "hero") {
                        LiquidGlassDetailHeroCard(
                            routeLabel = routeLabel,
                            destLabel = rawDest.ifBlank { destLabel },
                            stopCount = model.detailStops.size,
                            focusStop = focusStop,
                            focusNext = focusNextEta,
                            focusTimes = focusTimes,
                            accent = accent,
                            noneText = noneText,
                            refreshing = model.refreshing,
                            onJumpFocus = {
                                val idx = focusStop?.let { fs -> model.detailStops.indexOfFirst { it.id == fs.id } } ?: 0
                                if (idx >= 0) jump(idx)
                            },
                            onSpeak = speakFocusEta,
                            onRefresh = {
                                TransitHaptics.confirm(context, Ink.hapticFeedback)
                                model.refresh()
                            },
                        )
                    }

                    // 3. Loading Skeletons or Empty State
                    if (model.detailReady && model.detailStops.isEmpty()) {
                        item(key = "sp-glass-fail") {
                            LiquidGlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                cornerRadius = 24.dp,
                                elevation = 8.dp,
                            ) {
                                Box(Modifier.padding(16.dp)) {
                                    FailLine { model.openDetail(focus) }
                                }
                            }
                        }
                    } else if (!model.detailReady) {
                        item(key = "sp-glass-skel") {
                            LiquidGlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                cornerRadius = 26.dp,
                                elevation = 8.dp,
                            ) {
                                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                                    repeat(5) { idx ->
                                        if (idx > 0) SpatialInsetHairline(startIndent = 44.dp)
                                        Row(
                                            Modifier.fillMaxWidth().padding(vertical = 13.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            ShimmerBox(width = 26.dp, height = 26.dp, radius = 999.dp)
                                            Spacer(Modifier.width(12.dp))
                                            ShimmerBox(width = 160.dp, height = 16.dp, radius = 6.dp)
                                            Spacer(Modifier.weight(1f))
                                            ShimmerBox(width = 42.dp, height = 22.dp, radius = 10.dp)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // 4. Chunked Standalone LiquidGlassCard Stop Decks (max 6 stops/card -> zero clipping!)
                        itemsIndexed(
                            items = stopChunks,
                            key = { chunkIdx, chunk -> "sp-deck-$chunkIdx-${chunk.first().value.id}" },
                            contentType = { _, _ -> "stopDeck" },
                        ) { _, chunk ->
                            LiquidGlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                cornerRadius = 26.dp,
                                elevation = 8.dp,
                                contentAlignment = Alignment.TopStart,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 4.dp),
                                ) {
                                    chunk.forEachIndexed { localIdx, indexedStop ->
                                        val index = indexedStop.index
                                        val stop = indexedStop.value
                                        val rowKey = detailStopKey(stop.seq, stop.id)
                                        val open = expanded[rowKey] == true
                                        val isNearest = nearest?.id == stop.id || (focus.focusStopId.isNotBlank() && focus.focusStopId == stop.id)
                                        val stopSaved = model.isStopFav(focus, stop.id)
                                        val stopFare = boardingFare(model.detailFares[rowKey], busCo)
                                        val onOpenStationExits: (() -> Unit)? = when (focus) {
                                            is RouteFocus.Mtr -> {
                                                {
                                                    model.closeDetail()
                                                    model.openRailStationFromSearch("MTR", stop.id)
                                                }
                                            }
                                            is RouteFocus.Bus -> if (focus.route.co == "LRT") {
                                                {
                                                    model.closeDetail()
                                                    model.openRailStationFromSearch("LRT", stop.id)
                                                }
                                            } else null
                                        }
                                        SpatialDetailStopRow(
                                            stop = stop,
                                            accent = accent,
                                            isFirst = index == 0,
                                            isLast = index == model.detailStops.lastIndex,
                                            showBottomDivider = localIdx < chunk.lastIndex,
                                            isNearest = isNearest,
                                            saved = stopSaved,
                                            onToggleFav = {
                                                TransitHaptics.confirm(context, Ink.hapticFeedback)
                                                model.toggleStopFav(stop)
                                            },
                                            next = model.detailNext[stop.id],
                                            times = model.detailTimes[stop.id].orEmpty(),
                                            transfers = model.detailTransfers[stop.id],
                                            fare = stopFare,
                                            open = open,
                                            showCode = showCodes,
                                            onOpenStationExits = onOpenStationExits,
                                            onToggle = {
                                                val nextOpen = !open
                                                expanded[rowKey] = nextOpen
                                                if (nextOpen) model.ensureTransfers(stop.id)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Floating Top Header Capsule
            headerRow(
                Modifier
                    .align(Alignment.TopCenter)
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )

            // Floating Bottom 5-Action Liquid Glass Dock
            toolsCapsule(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )
        } else {
            // Non-glass Focus styles (Standard, Frameless, Elder, Material, EditorialPaper)
            val sheetContent: @Composable ColumnScope.() -> Unit = {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clickable(remember { MutableInteractionSource() }, null) { mapExpanded = !mapExpanded }
                        .padding(top = 10.dp, bottom = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .width(42.dp)
                            .height(4.5.dp)
                            .clip(PillShape)
                            .background(theme.inkSecondary.copy(alpha = 0.36f)),
                    )
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = if (model.detailStops.isNotEmpty()) {
                            stringResource(R.string.spatial_stops_count, model.detailStops.size)
                        } else {
                            stringResource(R.string.sec_along)
                        },
                        style = TextStyle(
                            fontFamily = Ink.displayFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = (15f * Ink.effectiveScale).sp,
                            color = theme.ink,
                        ),
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .clip(PillShape)
                            .background(theme.wellBg)
                            .border(0.75.dp, theme.hairline, PillShape)
                            .clickable(remember { MutableInteractionSource() }, null) { mapExpanded = !mapExpanded }
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    ) {
                        BasicText(
                            stringResource(if (mapExpanded) R.string.spatial_map_collapse else R.string.spatial_map_expand),
                            style = TextStyle(fontSize = (11f * Ink.effectiveScale).sp, fontWeight = FontWeight.Medium, color = theme.inkSecondary),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (Ink.voiceAnnounce) {
                        val speakCd = stringResource(R.string.cd_speak_eta)
                        Box(
                            modifier = Modifier
                                .size(if (Ink.largeTouch) 40.dp else 32.dp)
                                .clip(CircleShape)
                                .background(theme.wellBg)
                                .border(0.75.dp, theme.hairline, CircleShape)
                                .semantics {
                                    contentDescription = speakCd
                                    role = Role.Button
                                }
                                .clickable(remember { MutableInteractionSource() }, null, onClick = speakFocusEta),
                            contentAlignment = Alignment.Center,
                        ) {
                            Glyph(Glyphs.voice, null, theme.ink, 15.dp)
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    Row(
                        modifier = Modifier
                            .clip(PillShape)
                            .background(theme.wellBg)
                            .border(0.75.dp, theme.hairline, PillShape)
                            .clickable(remember { MutableInteractionSource() }, null) {
                                TransitHaptics.confirm(context, Ink.hapticFeedback)
                                model.refresh()
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LivePulseDot(active = !model.refreshing, size = 5.5.dp, color = theme.liveGreen)
                        Spacer(Modifier.width(6.dp))
                        BasicText(
                            text = stringResource(if (model.refreshing) R.string.live_syncing else R.string.live_now),
                            style = TextStyle(fontSize = (11.5f * Ink.effectiveScale).sp, fontWeight = FontWeight.Medium, color = theme.inkSecondary),
                        )
                        Spacer(Modifier.width(5.dp))
                        Glyph(Glyphs.refresh, stringResource(R.string.cd_refresh), theme.inkSecondary, 12.5.dp)
                    }
                }

                SpatialInsetHairline(startIndent = 16.dp)

                if (model.detailReady && model.detailStops.isEmpty()) {
                    Box(Modifier.padding(16.dp)) {
                        FailLine { model.openDetail(focus) }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 6.dp,
                            bottom = navBottom + 92.dp,
                        ),
                    ) {
                        if (!model.detailReady) {
                            items(6, key = { "sp-d-skel-$it" }) {
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ShimmerBox(width = 28.dp, height = 28.dp, radius = 999.dp)
                                    Spacer(Modifier.width(12.dp))
                                    ShimmerBox(width = 160.dp, height = 16.dp, radius = 6.dp)
                                    Spacer(Modifier.weight(1f))
                                    ShimmerBox(width = 40.dp, height = 20.dp, radius = 7.dp)
                                }
                            }
                        }
                        itemsIndexed(
                            model.detailStops,
                            key = { _, stop -> "${stop.seq}-${stop.id}" },
                            contentType = { _, _ -> "spStop" },
                        ) { index, stop ->
                            val rowKey = detailStopKey(stop.seq, stop.id)
                            val open = expanded[rowKey] == true
                            val isNearest = nearest?.id == stop.id || (focus.focusStopId.isNotBlank() && focus.focusStopId == stop.id)
                            val stopSaved = model.isStopFav(focus, stop.id)
                            val stopFare = boardingFare(model.detailFares[rowKey], busCo)
                            val onOpenStationExits: (() -> Unit)? = when (focus) {
                                is RouteFocus.Mtr -> {
                                    {
                                        model.closeDetail()
                                        model.openRailStationFromSearch("MTR", stop.id)
                                    }
                                }
                                is RouteFocus.Bus -> if (focus.route.co == "LRT") {
                                    {
                                        model.closeDetail()
                                        model.openRailStationFromSearch("LRT", stop.id)
                                    }
                                } else null
                            }
                            SpatialDetailStopRow(
                                stop = stop,
                                accent = accent,
                                isFirst = index == 0,
                                isLast = index == model.detailStops.lastIndex,
                                showBottomDivider = index < model.detailStops.lastIndex,
                                isNearest = isNearest,
                                saved = stopSaved,
                                onToggleFav = {
                                    TransitHaptics.confirm(context, Ink.hapticFeedback)
                                    model.toggleStopFav(stop)
                                },
                                next = model.detailNext[stop.id],
                                times = model.detailTimes[stop.id].orEmpty(),
                                transfers = model.detailTransfers[stop.id],
                                fare = stopFare,
                                open = open,
                                showCode = showCodes,
                                onOpenStationExits = onOpenStationExits,
                                onToggle = {
                                    val nextOpen = !open
                                    expanded[rowKey] = nextOpen
                                    if (nextOpen) model.ensureTransfers(stop.id)
                                },
                            )
                        }
                    }
                }
            }

            // 1. Full-Bleed Edge-to-Edge Live Map behind Status Bar
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(mapHeight)
                    .align(Alignment.TopCenter),
            ) {
                GoogleRouteMap(
                    stops = model.detailStops,
                    hereLat = model.lat,
                    hereLng = model.lng,
                    focusStopId = focus.focusStopId,
                    pathPoints = model.detailPathPoints,
                    onStop = { key ->
                        val idx = model.detailStops.indexOfFirst { "${it.seq}|${it.id}" == key }
                        if (idx >= 0) jump(idx)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Black.copy(alpha = 0.28f), Color.Transparent),
                            ),
                        ),
                )
            }

            // 2. Floating Map Chrome Overlay
            headerRow(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )

            // 3. Overlapping Elevated Spatial Sheet
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = (mapHeight - sheetOverlap).coerceAtLeast(156.dp)),
            ) {
                SpatialGlassSheet(
                    modifier = Modifier.fillMaxSize(),
                    content = sheetContent,
                )
            }

            // 4. Floating Bottom Segmented Action Pill
            toolsCapsule(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
    }
}

/**
 * Standalone top-level Focus + Liquid Glass Hero Summary Card over live wallpaper.
 * Layered with our generated daylight/obsidian architectural frosted glass caustic texture
 * (`bg_glass_detail_crystal` / `bg_glass_detail_obsidian`) — strictly ZERO nested glass-in-glass!
 */
@Composable
private fun LiquidGlassDetailHeroCard(
    routeLabel: String,
    destLabel: String,
    stopCount: Int,
    focusStop: DetailStop?,
    focusNext: EtaSlot?,
    focusTimes: List<EtaSlot>,
    accent: Color,
    noneText: String,
    refreshing: Boolean,
    onJumpFocus: () -> Unit,
    onSpeak: () -> Unit,
    onRefresh: () -> Unit,
) {
    val theme = rememberSpatialTheme()
    val shape = RoundedCornerShape(28.dp)
    val causticRes = if (theme.isDark) R.drawable.bg_glass_detail_obsidian else R.drawable.bg_glass_detail_crystal
    val upcoming = remember(focusTimes, focusNext) {
        val list = focusTimes.mapNotNull { it.minutes }.take(3)
        if (list.isNotEmpty()) list else listOfNotNull(focusNext?.minutes)
    }
    val speakCd = stringResource(R.string.cd_speak_eta)
    val refreshCd = stringResource(R.string.cd_refresh)
    val schedTag = stringResource(R.string.help_sched_t)
    val heroCd = remember(routeLabel, destLabel, focusStop?.name, upcoming, focusNext?.scheduled, Ink.lang) {
        TransitSpeech.formatEtaAnnouncement(
            routeLabel = routeLabel,
            stopName = focusStop?.name.orEmpty(),
            dest = destLabel,
            minutes = upcoming,
            scheduled = focusNext?.scheduled == true,
            langTag = Ink.lang,
        )
    }

    LiquidGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = heroCd
                liveRegion = LiveRegionMode.Polite
            },
        cornerRadius = 28.dp,
        elevation = 10.dp,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .clickable(remember { MutableInteractionSource() }, null, onClick = onJumpFocus),
        ) {
            Image(
                painter = painterResource(causticRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .alpha(if (theme.isDark) 0.30f else 0.26f),
            )
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                accent.copy(alpha = if (theme.isDark) 0.20f else 0.11f),
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                // Top metadata row: Live indicator + stop count + auto-sized nearest pill + action circles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    LivePulseDot(active = !refreshing, size = 6.dp, color = theme.liveGreen)
                    BasicText(
                        text = if (stopCount > 0) {
                            stringResource(R.string.spatial_stops_count, stopCount)
                        } else {
                            stringResource(R.string.sec_along)
                        },
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (11.5f * Ink.effectiveScale).sp,
                            color = theme.inkSecondary,
                        ),
                    )
                    if (focusStop != null) {
                        Box(
                            Modifier
                                .clip(PillShape)
                                .background(accent.copy(alpha = if (theme.isDark) 0.30f else 0.16f))
                                .border(0.7.dp, accent.copy(alpha = 0.44f), PillShape)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            BasicText(
                                text = stringResource(R.string.spatial_nearest_stop),
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (10.5f * Ink.effectiveScale).sp,
                                    color = if (theme.isDark) Color.White else accent,
                                ),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    if (focusNext?.scheduled == true) {
                        Box(
                            Modifier
                                .clip(PillShape)
                                .background(Color.White.copy(alpha = if (theme.isDark) 0.12f else 0.56f))
                                .border(0.7.dp, theme.rimLight, PillShape)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            BasicText(
                                text = schedTag,
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = (10f * Ink.effectiveScale).sp,
                                    color = theme.inkSecondary,
                                ),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    val actionBtnSize = if (Ink.largeTouch || Ink.isElder) 42.dp else 34.dp
                    if (Ink.voiceAnnounce) {
                        Box(
                            modifier = Modifier
                                .size(actionBtnSize)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = if (theme.isDark) 0.14f else 0.56f))
                                .border(0.75.dp, theme.rimLight, CircleShape)
                                .semantics {
                                    contentDescription = speakCd
                                    role = Role.Button
                                }
                                .clickable(remember { MutableInteractionSource() }, null, onClick = onSpeak),
                            contentAlignment = Alignment.Center,
                        ) {
                            Glyph(Glyphs.voice, null, theme.ink, 15.dp)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(actionBtnSize)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = if (theme.isDark) 0.14f else 0.56f))
                            .border(0.75.dp, theme.rimLight, CircleShape)
                            .semantics {
                                contentDescription = refreshCd
                                role = Role.Button
                            }
                            .clickable(remember { MutableInteractionSource() }, null, onClick = onRefresh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Glyph(Glyphs.refresh, null, theme.ink, 15.dp)
                    }
                }

                if (focusStop != null) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            BasicText(
                                text = focusStop.name,
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (18.5f * Ink.effectiveScale).sp,
                                    letterSpacing = (-0.3).sp,
                                    color = theme.ink,
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (upcoming.size > 1) {
                                Spacer(Modifier.height(7.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    upcoming.drop(1).forEach { m ->
                                        Box(
                                            Modifier
                                                .clip(PillShape)
                                                .background(Color.White.copy(alpha = if (theme.isDark) 0.12f else 0.56f))
                                                .border(0.7.dp, theme.rimLight, PillShape)
                                                .padding(horizontal = 8.dp, vertical = 2.5.dp),
                                        ) {
                                            BasicText(
                                                text = "${m}′",
                                                style = TextStyle(
                                                    fontFamily = FontFamily.SansSerif,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = (12f * Ink.effectiveScale).sp,
                                                    color = theme.inkSecondary,
                                                    fontFeatureSettings = "tnum",
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Primary Live Countdown Readout
                        val primaryMin = focusNext?.minutes
                        val imminent = primaryMin != null && primaryMin <= 2
                        val etaText = when {
                            focusNext == null -> "…"
                            primaryMin == null -> noneText
                            primaryMin <= 0 -> stringResource(R.string.spatial_arriving_now)
                            else -> "$primaryMin"
                        }
                        val showMinUnit = primaryMin != null && primaryMin > 0
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    if (imminent) accent.copy(alpha = if (theme.isDark) 0.34f else 0.18f)
                                    else Color.White.copy(alpha = if (theme.isDark) 0.12f else 0.62f),
                                )
                                .border(
                                    0.85.dp,
                                    if (imminent) accent.copy(alpha = 0.52f) else theme.rimLight,
                                    RoundedCornerShape(18.dp),
                                )
                                .padding(horizontal = 13.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                AnimatedEtaText(
                                    text = etaText,
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = ((if (showMinUnit) 24f else 15f) * Ink.effectiveScale).sp,
                                        color = if (imminent) (if (theme.isDark) Color.White else accent) else theme.ink,
                                        fontFeatureSettings = "tnum",
                                    ),
                                )
                                if (showMinUnit) {
                                    BasicText(
                                        text = stringResource(R.string.spatial_minutes_unit),
                                        style = TextStyle(
                                            fontFamily = FontFamily.SansSerif,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = (11.5f * Ink.effectiveScale).sp,
                                            color = if (imminent) (if (theme.isDark) Color.White.copy(alpha = 0.88f) else accent) else theme.inkSecondary,
                                        ),
                                        modifier = Modifier.padding(bottom = 3.dp),
                                    )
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
private fun SpatialDetailToolPill(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val theme = rememberSpatialTheme()
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = rememberPressScale(pressed, 0.91f)
    val glassPalette = LocalLiquidGlassPalette.current

    if (theme.isGlass) {
        val fg = if (selected) Color.White else glassPalette.foreground
        val opticalBg = when {
            selected -> Brush.verticalGradient(
                listOf(glassPalette.brandSolid, glassPalette.brandSolid.copy(alpha = 0.86f)),
            )
            pressed -> Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (theme.isDark) 0.18f else 0.62f),
                    Color.White.copy(alpha = if (theme.isDark) 0.08f else 0.36f),
                ),
            )
            else -> Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (theme.isDark) 0.07f else 0.30f),
                    Color.Transparent,
                ),
            )
        }
        val opticalRim = when {
            selected -> Color.White.copy(alpha = 0.44f)
            pressed -> theme.rimLight
            else -> Color.White.copy(alpha = if (theme.isDark) 0.14f else 0.48f)
        }
        Column(
            modifier = modifier
                .fillMaxHeight()
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(PillShape)
                .background(opticalBg)
                .border(0.75.dp, opticalRim, PillShape)
                .semantics {
                    contentDescription = label
                    role = Role.Button
                }
                .clickable(source, indication = null, onClick = onClick)
                .padding(horizontal = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Glyph(icon, null, fg, 16.5.dp)
            Spacer(Modifier.height(2.dp))
            BasicText(
                label,
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 10.sp,
                    color = fg,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }

    val bg = when {
        selected -> theme.accent
        pressed -> theme.wellBg
        else -> Color.Transparent
    }
    val fg = if (selected) {
        if (theme.isEditorial) Ink.onAccent else Color.White
    } else {
        theme.ink
    }
    val pillShape = if (theme.isEditorial) RoundedCornerShape(8.dp) else PillShape
    Column(
        modifier = modifier
            .fillMaxHeight()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(pillShape)
            .background(bg)
            .then(
                if (selected || pressed) {
                    Modifier.border(0.7.dp, if (selected) Color.White.copy(alpha = 0.34f) else theme.hairline, pillShape)
                } else Modifier,
            )
            .semantics {
                contentDescription = label
                role = Role.Button
            }
            .clickable(source, indication = null, onClick = onClick)
            .padding(horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Glyph(icon, null, fg, 17.dp)
        Spacer(Modifier.height(2.dp))
        BasicText(
            label,
            style = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 10.sp,
                color = fg,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SpatialDetailStopRow(
    stop: DetailStop,
    accent: Color,
    isFirst: Boolean,
    isLast: Boolean,
    showBottomDivider: Boolean,
    isNearest: Boolean,
    saved: Boolean,
    onToggleFav: () -> Unit,
    next: EtaSlot?,
    times: List<EtaSlot>,
    transfers: List<String>?,
    fare: String?,
    open: Boolean,
    showCode: Boolean,
    onOpenStationExits: (() -> Unit)? = null,
    onToggle: () -> Unit,
) {
    val theme = rememberSpatialTheme()
    val none = stringResource(R.string.none)
    val schedTag = stringResource(R.string.help_sched_t)
    val favCd = stringResource(if (saved) R.string.cd_fav_on else R.string.cd_fav_off)
    val fareLine = if (!Ink.isElder) fare?.let { stringResource(R.string.fare_line, it) } else null
    val upcoming = times.mapNotNull { it.minutes }.take(3)
    val favPop = remember(stop.seq, stop.id) { Animatable(1f) }
    LaunchedEffect(saved) {
        if (!Ink.reduceMotion) {
            favPop.snapTo(0.82f)
            favPop.animateTo(1f, spring(dampingRatio = 0.46f, stiffness = Spring.StiffnessMedium))
        }
    }
    val nodeHighlight = open || isNearest || isFirst || isLast
    val etaStateDesc = when {
        next == null -> ""
        next.minutes == null -> none
        next.scheduled -> "${next.minutes} $schedTag"
        else -> "${next.minutes}"
    }

    Column(
        Modifier
            .fillMaxWidth()
            .semantics {
                if (etaStateDesc.isNotEmpty()) stateDescription = etaStateDesc
            }
            .clickable(remember(stop.seq, stop.id) { MutableInteractionSource() }, null, onClick = onToggle),
    ) {
        Box(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.width(42.dp)) // 32dp spine + 10dp gap

                Row(
                    Modifier
                        .weight(1f)
                        .padding(vertical = if (Ink.isElder || Ink.largeTouch) 14.dp else 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BasicText(
                                stop.name,
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = if (isNearest || open || Ink.boldText) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = (15f * Ink.effectiveScale).sp,
                                    color = theme.ink,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (isNearest) {
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    Modifier
                                        .clip(PillShape)
                                        .background(accent.copy(alpha = if (theme.isDark) 0.28f else 0.16f))
                                        .border(0.65.dp, accent.copy(alpha = 0.44f), PillShape)
                                        .padding(horizontal = 7.dp, vertical = 1.5.dp),
                                ) {
                                    BasicText(
                                        stringResource(R.string.spatial_nearest_stop),
                                        style = TextStyle(
                                            fontFamily = FontFamily.SansSerif,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = (10f * Ink.effectiveScale).sp,
                                            color = if (theme.isDark) Color.White else accent,
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                        if (!Ink.isElder && fare != null) {
                            Spacer(Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Glyph(Glyphs.fare, null, theme.inkSecondary, 11.dp)
                                Spacer(Modifier.width(4.dp))
                                BasicText(
                                    fare,
                                    style = TextStyle(fontSize = (11.5f * Ink.effectiveScale).sp, color = theme.inkSecondary, fontFeatureSettings = "tnum"),
                                )
                            }
                        }
                        AnimatedVisibility(
                            visible = showCode,
                            enter = if (Ink.reduceMotion) EnterTransition.None else expandVertically(tween(180)) + fadeIn(tween(140)),
                            exit = if (Ink.reduceMotion) ExitTransition.None else shrinkVertically(tween(140)) + fadeOut(tween(100)),
                        ) {
                            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Glyph(Glyphs.codes, null, theme.inkSecondary, 11.dp)
                                Spacer(Modifier.width(4.dp))
                                BasicText(stop.id, style = TextStyle(fontSize = (11.5f * Ink.effectiveScale).sp, color = theme.inkSecondary))
                            }
                        }
                    }

                    Spacer(Modifier.width(8.dp))

                    // Live ETA pill (explicit scheduled marker so color is never the sole indicator)
                    when {
                        next == null -> ShimmerBox(width = 36.dp, height = 20.dp, radius = 6.dp)
                        next.minutes == null -> Box(
                            Modifier
                                .clip(PillShape)
                                .background(
                                    if (theme.isGlass) Color.White.copy(alpha = if (theme.isDark) 0.10f else 0.44f)
                                    else theme.wellBg,
                                )
                                .then(
                                    if (theme.isGlass) Modifier.border(0.7.dp, theme.rimLight, PillShape) else Modifier,
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            BasicText(none, style = TextStyle(fontSize = (11.5f * Ink.effectiveScale).sp, color = theme.inkSecondary))
                        }
                        theme.isGlass -> {
                            val imminent = next.minutes <= 1
                            Row(
                                modifier = Modifier
                                    .clip(PillShape)
                                    .background(
                                        if (imminent) accent.copy(alpha = if (theme.isDark) 0.34f else 0.16f)
                                        else Color.White.copy(alpha = if (theme.isDark) 0.12f else 0.56f),
                                    )
                                    .border(
                                        0.75.dp,
                                        if (imminent) accent.copy(alpha = 0.48f) else theme.rimLight,
                                        PillShape,
                                    )
                                    .padding(horizontal = 9.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                AnimatedEtaText(
                                    text = "${next.minutes}′",
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = (15f * Ink.effectiveScale).sp,
                                        color = if (imminent) (if (theme.isDark) Color.White else accent) else theme.ink,
                                        fontFeatureSettings = "tnum",
                                    ),
                                )
                                if (next.scheduled) {
                                    BasicText(
                                        text = schedTag,
                                        style = TextStyle(
                                            fontFamily = FontFamily.SansSerif,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = (9.5f * Ink.effectiveScale).sp,
                                            color = theme.inkSecondary,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        else -> Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            AnimatedEtaText(
                                text = "${next.minutes}′",
                                style = TextStyle(
                                    fontFamily = Ink.displayFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (18f * Ink.effectiveScale).sp,
                                    color = if (next.minutes <= 1) accent else theme.ink,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                            if (next.scheduled) {
                                BasicText(
                                    text = schedTag,
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = (9.5f * Ink.effectiveScale).sp,
                                        color = theme.inkSecondary,
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.width(8.dp))

                    // Clean 1-Tap Bookmark button (NEVER nested GlassButton inside LiquidGlassCard!)
                    val favBtnSize = if (Ink.largeTouch || Ink.isElder) 42.dp else 32.dp
                    Box(
                        Modifier
                            .size(favBtnSize)
                            .graphicsLayer { scaleX = favPop.value; scaleY = favPop.value }
                            .clip(CircleShape)
                            .background(
                                when {
                                    saved -> accent
                                    theme.isGlass -> Color.White.copy(alpha = if (theme.isDark) 0.14f else 0.54f)
                                    else -> theme.wellBg
                                },
                            )
                            .border(
                                0.75.dp,
                                when {
                                    saved -> Color.White.copy(alpha = 0.44f)
                                    theme.isGlass -> theme.rimLight
                                    else -> theme.hairline
                                },
                                CircleShape,
                            )
                            .semantics {
                                contentDescription = favCd
                                role = Role.Button
                            }
                            .clickable(remember(stop.seq, stop.id) { MutableInteractionSource() }, null, onClick = onToggleFav),
                        contentAlignment = Alignment.Center,
                    ) {
                        Glyph(
                            if (saved) Glyphs.favOn else Glyphs.saved,
                            null,
                            if (saved) Color.White else if (theme.isGlass) theme.ink else theme.inkSecondary,
                            14.5.dp,
                        )
                    }
                }
            }

            // Left Vertical Transit Spine
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .width(32.dp)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .width(2.5.dp)
                            .weight(1f)
                            .background(if (isFirst) Color.Transparent else accent.copy(alpha = if (theme.isGlass) 0.52f else 0.42f)),
                    )
                    Box(
                        Modifier
                            .width(2.5.dp)
                            .weight(1f)
                            .background(if (isLast && !open) Color.Transparent else accent.copy(alpha = if (theme.isGlass) 0.52f else 0.42f)),
                    )
                }
                Box(
                    Modifier
                        .size(if (isNearest) 30.dp else 24.dp)
                        .clip(CircleShape)
                        .background(
                            if (isNearest) accent.copy(alpha = if (theme.isGlass) 0.24f else 0.22f)
                            else Color.Transparent,
                        )
                        .then(
                            if (isNearest && theme.isGlass) {
                                Modifier.border(0.75.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                            } else Modifier,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    val beadBrush = if (theme.isGlass) {
                        if (nodeHighlight) {
                            Brush.verticalGradient(listOf(accent, accent.copy(alpha = 0.80f)))
                        } else {
                            Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = if (theme.isDark) 0.24f else 0.78f),
                                    Color.White.copy(alpha = if (theme.isDark) 0.10f else 0.42f),
                                ),
                            )
                        }
                    } else null
                    Box(
                        Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .then(
                                if (beadBrush != null) Modifier.background(beadBrush)
                                else Modifier.background(if (nodeHighlight) accent else theme.wellBg),
                            )
                            .border(
                                width = if (isNearest) 1.5.dp else 0.85.dp,
                                color = if (nodeHighlight) {
                                    Color.White.copy(alpha = if (theme.isGlass) 0.62f else 0.45f)
                                } else if (theme.isGlass) {
                                    Color.White.copy(alpha = if (theme.isDark) 0.30f else 0.82f)
                                } else {
                                    theme.hairline
                                },
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            if (stop.seq > 0) stop.seq.toString() else "",
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = if (nodeHighlight) Color.White else theme.ink,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                    }
                }
            }
        }

        // Smooth Inline Frosted Detail Recess (clean well surface — NEVER nested LiquidGlassCard!)
        AnimatedVisibility(
            visible = open,
            enter = if (Ink.reduceMotion) EnterTransition.None else expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
            exit = if (Ink.reduceMotion) ExitTransition.None else shrinkVertically(tween(170, easing = FastOutSlowInEasing)) + fadeOut(tween(120)),
        ) {
            val wellShape = RoundedCornerShape(if (theme.isEditorial) 8.dp else 18.dp)
            Box(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.width(42.dp))
                    Column(
                        Modifier
                            .weight(1f)
                            .padding(bottom = 12.dp)
                            .clip(wellShape)
                            .background(
                                if (theme.isGlass) Color.White.copy(alpha = if (theme.isDark) 0.08f else 0.42f)
                                else theme.wellBg,
                            )
                            .border(
                                0.8.dp,
                                if (theme.isGlass) theme.rimLight else theme.hairline,
                                wellShape,
                            )
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Glyph(Glyphs.clock, null, accent, 15.dp)
                            if (upcoming.isEmpty()) {
                                BasicText(none, style = TextStyle(fontSize = (13.5f * Ink.effectiveScale).sp, color = theme.inkSecondary))
                            } else {
                                upcoming.forEachIndexed { i, m ->
                                    Box(
                                        Modifier
                                            .clip(PillShape)
                                            .background(
                                                if (i == 0) accent.copy(alpha = if (theme.isGlass) 0.24f else 0.18f)
                                                else if (theme.isGlass) Color.White.copy(alpha = if (theme.isDark) 0.12f else 0.56f)
                                                else theme.chromeBg.copy(alpha = 0.5f),
                                            )
                                            .then(
                                                if (theme.isGlass) {
                                                    Modifier.border(
                                                        0.7.dp,
                                                        if (i == 0) accent.copy(alpha = 0.45f) else theme.rimLight,
                                                        PillShape,
                                                    )
                                                } else Modifier,
                                            )
                                            .padding(horizontal = 9.dp, vertical = 3.dp),
                                    ) {
                                        BasicText(
                                            "${m}′",
                                            style = TextStyle(
                                                fontFamily = Ink.displayFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = (13.5f * Ink.effectiveScale).sp,
                                                color = if (i == 0) (if (theme.isDark && theme.isGlass) Color.White else accent) else theme.ink,
                                                fontFeatureSettings = "tnum",
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                        if (fareLine != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Glyph(Glyphs.fare, null, theme.inkSecondary, 14.dp)
                                Spacer(Modifier.width(6.dp))
                                BasicText(fareLine, style = TextStyle(fontSize = (12.5f * Ink.effectiveScale).sp, color = theme.inkSecondary))
                            }
                        }
                        val uniqueTransfers = remember(transfers) { transfers?.distinct().orEmpty() }
                        if (uniqueTransfers.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Glyph(Glyphs.transfer, null, theme.inkSecondary, 14.dp)
                                Spacer(Modifier.width(6.dp))
                                LazyRow(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    items(uniqueTransfers, key = { it }) { routeCode ->
                                        Box(
                                            Modifier
                                                .clip(PillShape)
                                                .background(
                                                    if (theme.isGlass) Color.White.copy(alpha = if (theme.isDark) 0.14f else 0.58f)
                                                    else theme.chromeBg.copy(alpha = if (theme.isDark) 0.52f else 0.78f),
                                                )
                                                .border(0.65.dp, if (theme.isGlass) theme.rimLight else theme.hairline, PillShape)
                                                .padding(horizontal = 8.dp, vertical = 2.5.dp),
                                        ) {
                                            BasicText(
                                                routeCode,
                                                style = TextStyle(
                                                    fontFamily = FontFamily.SansSerif,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = (11.5f * Ink.effectiveScale).sp,
                                                    color = theme.ink,
                                                    fontFeatureSettings = "tnum",
                                                ),
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (onOpenStationExits != null) {
                            Row(
                                modifier = Modifier
                                    .clip(PillShape)
                                    .background(accent.copy(alpha = if (theme.isDark) 0.28f else 0.14f))
                                    .border(0.75.dp, accent.copy(alpha = 0.42f), PillShape)
                                    .semantics { role = Role.Button }
                                    .clickable(remember(stop.id) { MutableInteractionSource() }, null, onClick = onOpenStationExits)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Glyph(Glyphs.exit, null, if (theme.isDark) Color.White else accent, 14.dp)
                                Spacer(Modifier.width(6.dp))
                                BasicText(
                                    stringResource(R.string.rail_exit),
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = (12.5f * Ink.effectiveScale).sp,
                                        color = if (theme.isDark) Color.White else accent,
                                    ),
                                    maxLines = 1,
                                )
                                Spacer(Modifier.width(4.dp))
                                Glyph(Glyphs.chevronRight, null, if (theme.isDark) Color.White else accent, 13.dp)
                            }
                        }
                    }
                }
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .width(32.dp)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!isLast) {
                        Box(Modifier.width(2.5.dp).fillMaxHeight().background(accent.copy(alpha = if (theme.isGlass) 0.52f else 0.42f)))
                    }
                }
            }
        }
        if (showBottomDivider) {
            SpatialInsetHairline(startIndent = 42.dp)
        }
    }
}
