package com.wusper.eta.ui

import com.onemorethink.liquidglass.engine.GlassMaterial
import com.onemorethink.liquidglass.components.LocalGlassToast
import com.onemorethink.liquidglass.components.GlassButtonGroupSize
import com.onemorethink.liquidglass.components.GlassButtonGroupSeparator
import com.onemorethink.liquidglass.components.GlassButtonGroupItem
import com.onemorethink.liquidglass.components.GlassButtonGroup
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.components.GlassButton
import com.onemorethink.liquidglass.components.GlassButtonSize
import com.wusper.eta.R
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.EtaSlot
import com.wusper.eta.data.EtaState
import com.wusper.eta.data.Help
import com.wusper.eta.data.MtrLine
import com.wusper.eta.data.Route
import com.wusper.eta.data.RouteFocus
import com.wusper.eta.data.Stop
import com.wusper.eta.data.TrainBoard
import com.wusper.eta.data.dedupeDisplayedRoutes
import com.wusper.eta.data.filterNearbyRoutes
import com.wusper.eta.data.formatMeters

internal enum class Live { None, Bus, Fav }

@Immutable
internal data class Arrival(
    val key: String,
    val route: String,
    val dest: String,
    val stop: String,
    val state: EtaState,
    val etas: List<EtaSlot>,
    val help: Help?,
    val flip: Flip?,
    val focus: RouteFocus?,
    val meters: Int,
    val icon: ImageVector,
    val live: Live = Live.None,
    val boardKey: String? = null,
    val favId: String? = null,
)

@Immutable
internal sealed class Flip {
    @Immutable
    data class Bus(val route: Route) : Flip()
    @Immutable
    data class Mtr(val sta: String, val line: String) : Flip()
}

internal fun modeIcon(co: String): ImageVector = when (co) {
    "KMB" -> Glyphs.kmb
    "CTB" -> Glyphs.ctb
    "GMB" -> Glyphs.gmb
    "LRT" -> Glyphs.lightRail
    "MTR" -> Glyphs.mtr
    else -> Glyphs.bus
}

@Composable
fun FavoriteRoutes(model: AppModel, hasRecentBelow: Boolean = false) {
    val toast = LocalGlassToast.current
    val rows = remember(model.savedRoutes, model.favOrder) {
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
    ArrivalColumn(bottomOverlayInset = !hasRecentBelow) {
        item(key = "fav-live") {
            LiveStatusBar(
                lastUpdatedAt = model.lastUpdatedAt,
                refreshing = model.refreshing,
                onRefresh = { model.refresh() },
                leading = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Glyph(Glyphs.saved, null, Ink.mute, 14.dp)
                        Spacer(Modifier.width(6.dp))
                        BasicText(stringResource(R.string.sec_fav), style = Ink.meta)
                    }
                },
            )
        }
        items(rows, key = { it.key }, contentType = { "arrival" }) { row ->
            ArrivalLine(
                row = row.shown(model),
                onHelp = { model.help = it },
                onFlip = {},
                onUnfav = row.favId?.let { id ->
                    {
                        model.removeSavedRoute(id)
                        if (Ink.isLiquidGlass) {
                            toast?.show(title = row.route, description = row.stop, durationMs = 1800L, gather = false)
                        }
                    }
                },
                modifier = Modifier.animateItem(),
            ) { row.focus?.let { model.openDetail(it) } }
        }
    }
}

