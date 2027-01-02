package com.wusper.eta.ui

import com.onemorethink.liquidglass.components.LocalGlassToast
import com.onemorethink.liquidglass.components.GlassBadge
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.GoogleMapOptions
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.JointType
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.PolylineOptions
import com.google.android.gms.maps.model.RoundCap
import com.onemorethink.liquidglass.components.GlassButton
import com.onemorethink.liquidglass.components.GlassButtonSize
import com.onemorethink.liquidglass.engine.GlassStyles
import com.onemorethink.liquidglass.popup.GlassPopupFrom
import com.onemorethink.liquidglass.popup.GlassDropdownMenu
import com.onemorethink.liquidglass.popup.GlassDropdownEntry
import androidx.compose.material3.LocalContentColor
import com.wusper.eta.R
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.DetailStop
import com.wusper.eta.data.EtaSlot
import com.wusper.eta.data.RouteFocus
import com.wusper.eta.data.boardingFare
import com.wusper.eta.data.detailStopKey
import com.wusper.eta.data.haversineMeters
import com.wusper.eta.data.nearestStop
import kotlinx.coroutines.launch

@Composable
fun RouteDetailPane(model: AppModel, modifier: Modifier = Modifier) {
    val focus = model.detail ?: return
    val expanded = remember(focus.favId) { mutableStateMapOf<String, Boolean>() }
    var showCodes by remember(focus.favId) { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focusIcon = when (focus) {
        is RouteFocus.Mtr -> Glyphs.mtr
        is RouteFocus.Bus -> when (focus.route.co) {
            "KMB" -> Glyphs.kmb
            "CTB" -> Glyphs.ctb
            "GMB" -> Glyphs.gmb
            "LRT" -> Glyphs.lightRail
            else -> Glyphs.bus
        }
    }
    val nearest = remember(model.detailStops, model.lat, model.lng) {
        nearestStop(model.detailStops, model.lat, model.lng)
    }
    // Auto-scroll to favorited or focused stop once stops finish loading
    LaunchedEffect(focus.favId, focus.focusStopId, model.detailReady) {
        if (!model.detailReady || model.detailStops.isEmpty() || focus.focusStopId.isBlank()) return@LaunchedEffect
        val idx = model.detailStops.indexOfFirst { it.id == focus.focusStopId }
        if (idx >= 0) {
            if (Ink.reduceMotion) listState.scrollToItem(idx + 1) else listState.animateScrollToItem(idx + 1)
        }
    }
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(if (Ink.isLiquidGlass || Ink.isStandard || Ink.isEditorialPaper) Color.Transparent else Ink.paper),
    ) {
        val header = (maxHeight * 0.07f).coerceAtLeast(52.dp)
        val tools = (maxHeight * 0.10f).coerceAtLeast(62.dp)
        val map = if (Ink.isLiquidGlass) (maxHeight * 0.28f).coerceIn(170.dp, 260.dp) else maxHeight * 0.34f
        val list = (maxHeight - header - tools - map).coerceAtLeast(120.dp)
        fun jump(index: Int) {
            if (model.detailStops.isEmpty()) return
            val at = index.coerceIn(0, model.detailStops.lastIndex)
            scope.launch {
                // +1 offset for the LiveStatusBar header item in LazyColumn
                if (Ink.reduceMotion) listState.scrollToItem(at + 1) else listState.animateScrollToItem(at + 1)
            }
        }
        val toast = LocalGlassToast.current
        Column(Modifier.fillMaxSize()) {
            val nearestFare = nearest?.let { boardingFare(model.detailFares[detailStopKey(it.seq, it.id)]) }
            val routeLabel = when (focus) {
                is RouteFocus.Bus -> focus.route.route
                is RouteFocus.Mtr -> focus.name
            }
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
                        onClick = { model.closeDetail() },
                        tint = if (palette.isDark) 0.28f else 0.22f,
                        blur = 0f,
                        optics = LiquidGlassOpticalPresets.ControlPill,
                        contentColor = palette.foreground,
                        size = GlassButtonSize.Md,
                        icon = { Glyph(Glyphs.back, stringResource(R.string.label_back), palette.foreground, 18.dp) },
                    )
                    LiquidGlassChromeSurface(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        cornerRadius = 999.dp,
                        elevation = 14.dp,
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(palette.brandSolid),
                                contentAlignment = Alignment.Center,
                            ) {
                                when (focus) {
                                    is RouteFocus.Bus -> if (focus.route.co != "LRT") {
                                        OperatorMark(focus.route.co, Color.White, 14.dp)
                                    } else {
                                        Glyph(focusIcon, null, Color.White, 14.dp)
                                    }
                                    else -> Glyph(focusIcon, null, Color.White, 14.dp)
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            BasicText(
                                routeLabel,
                                style = Ink.detailTitle.copy(color = palette.foreground),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (nearestFare != null) {
                                Spacer(Modifier.width(8.dp))
                                GlassBadge(
                                    text = nearestFare,
                                    color = palette.brandSolid,
                                    speed = 0f,
                                    width = (nearestFare.length * 8 + 20).coerceIn(52, 92).dp,
                                    height = 22.dp,
                                )
                            }
                        }
                    }
                }
            } else {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(header)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    InkButton(Glyphs.back, stringResource(R.string.label_back), label = stringResource(R.string.label_back)) {
                        model.closeDetail()
                    }
                    Row(
                        Modifier.weight(1f).padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Ink.accent),
                            contentAlignment = Alignment.Center,
                        ) {
                            when (focus) {
                                is RouteFocus.Bus -> if (focus.route.co != "LRT") {
                                    OperatorMark(focus.route.co, Ink.onAccent, 14.dp)
                                } else {
                                    Glyph(focusIcon, null, Ink.onAccent, 14.dp)
                                }
                                else -> Glyph(focusIcon, null, Ink.onAccent, 14.dp)
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        BasicText(
                            routeLabel,
                            style = Ink.detailTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (nearestFare != null) {
                            Spacer(Modifier.width(8.dp))
                            if (!Ink.isElder) StreamlinedPill(nearestFare, icon = Glyphs.fare)
                        }
                    }
                }
                Hair()
            }
            if (Ink.isLiquidGlass) {
                val palette = LocalLiquidGlassPalette.current
                val mapShape = RoundedCornerShape(24.dp)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .height(map)
                        .clip(mapShape)
                        .border(0.85.dp, palette.border, mapShape),
                ) {
                    RouteStopMap(
                        model.detailStops,
                        hereLat = model.lat,
                        hereLng = model.lng,
                        focusStopId = focus.focusStopId,
                        pathPoints = model.detailPathPoints,
                        onStop = { key ->
                            val index = model.detailStops.indexOfFirst { "${it.seq}|${it.id}" == key }
                            if (index >= 0) jump(index)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else {
                RouteStopMap(
                    model.detailStops,
                    hereLat = model.lat,
                    hereLng = model.lng,
                    focusStopId = focus.focusStopId,
                    pathPoints = model.detailPathPoints,
                    onStop = { key ->
                        val index = model.detailStops.indexOfFirst { "${it.seq}|${it.id}" == key }
                        if (index >= 0) jump(index)
                    },
                    modifier = Modifier.fillMaxWidth().height(map),
                )
                Hair()
            }
            val listContent: @Composable () -> Unit = {
                if (model.detailReady && model.detailStops.isEmpty()) {
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        FailLine { model.openDetail(focus) }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            horizontal = if (Ink.isLiquidGlass) 14.dp else 18.dp,
                            vertical = if (Ink.isLiquidGlass) 4.dp else 0.dp,
                        ),
                    ) {
                        item(key = "detail-live") {
                            LiveStatusBar(
                                lastUpdatedAt = model.lastUpdatedAt,
                                refreshing = model.refreshing,
                                onRefresh = { model.refresh() },
                                embedded = Ink.isLiquidGlass,
                                leading = {
                                    val destLabel = when (focus) {
                                        is RouteFocus.Bus -> if (focus.route.dest.isNotBlank()) stringResource(R.string.bound_to, focus.route.dest) else ""
                                        is RouteFocus.Mtr -> stringResource(if (focus.side == "down") R.string.down else R.string.up)
                                    }
                                    if (destLabel.isNotEmpty()) {
                                        BasicText(destLabel, style = Ink.meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                },
                            )
                        }
                        if (!model.detailReady) {
                            items(5, key = { "detail-skel-$it" }) {
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ShimmerBox(width = 28.dp, height = 28.dp, radius = 999.dp)
                                    Spacer(Modifier.width(12.dp))
                                    ShimmerBox(width = 160.dp, height = 16.dp, radius = 6.dp)
                                    Spacer(Modifier.weight(1f))
                                    ShimmerBox(width = 36.dp, height = 18.dp, radius = 6.dp)
                                }
                            }
                        }
                        itemsIndexed(
                            model.detailStops,
                            key = { _, stop -> "${stop.seq}-${stop.id}" },
                            contentType = { _, _ -> "stop" },
                        ) { index, stop ->
                            val rowKey = detailStopKey(stop.seq, stop.id)
                            val open = expanded[rowKey] == true
                            val isNearest = nearest?.id == stop.id || (focus.focusStopId.isNotBlank() && focus.focusStopId == stop.id)
                            val stopSaved = model.isStopFav(focus, stop.id)
                            val stopFare = boardingFare(model.detailFares[rowKey])
                            StopEtaRow(
                                stop = stop,
                                isFirst = index == 0,
                                isLast = index == model.detailStops.lastIndex,
                                isNearest = isNearest,
                                saved = stopSaved,
                                onToggleFav = { model.toggleStopFav(stop) },
                                next = model.detailNext[stop.id],
                                times = model.detailTimes[stop.id].orEmpty(),
                                transfers = model.detailTransfers[stop.id],
                                fare = stopFare,
                                open = open,
                                showCode = showCodes,
                                onOpenChange = { next ->
                                    expanded[rowKey] = next
                                    if (next) model.ensureTransfers(stop.id)
                                },
                            )
                        }
                    }
                }
            }
            if (Ink.isLiquidGlass) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                ) {
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxSize(),
                        cornerRadius = 26.dp,
                        elevation = 8.dp,
                    ) {
                        listContent()
                    }
                }
            } else {
                Box(Modifier.fillMaxWidth().height(list)) {
                    listContent()
                }
                Hair()
            }
            val onNearAction = {
                val hereLat = model.lat
                val hereLng = model.lng
                val index = model.detailStops.indices.minByOrNull { i ->
                    val stop = model.detailStops[i]
                    if (stop.lat == 0.0 || stop.lng == 0.0 || hereLat == 0.0) Double.MAX_VALUE
                    else haversineMeters(hereLat, hereLng, stop.lat, stop.lng)
                } ?: 0
                jump(index)
            }
            if (Ink.isLiquidGlass) {
                val flipLabel = stringResource(R.string.tool_flip)
                val nearLabel = stringResource(R.string.tool_near)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    LiquidGlassChromeSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(tools),
                        cornerRadius = 999.dp,
                        elevation = 16.dp,
                    ) {
                        DetailTools(
                            Modifier
                                .fillMaxSize()
                                .padding(horizontal = 6.dp, vertical = 5.dp),
                            codesOn = showCodes,
                            onFlip = {
                                model.switchDetailDirection()
                                toast?.show(title = flipLabel, durationMs = 1500L, gather = false)
                            },
                            onTop = { jump(0) },
                            onEnd = { jump(model.detailStops.lastIndex) },
                            onNear = {
                                onNearAction()
                                toast?.show(title = nearLabel, durationMs = 1500L, gather = false)
                            },
                            onCodes = { showCodes = !showCodes },
                        )
                    }
                }
            } else {
                DetailTools(
                    Modifier
                        .fillMaxWidth()
                        .height(tools)
                        .background(Ink.bar)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    codesOn = showCodes,
                    onFlip = { model.switchDetailDirection() },
                    onTop = { jump(0) },
                    onEnd = { jump(model.detailStops.lastIndex) },
                    onNear = onNearAction,
                    onCodes = { showCodes = !showCodes },
                )
            }
        }
    }
}

