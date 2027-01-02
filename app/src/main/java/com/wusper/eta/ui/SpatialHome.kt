package com.wusper.eta.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wusper.eta.R
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.EtaState
import com.wusper.eta.data.Help
import com.wusper.eta.data.RouteFocus
import com.wusper.eta.data.TransitHaptics
import com.wusper.eta.data.TransitSpeech
import com.wusper.eta.data.formatMeters

/**
 * Rebuilt iOS 26 Spatial Bus Home:
 * 1. Editorial Large Display Masthead with nearest stop & route count eyebrow.
 * 2. Hero "Next Departure" Spotlight Card (giant tabular countdown + arrival urgency bar).
 * 3. Horizontal "Up Next" Bento Mini-Card Carousel for rapid departures.
 * 4. Stop-Grouped Inset Glass Decks — routes sharing a physical stop live inside ONE unified glass surface.
 */
@Composable
internal fun SpatialBusHome(model: AppModel) {
    val theme = rememberSpatialTheme()
    val listState = rememberLazyListState()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val rows = remember(model.stops, model.lat, model.lng, model.shownBound, model.boundState, model.boundEta, model.etaOrder) {
        busArrivals(model.stops, model.lat, model.lng, model.shownBound, model.boundState, model.boundEta, model.statePlain, model.etaPlain)
    }

    val groupedByStop = remember(rows) {
        val map = LinkedHashMap<String, MutableList<Arrival>>()
        for (r in rows) {
            map.getOrPut(r.stop) { ArrayList() }.add(r)
        }
        map.entries.map { (stopName, list) ->
            val minMeters = list.minOfOrNull { it.meters } ?: 0
            Triple(stopName, minMeters, list.toList())
        }
    }

    val heroRow = rows.firstOrNull()
    val upNextRows = remember(rows) {
        if (rows.size > 1) rows.drop(1).take(6) else emptyList()
    }
    val nearestStopName = groupedByStop.firstOrNull()?.first
    val countSuffix = if (rows.isNotEmpty()) stringResource(R.string.spatial_nearby_count, rows.size) else null
    val eyebrow = listOfNotNull(nearestStopName, countSuffix).joinToString(" · ").ifBlank { null }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                top = statusTop + SpatialTopOverlayClearance,
                bottom = navBottom + SpatialBottomOverlayClearance,
            ),
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
        ) {
            item(key = "sp-bus-head") {
                SpatialMasthead(
                    title = stringResource(R.string.tab_nearby),
                    eyebrow = eyebrow,
                    trailing = {
                        if (!Ink.isElder) HelpMark { model.help = Help.Nearby }
                    },
                )
            }

            if (model.failed && rows.isEmpty()) {
                item(key = "sp-bus-fail") { FailLine { model.refresh() } }
            } else if (rows.isEmpty()) {
                if (!model.started || model.refreshing) {
                    item(key = "sp-bus-skel-hero") { SpatialHeroSkeleton() }
                    item(key = "sp-bus-skel-deck") {
                        Spacer(Modifier.height(14.dp))
                        SpatialDeckSkeleton(3)
                    }
                } else {
                    item(key = "sp-bus-empty") {
                        EmptyStateCard(Glyphs.bus, stringResource(R.string.empty_bus))
                    }
                }
            } else {
                // 1. Hero Next-Departure Spotlight Card
                if (heroRow != null) {
                    item(key = "sp-bus-hero-${heroRow.key}") {
                        SpatialHeroDepartureCard(
                            row = heroRow.shown(model),
                            onFlip = { flipOf(model, it) },
                            onHelp = { model.help = it },
                            onOpen = { heroRow.focus?.let { model.openDetail(it) } },
                        )
                    }
                }

                // 2. Horizontal "Up Next" Bento Strip
                if (upNextRows.isNotEmpty()) {
                    item(key = "sp-bus-upnext-head") {
                        SpatialSectionEyebrow(
                            icon = Glyphs.sparkle,
                            title = stringResource(R.string.spatial_up_next),
                            badge = "${upNextRows.size}",
                        )
                    }
                    item(key = "sp-bus-upnext-strip") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(vertical = 2.dp),
                        ) {
                            items(upNextRows, key = { "bento-${it.key}" }) { item ->
                                SpatialBentoDepartureTile(
                                    row = item.shown(model),
                                    onFlip = { flipOf(model, it) },
                                    onOpen = { item.focus?.let { model.openDetail(it) } },
                                )
                            }
                        }
                    }
                }

                // 3. Stop-Grouped Inset Glass Decks
                item(key = "sp-bus-stops-title") {
                    SpatialSectionEyebrow(
                        icon = Glyphs.stopPole,
                        title = stringResource(R.string.spatial_nearby_stops),
                        badge = stringResource(R.string.spatial_stops_count, groupedByStop.size),
                    )
                }
                items(groupedByStop, key = { "stop-deck-${it.first}" }, contentType = { "stopDeck" }) { (stopName, meters, stopRows) ->
                    Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 6.dp, end = 6.dp, bottom = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(theme.accent),
                            )
                            Spacer(Modifier.width(7.dp))
                            BasicText(
                                text = stopName,
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = (13.5f * Ink.effectiveScale).sp,
                                    color = theme.ink,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (meters > 0) {
                                Spacer(Modifier.width(8.dp))
                                BasicText(
                                    text = formatMeters(meters),
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = (12f * Ink.effectiveScale).sp,
                                        color = theme.inkSecondary,
                                        fontFeatureSettings = "tnum",
                                    ),
                                )
                            }
                        }
                        val chunks = if (theme.isGlass && stopRows.size > 6) stopRows.chunked(6) else listOf(stopRows)
                        chunks.forEachIndexed { cIdx, chunk ->
                            if (cIdx > 0) Spacer(Modifier.height(10.dp))
                            SpatialDeckColumn(cornerRadius = 26.dp) {
                                chunk.forEachIndexed { idx, row ->
                                    if (idx > 0) SpatialInsetHairline(startIndent = 78.dp)
                                    SpatialBusDeckRow(
                                        row = row.shown(model),
                                        onFlip = { flipOf(model, it) },
                                        onHelp = { model.help = it },
                                        onOpen = { row.focus?.let { model.openDetail(it) } },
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
private fun SpatialHeroDepartureCard(
    row: Arrival,
    onFlip: (Flip) -> Unit,
    onHelp: (Help) -> Unit,
    onOpen: () -> Unit,
) {
    val context = LocalContext.current
    val theme = rememberSpatialTheme()
    val co = (row.focus as? RouteFocus.Bus)?.route?.co.orEmpty()
    val accent = spatialOperatorColor(co, theme.accent)
    val bound = if (row.dest.isBlank()) "" else stringResource(R.string.bound_to, row.dest)
    val primaryMin = row.etas.firstOrNull { it.minutes != null }?.minutes
    val upcomingMins = remember(row.etas) { row.etas.mapNotNull { it.minutes }.take(3) }
    val primaryScheduled = row.etas.firstOrNull { it.minutes != null }?.scheduled == true
    val speakCd = stringResource(R.string.cd_speak_eta)
    val flipCd = stringResource(R.string.cd_flip)
    val heroSummary = remember(row.route, row.stop, row.dest, upcomingMins, primaryScheduled, Ink.lang) {
        TransitSpeech.formatEtaAnnouncement(
            routeLabel = row.route,
            stopName = row.stop,
            dest = row.dest,
            minutes = upcomingMins,
            scheduled = primaryScheduled,
            langTag = Ink.lang,
        )
    }
    val urgencyFraction = when {
        primaryMin == null -> 0.25f
        primaryMin <= 1 -> 1f
        else -> (1f - ((primaryMin - 1).coerceAtMost(15) / 16f)).coerceIn(0.14f, 0.96f)
    }

    var flipTurns by remember(row.key) { mutableIntStateOf(0) }
    val flipRot by animateFloatAsState(
        targetValue = if (Ink.reduceMotion) 0f else flipTurns * 180f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        label = "heroFlip",
    )

    SpatialGlassDeck(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = heroSummary
                liveRegion = LiveRegionMode.Polite
            },
        cornerRadius = 30.dp,
        interactive = true,
        elevation = 14.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(remember { MutableInteractionSource() }, null, onClick = onOpen)
                .padding(horizontal = 18.dp, vertical = 18.dp),
        ) {
            // Top bar: Eyebrow + Route Squircle + Operator + Speak/Flip actions
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SpatialRouteSquircle(
                    code = row.route,
                    accentColor = accent,
                    icon = if (co.isBlank() || co == "LRT" || co == "MTR") row.icon else null,
                    large = true,
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(accent),
                        )
                        Spacer(Modifier.width(5.dp))
                        BasicText(
                            text = stringResource(R.string.spatial_next_departure),
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = (11.5f * Ink.effectiveScale).sp,
                                letterSpacing = 0.3.sp,
                                color = accent,
                            ),
                            maxLines = 1,
                        )
                    }
                    if (co.isNotBlank() && co != "LRT" && co != "MTR") {
                        Spacer(Modifier.height(3.dp))
                        Box(Modifier.alpha(0.82f)) {
                            OperatorMark(co, theme.inkSecondary, 11.dp)
                        }
                    }
                }
                if (Ink.voiceAnnounce) {
                    val btnSize = if (Ink.largeTouch || Ink.isElder) 46.dp else 38.dp
                    Box(
                        modifier = Modifier
                            .size(btnSize)
                            .clip(CircleShape)
                            .background(theme.wellBg)
                            .border(0.75.dp, theme.hairline, CircleShape)
                            .semantics {
                                contentDescription = speakCd
                                role = Role.Button
                            }
                            .clickable(remember { MutableInteractionSource() }, null) {
                                TransitHaptics.confirm(context, Ink.hapticFeedback)
                                TransitSpeech.speak(context, heroSummary, Ink.lang)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Glyph(Glyphs.voice, null, theme.ink, 16.dp)
                    }
                    Spacer(Modifier.width(6.dp))
                }
                if (row.flip != null) {
                    val btnSize = if (Ink.largeTouch || Ink.isElder) 46.dp else 38.dp
                    Box(
                        modifier = Modifier
                            .size(btnSize)
                            .graphicsLayer { rotationZ = flipRot }
                            .clip(CircleShape)
                            .background(theme.wellBg)
                            .border(0.75.dp, theme.hairline, CircleShape)
                            .semantics {
                                contentDescription = flipCd
                                role = Role.Button
                            }
                            .clickable(remember { MutableInteractionSource() }, null) {
                                TransitHaptics.confirm(context, Ink.hapticFeedback)
                                flipTurns += 1
                                onFlip(row.flip)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Glyph(Glyphs.bothWays, null, theme.ink, 16.dp)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Main Split: Destination & Stop on left, Giant Instrument Countdown on right
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(Modifier.weight(1f)) {
                    if (bound.isNotBlank()) {
                        BasicText(
                            text = row.dest.ifBlank { bound },
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Bold,
                                fontSize = (19f * Ink.effectiveScale).sp,
                                letterSpacing = (-0.4).sp,
                                color = theme.ink,
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    Row(
                        modifier = Modifier
                            .clip(PillShape)
                            .background(theme.wellBg)
                            .border(0.6.dp, theme.hairline, PillShape)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Glyph(Glyphs.stopPole, null, theme.inkSecondary, 12.dp)
                        Spacer(Modifier.width(5.dp))
                        val stopMeta = if (row.meters > 0) "${row.stop} · ${formatMeters(row.meters)}" else row.stop
                        BasicText(
                            text = stopMeta,
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Medium,
                                fontSize = (12f * Ink.effectiveScale).sp,
                                color = theme.inkSecondary,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))

                SpatialEtaReadout(
                    state = row.state,
                    etas = row.etas,
                    accentColor = accent,
                    large = true,
                    onHelp = onHelp,
                )
            }

            Spacer(Modifier.height(14.dp))

            // Sleek Arrival Urgency Progress Rail
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(PillShape)
                    .background(theme.wellBg),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(urgencyFraction)
                        .fillMaxHeight()
                        .clip(PillShape)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(accent.copy(alpha = 0.65f), accent),
                            ),
                        ),
                )
            }
        }
    }
}

@Composable
private fun SpatialBentoDepartureTile(
    row: Arrival,
    onFlip: (Flip) -> Unit,
    onOpen: () -> Unit,
) {
    val theme = rememberSpatialTheme()
    val co = (row.focus as? RouteFocus.Bus)?.route?.co.orEmpty()
    val accent = spatialOperatorColor(co, theme.accent)
    val primaryMin = row.etas.firstOrNull { it.minutes != null }?.minutes
    val secondaryMin = row.etas.mapNotNull { it.minutes }.getOrNull(1)

    SpatialGlassDeck(
        modifier = Modifier.width(166.dp),
        cornerRadius = 24.dp,
        interactive = true,
        elevation = 8.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(remember { MutableInteractionSource() }, null, onClick = onOpen)
                .padding(14.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SpatialRouteSquircle(code = row.route, accentColor = accent)
                if (row.flip != null) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(theme.wellBg)
                            .border(0.6.dp, theme.hairline, CircleShape)
                            .clickable(remember { MutableInteractionSource() }, null) { onFlip(row.flip) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Glyph(Glyphs.bothWays, stringResource(R.string.cd_flip), theme.inkSecondary, 13.5.dp)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            BasicText(
                text = row.dest.ifBlank { row.stop },
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = (14.5f * Ink.effectiveScale).sp,
                    color = theme.ink,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            BasicText(
                text = if (row.meters > 0) "${row.stop} · ${formatMeters(row.meters)}" else row.stop,
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Normal,
                    fontSize = (11.5f * Ink.effectiveScale).sp,
                    color = theme.inkSecondary,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(12.dp))

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                when (row.state) {
                    EtaState.Loading -> ShimmerBox(width = 48.dp, height = 26.dp, radius = 8.dp)
                    EtaState.Failed -> BasicText("–", style = Ink.arrivalEta.copy(color = theme.inkSecondary))
                    EtaState.Ready -> {
                        if (primaryMin == null) {
                            BasicText(
                                stringResource(R.string.none),
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = (13f * Ink.effectiveScale).sp,
                                    color = theme.inkSecondary,
                                ),
                            )
                        } else if (primaryMin <= 1) {
                            Row(
                                Modifier
                                    .clip(PillShape)
                                    .background(accent)
                                    .padding(horizontal = 9.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                LivePulseDot(active = true, size = 5.dp, color = Color.White)
                                Spacer(Modifier.width(4.dp))
                                AnimatedEtaText(
                                    "${primaryMin}′",
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = (15.5f * Ink.effectiveScale).sp,
                                        color = Color.White,
                                        fontFeatureSettings = "tnum",
                                    ),
                                )
                            }
                        } else {
                            AnimatedEtaText(
                                text = "${primaryMin}′",
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (24f * Ink.effectiveScale).sp,
                                    letterSpacing = (-0.8).sp,
                                    color = theme.ink,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        }
                    }
                }
                if (secondaryMin != null) {
                    BasicText(
                        text = "${secondaryMin}′",
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (12.5f * Ink.effectiveScale).sp,
                            color = theme.inkSecondary,
                            fontFeatureSettings = "tnum",
                        ),
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SpatialBusDeckRow(
    row: Arrival,
    onFlip: (Flip) -> Unit,
    onHelp: (Help) -> Unit,
    onOpen: () -> Unit,
) {
    val theme = rememberSpatialTheme()
    val co = (row.focus as? RouteFocus.Bus)?.route?.co.orEmpty()
    val accent = spatialOperatorColor(co, theme.accent)
    val hasBusLogo = co.isNotBlank() && co != "LRT" && co != "MTR"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(remember { MutableInteractionSource() }, null, onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = if (Ink.isElder) 15.dp else 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.width(62.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SpatialRouteSquircle(
                code = row.route,
                accentColor = accent,
                modifier = Modifier.fillMaxWidth(),
            )
            if (hasBusLogo) {
                Spacer(Modifier.height(4.dp))
                Box(Modifier.alpha(0.75f)) {
                    OperatorMark(co, theme.inkSecondary, 9.5.dp)
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = row.dest.ifBlank { row.stop },
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = (15.5f * Ink.effectiveScale).sp,
                        color = theme.ink,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!Ink.isElder && row.help != null) {
                    Spacer(Modifier.width(6.dp))
                    HelpMark { onHelp(row.help) }
                }
            }
            if (row.flip != null) {
                Spacer(Modifier.height(5.dp))
                Row(
                    modifier = Modifier
                        .clip(PillShape)
                        .background(theme.wellBg)
                        .border(0.55.dp, theme.hairline, PillShape)
                        .clickable(remember { MutableInteractionSource() }, null) { onFlip(row.flip) }
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Glyph(Glyphs.bothWays, stringResource(R.string.cd_flip), theme.inkSecondary, 11.dp)
                    Spacer(Modifier.width(4.dp))
                    BasicText(
                        text = stringResource(R.string.tool_flip),
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Medium,
                            fontSize = (10.5f * Ink.effectiveScale).sp,
                            color = theme.inkSecondary,
                        ),
                    )
                }
            }
        }

        Spacer(Modifier.width(10.dp))

        SpatialEtaReadout(
            state = row.state,
            etas = row.etas,
            accentColor = accent,
            large = false,
            onHelp = onHelp,
        )
    }
}

/**
 * Rebuilt iOS 26 Spatial MTR & Light Rail Home:
 * - Masthead with inline circular Local Rail Map & National Metro floating orbs.
 * - Station-Grouped Spatial Decks with authentic official Hong Kong MTR line-color pillars!
 */
@Composable
internal fun SpatialMtrHome(model: AppModel) {
    val theme = rememberSpatialTheme()
    val listState = rememberLazyListState()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val heavy = remember(model.mtr, model.lat, model.lng, model.mtrOrder) {
        mtrArrivals(model.mtr, model.lat, model.lng, model.sidePlain)
    }
    val lightRows = remember(model.lrt, model.lat, model.lng, model.shownBound, model.boundState, model.boundEta, model.etaOrder) {
        busArrivals(model.lrt, model.lat, model.lng, model.shownBound, model.boundState, model.boundEta, model.statePlain, model.etaPlain)
    }
    val rows = remember(heavy, lightRows) { (heavy + lightRows).byLiveEtaThenDistance() }

    val groupedStations = remember(rows) {
        val map = LinkedHashMap<String, MutableList<Arrival>>()
        for (r in rows) {
            map.getOrPut(r.stop) { ArrayList() }.add(r)
        }
        map.entries.map { (stationName, list) ->
            val minMeters = list.minOfOrNull { it.meters } ?: 0
            Triple(stationName, minMeters, list.toList())
        }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                top = statusTop + SpatialTopOverlayClearance,
                bottom = navBottom + SpatialBottomOverlayClearance,
            ),
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
        ) {
            item(key = "sp-mtr-head") {
                SpatialMasthead(
                    title = stringResource(R.string.spatial_rail_live),
                    eyebrow = if (groupedStations.isNotEmpty()) {
                        stringResource(R.string.spatial_stops_count, groupedStations.size)
                    } else null,
                )
            }
            item(key = "sp-mtr-entry-split") {
                SpatialMetroEntrySplitCard(
                    onNation = { model.openNation() },
                    onLocal = { model.openLocalMap() },
                    modifier = Modifier.padding(bottom = 14.dp),
                )
            }

            if (rows.isEmpty()) {
                if (!model.started || model.refreshing) {
                    item(key = "sp-mtr-skel") { SpatialDeckSkeleton(4) }
                } else {
                    item(key = "sp-mtr-empty") {
                        EmptyStateCard(Glyphs.mtr, stringResource(R.string.empty_rail))
                    }
                }
            } else {
                items(groupedStations, key = { "rail-sta-${it.first}" }, contentType = { "railDeck" }) { (stationName, meters, stationRows) ->
                    Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 6.dp, end = 6.dp, bottom = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Glyph(Glyphs.mtr, null, theme.inkSecondary, 14.dp)
                            Spacer(Modifier.width(6.dp))
                            BasicText(
                                text = stationName,
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (14.5f * Ink.effectiveScale).sp,
                                    color = theme.ink,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (meters > 0) {
                                Spacer(Modifier.width(8.dp))
                                BasicText(
                                    text = formatMeters(meters),
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = (12f * Ink.effectiveScale).sp,
                                        color = theme.inkSecondary,
                                        fontFeatureSettings = "tnum",
                                    ),
                                )
                            }
                            if (!Ink.isElder) {
                                Spacer(Modifier.width(6.dp))
                                HelpMark { model.help = Help.MtrGeo }
                            }
                        }
                        val railChunks = if (theme.isGlass && stationRows.size > 6) stationRows.chunked(6) else listOf(stationRows)
                        railChunks.forEachIndexed { cIdx, chunk ->
                            if (cIdx > 0) Spacer(Modifier.height(10.dp))
                            SpatialDeckColumn(cornerRadius = 26.dp) {
                                chunk.forEachIndexed { idx, row ->
                                    if (idx > 0) SpatialInsetHairline(startIndent = 30.dp)
                                    SpatialRailDeckRow(
                                        row = row.shown(model),
                                        onFlip = { flipOf(model, it) },
                                        onHelp = { model.help = it },
                                        onOpen = { row.focus?.let { model.openDetail(it) } },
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
private fun SpatialRailDeckRow(
    row: Arrival,
    onFlip: (Flip) -> Unit,
    onHelp: (Help) -> Unit,
    onOpen: () -> Unit,
) {
    val theme = rememberSpatialTheme()
    val lineColor = when (val f = row.focus) {
        is RouteFocus.Mtr -> spatialMtrLineColor(f.code)
        is RouteFocus.Bus -> spatialMtrLineColor("LRT")
        else -> theme.accent
    }
    val isLrt = row.focus is RouteFocus.Bus

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(remember { MutableInteractionSource() }, null, onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = if (Ink.isElder) 15.dp else 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Authentic official HK MTR line-color accent pillar
        Box(
            Modifier
                .width(5.dp)
                .height(38.dp)
                .clip(PillShape)
                .background(lineColor),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isLrt) {
                    SpatialRouteSquircle(code = row.route, accentColor = lineColor)
                    Spacer(Modifier.width(8.dp))
                } else {
                    BasicText(
                        text = row.route,
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Bold,
                            fontSize = (15.5f * Ink.effectiveScale).sp,
                            color = theme.ink,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                if (row.flip != null) {
                    Row(
                        modifier = Modifier
                            .clip(PillShape)
                            .background(theme.wellBg)
                            .border(0.55.dp, theme.hairline, PillShape)
                            .clickable(remember { MutableInteractionSource() }, null) { onFlip(row.flip) }
                            .padding(horizontal = 7.dp, vertical = 2.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Glyph(Glyphs.bothWays, stringResource(R.string.cd_flip), theme.inkSecondary, 11.dp)
                    }
                }
            }
            if (row.dest.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                BasicText(
                    text = stringResource(R.string.bound_to, row.dest),
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Medium,
                        fontSize = (13f * Ink.effectiveScale).sp,
                        color = theme.inkSecondary,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        SpatialEtaReadout(
            state = row.state,
            etas = row.etas,
            accentColor = lineColor,
            large = false,
            onHelp = onHelp,
        )
    }
}

@Composable
private fun SpatialHeroSkeleton() {
    SpatialGlassDeck(modifier = Modifier.fillMaxWidth(), cornerRadius = 30.dp) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                ShimmerBox(width = 72.dp, height = 34.dp, radius = 14.dp)
                ShimmerBox(width = 36.dp, height = 36.dp, radius = 999.dp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShimmerBox(width = 140.dp, height = 20.dp, radius = 7.dp)
                    ShimmerBox(width = 110.dp, height = 22.dp, radius = 999.dp)
                }
                ShimmerBox(width = 74.dp, height = 42.dp, radius = 10.dp)
            }
            ShimmerBox(width = 240.dp, height = 4.dp, radius = 999.dp)
        }
    }
}

@Composable
private fun SpatialDeckSkeleton(count: Int) {
    SpatialDeckColumn(cornerRadius = 26.dp) {
        repeat(count) { i ->
            if (i > 0) SpatialInsetHairline(startIndent = 78.dp)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShimmerBox(width = 58.dp, height = 28.dp, radius = 12.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ShimmerBox(width = 130.dp, height = 16.dp, radius = 6.dp)
                    ShimmerBox(width = 72.dp, height = 14.dp, radius = 999.dp)
                }
                ShimmerBox(width = 48.dp, height = 26.dp, radius = 8.dp)
            }
        }
    }
}

@Composable
private fun SpatialMetroEntrySplitCard(
    onNation: () -> Unit,
    onLocal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = rememberSpatialTheme()
    val dividerColor = if (theme.isGlass) theme.rimLight else theme.hairline
    val scale = Ink.effectiveScale.coerceIn(1f, 1.32f)
    val halfPadH = if (Ink.isElder) 12.dp else 14.dp
    val iconBox = if (Ink.isElder) 38.dp else 36.dp

    SpatialDeckColumn(modifier = modifier, cornerRadius = 26.dp) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = if (Ink.isElder) 10.dp else 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph(Glyphs.map, null, theme.accent, if (Ink.isElder) 16.dp else 14.dp)
            Spacer(Modifier.width(7.dp))
            BasicText(
                text = stringResource(R.string.rail_view_all),
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = (12.5f * scale).sp,
                    color = theme.inkSecondary,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(Modifier.fillMaxWidth().height(0.75.dp).background(dividerColor))
        Row(
            Modifier
                .fillMaxWidth()
                .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left half: National
            Row(
                Modifier
                    .weight(1f)
                    .clickable(remember { MutableInteractionSource() }, null, onClick = onNation)
                    .padding(horizontal = halfPadH, vertical = if (Ink.isElder) 16.dp else 15.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(iconBox)
                        .clip(CircleShape)
                        .background(theme.accentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Glyph(Glyphs.globe, null, theme.accent, if (Ink.isElder) 20.dp else 18.dp)
                }
                Spacer(Modifier.width(if (Ink.isElder) 8.dp else 10.dp))
                Column(Modifier.weight(1f)) {
                    BasicText(
                        text = stringResource(R.string.rail_scope_nation),
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Bold,
                            fontSize = (16f * scale).sp,
                            color = theme.ink,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    BasicText(
                        text = stringResource(R.string.rail_nation),
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Medium,
                            fontSize = (11.5f * scale).sp,
                            color = theme.inkSecondary,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!Ink.isElder) {
                    Glyph(Glyphs.chevronRight, null, theme.inkSecondary, 15.dp)
                }
            }
            Box(
                Modifier
                    .width(0.75.dp)
                    .height(if (Ink.isElder) 50.dp else 44.dp)
                    .background(dividerColor),
            )
            // Right half: Local HK
            Row(
                Modifier
                    .weight(1f)
                    .clickable(remember { MutableInteractionSource() }, null, onClick = onLocal)
                    .padding(horizontal = halfPadH, vertical = if (Ink.isElder) 16.dp else 15.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(iconBox)
                        .clip(CircleShape)
                        .background(theme.accentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Glyph(Glyphs.mtr, null, theme.accent, if (Ink.isElder) 20.dp else 18.dp)
                }
                Spacer(Modifier.width(if (Ink.isElder) 8.dp else 10.dp))
                Column(Modifier.weight(1f)) {
                    BasicText(
                        text = stringResource(R.string.rail_scope_local),
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Bold,
                            fontSize = (16f * scale).sp,
                            color = theme.ink,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    BasicText(
                        text = stringResource(R.string.rail_pair),
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Medium,
                            fontSize = (11.5f * scale).sp,
                            color = theme.inkSecondary,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!Ink.isElder) {
                    Glyph(Glyphs.chevronRight, null, theme.inkSecondary, 15.dp)
                }
            }
        }
    }
}