@Composable
fun BusHome(model: AppModel) {
    val rows = remember(model.stops, model.lat, model.lng, model.shownBound, model.boundState, model.boundEta, model.etaOrder) {
        busArrivals(model.stops, model.lat, model.lng, model.shownBound, model.boundState, model.boundEta, model.statePlain, model.etaPlain)
    }
    ArrivalColumn {
        item(key = "bus-head") {
            LiveStatusBar(
                lastUpdatedAt = model.lastUpdatedAt,
                refreshing = model.refreshing,
                onRefresh = { model.refresh() },
                leading = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Glyph(Glyphs.nearby, null, Ink.mute, 15.dp)
                        Spacer(Modifier.width(6.dp))
                        BasicText(stringResource(R.string.tab_nearby), style = Ink.meta)
                        Spacer(Modifier.width(6.dp))
                        if (!Ink.isElder) HelpMark { model.help = Help.Nearby }
                    }
                },
            )
        }
        if (model.failed && rows.isEmpty()) {
            item(key = "bus-fail") { FailLine { model.refresh() } }
        } else if (rows.isEmpty()) {
            if (!model.started || model.refreshing) {
                items(4, key = { "skel-bus-$it" }) { ArrivalSkeleton() }
            } else {
                item(key = "bus-empty") {
                    EmptyStateCard(Glyphs.bus, stringResource(R.string.empty_bus))
                }
            }
        }
        items(rows, key = { it.key }, contentType = { "arrival" }) { row ->
            ArrivalLine(
                row = row.shown(model),
                onHelp = { model.help = it },
                onFlip = { flipOf(model, it) },
                modifier = Modifier.animateItem(),
            ) {
                row.focus?.let { model.openDetail(it) }
            }
        }
    }
}

@Composable
fun MtrHome(model: AppModel) {
    val heavy = remember(model.mtr, model.lat, model.lng, model.mtrOrder) {
        mtrArrivals(model.mtr, model.lat, model.lng, model.sidePlain)
    }
    val lightRows = remember(model.lrt, model.lat, model.lng, model.shownBound, model.boundState, model.boundEta, model.etaOrder) {
        busArrivals(model.lrt, model.lat, model.lng, model.shownBound, model.boundState, model.boundEta, model.statePlain, model.etaPlain)
    }
    val rows = remember(heavy, lightRows) { (heavy + lightRows).byLiveEtaThenDistance() }
    ArrivalColumn {
        item(key = "mtr-entry-split") {
            MetroEntrySplitCard(
                onNation = { model.openNation() },
                onLocal = { model.openLocalMap() },
            )
        }
        item(key = "mtr-live") {
            LiveStatusBar(
                lastUpdatedAt = model.lastUpdatedAt,
                refreshing = model.refreshing,
                onRefresh = { model.refresh() },
                leading = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Glyph(Glyphs.mtr, null, Ink.mute, 14.dp)
                        Spacer(Modifier.width(6.dp))
                        BasicText(stringResource(R.string.tab_mtr), style = Ink.meta)
                        if (!Ink.isElder) {
                            Spacer(Modifier.width(6.dp))
                            HelpMark { model.help = Help.MtrGeo }
                        }
                    }
                },
            )
        }
        if (rows.isEmpty()) {
            if (!model.started || model.refreshing) {
                items(3, key = { "skel-mtr-$it" }) { ArrivalSkeleton() }
            } else {
                item(key = "mtr-empty") {
                    EmptyStateCard(Glyphs.mtr, stringResource(R.string.empty_rail))
                }
            }
        }
        items(rows, key = { it.key }, contentType = { "arrival" }) { row ->
            ArrivalLine(
                row = row.shown(model),
                onHelp = { model.help = it },
                onFlip = { flipOf(model, it) },
                modifier = Modifier.animateItem(),
            ) {
                row.focus?.let { model.openDetail(it) }
            }
        }
    }
}

