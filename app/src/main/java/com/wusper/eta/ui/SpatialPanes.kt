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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.components.GlassInput
import com.onemorethink.liquidglass.components.GlassInputSize
import com.onemorethink.liquidglass.components.LocalGlassToast
import com.onemorethink.liquidglass.engine.LocalGlassBackdrop
import com.wusper.eta.R
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.EtaState
import com.wusper.eta.data.FavRoute
import com.wusper.eta.data.Help
import com.wusper.eta.data.RideLeg
import com.wusper.eta.data.Route
import com.wusper.eta.data.RouteFocus
import com.wusper.eta.data.SearchMode
import com.wusper.eta.data.TripPlan
import com.wusper.eta.data.boardingFare
import com.wusper.eta.data.formatMeters

/**
 * Rebuilt iOS 26 Spatial Saved & Recent Pane:
 * - 2-Column Apple Widget–style Bento Grid for pinned favorite routes (4–6 visible at once!).
 * - Horizontal scrollable glass pill carousel for Recent Routes below.
 */
@Composable
internal fun SpatialSavedPane(model: AppModel) {
    val theme = rememberSpatialTheme()
    val toast = LocalGlassToast.current
    val listState = rememberLazyListState()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val favRows = remember(model.savedRoutes, model.favOrder) {
        model.savedRoutes.map { fav ->
            val slots = model.favPlain[fav.id]
            Arrival(
                key = fav.id,
                route = fav.title,
                dest = fav.dest,
                stop = fav.stopName,
                state = if (slots == null) EtaState.Loading else EtaState.Ready,
                etas = slots.orEmpty(),
                help = null,
                flip = null,
                focus = if (fav.line.isNotBlank()) {
                    RouteFocus.Mtr(fav.line, fav.title, fav.side, fav.stopId)
                } else {
                    RouteFocus.Bus(fav.asRoute(), fav.stopId)
                },
                meters = 0,
                icon = if (fav.line.isNotBlank()) Glyphs.mtr else modeIcon(fav.co),
                live = Live.Fav,
                favId = fav.id,
            )
        }.byLiveEtaThenDistance()
    }
    val favPairs = remember(favRows) { favRows.chunked(2) }
    val recents = model.recentRoutes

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
            item(key = "sp-saved-head") {
                SpatialMasthead(
                    title = stringResource(R.string.spatial_saved_pinned),
                    eyebrow = if (favRows.isNotEmpty()) stringResource(R.string.spatial_nearby_count, favRows.size) else null,
                )
            }

            if (favRows.isEmpty()) {
                item(key = "sp-saved-empty") {
                    EmptyStateCard(
                        icon = Glyphs.saved,
                        title = stringResource(R.string.empty_saved_title),
                        subtitle = stringResource(R.string.empty_saved_hint),
                    )
                }
            } else {
                itemsIndexed(favPairs, key = { idx, pair -> "fav-pair-$idx-${pair.first().key}" }) { _, pair ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEach { item ->
                            SpatialSavedBentoCard(
                                row = item.shown(model),
                                modifier = Modifier.weight(1f),
                                onUnfav = {
                                    item.favId?.let { id ->
                                        model.removeSavedRoute(id)
                                        if (Ink.isLiquidGlass) {
                                            toast?.show(title = item.route, description = item.stop, durationMs = 1600L, gather = false)
                                        }
                                    }
                                },
                                onOpen = { item.focus?.let { model.openDetail(it) } },
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            if (recents.isNotEmpty()) {
                item(key = "sp-recent-head") {
                    SpatialSectionEyebrow(
                        icon = Glyphs.recent,
                        title = stringResource(R.string.sec_recent),
                        badge = "${recents.size}",
                        trailing = {
                            Row(
                                modifier = Modifier
                                    .clip(PillShape)
                                    .background(theme.wellBg)
                                    .border(0.6.dp, theme.hairline, PillShape)
                                    .clickable(remember { MutableInteractionSource() }, null) { model.clearRecentRoutes() }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Glyph(Glyphs.clear, stringResource(R.string.cd_clear), theme.inkSecondary, 13.dp)
                                Spacer(Modifier.width(4.dp))
                                BasicText(
                                    stringResource(R.string.cd_clear),
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = (11.5f * Ink.effectiveScale).sp,
                                        color = theme.inkSecondary,
                                    ),
                                )
                            }
                        },
                    )
                }
                item(key = "sp-recent-strip") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 2.dp),
                    ) {
                        items(recents, key = { "sp-rc-${it.id}" }) { item ->
                            SpatialRecentChipCard(
                                item = item,
                                onClick = { model.openRecentRoute(item) },
                                onRemove = { model.removeRecentRoute(item.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpatialSavedBentoCard(
    row: Arrival,
    modifier: Modifier = Modifier,
    onUnfav: () -> Unit,
    onOpen: () -> Unit,
) {
    val theme = rememberSpatialTheme()
    val accent = when (val f = row.focus) {
        is RouteFocus.Mtr -> spatialMtrLineColor(f.code)
        is RouteFocus.Bus -> spatialOperatorColor(f.route.co, theme.accent)
        else -> theme.accent
    }
    val primaryMin = row.etas.firstOrNull { it.minutes != null }?.minutes
    val secondaryMin = row.etas.mapNotNull { it.minutes }.getOrNull(1)

    SpatialGlassDeck(
        modifier = modifier,
        cornerRadius = 24.dp,
        interactive = true,
        elevation = 10.dp,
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
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(theme.accentSoft)
                        .clickable(remember { MutableInteractionSource() }, null, onClick = onUnfav),
                    contentAlignment = Alignment.Center,
                ) {
                    Glyph(Glyphs.favOn, stringResource(R.string.cd_fav_on), theme.accent, 13.5.dp)
                }
            }

            Spacer(Modifier.height(12.dp))

            BasicText(
                text = row.stop.ifBlank { row.dest },
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = (14.5f * Ink.effectiveScale).sp,
                    color = theme.ink,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (row.dest.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                BasicText(
                    text = stringResource(R.string.bound_to, row.dest),
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Normal,
                        fontSize = (11.5f * Ink.effectiveScale).sp,
                        color = theme.inkSecondary,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(14.dp))

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                when (row.state) {
                    EtaState.Loading -> ShimmerBox(width = 50.dp, height = 28.dp, radius = 8.dp)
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
                                        fontSize = (16f * Ink.effectiveScale).sp,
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
                                    fontSize = (28f * Ink.effectiveScale).sp,
                                    letterSpacing = (-0.9).sp,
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
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SpatialRecentChipCard(
    item: FavRoute,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val theme = rememberSpatialTheme()
    val accent = if (item.line.isNotBlank()) spatialMtrLineColor(item.line) else spatialOperatorColor(item.co, theme.accent)
    SpatialGlassDeck(
        cornerRadius = 20.dp,
        interactive = true,
        elevation = 6.dp,
    ) {
        Row(
            modifier = Modifier
                .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
                .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SpatialRouteSquircle(code = item.title.ifBlank { item.route }, accentColor = accent)
            if (item.stopName.isNotBlank() || item.dest.isNotBlank()) {
                Spacer(Modifier.width(8.dp))
                Column(Modifier.widthIn(max = 132.dp)) {
                    if (item.dest.isNotBlank()) {
                        BasicText(
                            text = item.dest,
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = (13f * Ink.effectiveScale).sp,
                                color = theme.ink,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (item.stopName.isNotBlank()) {
                        BasicText(
                            text = item.stopName,
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Normal,
                                fontSize = (11f * Ink.effectiveScale).sp,
                                color = theme.inkSecondary,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(theme.wellBg)
                    .clickable(remember { MutableInteractionSource() }, null, onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(Glyphs.close, stringResource(R.string.cd_clear), theme.inkSecondary, 12.dp)
            }
        }
    }
}

/**
 * Rebuilt iOS 26 Spotlight Search Pane:
 * - Unified floating glass search capsule + inline segmented pill mode switcher.
 * - Quick Recent & Nearby route suggestion chips when input is empty.
 * - Inset-grouped glass result decks.
 */
@Composable
internal fun SpatialSearchPane(model: AppModel) {
    val theme = rememberSpatialTheme()
    val routeMode = model.searchMode == SearchMode.Route
    val listState = rememberLazyListState()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listed = if (routeMode) model.foundRoutes.isNotEmpty() else model.foundStops.isNotEmpty() || model.foundMtr.isNotEmpty()

    val quickNearby = remember(model.stops) {
        model.stops.flatMap { it.routes }.distinctBy { "${it.co}|${it.route}|${it.dir}" }.take(8)
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(statusTop + SpatialTopOverlayClearance))

            SpatialMasthead(title = stringResource(R.string.spatial_search_title))

            // Unified Spotlight Input Capsule
            if (theme.isGlass) {
                val frostedBackdrop = LocalLiquidFrostedBackdrop.current ?: LocalGlassBackdrop.current
                CompositionLocalProvider(LocalGlassBackdrop provides frostedBackdrop) {
                    GlassInput(
                        value = model.query,
                        onValueChange = { model.onQuery(it) },
                        placeholder = stringResource(if (routeMode) R.string.hint_route else R.string.hint_stop),
                        size = GlassInputSize.Lg,
                        maxWidth = Dp.Unspecified,
                        tint = if (theme.isDark) 0.38f else 0.44f,
                        blur = 0f,
                        optics = LiquidGlassOpticalPresets.Field,
                        leadingIcon = { Glyph(Glyphs.search, null, theme.ink, 18.dp) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                SpatialChromeCapsule(
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    cornerRadius = 999.dp,
                    elevation = 10.dp,
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Glyph(Glyphs.search, null, theme.inkSecondary, 18.dp)
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (model.query.isEmpty()) {
                                BasicText(
                                    stringResource(if (routeMode) R.string.hint_route else R.string.hint_stop),
                                    style = TextStyle(fontSize = (15f * Ink.effectiveScale).sp, color = theme.inkSecondary),
                                )
                            }
                            BasicTextField(
                                value = model.query,
                                onValueChange = { model.onQuery(it) },
                                textStyle = TextStyle(fontSize = (15f * Ink.effectiveScale).sp, color = theme.ink),
                                singleLine = true,
                                cursorBrush = SolidColor(theme.accent),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (model.query.isNotEmpty()) {
                            Box(
                                Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(theme.wellBg)
                                    .clickable(remember { MutableInteractionSource() }, null) { model.onQuery("") },
                                contentAlignment = Alignment.Center,
                            ) {
                                Glyph(Glyphs.close, stringResource(R.string.cd_clear), theme.ink, 13.dp)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Compact iOS 26 Segmented Pill Mode Toggle
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SpatialModeChip(
                    icon = Glyphs.routeCol,
                    label = stringResource(R.string.search_route),
                    selected = routeMode,
                    modifier = Modifier.weight(1f),
                ) { model.chooseSearch(SearchMode.Route) }
                SpatialModeChip(
                    icon = Glyphs.stopPole,
                    label = stringResource(R.string.search_stop),
                    selected = !routeMode,
                    modifier = Modifier.weight(1f),
                ) { model.chooseSearch(SearchMode.StopName) }
            }

            Spacer(Modifier.height(10.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = navBottom + SpatialBottomOverlayClearance),
            ) {
                if (model.query.isBlank()) {
                    if (model.recentRoutes.isNotEmpty() || quickNearby.isNotEmpty()) {
                        item(key = "sp-search-quick-head") {
                            SpatialSectionEyebrow(
                                icon = Glyphs.sparkle,
                                title = stringResource(R.string.spatial_search_quick),
                            )
                        }
                        if (quickNearby.isNotEmpty()) {
                            item(key = "sp-search-quick-row") {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(vertical = 2.dp),
                                ) {
                                    items(quickNearby, key = { "qn-${it.key}" }) { r ->
                                        val acc = spatialOperatorColor(r.co, theme.accent)
                                        SpatialGlassDeck(cornerRadius = 18.dp, interactive = true, elevation = 6.dp) {
                                            Row(
                                                Modifier
                                                    .clickable(remember { MutableInteractionSource() }, null) { model.openRoute(r) }
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                SpatialRouteSquircle(code = r.route, accentColor = acc)
                                                if (r.dest.isNotBlank()) {
                                                    Spacer(Modifier.width(7.dp))
                                                    BasicText(
                                                        r.dest,
                                                        style = TextStyle(
                                                            fontSize = (12.5f * Ink.effectiveScale).sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = theme.ink,
                                                        ),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.widthIn(max = 108.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (model.recentRoutes.isNotEmpty()) {
                            item(key = "sp-search-recents-deck") {
                                Spacer(Modifier.height(12.dp))
                                SpatialDeckColumn(cornerRadius = 24.dp) {
                                    model.recentRoutes.take(6).forEachIndexed { idx, fav ->
                                        if (idx > 0) SpatialInsetHairline(startIndent = 64.dp)
                                        val acc = if (fav.line.isNotBlank()) spatialMtrLineColor(fav.line) else spatialOperatorColor(fav.co, theme.accent)
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .clickable(remember { MutableInteractionSource() }, null) { model.openRecentRoute(fav) }
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            SpatialRouteSquircle(code = fav.title.ifBlank { fav.route }, accentColor = acc)
                                            Spacer(Modifier.width(12.dp))
                                            Column(Modifier.weight(1f)) {
                                                BasicText(
                                                    fav.dest.ifBlank { fav.stopName },
                                                    style = TextStyle(fontSize = (14.5f * Ink.effectiveScale).sp, fontWeight = FontWeight.SemiBold, color = theme.ink),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (fav.stopName.isNotBlank() && fav.dest.isNotBlank()) {
                                                    BasicText(
                                                        fav.stopName,
                                                        style = TextStyle(fontSize = (12f * Ink.effectiveScale).sp, color = theme.inkSecondary),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            Glyph(Glyphs.chevronRight, null, theme.inkSecondary, 15.dp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (model.searching && !listed) {
                        item(key = "sp-s-load") {
                            SpatialStatusCard(stringResource(R.string.search_loading))
                        }
                    } else if (model.searchFailed && !listed) {
                        item(key = "sp-s-fail") { FailLine { model.retrySearch() } }
                    } else if (!model.searching && !listed) {
                        item(key = "sp-s-empty") {
                            SpatialStatusCard(stringResource(R.string.search_empty))
                        }
                    }
                    if (routeMode && model.foundRoutes.isNotEmpty()) {
                        item(key = "sp-s-routes") {
                            SpatialDeckColumn(cornerRadius = 26.dp) {
                                model.foundRoutes.forEachIndexed { idx, route ->
                                    if (idx > 0) SpatialInsetHairline(startIndent = 72.dp)
                                    SpatialSearchRouteItem(route) { model.openRoute(route) }
                                }
                            }
                        }
                    } else if (!routeMode) {
                        if (model.foundStops.isNotEmpty()) {
                            item(key = "sp-s-stops") {
                                SpatialDeckColumn(cornerRadius = 26.dp) {
                                    model.foundStops.forEachIndexed { idx, stop ->
                                        if (idx > 0) SpatialInsetHairline(startIndent = 56.dp)
                                        SpatialSearchPlaceItem(Glyphs.stopPole, stop.name, stop.nameEn) {
                                            model.openStop(stop)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                            }
                        }
                        if (model.foundMtr.isNotEmpty()) {
                            item(key = "sp-s-mtr") {
                                SpatialDeckColumn(cornerRadius = 26.dp) {
                                    model.foundMtr.forEachIndexed { idx, station ->
                                        if (idx > 0) SpatialInsetHairline(startIndent = 56.dp)
                                        SpatialSearchPlaceItem(Glyphs.mtr, station.name, station.nameEn) {
                                            model.openRailStationFromSearch("MTR", station.sta)
                                        }
                                    }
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
private fun SpatialModeChip(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val theme = rememberSpatialTheme()
    val bg = if (selected) theme.accent else theme.wellBg
    val fg = if (selected) Color.White else theme.ink
    Row(
        modifier = modifier
            .clip(PillShape)
            .background(bg)
            .border(0.75.dp, if (selected) Color.White.copy(alpha = 0.34f) else theme.hairline, PillShape)
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Glyph(icon, null, fg, 15.dp)
        Spacer(Modifier.width(6.dp))
        BasicText(
            label,
            style = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = (13f * Ink.effectiveScale).sp,
                color = fg,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun SpatialStatusCard(text: String) {
    val theme = rememberSpatialTheme()
    SpatialGlassDeck(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Glyph(Glyphs.info, null, theme.inkSecondary, 16.dp)
            Spacer(Modifier.width(10.dp))
            BasicText(text, style = TextStyle(fontSize = (14f * Ink.effectiveScale).sp, color = theme.ink))
        }
    }
}

@Composable
private fun SpatialSearchRouteItem(route: Route, onClick: () -> Unit) {
    val theme = rememberSpatialTheme()
    val accent = spatialOperatorColor(route.co, theme.accent)
    val bound = if (route.dest.isBlank()) "" else stringResource(R.string.bound_to, route.dest)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpatialRouteSquircle(code = route.route, accentColor = accent, modifier = Modifier.widthIn(min = 52.dp))
        Spacer(Modifier.width(12.dp))
        BasicText(
            text = bound.ifBlank { route.co },
            style = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
                fontSize = (14.5f * Ink.effectiveScale).sp,
                color = theme.ink,
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Glyph(Glyphs.chevronRight, null, theme.inkSecondary, 15.dp)
    }
}

@Composable
private fun SpatialSearchPlaceItem(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    val theme = rememberSpatialTheme()
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(theme.wellBg),
            contentAlignment = Alignment.Center,
        ) {
            Glyph(icon, null, theme.ink, 16.dp)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            BasicText(
                title,
                style = TextStyle(fontSize = (15f * Ink.effectiveScale).sp, fontWeight = FontWeight.SemiBold, color = theme.ink),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank() && !subtitle.equals(title, ignoreCase = true)) {
                BasicText(
                    subtitle,
                    style = TextStyle(fontSize = (12f * Ink.effectiveScale).sp, color = theme.inkSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Glyph(Glyphs.chevronRight, null, theme.inkSecondary, 15.dp)
    }
}

/**
 * Rebuilt iOS 26 Journey Planner:
 * - Connected vertical origin -> destination node timeline card with straddling circular Swap orb.
 * - Full-width Sapphire primary CTA pill + Apple Maps–style color-coded leg timeline result.
 */
@Composable
internal fun SpatialNavPane(model: AppModel) {
    val theme = rememberSpatialTheme()
    val ready = model.origin != null && model.dest != null && model.navHits.isEmpty()
    val hereLabel = stringResource(R.string.here)
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val showHere = model.lat != 0.0 && model.lng != 0.0 && (model.origin == null || model.dest == null)

    var swapTurns by remember { mutableIntStateOf(0) }
    val swapAngle by animateFloatAsState(
        targetValue = if (Ink.reduceMotion) 0f else swapTurns * 180f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "spatialSwapSpin",
    )

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(statusTop + SpatialTopOverlayClearance))

            SpatialMasthead(title = stringResource(R.string.spatial_nav_title))

            // Connected Origin -> Destination Glass Deck
            SpatialGlassDeck(modifier = Modifier.fillMaxWidth(), cornerRadius = 28.dp, elevation = 12.dp) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        // Left vertical origin -> destination visual node connector
                        Column(
                            modifier = Modifier.width(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                Modifier
                                    .size(11.dp)
                                    .clip(CircleShape)
                                    .background(if (model.origin != null) theme.liveGreen else theme.accent)
                                    .border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                            )
                            Spacer(Modifier.height(5.dp))
                            repeat(3) {
                                Box(
                                    Modifier
                                        .padding(vertical = 2.dp)
                                        .size(3.dp)
                                        .clip(CircleShape)
                                        .background(theme.inkSecondary.copy(alpha = 0.45f)),
                                )
                            }
                            Spacer(Modifier.height(5.dp))
                            Glyph(Glyphs.hereDest, null, if (model.dest != null) theme.accent else theme.inkSecondary, 15.dp)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            SpatialNavInlineField(
                                label = stringResource(R.string.origin),
                                value = model.originText,
                                chosen = model.origin != null,
                                onFocus = { model.focusNav("o") },
                                onValue = { model.editNav("o", it) },
                            )
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp)
                                    .height(0.75.dp)
                                    .background(theme.hairline),
                            )
                            SpatialNavInlineField(
                                label = stringResource(R.string.dest),
                                value = model.destText,
                                chosen = model.dest != null,
                                onFocus = { model.focusNav("d") },
                                onValue = { model.editNav("d", it) },
                            )
                        }
                        if (model.originText.isNotBlank() || model.destText.isNotBlank()) {
                            Spacer(Modifier.width(10.dp))
                            SpatialOrbButton(
                                icon = Glyphs.swap,
                                cd = stringResource(R.string.cd_swap),
                                size = 38.dp,
                                iconSize = 16.dp,
                                inScrollList = true,
                                modifier = Modifier.graphicsLayer { rotationZ = swapAngle },
                            ) {
                                swapTurns += 1
                                model.swapNav()
                            }
                        }
                    }

                    if (showHere || ready) {
                        Spacer(Modifier.height(14.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (showHere) {
                                val target = if (model.origin == null) "o" else "d"
                                Row(
                                    modifier = Modifier
                                        .clip(PillShape)
                                        .background(theme.wellBg)
                                        .border(0.7.dp, theme.hairline, PillShape)
                                        .clickable(remember { MutableInteractionSource() }, null) {
                                            model.useHereNav(target, hereLabel)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Glyph(Glyphs.locate, hereLabel, theme.accent, 15.dp)
                                    Spacer(Modifier.width(6.dp))
                                    BasicText(
                                        hereLabel,
                                        style = TextStyle(fontSize = (13f * Ink.effectiveScale).sp, fontWeight = FontWeight.SemiBold, color = theme.ink),
                                    )
                                }
                            }
                            if (ready) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(PillShape)
                                        .background(theme.accent)
                                        .border(0.85.dp, Color.White.copy(alpha = 0.36f), PillShape)
                                        .clickable(remember { MutableInteractionSource() }, null) { model.confirmNav() }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Glyph(Glyphs.go, stringResource(R.string.nav_confirm), Color.White, 16.dp)
                                    Spacer(Modifier.width(7.dp))
                                    BasicText(
                                        stringResource(R.string.spatial_plan_cta),
                                        style = TextStyle(fontSize = (14f * Ink.effectiveScale).sp, fontWeight = FontWeight.Bold, color = Color.White),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            val plan = model.plan
            when {
                model.navHits.isNotEmpty() -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = navBottom + SpatialBottomOverlayClearance),
                    ) {
                        item(key = "sp-nav-hits") {
                            SpatialDeckColumn(cornerRadius = 24.dp) {
                                model.navHits.forEachIndexed { idx, hit ->
                                    if (idx > 0) SpatialInsetHairline(startIndent = 56.dp)
                                    SpatialSearchPlaceItem(Glyphs.mapPin, hit.name, hit.nameEn) {
                                        model.pickNav(hit)
                                    }
                                }
                            }
                        }
                    }
                }
                model.planning -> {
                    SpatialGlassDeck(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LivePulseDot(active = true, size = 7.dp, color = theme.accent)
                                Spacer(Modifier.width(8.dp))
                                BasicText(
                                    stringResource(R.string.nav_planning),
                                    style = TextStyle(fontSize = (15f * Ink.effectiveScale).sp, fontWeight = FontWeight.SemiBold, color = theme.ink),
                                )
                            }
                            ShimmerBox(width = 170.dp, height = 22.dp, radius = 8.dp)
                            ShimmerBox(width = 230.dp, height = 14.dp, radius = 6.dp)
                        }
                    }
                }
                model.planFailed -> FailLine { model.confirmNav() }
                model.planUnavailable || plan?.mock == true -> {
                    SpatialGlassDeck(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Glyph(Glyphs.info, null, theme.inkSecondary, 18.dp)
                            Spacer(Modifier.width(10.dp))
                            BasicText(
                                stringResource(R.string.plan_none),
                                style = TextStyle(fontSize = (14.5f * Ink.effectiveScale).sp, color = theme.ink),
                                modifier = Modifier.weight(1f),
                            )
                            HelpMark { model.help = Help.Mock }
                        }
                    }
                }
                plan != null -> SpatialTripResult(plan, Modifier.weight(1f), navBottom)
            }
        }
    }
}

@Composable
private fun SpatialNavInlineField(
    label: String,
    value: String,
    chosen: Boolean,
    onFocus: () -> Unit,
    onValue: (String) -> Unit,
) {
    val theme = rememberSpatialTheme()
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 32.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            BasicText(
                label,
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = (15f * Ink.effectiveScale).sp,
                    color = theme.inkSecondary,
                ),
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValue,
            textStyle = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontSize = (15.5f * Ink.effectiveScale).sp,
                fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
                color = theme.ink,
            ),
            singleLine = true,
            cursorBrush = SolidColor(theme.accent),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { if (it.isFocused) onFocus() },
        )
    }
}

@Composable
private fun SpatialTripResult(plan: TripPlan, modifier: Modifier, navBottom: Dp) {
    val theme = rememberSpatialTheme()
    val durationText = if (plan.minutesMax > plan.minutes) {
        stringResource(R.string.nav_range, plan.minutes, plan.minutesMax)
    } else {
        stringResource(R.string.minutes_n, plan.minutes)
    }
    val fareText = boardingFare(plan.fare)?.let { stringResource(R.string.fare_total, it) }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = navBottom + SpatialBottomOverlayClearance),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "sp-trip-hero") {
            SpatialGlassDeck(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 26.dp,
                tinted = true,
                tintedColor = theme.accent,
                elevation = 12.dp,
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        BasicText(
                            durationText,
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Bold,
                                fontSize = (26f * Ink.effectiveScale).sp,
                                letterSpacing = (-0.7).sp,
                                color = Color.White,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                        Spacer(Modifier.height(4.dp))
                        val meta = buildList {
                            if (plan.walkMinutes > 0) add(stringResource(R.string.nav_walk_min, plan.walkMinutes))
                            if (plan.meters > 0) add(formatMeters(plan.meters))
                        }.joinToString(" · ")
                        if (meta.isNotBlank()) {
                            BasicText(
                                meta,
                                style = TextStyle(fontSize = (12.5f * Ink.effectiveScale).sp, color = Color.White.copy(alpha = 0.85f)),
                            )
                        }
                    }
                    if (fareText != null) {
                        Box(
                            Modifier
                                .clip(PillShape)
                                .background(Color.White.copy(alpha = 0.22f))
                                .border(0.75.dp, Color.White.copy(alpha = 0.38f), PillShape)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            BasicText(
                                fareText,
                                style = TextStyle(fontSize = (12.5f * Ink.effectiveScale).sp, fontWeight = FontWeight.SemiBold, color = Color.White),
                            )
                        }
                    }
                }
            }
        }
        if (plan.rides.isNotEmpty()) {
            item(key = "sp-trip-legs") {
                SpatialDeckColumn(cornerRadius = 26.dp) {
                    plan.rides.forEachIndexed { idx, leg ->
                        if (idx > 0) SpatialInsetHairline(startIndent = 56.dp)
                        SpatialRideLegRow(leg)
                    }
                }
            }
        }
    }
}

@Composable
private fun SpatialRideLegRow(leg: RideLeg) {
    val theme = rememberSpatialTheme()
    val (icon, color) = when (leg.kind) {
        "rail" -> Glyphs.mtr to Color(0xFF0071CE)
        "gmb" -> Glyphs.gmb to Color(0xFF0E9F6E)
        else -> Glyphs.bus to Color(0xFFD92B2B)
    }
    val span = if (leg.minutesMax > leg.minutes) {
        stringResource(R.string.nav_range, leg.minutes, leg.minutesMax)
    } else {
        stringResource(R.string.minutes_n, leg.minutes)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(color),
            contentAlignment = Alignment.Center,
        ) {
            Glyph(icon, null, Color.White, 17.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    leg.name,
                    style = TextStyle(fontSize = (15.5f * Ink.effectiveScale).sp, fontWeight = FontWeight.Bold, color = theme.ink),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                BasicText(
                    span,
                    style = TextStyle(fontSize = (13f * Ink.effectiveScale).sp, fontWeight = FontWeight.SemiBold, color = theme.accent, fontFeatureSettings = "tnum"),
                )
            }
            if (leg.board.isNotBlank() || leg.alight.isNotBlank()) {
                Spacer(Modifier.height(5.dp))
                val stopsText = listOf(leg.board, leg.alight).filter { it.isNotBlank() }.joinToString("  →  ")
                BasicText(
                    stopsText,
                    style = TextStyle(fontSize = (12.5f * Ink.effectiveScale).sp, color = theme.inkSecondary),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            boardingFare(leg.fare)?.let { f ->
                Spacer(Modifier.height(4.dp))
                BasicText(
                    stringResource(R.string.fare_line, f),
                    style = TextStyle(fontSize = (11.5f * Ink.effectiveScale).sp, fontWeight = FontWeight.Medium, color = theme.inkSecondary),
                )
            }
        }
    }
}

/**
 * Rebuilt iOS 26 Spatial Stop Board Page (opened from Stop Name search):
 * - Full-bleed edge-to-edge top station map (when coordinates exist) behind floating Back, Stop, Fav & Refresh orbs.
 * - Overlapping 32dp rounded Apple Maps sheet with grabber, route count summary, operator marks,
 *   live ETA readouts, and clean loading / retry / empty states.
 */
@Composable
internal fun SpatialStopBoardPane(model: AppModel) {
    val theme = rememberSpatialTheme()
    val stop = model.stopPageStop
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val isFav = stop != null && model.fav.any { it.key == stop.key }
    val hasCoords = stop != null && stop.lat != 0.0 && stop.lng != 0.0
    val allFailed = stop != null && stop.routes.isNotEmpty() && stop.routes.all { r ->
        (model.etaState[r.key] ?: r.state) == EtaState.Failed
    }

    Box(
        Modifier
            .fillMaxSize()
            .then(if (!theme.isGlass && !Ink.isStandard && !Ink.isEditorialPaper) Modifier.background(theme.canvas) else Modifier),
    ) {
        val mapHeight = if (hasCoords) (if (theme.isGlass) 190.dp else 248.dp) else 0.dp
        val sheetOverlap = 26.dp

        val headerRow: @Composable (Modifier) -> Unit = { rowMod ->
            Row(
                rowMod,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SpatialOrbButton(
                    icon = Glyphs.back,
                    cd = stringResource(R.string.label_back),
                    size = 44.dp,
                    iconSize = 18.dp,
                ) { model.closeStopPage() }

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
                                .background(spatialOperatorColor(stop?.co.orEmpty(), theme.accent)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Glyph(Glyphs.stopPole, null, Color.White, 14.dp)
                        }
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            BasicText(
                                stop?.name ?: stringResource(R.string.sec_stops),
                                style = TextStyle(fontSize = (15f * Ink.effectiveScale).sp, fontWeight = FontWeight.Bold, color = theme.ink),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val en = stop?.nameEn.orEmpty()
                            if (en.isNotBlank() && !en.equals(stop?.name, ignoreCase = true)) {
                                BasicText(
                                    en,
                                    style = TextStyle(fontSize = (11.5f * Ink.effectiveScale).sp, color = theme.inkSecondary),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                if (stop != null) {
                    SpatialOrbButton(
                        icon = if (isFav) Glyphs.favOn else Glyphs.saved,
                        cd = stringResource(if (isFav) R.string.cd_fav_on else R.string.cd_fav_off),
                        selected = isFav,
                        size = 44.dp,
                        iconSize = 18.dp,
                    ) { model.toggleFav(stop) }
                }

                SpatialOrbButton(
                    icon = Glyphs.refresh,
                    cd = stringResource(R.string.cd_refresh),
                    size = 44.dp,
                    iconSize = 18.dp,
                ) { model.refresh() }
            }
        }

        val boardList: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = navBottom + 28.dp),
                ) {
                    if (stop != null) {
                        item(key = "sp-stop-summary") {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    BasicText(
                                        stop.name,
                                        style = TextStyle(
                                            fontFamily = FontFamily.SansSerif,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = (20f * Ink.effectiveScale).sp,
                                            letterSpacing = (-0.4).sp,
                                            color = theme.ink,
                                        ),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val subParts = buildList {
                                        if (stop.routes.isNotEmpty()) add(stringResource(R.string.spatial_nearby_count, stop.routes.size))
                                        if (stop.meters > 0) add(formatMeters(stop.meters))
                                    }
                                    if (subParts.isNotEmpty()) {
                                        Spacer(Modifier.height(3.dp))
                                        BasicText(
                                            subParts.joinToString(" · "),
                                            style = TextStyle(fontSize = (12.5f * Ink.effectiveScale).sp, color = theme.inkSecondary),
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .clip(PillShape)
                                        .background(theme.wellBg)
                                        .border(0.6.dp, theme.hairline, PillShape)
                                        .clickable(remember { MutableInteractionSource() }, null) { model.refresh() }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    LivePulseDot(active = !model.refreshing, size = 5.5.dp, color = theme.liveGreen)
                                    Spacer(Modifier.width(6.dp))
                                    BasicText(
                                        stringResource(if (model.refreshing) R.string.live_syncing else R.string.live_now),
                                        style = TextStyle(fontSize = (11.5f * Ink.effectiveScale).sp, fontWeight = FontWeight.Medium, color = theme.inkSecondary),
                                    )
                                }
                            }
                        }

                        if (stop.routes.isEmpty()) {
                            item(key = "sp-stop-loading-or-empty") {
                                if (model.refreshing) {
                                    SpatialDeckColumn(cornerRadius = 26.dp) {
                                        repeat(4) { i ->
                                            if (i > 0) SpatialInsetHairline(startIndent = 72.dp)
                                            Row(
                                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                ShimmerBox(width = 56.dp, height = 28.dp, radius = 12.dp)
                                                Spacer(Modifier.width(12.dp))
                                                ShimmerBox(width = 140.dp, height = 16.dp, radius = 6.dp)
                                                Spacer(Modifier.weight(1f))
                                                ShimmerBox(width = 44.dp, height = 22.dp, radius = 7.dp)
                                            }
                                        }
                                    }
                                } else {
                                    EmptyStateCard(Glyphs.bus, stringResource(R.string.spatial_no_routes_stop))
                                }
                            }
                        } else {
                            if (allFailed) {
                                item(key = "sp-stop-fail") {
                                    Box(Modifier.padding(bottom = 10.dp)) {
                                        FailLine { model.refresh() }
                                    }
                                }
                            }
                            item(key = "sp-stop-board-${stop.key}") {
                                SpatialDeckColumn(cornerRadius = 28.dp) {
                                    stop.routes.forEachIndexed { idx, route ->
                                        if (idx > 0) SpatialInsetHairline(startIndent = 78.dp)
                                        val state = model.etaState[route.key] ?: route.state
                                        val etas = model.etaSlots[route.key] ?: route.etas
                                        val accent = spatialOperatorColor(route.co, theme.accent)
                                        val hasBusLogo = route.co.isNotBlank() && route.co != "LRT" && route.co != "MTR"
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .clickable(remember { MutableInteractionSource() }, null) {
                                                    model.openRoute(route)
                                                }
                                                .padding(horizontal = 16.dp, vertical = 13.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(
                                                Modifier.width(60.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                            ) {
                                                SpatialRouteSquircle(
                                                    code = route.route,
                                                    accentColor = accent,
                                                    modifier = Modifier.fillMaxWidth(),
                                                )
                                                if (hasBusLogo) {
                                                    Spacer(Modifier.height(4.dp))
                                                    OperatorMark(route.co, theme.inkSecondary, 9.5.dp)
                                                }
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Column(Modifier.weight(1f)) {
                                                BasicText(
                                                    if (route.dest.isNotBlank()) stringResource(R.string.bound_to, route.dest) else route.co,
                                                    style = TextStyle(fontSize = (15f * Ink.effectiveScale).sp, fontWeight = FontWeight.SemiBold, color = theme.ink),
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (route.serviceType != "1") {
                                                    Spacer(Modifier.height(2.dp))
                                                    BasicText(
                                                        stringResource(R.string.service_n, route.serviceType),
                                                        style = TextStyle(fontSize = (11.5f * Ink.effectiveScale).sp, color = theme.inkSecondary),
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.width(10.dp))
                                            SpatialEtaReadout(state = state, etas = etas, accentColor = accent) {
                                                model.help = it
                                            }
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
            val glassPalette = LocalLiquidGlassPalette.current
            val mapShape = RoundedCornerShape(24.dp)
            Column(Modifier.fillMaxSize()) {
                headerRow(
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
                if (hasCoords && stop != null) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                            .height(mapHeight)
                            .clip(mapShape)
                            .border(0.85.dp, glassPalette.border, mapShape),
                    ) {
                        StationMap(stop.lat, stop.lng, stop.name, Modifier.fillMaxSize())
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    boardList()
                }
            }
        } else {
            if (hasCoords && stop != null) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(mapHeight)
                        .align(Alignment.TopCenter),
                ) {
                    StationMap(stop.lat, stop.lng, stop.name, Modifier.fillMaxSize())
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(96.dp)
                            .align(Alignment.TopCenter)
                            .background(
                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                    colors = listOf(Color.Black.copy(alpha = 0.28f), Color.Transparent),
                                ),
                            ),
                    )
                }
            }

            // Top Floating Orbs + Stop Title Capsule
            headerRow(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )

            // Overlapping 32dp Apple Maps Sheet (or top-padded sheet when no coordinates)
            val sheetTop = if (hasCoords) (mapHeight - sheetOverlap).coerceAtLeast(160.dp) else (statusTop + SpatialTopOverlayClearance)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = sheetTop),
            ) {
                SpatialGlassSheet(
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (hasCoords) {
                        Box(
                            Modifier
                                .fillMaxWidth()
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
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        boardList()
                    }
                }
            }
        }
    }
}