@Composable
private fun DetailTools(
    modifier: Modifier,
    codesOn: Boolean,
    onFlip: () -> Unit,
    onTop: () -> Unit,
    onEnd: () -> Unit,
    onNear: () -> Unit,
    onCodes: () -> Unit,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ToolAction(Glyphs.bothWays, stringResource(R.string.tool_flip), false, Modifier.weight(1f), onFlip)
        ToolAction(Glyphs.toTop, stringResource(R.string.tool_top), false, Modifier.weight(1f), onTop)
        ToolAction(Glyphs.toBottom, stringResource(R.string.tool_end), false, Modifier.weight(1f), onEnd)
        ToolAction(Glyphs.locate, stringResource(R.string.tool_near), false, Modifier.weight(1f), onNear)
        ToolAction(Glyphs.codes, stringResource(R.string.tool_code), codesOn, Modifier.weight(1f), onCodes)
    }
}

@Composable
private fun ToolAction(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val on = selected || pressed
    val scale = rememberPressScale(pressed, 0.92f)
    if (Ink.isLiquidGlass) {
        // Rendered inside the outer LiquidGlassChromeSurface capsule — avoids glass-in-glass
        // shader stacking and keeps all 5 icon+label slots 100% legible on narrow screens.
        val palette = LocalLiquidGlassPalette.current
        val bg = when {
            selected -> palette.brandSolid
            pressed -> palette.well
            else -> Color.Transparent
        }
        val fg = if (selected) Color.White else palette.foreground
        val rim = when {
            selected -> Color.White.copy(alpha = 0.34f)
            pressed -> palette.border
            else -> Color.Transparent
        }
        Column(
            modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(PillShape)
                .background(bg)
                .then(if (selected || pressed) Modifier.border(0.75.dp, rim, PillShape) else Modifier)
                .clickable(source, indication = null, onClick = onClick)
                .padding(horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Glyph(icon, label, fg, 17.dp)
            Spacer(Modifier.height(2.dp))
            BasicText(
                label,
                style = Ink.small.copy(
                    color = fg,
                    fontSize = 10.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }
    val bg by animateColorAsState(
        targetValue = if (on) Ink.accent else Ink.wash,
        animationSpec = tween(if (Ink.reduceMotion) 0 else 140),
        label = "toolBg",
    )
    val fg by animateColorAsState(
        targetValue = if (on) Ink.onAccent else Ink.black,
        animationSpec = tween(if (Ink.reduceMotion) 0 else 140),
        label = "toolFg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (on) Ink.accent else Ink.line,
        animationSpec = tween(if (Ink.reduceMotion) 0 else 140),
        label = "toolBorder",
    )
    Column(
        modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CardShape16)
            .background(bg)
            .border(Ink.lineWidth, borderColor, CardShape16)
            .clickable(source, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Glyph(icon, label, fg, 18.dp)
        Spacer(Modifier.height(2.dp))
        BasicText(
            label,
            style = if (on) Ink.toolLabelOn else Ink.toolLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StopEtaRow(
    stop: DetailStop,
    isFirst: Boolean,
    isLast: Boolean,
    isNearest: Boolean,
    saved: Boolean,
    onToggleFav: () -> Unit,
    next: EtaSlot?,
    times: List<EtaSlot>,
    transfers: List<String>?,
    fare: String?,
    open: Boolean,
    showCode: Boolean,
    onOpenChange: (Boolean) -> Unit,
) {
    val onToggle = { onOpenChange(!open) }
    val none = stringResource(R.string.none)
    val more = stringResource(R.string.cd_more_eta)
    val favCd = stringResource(if (saved) R.string.cd_fav_on else R.string.cd_fav_off)
    val fareLine = if (!Ink.isElder) fare?.let { stringResource(R.string.fare_line, it) } else null
    val eta = when {
        next == null -> ""
        next.minutes == null -> none
        else -> "${next.minutes}′"
    }
    val upcoming = times.mapNotNull { it.minutes }.take(3)
    val extra = when {
        next == null -> ""
        upcoming.isEmpty() -> none
        else -> upcoming.joinToString("   ") { "$it′" }
    }
    val rowClick = remember(stop.seq, stop.id) { MutableInteractionSource() }
    val chevronAngle by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "chevron",
    )
    val favPop = remember(stop.seq, stop.id) { Animatable(1f) }
    LaunchedEffect(saved) {
        if (!Ink.reduceMotion) {
            favPop.snapTo(0.84f)
            favPop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium))
        }
    }
    val glassPalette = LocalLiquidGlassPalette.current
    val nodeSolid = open || isFirst || isLast || isNearest
    val nodeBg by animateColorAsState(
        targetValue = when {
            nodeSolid && Ink.isLiquidGlass -> glassPalette.brandSolid
            nodeSolid -> Ink.accent
            Ink.isLiquidGlass -> glassPalette.well
            else -> Ink.wash
        },
        animationSpec = tween(if (Ink.reduceMotion) 0 else 160),
        label = "nodeBg",
    )
    val nodeFg by animateColorAsState(
        targetValue = if (nodeSolid) Color.White else if (Ink.isLiquidGlass) glassPalette.foreground else Ink.black,
        animationSpec = tween(if (Ink.reduceMotion) 0 else 160),
        label = "nodeFg",
    )
    val trackColor = if (Ink.isLiquidGlass) glassPalette.rail else if (Ink.lineWidth > 0.dp) Ink.line else Ink.mute.copy(alpha = 0.25f)

    // Sample GlassDropdownMenu surface content: ETA extras, fare, transfers.
    val dropdownItems = buildList {
        if (extra.isNotEmpty()) {
            add(
                GlassDropdownEntry.Action(
                    label = extra,
                    icon = {
                        Glyph(Glyphs.clock, null, LocalContentColor.current, 16.dp)
                    },
                    onClick = {},
                ),
            )
        }
        if (fareLine != null) {
            add(
                GlassDropdownEntry.Action(
                    label = fareLine,
                    icon = {
                        Glyph(Glyphs.fare, null, LocalContentColor.current, 16.dp)
                    },
                    onClick = {},
                ),
            )
        }
        if (!transfers.isNullOrEmpty()) {
            add(
                GlassDropdownEntry.Action(
                    label = transfers.joinToString("   "),
                    icon = {
                        Glyph(Glyphs.transfer, null, LocalContentColor.current, 16.dp)
                    },
                    onClick = {},
                ),
            )
        }
        if (isEmpty()) {
            add(GlassDropdownEntry.Action(label = none, onClick = {}))
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clickable(rowClick, indication = null, onClick = onToggle),
    ) {
        // Overlay spine: avoid intrinsic height with SubcomposeLayout descendants (AnimatedVisibility).
        Box(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.width(44.dp))
                Row(
                    Modifier
                        .weight(1f)
                        .padding(vertical = if (Ink.isElder) 14.dp else 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                Column(Modifier.weight(1f)) {
                    BasicText(
                        stop.name,
                        style = if (isNearest) Ink.detailStop.copy(fontWeight = FontWeight.Bold) else Ink.detailStop,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!Ink.isElder && fare != null) {
                        Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Glyph(Glyphs.fare, null, Ink.mute, 11.dp)
                            Spacer(Modifier.width(3.dp))
                            BasicText(fare, style = Ink.meta, maxLines = 1, softWrap = false)
                        }
                    }
                    AnimatedVisibility(
                        visible = showCode,
                        enter = if (Ink.reduceMotion) EnterTransition.None else expandVertically(tween(180)) + fadeIn(tween(140)),
                        exit = if (Ink.reduceMotion) ExitTransition.None else shrinkVertically(tween(150)) + fadeOut(tween(110)),
                    ) {
                        Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Glyph(Glyphs.codes, null, Ink.mute, 12.dp)
                            Spacer(Modifier.width(4.dp))
                            BasicText(stop.id, style = Ink.detailMeta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Spacer(Modifier.width(6.dp))
                if (next == null) {
                    ShimmerBox(width = 34.dp, height = 18.dp, radius = 6.dp)
                } else if (next.minutes == null) {
                    StreamlinedPill(eta)
                } else {
                    AnimatedEtaText(eta, style = Ink.detailEta)
                }
                Spacer(Modifier.width(8.dp))
                // Per-stop 1-tap bookmark toggle
                val favSource = remember(stop.seq, stop.id) { MutableInteractionSource() }
                val favBg = when {
                    saved && Ink.isLiquidGlass -> glassPalette.brandSolid
                    saved -> Ink.accent
                    Ink.isLiquidGlass -> glassPalette.well
                    else -> Ink.wash
                }
                val favBorder = when {
                    saved && Ink.isLiquidGlass -> glassPalette.brand
                    saved -> Ink.accent
                    Ink.isLiquidGlass -> glassPalette.border
                    else -> Ink.line
                }
                if (Ink.isLiquidGlass) {
                    GlassButton(
                        onClick = onToggleFav,
                        tint = if (saved) 0.62f else (if (glassPalette.isDark) 0.28f else 0.22f),
                        blur = 0f,
                        preset = if (saved) GlassStyles.Sapphire else null,
                        optics = if (saved) GlassStyles.Sapphire.optics else LiquidGlassOpticalPresets.ControlPill,
                        contentColor = if (saved) Color.White else glassPalette.foreground,
                        size = GlassButtonSize.Sm,
                        pull = false,
                        cohesionEnabled = false,
                        icon = {
                            Glyph(
                                if (saved) Glyphs.favOn else Glyphs.saved,
                                favCd,
                                if (saved) Color.White else glassPalette.foreground,
                                15.dp,
                            )
                        },
                        modifier = Modifier.graphicsLayer {
                            scaleX = favPop.value
                            scaleY = favPop.value
                        },
                    )
                    Spacer(Modifier.width(6.dp))
                    // Real sample GlassDropdownMenu (Morph / over=true), synced safely across LazyColumn reuse.
                    GlassDropdownMenu(
                        triggerLabel = more,
                        items = dropdownItems,
                        over = true,
                        from = GlassPopupFrom.Top,
                        customAnchor = { popupState ->
                            val currentOpen by rememberUpdatedState(open)
                            val currentOnOpenChange by rememberUpdatedState(onOpenChange)
                            var synced by remember(popupState) { mutableStateOf(false) }
                            LaunchedEffect(open) {
                                if (open) popupState.open() else popupState.close()
                                synced = true
                            }
                            LaunchedEffect(popupState.expanded) {
                                if (synced && !popupState.expanded && currentOpen) {
                                    currentOnOpenChange(false)
                                }
                            }
                            DisposableEffect(popupState) {
                                onDispose { popupState.close() }
                            }
                            GlassButton(
                                onClick = onToggle,
                                tint = if (open) 0.62f else (if (glassPalette.isDark) 0.28f else 0.22f),
                                blur = 0f,
                                preset = if (open) GlassStyles.Sapphire else null,
                                optics = if (open) GlassStyles.Sapphire.optics else LiquidGlassOpticalPresets.ControlPill,
                                contentColor = if (open) Color.White else glassPalette.foreground,
                                size = GlassButtonSize.Sm,
                                pull = false,
                                cohesionEnabled = false,
                                icon = {
                                    Glyph(
                                        Glyphs.chevron,
                                        more,
                                        if (open) Color.White else glassPalette.foreground,
                                        16.dp,
                                    )
                                },
                                modifier = Modifier.graphicsLayer {
                                    rotationZ = if (Ink.reduceMotion) (if (open) 180f else 0f) else chevronAngle
                                },
                            )
                        },
                    )
                } else {
                    Box(
                        Modifier
                            .size(32.dp)
                            .graphicsLayer {
                                scaleX = favPop.value
                                scaleY = favPop.value
                            }
                            .clip(CircleShape)
                            .background(favBg)
                            .border(Ink.lineWidth, favBorder, CircleShape)
                            .semantics {
                                contentDescription = favCd
                                role = Role.Button
                            }
                            .clickable(favSource, indication = null, onClick = onToggleFav),
                        contentAlignment = Alignment.Center,
                    ) {
                        Glyph(
                            if (saved) Glyphs.favOn else Glyphs.saved,
                            null,
                            if (saved) Ink.onAccent else Ink.black,
                            15.dp,
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    val source = remember(stop.seq, stop.id) { MutableInteractionSource() }
                    val openBg = when {
                        open -> Ink.accent
                        else -> Ink.wash
                    }
                    val openBorder = when {
                        open -> Ink.accent
                        else -> Ink.line
                    }
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(openBg)
                            .border(Ink.lineWidth, openBorder, CircleShape)
                            .graphicsLayer { rotationZ = if (Ink.reduceMotion) (if (open) 180f else 0f) else chevronAngle }
                            .semantics {
                                contentDescription = more
                                role = Role.Button
                            }
                            .clickable(source, indication = null, onClick = onToggle),
                        contentAlignment = Alignment.Center,
                    ) {
                        Glyph(Glyphs.chevron, null, if (open) Ink.onAccent else Ink.black, 16.dp)
                    }
                }
                }
            }

            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .width(34.dp)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .width(2.dp)
                            .weight(1f)
                            .background(if (isFirst) Color.Transparent else trackColor),
                    )
                    Box(
                        Modifier
                            .width(2.dp)
                            .weight(1f)
                            .background(if (isLast && !open) Color.Transparent else trackColor),
                    )
                }
                val outerRingBg = when {
                    isNearest && Ink.isLiquidGlass -> glassPalette.well
                    isNearest -> Ink.paper
                    else -> nodeBg
                }
                val outerBorderColor = when {
                    nodeSolid && Ink.isLiquidGlass -> glassPalette.brand
                    nodeSolid -> Ink.accent
                    Ink.isLiquidGlass -> glassPalette.border
                    else -> Ink.line
                }
                Box(
                    Modifier
                        .size(if (isNearest) 32.dp else 28.dp)
                        .clip(CircleShape)
                        .background(outerRingBg)
                        .border(if (isNearest) 2.dp else if (Ink.isLiquidGlass) 0.75.dp else Ink.lineWidth, outerBorderColor, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(if (isNearest) 24.dp else 28.dp)
                            .clip(CircleShape)
                            .background(nodeBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            if (stop.seq > 0) stop.seq.toString() else "",
                            style = Ink.small.copy(
                                color = nodeFg,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                            ),
                        )
                    }
                }
            }
        }
        // Non-liquid-glass keeps the inline expand panel. Liquid glass uses GlassDropdownMenu above.
        if (!Ink.isLiquidGlass) {
            AnimatedVisibility(
                visible = open,
                enter = if (Ink.reduceMotion) {
                    EnterTransition.None
                } else {
                    expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(180))
                },
                exit = if (Ink.reduceMotion) {
                    ExitTransition.None
                } else {
                    shrinkVertically(tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(130))
                },
            ) {
                Box(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.width(44.dp))
                        Box(
                            Modifier
                                .weight(1f)
                                .padding(bottom = 12.dp)
                                .clip(FieldShape14)
                                .background(Ink.wash)
                                .border(Ink.lineWidth, Ink.line, FieldShape14),
                        ) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                            if (extra.isNotEmpty()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Glyph(Glyphs.clock, null, Ink.black, 15.dp)
                                    Spacer(Modifier.width(6.dp))
                                    AnimatedEtaText(extra, style = Ink.detailEta)
                                }
                            }
                            if (!Ink.isElder && fare != null) {
                                Spacer(Modifier.height(6.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Glyph(Glyphs.fare, null, Ink.mute, 14.dp)
                                    Spacer(Modifier.width(6.dp))
                                    BasicText(fareLine ?: fare, style = Ink.detailMeta)
                                }
                            }
                            if (!transfers.isNullOrEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Row(verticalAlignment = Alignment.Top) {
                                    Glyph(Glyphs.transfer, null, Ink.mute, 14.dp)
                                    Spacer(Modifier.width(6.dp))
                                    BasicText(
                                        transfers.joinToString("   "),
                                        style = Ink.detailMeta,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            }
                        }
                    }
                    Box(
                        Modifier
                            .align(Alignment.CenterStart)
                            .width(34.dp)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!isLast) {
                            Box(Modifier.width(2.dp).fillMaxHeight().background(trackColor))
                        }
                    }
                }
            }
        }
        Hair()
    }
}

@Composable
private fun RouteStopMap(
    stops: List<DetailStop>,
    hereLat: Double,
    hereLng: Double,
    focusStopId: String,
    pathPoints: List<Pair<Double, Double>>,
    onStop: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    GoogleRouteMap(stops, hereLat, hereLng, focusStopId, pathPoints, onStop, modifier)
}

@Composable
internal fun GoogleRouteMap(
    stops: List<DetailStop>,
    hereLat: Double,
    hereLng: Double,
    focusStopId: String,
    pathPoints: List<Pair<Double, Double>>,
    onStop: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = context as? LifecycleOwner
    var map by remember { mutableStateOf<GoogleMap?>(null) }
    var followed by remember(stops) { mutableStateOf(true) }
    val icons = remember { HashMap<Int, com.google.android.gms.maps.model.BitmapDescriptor>() }
    val onStopNow = rememberUpdatedState(onStop)
    val initialPos = remember {
        val target = (if (focusStopId.isNotBlank()) stops.firstOrNull { it.id == focusStopId && it.lat != 0.0 } else null)
            ?: nearestStop(stops, hereLat, hereLng)
            ?: stops.firstOrNull { it.lat != 0.0 && it.lng != 0.0 }
        when {
            target != null -> LatLng(target.lat, target.lng)
            hereLat != 0.0 && hereLng != 0.0 -> LatLng(hereLat, hereLng)
            else -> LatLng(22.3193, 114.1694)
        }
    }
    val mapView = remember {
        val options = GoogleMapOptions().camera(CameraPosition.fromLatLngZoom(initialPos, 16f))
        MapView(context, options).apply {
            onCreate(Bundle())
            getMapAsync { google ->
                google.uiSettings.apply {
                    isZoomControlsEnabled = false
                    isMapToolbarEnabled = false
                    isCompassEnabled = false
                    isMyLocationButtonEnabled = false
                }
                google.moveCamera(CameraUpdateFactory.newLatLngZoom(initialPos, 16f))
                google.setOnCameraMoveStartedListener { reason ->
                    if (reason == GoogleMap.OnCameraMoveStartedListener.REASON_GESTURE) followed = false
                }
                map = google
            }
        }
    }
    DisposableEffect(lifecycleOwner, mapView) {
        var destroyed = false
        fun teardown() {
            if (destroyed) return
            destroyed = true
            icons.clear()
            runCatching { mapView.onPause() }
            runCatching { mapView.onStop() }
            runCatching { mapView.onDestroy() }
        }
        val owner = lifecycleOwner
        if (owner == null) {
            runCatching { mapView.onStart() }
            runCatching { mapView.onResume() }
            onDispose { teardown() }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> if (!destroyed) runCatching { mapView.onStart() }
                    Lifecycle.Event.ON_RESUME -> if (!destroyed) runCatching { mapView.onResume() }
                    Lifecycle.Event.ON_PAUSE -> if (!destroyed) runCatching { mapView.onPause() }
                    Lifecycle.Event.ON_STOP -> if (!destroyed) runCatching { mapView.onStop() }
                    Lifecycle.Event.ON_DESTROY -> teardown()
                    else -> Unit
                }
            }
            owner.lifecycle.addObserver(observer)
            val state = owner.lifecycle.currentState
            if (state.isAtLeast(Lifecycle.State.STARTED)) runCatching { mapView.onStart() }
            if (state.isAtLeast(Lifecycle.State.RESUMED)) runCatching { mapView.onResume() }
            onDispose {
                owner.lifecycle.removeObserver(observer)
                teardown()
            }
        }
    }
    AndroidView(factory = { mapView }, modifier = modifier)
    LaunchedEffect(map, stops, pathPoints) {
        val google = map ?: return@LaunchedEffect
        placeStops(google, stops, icons, pathPoints) { onStopNow.value(it) }
    }
    LaunchedEffect(map, stops, hereLat, hereLng, focusStopId, followed) {
        val google = map ?: return@LaunchedEffect
        if (!followed) return@LaunchedEffect
        val stop = (if (focusStopId.isNotBlank()) stops.firstOrNull { it.id == focusStopId && it.lat != 0.0 } else null)
            ?: nearestStop(stops, hereLat, hereLng)
            ?: return@LaunchedEffect
        val update = CameraUpdateFactory.newLatLngZoom(LatLng(stop.lat, stop.lng), 16f)
        try {
            google.moveCamera(update)
        } catch (_: Exception) {
            google.setOnMapLoadedCallback {
                if (followed) {
                    try {
                        google.moveCamera(update)
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }
}

private fun placeStops(
    google: GoogleMap,
    stops: List<DetailStop>,
    icons: MutableMap<Int, com.google.android.gms.maps.model.BitmapDescriptor>,
    pathPoints: List<Pair<Double, Double>>,
    onStop: (String) -> Unit,
) {
    google.clear()
    google.setOnMarkerClickListener { marker ->
        (marker.tag as? String)?.let(onStop)
        true
    }
    val valid = stops.filter { it.lat != 0.0 && it.lng != 0.0 }
    val path = pathPoints.filter { it.first != 0.0 || it.second != 0.0 }
    if (path.size >= 2 || valid.size >= 2) {
        val poly = PolylineOptions()
            .color(android.graphics.Color.argb(210, 11, 11, 12))
            .width(10f)
            .startCap(RoundCap())
            .endCap(RoundCap())
            .jointType(JointType.ROUND)
            .zIndex(1f)
        if (path.size >= 2) {
            // Real geometry from eta.wusper.com Worker (Google Routes, cached 30d).
            path.forEach { poly.add(LatLng(it.first, it.second)) }
        } else {
            // Graceful fallback only when Worker/Google geometry is missing.
            valid.forEach { poly.add(LatLng(it.lat, it.lng)) }
        }
        google.addPolyline(poly)
    }
    valid.forEach { stop ->
        val order = if (stop.seq > 0) stop.seq else 0
        val icon = icons.getOrPut(order) { numberedMarker(order) }
        google.addMarker(
            MarkerOptions()
                .position(LatLng(stop.lat, stop.lng))
                .icon(icon)
                .anchor(0.5f, 0.5f)
                .title(stop.name)
                .zIndex(2f),
        )?.apply { tag = "${stop.seq}|${stop.id}" }
    }
}

private fun numberedMarker(order: Int) = BitmapDescriptorFactory.fromBitmap(
    Bitmap.createBitmap(148, 148, Bitmap.Config.ARGB_8888).also { bitmap ->
        val canvas = Canvas(bitmap)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(11, 11, 12)
            style = Paint.Style.FILL
        }
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 10f
        }
        canvas.drawCircle(74f, 74f, 60f, fill)
        canvas.drawCircle(74f, 74f, 54f, ring)
        val label = if (order > 0) order.toString() else ""
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = if (label.length >= 3) 42f else 54f
            isFakeBoldText = true
        }
        val baseline = 74f - (text.descent() + text.ascent()) / 2f
        canvas.drawText(label, 74f, baseline, text)
    },
)