@Composable
private fun MetroEntrySplitCard(
    onNation: () -> Unit,
    onLocal: () -> Unit,
) {
    val glassPalette = LocalLiquidGlassPalette.current
    val nationSource = remember { MutableInteractionSource() }
    val localSource = remember { MutableInteractionSource() }
    val nationPressed by nationSource.collectIsPressedAsState()
    val localPressed by localSource.collectIsPressedAsState()
    val dividerColor = if (Ink.isLiquidGlass) glassPalette.border else Ink.line.takeIf { it != Color.Transparent } ?: Ink.black.copy(alpha = 0.08f)
    val badgeBg = if (Ink.isLiquidGlass) glassPalette.brandSolid.copy(alpha = 0.16f) else Ink.accentSoft
    val badgeFg = if (Ink.isLiquidGlass) glassPalette.brand else Ink.accent
    val titleColor = if (Ink.isLiquidGlass) glassPalette.foreground else Ink.black
    val metaColor = if (Ink.isLiquidGlass) glassPalette.mutedForeground else Ink.mute
    val pressOverlay = if (Ink.isLiquidGlass) Color.White.copy(alpha = if (glassPalette.isDark) 0.08f else 0.24f) else Ink.surface.copy(alpha = 0.72f)
    val minHalfHeight = if (Ink.isElder) 68.dp else 58.dp

    val body: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth()) {
            // Subtle eyebrow bar displaying the requested full action label
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = if (Ink.isElder) 10.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Glyph(Glyphs.map, null, badgeFg, if (Ink.isElder) 16.dp else 14.dp)
                Spacer(Modifier.width(7.dp))
                BasicText(
                    stringResource(R.string.rail_view_all),
                    style = Ink.small.copy(
                        color = metaColor,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = (12.5f * Ink.effectiveScale).sp,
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
                        .height(androidx.compose.foundation.layout.IntrinsicSize.Max)
                        .background(if (nationPressed) pressOverlay else Color.Transparent)
                        .clickable(nationSource, indication = null, onClick = onNation)
                        .padding(horizontal = 14.dp, vertical = if (Ink.isElder) 16.dp else 14.dp)
                        .semantics { role = Role.Button },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(if (Ink.isElder) 42.dp else 36.dp)
                            .clip(CircleShape)
                            .background(badgeBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Glyph(Glyphs.globe, null, badgeFg, if (Ink.isElder) 21.dp else 18.dp)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(
                        Modifier.weight(1f).padding(vertical = 1.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        BasicText(
                            stringResource(R.string.rail_scope_nation),
                            style = Ink.title.copy(
                                color = titleColor,
                                fontWeight = FontWeight.Bold,
                                fontSize = (16.5f * Ink.effectiveScale).sp,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        BasicText(
                            stringResource(R.string.rail_nation),
                            style = Ink.meta.copy(color = metaColor),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Glyph(Glyphs.chevronRight, null, metaColor, 15.dp)
                }
                // Center divider
                Box(
                    Modifier
                        .width(0.75.dp)
                        .padding(vertical = 10.dp)
                        .background(dividerColor)
                        .height(minHalfHeight - 16.dp),
                )
                // Right half: Local HK
                Row(
                    Modifier
                        .weight(1f)
                        .height(androidx.compose.foundation.layout.IntrinsicSize.Max)
                        .background(if (localPressed) pressOverlay else Color.Transparent)
                        .clickable(localSource, indication = null, onClick = onLocal)
                        .padding(horizontal = 14.dp, vertical = if (Ink.isElder) 16.dp else 14.dp)
                        .semantics { role = Role.Button },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(if (Ink.isElder) 42.dp else 36.dp)
                            .clip(CircleShape)
                            .background(badgeBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Glyph(Glyphs.mtr, null, badgeFg, if (Ink.isElder) 21.dp else 18.dp)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(
                        Modifier.weight(1f).padding(vertical = 1.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        BasicText(
                            stringResource(R.string.rail_scope_local),
                            style = Ink.title.copy(
                                color = titleColor,
                                fontWeight = FontWeight.Bold,
                                fontSize = (16.5f * Ink.effectiveScale).sp,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        BasicText(
                            stringResource(R.string.rail_pair),
                            style = Ink.meta.copy(color = metaColor),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Glyph(Glyphs.chevronRight, null, metaColor, 15.dp)
                }
            }
        }
    }

    if (Ink.isLiquidGlass) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 8.dp),
        ) {
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 26.dp,
            ) {
                body()
            }
        }
    } else {
        val cardShape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp)
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 8.dp)
                .clip(cardShape)
                .background(Ink.wash)
                .border(Ink.lineWidth, Ink.line, cardShape),
        ) {
            body()
        }
    }
}

internal fun flipOf(model: AppModel, flip: Flip) {
    when (flip) {
        is Flip.Bus -> model.flipBus(flip.route)
        is Flip.Mtr -> model.flipMtr(flip.sta, flip.line)
    }
}

internal fun Arrival.shown(model: AppModel): Arrival {
    val boardKey = this.boardKey
    if (boardKey != null) {
        val board = model.mtrLive[boardKey] ?: return this
        return projectMtr(this, board, model.mtrSide[boardKey])
    }
    return when (live) {
        Live.Bus -> {
            val state = model.etaState[key] ?: return this
            overlay(state, model.etaSlots[key].orEmpty())
        }
        Live.Fav -> {
            val slots = model.favEta[key] ?: return this
            overlay(EtaState.Ready, slots)
        }
        Live.None -> this
    }
}

private fun Arrival.overlay(state: EtaState, etas: List<EtaSlot>): Arrival {
    return if (this.state == state && this.etas == etas) this else copy(state = state, etas = etas)
}

private fun projectMtr(row: Arrival, board: TrainBoard, side: String?): Arrival {
    val key = row.boardKey ?: return row
    val line = MtrLine(key.substringAfter('|'), row.route, board.up, board.down)
    val sides = if (side == null) emptyMap() else mapOf(key to side)
    val next = mtrLine(key.substringBefore('|'), row.stop, line, sides, row.meters).copy(boardKey = key)
    return if (next.dest == row.dest && next.state == row.state && next.etas == row.etas && next.focus == row.focus) row else next
}

internal fun busArrivals(
    stops: List<Stop>,
    lat: Double,
    lng: Double,
    shown: Map<String, com.wusper.eta.data.BoundHit>,
    states: Map<String, EtaState>,
    etas: Map<String, List<EtaSlot>>,
    liveState: Map<String, EtaState>,
    liveEta: Map<String, List<EtaSlot>>,
): List<Arrival> {
    val ranked = stops
        .filter { it.co != "MTR" && it.routes.isNotEmpty() }
        .map { stop -> stop.copy(meters = distanceOf(stop.lat, stop.lng, stop.meters, lat, lng)) }
        .sortedBy { it.meters }

    // Step 1: Hide alighting-only / destination-terminus stops when a boarding stop of the same route is nearby
    val rawPairs = ranked.flatMap { stop -> stop.routes.map { route -> stop to route } }
    val filteredPairs = filterNearbyRoutes(rawPairs)

    // Step 2: Project any flipped bounds and deduplicate effective displayed directions
    val projectedPairs = filteredPairs.map { (stop, route) ->
        val hit = shown[route.key]
        val displayStop = if (hit != null) stop.copy(name = hit.stopName, meters = hit.meters.takeIf { it > 0 } ?: stop.meters) else stop
        val displayRoute = hit?.asRoute() ?: route
        Triple(route, displayStop, displayRoute)
    }
    val dedupedKeys = dedupeDisplayedRoutes(projectedPairs.map { it.second to it.third })
        .map { "${it.second.co}|${it.second.route}|${it.second.dir}|${it.second.serviceType}|${it.second.routeId}|${it.first.name}" }
        .toHashSet()

    val kept = ArrayList<Arrival>(projectedPairs.size)
    val seenDisplayed = HashSet<String>()
    for ((origRoute, displayStop, displayRoute) in projectedPairs) {
        val sig = "${displayRoute.co}|${displayRoute.route}|${displayRoute.dir}|${displayRoute.serviceType}|${displayRoute.routeId}|${displayStop.name}"
        if (sig !in dedupedKeys) continue
        val dirSig = "${displayRoute.co}|${displayRoute.route}|${displayRoute.dir}|${displayRoute.serviceType}|${displayRoute.routeId}"
        if (!seenDisplayed.add(dirSig)) continue
        val hit = shown[origRoute.key]
        kept.add(
            Arrival(
                key = origRoute.key,
                route = origRoute.route,
                dest = hit?.dest ?: origRoute.dest,
                stop = hit?.stopName ?: displayStop.name,
                state = if (hit != null) {
                    states[origRoute.key] ?: EtaState.Loading
                } else {
                    liveState[origRoute.key] ?: origRoute.state
                },
                etas = if (hit != null) etas[origRoute.key].orEmpty() else liveEta[origRoute.key] ?: origRoute.etas,
                help = when {
                    origRoute.co == "GMB" -> Help.Gmb
                    origRoute.serviceType != "1" -> Help.Service
                    else -> null
                },
                flip = Flip.Bus(origRoute),
                focus = RouteFocus.Bus(displayRoute, displayRoute.stopId),
                meters = displayStop.meters,
                icon = modeIcon(origRoute.co),
                live = if (hit == null) Live.Bus else Live.None,
            ),
        )
    }
    return kept.distinctBy { it.key }.byLiveEtaThenDistance()
}

private fun distanceOf(lat: Double, lng: Double, fallback: Int, userLat: Double, userLng: Double): Int {
    if (lat != 0.0 && lng != 0.0 && userLat != 0.0 && userLng != 0.0) {
        return com.wusper.eta.data.haversineMeters(userLat, userLng, lat, lng).toInt()
    }
    return fallback
}

internal fun mtrArrivals(
    stations: List<com.wusper.eta.data.MtrStop>,
    lat: Double,
    lng: Double,
    sides: Map<String, String>,
): List<Arrival> {
    return stations.sortedBy { distanceOf(it.lat, it.lng, it.meters, lat, lng) }.flatMap { station ->
        val meters = distanceOf(station.lat, station.lng, station.meters, lat, lng)
        if (station.lines.isEmpty()) {
            listOf(
                Arrival(
                    key = "${station.sta}-wait",
                    route = station.name,
                    dest = "",
                    stop = station.name,
                    state = EtaState.Loading,
                    etas = emptyList(),
                    help = null,
                    flip = null,
                    focus = null,
                    meters = meters,
                    icon = Glyphs.mtr,
                ),
            )
        } else {
            station.lines.map { line -> mtrLine(station.sta, station.name, line, sides, meters) }
        }
    }.byLiveEtaThenDistance()
}

private fun mtrLine(sta: String, stop: String, line: MtrLine, sides: Map<String, String>, meters: Int): Arrival {
    val preferred = com.wusper.eta.data.preferredMtrSide(line.up, line.down)
    var side = sides["$sta|${line.code}"] ?: com.wusper.eta.data.usefulMtrSide(line.code, sta, preferred)
    var trains = if (side == "down") line.down else line.up
    val heading = trains.firstOrNull()?.dest.orEmpty()
    if (heading.isNotBlank() && com.wusper.eta.data.atDestinationTerminus(stop, heading)) {
        val flipped = if (side == "down") "up" else "down"
        val other = if (flipped == "down") line.down else line.up
        val otherDest = other.firstOrNull()?.dest.orEmpty()
        if (otherDest.isBlank() || !com.wusper.eta.data.atDestinationTerminus(stop, otherDest)) {
            side = flipped
            trains = other
        }
    }
    val waiting = line.up.isEmpty() && line.down.isEmpty()
    return Arrival(
        key = "$sta-${line.code}",
        route = line.name,
        dest = trains.firstOrNull()?.dest.orEmpty(),
        stop = stop,
        state = if (waiting) EtaState.Loading else EtaState.Ready,
        etas = trains.map { EtaSlot(it.minutes, it.scheduled) },
        help = null,
        flip = Flip.Mtr(sta, line.code),
        focus = RouteFocus.Mtr(line.code, line.name, side, sta),
        meters = meters,
        icon = Glyphs.mtr,
        boardKey = "$sta|${line.code}",
    )
}

internal fun List<Arrival>.byLiveEtaThenDistance(): List<Arrival> =
    sortedWith(compareBy({ if (it.noDeparture) 1 else 0 }, { it.meters }))

internal val Arrival.noDeparture: Boolean
    get() = state == EtaState.Ready && etas.none { it.minutes != null }

@Composable
private fun ArrivalColumn(
    topOverlayInset: Boolean = true,
    bottomOverlayInset: Boolean = true,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    val listState = rememberLazyListState()
    val statusTop = if (Ink.isLiquidGlass) WindowInsets.statusBars.asPaddingValues().calculateTopPadding() else 0.dp
    val navBottom = if (Ink.isLiquidGlass) WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                top = if (Ink.isLiquidGlass && topOverlayInset) statusTop + LiquidTopOverlayPadding else 0.dp,
                bottom = if (Ink.isLiquidGlass && bottomOverlayInset) navBottom + LiquidBottomOverlayPadding else 14.dp,
            ),
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .padding(horizontal = if (Ink.isLiquidGlass) 16.dp else 20.dp),
            content = content,
        )
    }
}

@Composable
private fun ArrivalSkeleton() {
    val body: @Composable () -> Unit = {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ShimmerBox(width = 64.dp, height = 26.dp, radius = 999.dp)
                    Spacer(Modifier.width(10.dp))
                    ShimmerBox(width = 110.dp, height = 16.dp, radius = 6.dp)
                }
                ShimmerBox(width = 148.dp, height = 13.dp, radius = 6.dp)
            }
            Spacer(Modifier.width(12.dp))
            ShimmerBox(width = 48.dp, height = 26.dp, radius = 8.dp)
        }
    }
    if (Ink.isLiquidGlass) {
        Box(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) { body() }
        }
        return
    }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(Ink.cardShape)
            .background(Ink.wash)
            .border(Ink.lineWidth, Ink.line, Ink.cardShape),
    ) {
        body()
    }
}

@Composable
private fun ArrivalLine(
    row: Arrival,
    onHelp: (Help) -> Unit,
    onFlip: (Flip) -> Unit,
    onUnfav: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
) {
    val bound = if (row.dest.isBlank()) "" else stringResource(R.string.bound_to, row.dest)
    val open = remember { MutableInteractionSource() }
    val vPad = if (Ink.isElder) 15.dp else if (Ink.isLiquidGlass) 15.dp else 12.dp

    val co = when (val f = row.focus) {
        is RouteFocus.Bus -> f.route.co
        else -> ""
    }
    val hasBusLogo = co.isNotBlank() && co != "LRT" && co != "MTR"
    val showDistance = !Ink.isElder && row.meters > 0
    val distanceSuffix = if (showDistance) " · ${formatMeters(row.meters)}" else ""
    val stopColor = Ink.arrivalStop.color
    val metaColor = Ink.meta.color
    val metaFontSize = Ink.meta.fontSize
    val stopLabel = remember(row.stop, distanceSuffix, stopColor, metaColor, metaFontSize) {
        buildAnnotatedString {
            append(row.stop)
            if (distanceSuffix.isNotEmpty()) {
                withStyle(SpanStyle(color = metaColor, fontSize = metaFontSize, fontWeight = FontWeight.Normal)) {
                    append(distanceSuffix)
                }
            }
        }
    }

    val innerContent: @Composable () -> Unit = {
        val glassPalette = LocalLiquidGlassPalette.current
        val routePillBg = if (Ink.isLiquidGlass) glassPalette.brandSolid.copy(alpha = 0.84f) else Ink.accent
        val routePillFg = if (Ink.isLiquidGlass) Color.White else Ink.onAccent
        val routePillRim = if (Ink.isLiquidGlass) {
            Modifier.border(
                width = 0.85.dp,
                color = Color.White.copy(alpha = if (glassPalette.isDark) 0.34f else 0.54f),
                shape = PillShape,
            )
        } else {
            Modifier
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(open, indication = null, onClick = onOpen)
                .padding(horizontal = if (Ink.isLiquidGlass) 16.dp else 14.dp, vertical = vPad),
        ) {
            // Top row: Route pill + swapped Stop location info (up to 2 lines) + Unfav + ETA
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier
                        .clip(PillShape)
                        .background(routePillBg)
                        .then(routePillRim)
                        .padding(horizontal = if (hasBusLogo) 11.dp else 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!hasBusLogo) {
                        Glyph(row.icon, null, routePillFg, if (Ink.isElder) 18.dp else 14.dp)
                        Spacer(Modifier.width(5.dp))
                    }
                    BasicText(
                        row.route,
                        style = Ink.route.copy(color = routePillFg, fontSize = (16.5f * Ink.effectiveScale).sp),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.Top,
                ) {
                    Glyph(
                        Glyphs.stopPole,
                        null,
                        Ink.mute,
                        12.dp,
                    )
                    Spacer(Modifier.width(4.dp))
                    BasicText(
                        text = stopLabel,
                        style = Ink.arrivalStop,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (onUnfav != null) {
                    Spacer(Modifier.width(6.dp))
                    val cd = stringResource(R.string.cd_fav_on)
                    val unfavBg = if (Ink.isLiquidGlass) glassPalette.brand.copy(alpha = if (glassPalette.isDark) 0.20f else 0.14f) else Ink.accentSoft
                    val unfavFg = if (Ink.isLiquidGlass) glassPalette.brand else Ink.accent
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(unfavBg)
                            .then(
                                if (Ink.isLiquidGlass) {
                                    Modifier.border(0.5.dp, glassPalette.brand.copy(alpha = 0.25f), CircleShape)
                                } else {
                                    Modifier
                                }
                            )
                            .semantics {
                                contentDescription = cd
                                role = Role.Button
                            }
                            .clickable(remember { MutableInteractionSource() }, null, onClick = onUnfav),
                        contentAlignment = Alignment.Center,
                    ) {
                        Glyph(Glyphs.favOn, null, unfavFg, 14.dp)
                    }
                }
                Spacer(Modifier.width(8.dp))
                MinuteCluster(row.state, row.etas, onHelp)
            }

            // Bottom row: Expanded Route Direction (swapped from top) + Flip/Help + Shrunken Operator Logo at bottom-right
            val hasBottomRow = bound.isNotEmpty() || row.flip != null || hasBusLogo || (!Ink.isElder && row.help != null)
            if (hasBottomRow) {
                Spacer(Modifier.height(7.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    if (bound.isNotEmpty()) {
                        BasicText(
                            bound,
                            style = Ink.arrivalBound,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    if (!Ink.isElder && row.help != null) {
                        Spacer(Modifier.width(6.dp))
                        HelpMark { onHelp(row.help) }
                    }
                    if (row.flip != null) {
                        Spacer(Modifier.width(6.dp))
                        BoundButton { onFlip(row.flip) }
                    }
                    if (hasBusLogo) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier
                                .align(Alignment.Bottom)
                                .alpha(0.84f),
                            contentAlignment = Alignment.BottomEnd,
                        ) {
                            OperatorMark(co, Ink.mute, if (Ink.isElder) 13.dp else 11.dp)
                        }
                    }
                }
            }
        }
    }

    if (Ink.isLiquidGlass) {
        // GlassCard swell handles tactile spring feedback — avoid running unused non-glass animations.
        Box(
            modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
        ) {
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 26.dp,
                interactive = true,
            ) {
                innerContent()
            }
        }
        return
    }

    val pressed by open.collectIsPressedAsState()
    val cardScale = rememberPressScale(pressed, 0.982f)
    val cardBg by animateColorAsState(
        targetValue = if (pressed) Ink.surface else Ink.wash,
        animationSpec = tween(if (Ink.reduceMotion) 0 else 130),
        label = "cardBg",
    )

    Box(
        modifier
            .fillMaxWidth()
            .padding(vertical = if (Ink.isFrameless) 5.dp else 4.dp)
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
            .clip(Ink.cardShape)
            .background(cardBg)
            .border(Ink.lineWidth, Ink.line, Ink.cardShape),
    ) {
        innerContent()
    }
}

@Composable
private fun BoundButton(onClick: () -> Unit) {
    val cd = stringResource(R.string.cd_flip)
    val diameter = with(LocalDensity.current) { (30f * Ink.effectiveScale).sp.toDp() }
    var turns by remember { mutableIntStateOf(0) }
    val rotation by animateFloatAsState(
        targetValue = if (Ink.reduceMotion) 0f else turns * 180f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        label = "flipSpin",
    )
    if (Ink.isLiquidGlass) {
        val palette = LocalLiquidGlassPalette.current
        GlassButton(
            onClick = {
                turns += 1
                onClick()
            },
            tint = if (palette.isDark) 0.28f else 0.22f,
            blur = 0f,
            optics = LiquidGlassOpticalPresets.ControlPill,
            contentColor = palette.foreground,
            size = GlassButtonSize.Sm,
            pull = false,
            cohesionEnabled = false,
            icon = {
                Glyph(
                    Glyphs.bothWays,
                    cd,
                    palette.foreground,
                    diameter * 0.52f,
                )
            },
            modifier = Modifier.graphicsLayer { rotationZ = rotation },
        )
        return
    }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = rememberPressScale(pressed, 0.88f)
    val fill by animateColorAsState(
        targetValue = when {
            pressed -> Ink.accent
            else -> Ink.paper
        },
        animationSpec = tween(if (Ink.reduceMotion) 0 else 130),
        label = "flipFill",
    )
    val glyph by animateColorAsState(
        targetValue = if (pressed) Ink.onAccent else Ink.black,
        animationSpec = tween(if (Ink.reduceMotion) 0 else 130),
        label = "flipGlyph",
    )
    Box(
        Modifier
            .size(diameter)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationZ = rotation
            }
            .clip(CircleShape)
            .background(fill)
            .border(Ink.lineWidth, if (pressed) Ink.accent else Ink.line, CircleShape)
            .semantics {
                contentDescription = cd
                role = Role.Button
            }
            .clickable(interactionSource = source, indication = null) {
                turns += 1
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Glyph(Glyphs.bothWays, null, glyph, diameter * 0.52f)
    }
}

@Composable
private fun MinuteCluster(state: EtaState, etas: List<EtaSlot>, onHelp: (Help) -> Unit) {
    val noneLabel = stringResource(R.string.none)
    when (state) {
        EtaState.Loading -> ShimmerBox(width = 48.dp, height = 24.dp, radius = 8.dp)
        EtaState.Failed -> BasicText("–", style = Ink.arrivalEta.copy(color = Ink.mute))
        EtaState.Ready -> {
            val mins = etas.mapNotNull { it.minutes }
            val scheduled = etas.any { it.scheduled && it.minutes != null }
            val none = mins.isEmpty()
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (none) {
                    StreamlinedPill(noneLabel)
                } else {
                    val primary = mins[0]
                    val secondary = mins.getOrNull(1)
                    Row(verticalAlignment = Alignment.Bottom) {
                        if (primary <= 1) {
                            val glassPalette = LocalLiquidGlassPalette.current
                            val beaconBg = if (Ink.isLiquidGlass) glassPalette.brandSolid else Ink.accent
                            val beaconRim = if (Ink.isLiquidGlass) {
                                Modifier.border(
                                    width = 0.5.dp,
                                    color = Color.White.copy(alpha = if (glassPalette.isDark) 0.28f else 0.48f),
                                    shape = PillShape,
                                )
                            } else {
                                Modifier
                            }
                            Row(
                                Modifier
                                    .clip(PillShape)
                                    .background(beaconBg)
                                    .then(beaconRim)
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                LivePulseDot(active = true, size = 5.dp, color = Ink.onAccent)
                                Spacer(Modifier.width(4.dp))
                                AnimatedEtaText(
                                    text = "${primary}′",
                                    style = Ink.arrivalEta.copy(
                                        color = Ink.onAccent,
                                        fontSize = (18f * Ink.effectiveScale).sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        } else {
                            AnimatedEtaText(
                                text = "${primary}′",
                                style = Ink.arrivalEta.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                        if (secondary != null) {
                            Spacer(Modifier.width(6.dp))
                            AnimatedEtaText(
                                text = "${secondary}′",
                                style = Ink.arrivalStop.copy(
                                    fontSize = (15f * Ink.effectiveScale).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                ),
                                modifier = Modifier.padding(bottom = 2.dp),
                            )
                        }
                    }
                }
                if (scheduled || none) {
                    Spacer(Modifier.width(5.dp))
                    if (!Ink.isElder) HelpMark { onHelp(if (none) Help.None else Help.Scheduled) }
                }
            }
        }
    }
}

@Composable
internal fun FailLine(onRetry: () -> Unit) {
    if (Ink.isLiquidGlass) {
        val palette = LocalLiquidGlassPalette.current
        Box(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Glyph(Glyphs.info, null, palette.foreground, 16.dp)
                    Spacer(Modifier.width(8.dp))
                    BasicText(stringResource(R.string.fail), style = Ink.body.copy(color = palette.foreground), modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Row(
                        modifier = Modifier
                            .clip(PillShape)
                            .background(palette.brandSolid)
                            .clickable(remember { MutableInteractionSource() }, null, onClick = onRetry)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Glyph(Glyphs.retry, stringResource(R.string.cd_retry), Color.White, 14.dp)
                        Spacer(Modifier.width(5.dp))
                        BasicText(stringResource(R.string.label_retry), style = Ink.small.copy(color = Color.White, fontWeight = FontWeight.SemiBold))
                    }
                }
            }
        }
        return
    }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .clip(Ink.cardShape)
            .background(Ink.wash)
            .border(Ink.lineWidth, Ink.line, Ink.cardShape),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Glyph(Glyphs.info, null, Ink.black, 16.dp)
            Spacer(Modifier.width(8.dp))
            BasicText(stringResource(R.string.fail), style = Ink.body, modifier = Modifier.weight(1f))
            InkButton(Glyphs.retry, stringResource(R.string.cd_retry), label = stringResource(R.string.label_retry), onClick = onRetry)
        }
    }
}
