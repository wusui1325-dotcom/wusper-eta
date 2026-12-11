package com.wusper.eta.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.components.GlassButton
import com.onemorethink.liquidglass.components.GlassButtonSize
import com.onemorethink.liquidglass.components.GlassIconPosition
import com.onemorethink.liquidglass.components.GlassInput
import com.onemorethink.liquidglass.components.GlassInputSize
import com.onemorethink.liquidglass.components.GlassTabOption
import com.onemorethink.liquidglass.components.GlassTabs
import com.onemorethink.liquidglass.components.GlassTabsSize
import com.onemorethink.liquidglass.engine.GlassStyles
import com.onemorethink.liquidglass.engine.LocalGlassBackdrop
import com.wusper.eta.R
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.FavRoute
import com.wusper.eta.data.Filter
import com.wusper.eta.data.Help
import com.wusper.eta.data.MtrLine
import com.wusper.eta.data.MtrStop
import com.wusper.eta.data.RideLeg
import com.wusper.eta.data.Route
import com.wusper.eta.data.SavedStop
import com.wusper.eta.data.Stop
import com.wusper.eta.data.TripPlan
import com.wusper.eta.data.accepts
import com.wusper.eta.data.boardingFare
import com.wusper.eta.data.formatMeters

@Composable
fun NearbyPane(model: AppModel, inline: Boolean) {
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) model.locateGranted()
    }
    Column(Modifier.fillMaxSize()) {
        Bar(
            icon = Glyphs.nearby,
            title = stringResource(R.string.tab_nearby),
            help = Help.Nearby,
            onHelp = { model.help = it },
        ) {
            InkButton(Glyphs.locate, stringResource(R.string.cd_locate)) {
                if (model.permitted(context)) model.locateGranted() else permission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            Spacer(Modifier.width(6.dp))
            InkButton(Glyphs.radiusIn, stringResource(R.string.cd_radius_in)) { model.radiusIn() }
            Spacer(Modifier.width(6.dp))
            InkButton(Glyphs.radiusOut, stringResource(R.string.cd_radius_out)) { model.radiusOut() }
            Spacer(Modifier.width(6.dp))
            InkButton(Glyphs.refresh, stringResource(R.string.cd_refresh)) { model.refresh() }
        }
        Filters(model)
        val shown = visibleStops(model)
        val open = shown.firstOrNull { it.key == model.openKey }
        val rest = shown.filter { it.key != model.openKey }
        val mtr = if (model.filter == Filter.All || model.filter == Filter.Mtr) model.mtr else emptyList()
        LazyColumn(Modifier.weight(1f)) {
            if (model.failed && shown.isEmpty()) {
                item { FailRow { model.refresh() } }
            }
            if (inline && open != null) {
                item(key = "board-${open.key}") { StopBoard(open, model, fav = true) }
            }
            if (inline) {
                items(mtr, key = { "m-${it.sta}" }) { station -> MtrBoard(station) { model.help = it } }
            } else {
                items(mtr, key = { "mc-${it.sta}" }) { station ->
                    CompactMtr(station) { model.openMtr(station) }
                }
            }
            items(if (inline) rest else shown, key = { it.key }) { stop ->
                CompactStop(stop, selected = stop.key == model.openKey) { model.open(stop.key) }
            }
        }
    }
}

@Composable
fun BoardPane(model: AppModel) {
    val stop = model.stopPageStop
    val boardListState = rememberLazyListState()
    val navBottom = if (Ink.isLiquidGlass) WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp
    Column(
        Modifier
            .fillMaxSize()
            .background(if (Ink.isLiquidGlass || Ink.isStandard) Color.Transparent else Ink.paper),
    ) {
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
                    onClick = { model.closeStopPage() },
                    tint = if (palette.isDark) 0.28f else 0.22f,
                    blur = 0f,
                    optics = LiquidGlassOpticalPresets.ControlPill,
                    contentColor = palette.foreground,
                    size = GlassButtonSize.Md,
                    icon = { Glyph(Glyphs.back, stringResource(R.string.label_back), palette.foreground, 18.dp) },
                )
                LiquidGlassChromeSurface(
                    modifier = Modifier.weight(1f),
                    cornerRadius = 24.dp,
                    elevation = 14.dp,
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Glyph(Glyphs.stopPole, null, palette.brand, 17.dp)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            BasicText(
                                stop?.name ?: stringResource(R.string.sec_stops),
                                style = Ink.title.copy(color = palette.foreground),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val nameEn = stop?.nameEn.orEmpty()
                            if (nameEn.isNotBlank() && !nameEn.equals(stop?.name, ignoreCase = true)) {
                                BasicText(nameEn, style = Ink.meta.copy(color = palette.mutedForeground), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                if (stop != null) {
                    val on = model.fav.any { it.key == stop.key }
                    val favFg = if (on) Color.White else palette.foreground
                    GlassButton(
                        onClick = { model.toggleFav(stop) },
                        preset = if (on) GlassStyles.Sapphire else null,
                        tint = if (on) 0.62f else (if (palette.isDark) 0.28f else 0.22f),
                        blur = 0f,
                        optics = if (on) GlassStyles.Sapphire.optics else LiquidGlassOpticalPresets.ControlPill,
                        contentColor = favFg,
                        size = GlassButtonSize.Md,
                        icon = { Glyph(if (on) Glyphs.favOn else Glyphs.saved, stringResource(if (on) R.string.cd_fav_on else R.string.cd_fav_off), favFg, 18.dp) },
                    )
                }
                GlassButton(
                    onClick = { model.refresh() },
                    tint = if (palette.isDark) 0.28f else 0.22f,
                    blur = 0f,
                    optics = LiquidGlassOpticalPresets.ControlPill,
                    contentColor = palette.foreground,
                    size = GlassButtonSize.Md,
                    icon = { Glyph(Glyphs.refresh, stringResource(R.string.cd_refresh), palette.foreground, 18.dp) },
                )
            }
        } else {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InkButton(Glyphs.back, stringResource(R.string.label_back), label = stringResource(R.string.label_back)) {
                    model.closeStopPage()
                }
                Spacer(Modifier.width(10.dp))
                Glyph(Glyphs.stopPole, null, Ink.black, 18.dp)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    BasicText(
                        stop?.name ?: stringResource(R.string.sec_stops),
                        style = Ink.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val nameEn = stop?.nameEn.orEmpty()
                    if (nameEn.isNotBlank() && !nameEn.equals(stop?.name, ignoreCase = true)) {
                        BasicText(nameEn, style = Ink.meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (stop != null) {
                    val on = model.fav.any { it.key == stop.key }
                    InkButton(if (on) Glyphs.favOn else Glyphs.saved, stringResource(if (on) R.string.cd_fav_on else R.string.cd_fav_off)) {
                        model.toggleFav(stop)
                    }
                    Spacer(Modifier.width(6.dp))
                }
                InkButton(Glyphs.refresh, stringResource(R.string.cd_refresh)) { model.refresh() }
            }
            Hair()
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                state = boardListState,
                modifier = Modifier.widthIn(max = 640.dp).fillMaxSize(),
                contentPadding = PaddingValues(
                    start = if (Ink.isLiquidGlass) 14.dp else 0.dp,
                    end = if (Ink.isLiquidGlass) 14.dp else 0.dp,
                    top = if (Ink.isLiquidGlass) 6.dp else 0.dp,
                    bottom = if (Ink.isLiquidGlass) navBottom + 24.dp else 12.dp,
                ),
            ) {
                if (stop != null) {
                    item(key = "board-${stop.key}") {
                        if (Ink.isLiquidGlass) {
                            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                                Box(Modifier.padding(vertical = 10.dp)) {
                                    StopBody(stop) { model.help = it }
                                }
                            }
                        } else {
                            Spacer(Modifier.height(8.dp))
                            StopBody(stop) { model.help = it }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SearchPane(model: AppModel) {
    val routeMode = model.searchMode == com.wusper.eta.data.SearchMode.Route
    val resultsListState = rememberLazyListState()
    val navBottom = if (Ink.isLiquidGlass) WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .then(if (Ink.isLiquidGlass) Modifier.imePadding() else Modifier),
        ) {
            if (Ink.isLiquidGlass) {
                val palette = LocalLiquidGlassPalette.current
                val frostedBackdrop = LocalLiquidFrostedBackdrop.current ?: LocalGlassBackdrop.current
                Box(
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = LiquidTopOverlayPadding + 4.dp,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    LiquidGlassChromeSurface(
                        cornerRadius = 999.dp,
                        elevation = 10.dp,
                    ) {
                        GlassTabs(
                            options = listOf(
                                GlassTabOption(
                                    value = com.wusper.eta.data.SearchMode.Route,
                                    label = stringResource(R.string.search_route),
                                    icon = { Glyph(Glyphs.routeCol, null, LocalContentColor.current, 15.dp) },
                                ),
                                GlassTabOption(
                                    value = com.wusper.eta.data.SearchMode.StopName,
                                    label = stringResource(R.string.search_stop),
                                    icon = { Glyph(Glyphs.stopPole, null, LocalContentColor.current, 15.dp) },
                                ),
                            ),
                            value = model.searchMode,
                            onValueChange = { model.chooseSearch(it) },
                            size = GlassTabsSize.Md,
                        )
                    }
                }
                Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth()) {
                    CompositionLocalProvider(LocalGlassBackdrop provides frostedBackdrop) {
                        GlassInput(
                            value = model.query,
                            onValueChange = { model.onQuery(it) },
                            placeholder = stringResource(if (routeMode) R.string.hint_route else R.string.hint_stop),
                            size = GlassInputSize.Lg,
                            maxWidth = Dp.Unspecified,
                            tint = if (palette.isDark) 0.38f else 0.44f,
                            blur = 0f,
                            optics = LiquidGlassOpticalPresets.Field,
                            leadingIcon = { Glyph(Glyphs.search, null, palette.foreground, 18.dp) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            } else {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    InkButton(
                        icon = Glyphs.routeCol,
                        cd = stringResource(R.string.search_route),
                        selected = routeMode,
                        label = stringResource(R.string.search_route),
                    ) {
                        model.chooseSearch(com.wusper.eta.data.SearchMode.Route)
                    }
                    InkButton(
                        icon = Glyphs.stopPole,
                        cd = stringResource(R.string.search_stop),
                        selected = !routeMode,
                        label = stringResource(R.string.search_stop),
                    ) {
                        model.chooseSearch(com.wusper.eta.data.SearchMode.StopName)
                    }
                }
                val fieldShape = RoundedCornerShape(16.dp)
                val searchFieldMod = Modifier.clip(fieldShape).background(Ink.wash).border(Ink.lineWidth, Ink.line, fieldShape)
                Row(
                    Modifier
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .fillMaxWidth()
                        .heightIn(min = 46.dp)
                        .then(searchFieldMod)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Glyph(Glyphs.search, null, Ink.mute, 18.dp)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (model.query.isEmpty()) {
                            BasicText(
                                stringResource(if (routeMode) R.string.hint_route else R.string.hint_stop),
                                style = Ink.meta,
                            )
                        }
                        BasicTextField(
                            value = model.query,
                            onValueChange = { model.onQuery(it) },
                            textStyle = Ink.body,
                            singleLine = true,
                            cursorBrush = SolidColor(Ink.black),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (model.query.isNotEmpty()) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Ink.surface)
                                .clickable(remember { MutableInteractionSource() }, null) { model.onQuery("") },
                            contentAlignment = Alignment.Center,
                        ) {
                            Glyph(Glyphs.close, stringResource(R.string.cd_clear), Ink.black, 14.dp)
                        }
                    }
                }
            }
            val listed = if (routeMode) model.foundRoutes.isNotEmpty() else model.foundStops.isNotEmpty() || model.foundMtr.isNotEmpty()
            LazyColumn(
                state = resultsListState,
                modifier = Modifier.weight(1f).padding(horizontal = if (Ink.isLiquidGlass) 16.dp else 20.dp),
                contentPadding = PaddingValues(bottom = if (Ink.isLiquidGlass) navBottom + LiquidBottomOverlayPadding else 12.dp),
            ) {
                if (model.searching && !listed) {
                    item { SearchNote(stringResource(R.string.search_loading)) }
                } else if (model.searchFailed && !listed) {
                    item { FailLine { model.retrySearch() } }
                } else if (model.searchFailed) {
                    item { SearchNote(stringResource(R.string.search_cached), retry = { model.retrySearch() }) }
                } else if (!model.searching && model.query.isNotBlank() && !listed) {
                    item { SearchNote(stringResource(R.string.search_empty)) }
                }
                if (routeMode) {
                    items(
                        model.foundRoutes,
                        key = { route -> "${route.key}|${route.dest}" },
                        contentType = { "route" },
                    ) { route ->
                        SearchRouteRow(route) { model.openRoute(route) }
                    }
                } else {
                    items(model.foundStops, key = { "fs-${it.key}" }, contentType = { "stop" }) { stop ->
                        NameRow(Glyphs.stopPole, stop.name, stop.nameEn) { model.openStop(stop) }
                    }
                    items(model.foundMtr, key = { "fm-${it.sta}" }, contentType = { "mtr" }) { station ->
                        NameRow(Glyphs.mtr, station.name, station.nameEn) { model.openRailStationFromSearch("MTR", station.sta) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchNote(text: String, retry: (() -> Unit)? = null) {
    if (Ink.isLiquidGlass) {
        val palette = LocalLiquidGlassPalette.current
        Box(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Glyph(Glyphs.info, null, palette.mutedForeground, 15.dp)
                    Spacer(Modifier.width(8.dp))
                    BasicText(text, style = Ink.body.copy(color = palette.foreground), modifier = Modifier.weight(1f))
                    if (retry != null) {
                        Spacer(Modifier.width(8.dp))
                        Row(
                            modifier = Modifier
                                .clip(PillShape)
                                .background(palette.brandSolid)
                                .clickable(remember { MutableInteractionSource() }, null, onClick = retry)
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
        }
        return
    }
    Box(Modifier.padding(top = 4.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph(Glyphs.info, null, Ink.mute, 15.dp)
            Spacer(Modifier.width(8.dp))
            BasicText(text, style = Ink.body, modifier = Modifier.weight(1f))
            if (retry != null) {
                Spacer(Modifier.width(8.dp))
                InkButton(Glyphs.retry, stringResource(R.string.cd_retry), label = stringResource(R.string.label_retry), onClick = retry)
            }
        }
    }
}

@Composable
private fun SearchRouteRow(route: Route, onClick: () -> Unit) {
    val bound = if (route.dest.isBlank()) "" else stringResource(R.string.bound_to, route.dest)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = if (Ink.isLiquidGlass) rememberLiquidPress(pressed, 0.985f) else rememberPressScale(pressed, 0.98f)
    val bg by animateColorAsState(if (pressed) Ink.surface else Ink.wash, tween(if (Ink.reduceMotion) 0 else 130), label = "srBg")
    val hasBusLogo = route.co.isNotBlank() && route.co != "LRT" && route.co != "MTR"
    val rowContent: @Composable () -> Unit = {
        val glassPalette = LocalLiquidGlassPalette.current
        val badgeBg = if (Ink.isLiquidGlass) glassPalette.brandSolid else Ink.black
        val badgeFg = if (Ink.isLiquidGlass) Color.White else Ink.paper
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(source, null, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(badgeBg)
                        .then(
                            if (Ink.isLiquidGlass) {
                                Modifier.border(
                                    0.5.dp,
                                    Color.White.copy(alpha = if (glassPalette.isDark) 0.24f else 0.44f),
                                    RoundedCornerShape(999.dp),
                                )
                            } else {
                                Modifier
                            }
                        )
                        .padding(horizontal = 11.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!hasBusLogo) {
                        OperatorMark(route.co, badgeFg, 13.dp)
                        Spacer(Modifier.width(5.dp))
                    }
                    BasicText(
                        route.route,
                        style = Ink.route.copy(color = badgeFg, fontSize = 16.sp),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Spacer(Modifier.width(10.dp))
                BasicText(
                    bound,
                    style = Ink.body,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Glyph(Glyphs.chevronRight, null, Ink.mute, 16.dp)
                    if (hasBusLogo) {
                        Box(Modifier.alpha(0.84f), contentAlignment = Alignment.BottomEnd) {
                            OperatorMark(route.co, Ink.mute, 11.dp)
                        }
                    }
                }
            }
        }
    }
    if (Ink.isLiquidGlass) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 5.dp),
        ) {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp, interactive = true) {
                rowContent()
            }
        }
        return
    }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CardShape16)
            .background(bg)
            .border(Ink.lineWidth, Ink.line, CardShape16),
    ) {
        rowContent()
    }
}

@Composable
private fun NameRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = if (Ink.isLiquidGlass) rememberLiquidPress(pressed, 0.985f) else rememberPressScale(pressed, 0.98f)
    val bg by animateColorAsState(if (pressed) Ink.surface else Ink.wash, tween(if (Ink.reduceMotion) 0 else 130), label = "nrBg")
    val rowContent: @Composable () -> Unit = {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(source, null, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (Ink.isLiquidGlass) LocalLiquidGlassPalette.current.well else Ink.paper)
                    .then(if (Ink.isLiquidGlass) Modifier else Modifier.border(Ink.lineWidth, Ink.line, CircleShape)),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(icon, null, Ink.black, 15.dp)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                BasicText(title, style = Ink.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotBlank() && !subtitle.equals(title, ignoreCase = true)) {
                    BasicText(subtitle, style = Ink.meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(8.dp))
            Glyph(Glyphs.chevronRight, null, Ink.mute, 16.dp)
        }
    }
    if (Ink.isLiquidGlass) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 5.dp),
        ) {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp, interactive = true) {
                rowContent()
            }
        }
        return
    }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CardShape16)
            .background(bg)
            .border(Ink.lineWidth, Ink.line, CardShape16),
    ) {
        rowContent()
    }
}

@Composable
fun SavedPane(model: AppModel) {
    val hasFav = model.savedRoutes.isNotEmpty()
    val hasRecent = model.recentRoutes.isNotEmpty()
    val statusTop = if (Ink.isLiquidGlass) WindowInsets.statusBars.asPaddingValues().calculateTopPadding() else 0.dp
    val navBottom = if (Ink.isLiquidGlass) WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp
    if (!hasFav && !hasRecent) {
        Box(
            Modifier
                .fillMaxSize()
                .then(if (Ink.isLiquidGlass) Modifier.statusBarsPadding() else Modifier)
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = if (Ink.isLiquidGlass) LiquidTopOverlayPadding else 0.dp,
                ),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                EmptyStateCard(
                    icon = Glyphs.saved,
                    title = stringResource(R.string.empty_saved_title),
                    subtitle = stringResource(R.string.empty_saved_hint),
                )
            }
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        if (hasFav) {
            Box(Modifier.weight(1f).fillMaxWidth()) { FavoriteRoutes(model, hasRecentBelow = hasRecent) }
        }
        if (hasRecent) {
            val recentListState = rememberLazyListState()
            Box(
                Modifier
                    .then(if (!hasFav) Modifier.weight(1f) else Modifier.heightIn(max = 260.dp))
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter,
            ) {
                LazyColumn(
                    state = recentListState,
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .padding(horizontal = if (Ink.isLiquidGlass) 16.dp else 20.dp),
                    contentPadding = PaddingValues(
                        top = if (Ink.isLiquidGlass && !hasFav) statusTop + LiquidTopOverlayPadding else 0.dp,
                        bottom = if (Ink.isLiquidGlass) navBottom + LiquidBottomOverlayPadding else 12.dp,
                    ),
                ) {
                    if (!hasFav) {
                        item(key = "fav-empty-hint") {
                            EmptyStateCard(
                                icon = Glyphs.saved,
                                title = stringResource(R.string.empty_saved_title),
                                subtitle = stringResource(R.string.empty_saved_hint),
                            )
                        }
                    }
                    item(key = "rc-head") {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.weight(1f)) {
                                SectionPad(Glyphs.recent, stringResource(R.string.sec_recent))
                            }
                            InkButton(
                                Glyphs.clear,
                                stringResource(R.string.cd_clear),
                                label = stringResource(R.string.cd_clear),
                            ) {
                                model.clearRecentRoutes()
                            }
                        }
                    }
                    items(model.recentRoutes, key = { "rc-${it.id}" }) { item ->
                        RecentRouteRow(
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

@Composable
private fun RecentRouteRow(item: FavRoute, onClick: () -> Unit, onRemove: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = if (Ink.isLiquidGlass) rememberLiquidPress(pressed, 0.985f) else rememberPressScale(pressed, 0.98f)
    val bg by animateColorAsState(if (pressed) Ink.surface else Ink.wash, tween(if (Ink.reduceMotion) 0 else 130), label = "recentBg")
    val icon = opIcon(if (item.line.isNotBlank()) "MTR" else item.co)
    val hasBusLogo = item.line.isBlank() && item.co.isNotBlank() && item.co != "LRT" && item.co != "MTR"
    val rowContent: @Composable () -> Unit = {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(source, null, onClick = onClick)
                .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!hasBusLogo) {
                    Glyph(icon, null, Ink.black, 16.dp)
                    Spacer(Modifier.width(8.dp))
                }
                BasicText(
                    item.title.ifBlank { item.route },
                    style = Ink.title,
                    maxLines = 1,
                    softWrap = false,
                )
                if (item.stopName.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    BasicText(
                        item.stopName,
                        style = Ink.meta,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.width(4.dp))
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(remember { MutableInteractionSource() }, null, onClick = onRemove),
                    contentAlignment = Alignment.Center,
                ) {
                    Glyph(Glyphs.close, stringResource(R.string.cd_clear), Ink.mute, 14.dp)
                }
            }
            if (item.dest.isNotBlank() || hasBusLogo) {
                Spacer(Modifier.height(4.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    if (item.dest.isNotBlank()) {
                        BasicText(
                            item.dest,
                            style = Ink.body,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    if (hasBusLogo) {
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.alpha(0.84f), contentAlignment = Alignment.BottomEnd) {
                            OperatorMark(item.co, Ink.mute, 11.dp)
                        }
                    }
                }
            }
        }
    }
    if (Ink.isLiquidGlass) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 5.dp),
        ) {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp, interactive = true) {
                rowContent()
            }
        }
        return
    }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(FieldShape14)
            .background(bg)
            .border(Ink.lineWidth, Ink.line, FieldShape14),
    ) {
        rowContent()
    }
}

@Composable
fun NavPane(model: AppModel) {
    val ready = model.origin != null && model.dest != null && model.navHits.isEmpty()
    val hereLabel = stringResource(R.string.here)
    val navBottom = if (Ink.isLiquidGlass) WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp
    var swapTurns by remember { mutableIntStateOf(0) }
    val swapAngle by animateFloatAsState(
        targetValue = if (Ink.reduceMotion) 0f else swapTurns * 180f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "swapSpin",
    )
    val showHere = model.lat != 0.0 && model.lng != 0.0 && (model.origin == null || model.dest == null)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = 640.dp)
                .fillMaxHeight()
                .then(if (Ink.isLiquidGlass) Modifier.imePadding() else Modifier),
        ) {
            val navFormContent: @Composable () -> Unit = {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    NavField(
                        icon = Glyphs.hereOrigin,
                        label = stringResource(R.string.origin),
                        value = model.originText,
                        chosen = model.origin != null,
                        onFocus = { model.focusNav("o") },
                        onValue = { model.editNav("o", it) },
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { Hair() }
                        if (model.originText.isNotBlank() || model.destText.isNotBlank()) {
                            Spacer(Modifier.width(8.dp))
                            if (Ink.isLiquidGlass) {
                                val palette = LocalLiquidGlassPalette.current
                                GlassButton(
                                    onClick = {
                                        swapTurns += 1
                                        model.swapNav()
                                    },
                                    tint = if (palette.isDark) 0.28f else 0.22f,
                                    blur = 0f,
                                    optics = LiquidGlassOpticalPresets.ControlPill,
                                    contentColor = palette.foreground,
                                    size = GlassButtonSize.Sm,
                                    icon = {
                                        Glyph(Glyphs.swap, stringResource(R.string.cd_swap), palette.foreground, 15.dp)
                                    },
                                    modifier = Modifier.graphicsLayer { rotationZ = swapAngle },
                                )
                            } else {
                                val swapSrc = remember { MutableInteractionSource() }
                                val swapPressed by swapSrc.collectIsPressedAsState()
                                val swapScale = rememberPressScale(swapPressed, 0.88f)
                                Box(
                                    Modifier
                                        .size(30.dp)
                                        .graphicsLayer {
                                            scaleX = swapScale
                                            scaleY = swapScale
                                            rotationZ = swapAngle
                                        }
                                        .clip(CircleShape)
                                        .background(Ink.paper)
                                        .border(Ink.lineWidth, Ink.line, CircleShape)
                                        .clickable(swapSrc, indication = null) {
                                            swapTurns += 1
                                            model.swapNav()
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Glyph(Glyphs.swap, stringResource(R.string.cd_swap), Ink.black, 15.dp)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    NavField(
                        icon = Glyphs.hereDest,
                        label = stringResource(R.string.dest),
                        value = model.destText,
                        chosen = model.dest != null,
                        onFocus = { model.focusNav("d") },
                        onValue = { model.editNav("d", it) },
                    )
                    if (!Ink.isLiquidGlass && (ready || showHere)) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (ready) {
                                InkButton(
                                    Glyphs.go,
                                    stringResource(R.string.nav_confirm),
                                    selected = true,
                                    label = stringResource(R.string.nav_confirm),
                                ) { model.confirmNav() }
                            }
                            if (showHere) {
                                val target = if (model.origin == null) "o" else "d"
                                InkButton(
                                    Glyphs.locate,
                                    hereLabel,
                                    selected = false,
                                    label = hereLabel,
                                ) { model.useHereNav(target, hereLabel) }
                            }
                        }
                    }
                }
            }
            if (Ink.isLiquidGlass) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = LiquidTopOverlayPadding + 4.dp,
                            bottom = 10.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 28.dp) {
                        navFormContent()
                    }
                    if (ready || showHere) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (ready) {
                                InkButton(
                                    Glyphs.go,
                                    stringResource(R.string.nav_confirm),
                                    selected = true,
                                    label = stringResource(R.string.nav_confirm),
                                ) { model.confirmNav() }
                            }
                            if (showHere) {
                                val target = if (model.origin == null) "o" else "d"
                                InkButton(
                                    Glyphs.locate,
                                    hereLabel,
                                    selected = false,
                                    label = hereLabel,
                                ) { model.useHereNav(target, hereLabel) }
                            }
                        }
                    }
                }
            } else {
                Box(
                    Modifier
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                        .fillMaxWidth()
                        .clip(CardShape20)
                        .background(Ink.wash)
                        .border(Ink.lineWidth, Ink.line, CardShape20),
                ) {
                    navFormContent()
                }
            }
            val plan = model.plan
            when {
                model.navHits.isNotEmpty() -> {
                    val navHitsState = rememberLazyListState()
                    LazyColumn(
                        state = navHitsState,
                        modifier = Modifier.weight(1f).padding(horizontal = if (Ink.isLiquidGlass) 16.dp else 20.dp),
                        contentPadding = PaddingValues(bottom = if (Ink.isLiquidGlass) navBottom + LiquidBottomOverlayPadding else 12.dp),
                    ) {
                        itemsIndexed(model.navHits, key = { index, hit -> "$index|${hit.name}|${hit.lat}|${hit.lng}" }, contentType = { _, _ -> "stop" }) { _, hit ->
                            NameRow(Glyphs.mapPin, hit.name, hit.nameEn) { model.pickNav(hit) }
                        }
                    }
                }
                model.planning -> {
                    val planBody: @Composable () -> Unit = {
                        Column(
                            Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LivePulseDot(active = true, size = 7.dp, color = Ink.accent)
                                Spacer(Modifier.width(8.dp))
                                BasicText(stringResource(R.string.nav_planning), style = Ink.title)
                            }
                            ShimmerBox(width = 180.dp, height = 18.dp, radius = 6.dp)
                            ShimmerBox(width = 240.dp, height = 14.dp, radius = 6.dp)
                        }
                    }
                    if (Ink.isLiquidGlass) {
                        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth()) {
                            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                                planBody()
                            }
                        }
                    } else {
                        Box(
                            Modifier
                                .padding(horizontal = 20.dp, vertical = 8.dp)
                                .fillMaxWidth()
                                .clip(CardShape18)
                                .background(Ink.wash)
                                .border(Ink.lineWidth, Ink.line, CardShape18),
                        ) {
                            planBody()
                        }
                    }
                }
                model.planFailed -> Box(Modifier.padding(horizontal = 20.dp)) { FailLine { model.confirmNav() } }
                model.planUnavailable || plan?.mock == true -> {
                    PlanUnavailable { model.help = Help.Mock }
                }
                plan != null -> RideResult(plan, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun NavField(
    icon: ImageVector,
    label: String,
    value: String,
    chosen: Boolean,
    onFocus: () -> Unit,
    onValue: (String) -> Unit,
) {
    if (Ink.isLiquidGlass) {
        val palette = LocalLiquidGlassPalette.current
        val wellShape = RoundedCornerShape(16.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 46.dp)
                .clip(wellShape)
                .background(palette.well)
                .border(
                    width = if (chosen) 1.dp else 0.75.dp,
                    color = if (chosen) palette.brand.copy(alpha = 0.55f) else palette.border,
                    shape = wellShape,
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (chosen) palette.brandSolid else palette.muted),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(icon, null, if (chosen) Color.White else palette.foreground, 14.dp)
            }
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    BasicText(label, style = Ink.meta.copy(color = palette.mutedForeground))
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValue,
                    textStyle = Ink.body.copy(
                        color = palette.foreground,
                        fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                    singleLine = true,
                    cursorBrush = SolidColor(palette.brand),
                    modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) onFocus() },
                )
            }
            if (value.isNotEmpty()) {
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(palette.muted)
                        .clickable(remember { MutableInteractionSource() }, null) { onValue("") },
                    contentAlignment = Alignment.Center,
                ) {
                    Glyph(Glyphs.close, stringResource(R.string.cd_clear), palette.foreground, 13.dp)
                }
            }
        }
        return
    }
    val activeBg = Ink.black
    val activeFg = Ink.paper
    val idleBg = Ink.paper
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(if (chosen) activeBg else idleBg)
                .border(Ink.lineWidth, if (chosen) Ink.black else Ink.line, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Glyph(icon, null, if (chosen) activeFg else Ink.black, 14.dp)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            BasicText(label, style = Ink.meta)
            Box(Modifier.fillMaxWidth().heightIn(min = 30.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) BasicText(label, style = Ink.meta)
                BasicTextField(
                    value = value,
                    onValueChange = onValue,
                    textStyle = Ink.body.copy(fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal),
                    singleLine = true,
                    cursorBrush = SolidColor(Ink.black),
                    modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) onFocus() },
                )
            }
        }
        if (value.isNotEmpty()) {
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Ink.surface)
                    .clickable(remember { MutableInteractionSource() }, null) { onValue("") },
                contentAlignment = Alignment.Center,
            ) {
                Glyph(Glyphs.close, stringResource(R.string.cd_clear), Ink.black, 14.dp)
            }
        }
    }
}

@Composable
private fun PlanUnavailable(onHelp: () -> Unit) {
    val body: @Composable () -> Unit = {
        Row(
            Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph(Glyphs.info, null, Ink.black, 18.dp)
            Spacer(Modifier.width(8.dp))
            BasicText(stringResource(R.string.plan_none), style = Ink.title, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(6.dp))
            HelpMark(onHelp)
        }
    }
    if (Ink.isLiquidGlass) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                body()
            }
        }
    } else {
        Box(Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) { body() }
    }
}

@Composable
private fun RideResult(plan: TripPlan, modifier: Modifier) {
    val scrollState = rememberScrollState()
    val navBottom = if (Ink.isLiquidGlass) WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp
    Column(
        modifier
            .verticalScroll(scrollState)
            .padding(horizontal = if (Ink.isLiquidGlass) 16.dp else 20.dp, vertical = 8.dp),
    ) {
        val range = if (plan.minutes == plan.minutesMax) {
            stringResource(R.string.minutes_n, plan.minutes)
        } else {
            stringResource(R.string.nav_range, plan.minutes, plan.minutesMax)
        }
        val summaryShape = RoundedCornerShape(18.dp)
        val summaryFg = if (Ink.isLiquidGlass) Color.White else Ink.paper
        val summaryBody: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Glyph(Glyphs.clock, null, summaryFg, 20.dp)
                    Spacer(Modifier.width(8.dp))
                    BasicText(range, style = Ink.display.copy(color = summaryFg))
                }
                val fare = boardingFare(plan.fare)
                if (fare != null || plan.walkMinutes > 0) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (fare != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Glyph(Glyphs.fare, null, summaryFg.copy(alpha = 0.85f), 14.dp)
                                Spacer(Modifier.width(4.dp))
                                BasicText(stringResource(R.string.fare_total, fare), style = Ink.small.copy(color = summaryFg))
                            }
                        }
                        if (plan.walkMinutes > 0) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Glyph(Glyphs.stepWalk, null, summaryFg.copy(alpha = 0.85f), 14.dp)
                                Spacer(Modifier.width(4.dp))
                                BasicText(stringResource(R.string.nav_walk_min, plan.walkMinutes), style = Ink.small.copy(color = summaryFg))
                            }
                        }
                    }
                }
            }
        }
        if (Ink.isLiquidGlass) {
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 26.dp,
                tinted = true,
            ) {
                summaryBody()
            }
        } else {
            Box(Modifier.fillMaxWidth().clip(summaryShape).background(Ink.black)) {
                summaryBody()
            }
        }
        Spacer(Modifier.height(10.dp))
        plan.rides.forEach { ride ->
            RideRow(ride)
        }
        if (Ink.isLiquidGlass) {
            Spacer(Modifier.height(navBottom + LiquidBottomOverlayPadding))
        }
    }
}

@Composable
private fun RideRow(ride: RideLeg) {
    val kind = when (ride.kind) {
        "gmb" -> stringResource(R.string.nav_gmb)
        "rail" -> stringResource(R.string.nav_rail)
        else -> stringResource(R.string.nav_bus)
    }
    val kindIcon = when (ride.kind) {
        "gmb" -> Glyphs.gmb
        "rail" -> Glyphs.mtr
        else -> Glyphs.bus
    }
    val time = if (ride.minutes == ride.minutesMax) {
        stringResource(R.string.minutes_n, ride.minutes)
    } else {
        stringResource(R.string.nav_range, ride.minutes, ride.minutesMax)
    }
    val path = when {
        ride.board.isNotBlank() && ride.alight.isNotBlank() -> "${ride.board} → ${ride.alight}"
        ride.board.isNotBlank() -> ride.board
        else -> ride.alight
    }
    val shape = RoundedCornerShape(16.dp)
    val content: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StreamlinedPill(kind, icon = kindIcon, inverted = true)
                Spacer(Modifier.width(8.dp))
                BasicText(ride.name, style = Ink.route, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                BasicText(time, style = Ink.minute)
            }
            if (path.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Glyph(Glyphs.along, null, Ink.mute, 14.dp)
                    Spacer(Modifier.width(6.dp))
                    BasicText(path, style = Ink.body)
                }
            }
        }
    }
    if (Ink.isLiquidGlass) {
        Box(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                content()
            }
        }
        return
    }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .clip(shape)
            .background(Ink.wash)
            .border(Ink.lineWidth, Ink.line, shape),
    ) {
        content()
    }
}

@Composable
private fun Bar(
    icon: ImageVector,
    title: String,
    help: Help?,
    onHelp: (Help) -> Unit,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(icon, null, Ink.black, 18.dp)
        Spacer(Modifier.width(8.dp))
        BasicText(title, style = Ink.title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (help != null) {
            HelpMark { onHelp(help) }
            Spacer(Modifier.width(6.dp))
        }
        actions()
    }
}

@Composable
private fun Filters(model: AppModel) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(Glyphs.all, stringResource(R.string.op_all), model.filter == Filter.All, null, { model.choose(Filter.All) }) {}
        FilterChip(Glyphs.kmb, stringResource(R.string.op_kmb), model.filter == Filter.Kmb, null, { model.choose(Filter.Kmb) }) {}
        FilterChip(Glyphs.ctb, stringResource(R.string.op_ctb), model.filter == Filter.Ctb, null, { model.choose(Filter.Ctb) }) {}
        FilterChip(Glyphs.gmb, stringResource(R.string.op_gmb), model.filter == Filter.Gmb, Help.Gmb, { model.choose(Filter.Gmb) }) { model.help = it }
        FilterChip(Glyphs.mtr, stringResource(R.string.op_mtr), model.filter == Filter.Mtr, Help.MtrGeo, { model.choose(Filter.Mtr) }) { model.help = it }
    }
}

@Composable
private fun FilterChip(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    help: Help?,
    onClick: () -> Unit,
    onHelp: (Help) -> Unit,
) {
    if (Ink.isLiquidGlass) {
        val palette = LocalLiquidGlassPalette.current
        val fg = if (selected) Color.White else palette.foreground
        Row(Modifier.padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassButton(
                onClick = onClick,
                text = label,
                preset = if (selected) GlassStyles.Sapphire else null,
                tint = if (selected) 0.62f else (if (palette.isDark) 0.28f else 0.22f),
                blur = 0f,
                optics = if (selected) GlassStyles.Sapphire.optics else LiquidGlassOpticalPresets.ControlPill,
                contentColor = fg,
                size = GlassButtonSize.Sm,
                icon = { Glyph(icon, label, fg, 15.dp) },
                iconPosition = GlassIconPosition.Start,
            )
            if (help != null) {
                Spacer(Modifier.width(4.dp))
                HelpMark { onHelp(help) }
            }
        }
        return
    }
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(999.dp)
    Row(Modifier.padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .height(34.dp)
                .clip(shape)
                .background(if (selected) Ink.black else Ink.wash)
                .border(Ink.lineWidth, if (selected) Ink.black else Ink.line, shape)
                .clickable(source, null, onClick = onClick)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph(icon, label, if (selected) Ink.paper else Ink.black, 15.dp)
            Spacer(Modifier.width(5.dp))
            BasicText(label, style = if (selected) Ink.small.copy(color = Ink.paper) else Ink.small)
        }
        if (help != null) {
            Spacer(Modifier.width(4.dp))
            HelpMark { onHelp(help) }
        }
    }
}

@Composable
private fun SectionPad(icon: ImageVector, title: String, help: Help? = null, onHelp: (Help) -> Unit = {}) {
    Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        SectionHead(icon, title, help, onHelp)
    }
}

@Composable
private fun StopBoard(stop: Stop, model: AppModel, fav: Boolean) {
    Column {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Glyph(Glyphs.stopPole, null, Ink.black, 18.dp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                BasicText(stop.name, style = Ink.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Glyph(Glyphs.distance, null, Ink.mute, 14.dp)
                    Spacer(Modifier.width(4.dp))
                    BasicText(formatMeters(stop.meters), style = Ink.meta)
                }
            }
            if (fav) {
                val on = model.fav.any { it.key == stop.key }
                InkButton(if (on) Glyphs.favOn else Glyphs.saved, stringResource(if (on) R.string.cd_fav_on else R.string.cd_fav_off)) {
                    model.toggleFav(stop)
                }
                Spacer(Modifier.width(6.dp))
            }
            InkButton(Glyphs.mapPin, stringResource(R.string.cd_map_stop)) { model.openMap() }
        }
        StopBody(stop) { model.help = it }
    }
}

@Composable
private fun StopBody(stop: Stop, onHelp: (Help) -> Unit) {
    var more by remember(stop.key) { mutableStateOf(false) }
    val routes = if (more || stop.routes.size <= 6) stop.routes else stop.routes.take(6)
    Column(Modifier.padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Glyph(Glyphs.routeCol, null, Ink.mute, 14.dp)
            Spacer(Modifier.width(4.dp))
            BasicText(stringResource(R.string.col_route), style = Ink.meta)
            Spacer(Modifier.width(12.dp))
            Glyph(Glyphs.destCol, null, Ink.mute, 14.dp)
            Spacer(Modifier.width(4.dp))
            BasicText(stringResource(R.string.col_dest), style = Ink.meta)
            Spacer(Modifier.weight(1f))
            Glyph(Glyphs.minuteCol, null, Ink.mute, 14.dp)
            Spacer(Modifier.width(4.dp))
            BasicText(stringResource(R.string.col_min), style = Ink.meta)
            Spacer(Modifier.width(4.dp))
            HelpMark { onHelp(Help.Minutes) }
        }
        routes.forEach { route ->
            RouteLine(route, onHelp)
            Hair()
        }
        if (!more && stop.routes.size > 6) {
            if (Ink.isLiquidGlass) {
                val palette = LocalLiquidGlassPalette.current
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .clip(PillShape)
                        .background(palette.well)
                        .border(0.75.dp, palette.border, PillShape)
                        .clickable(remember { MutableInteractionSource() }, null) { more = true }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Glyph(Glyphs.more, stringResource(R.string.cd_more), palette.foreground, 15.dp)
                    Spacer(Modifier.width(5.dp))
                    BasicText(stringResource(R.string.cd_more), style = Ink.small.copy(color = palette.foreground))
                }
            } else {
                InkButton(Glyphs.more, stringResource(R.string.cd_more)) { more = true }
            }
        }
        val failed = stop.routes.isNotEmpty() && stop.routes.all { it.state == com.wusper.eta.data.EtaState.Failed }
        if (failed) BasicText(stringResource(R.string.fail), style = Ink.meta, modifier = Modifier.padding(vertical = 6.dp))
    }
}

@Composable
private fun RouteLine(route: Route, onHelp: (Help) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OperatorMark(route.co, Ink.black, 16.dp)
            Spacer(Modifier.width(6.dp))
            BasicText(route.route, style = Ink.route)
            if (route.serviceType != "1") {
                Spacer(Modifier.width(6.dp))
                BasicText(stringResource(R.string.service_n, route.serviceType), style = Ink.meta)
                Spacer(Modifier.width(2.dp))
                HelpMark { onHelp(Help.Service) }
            }
            Spacer(Modifier.weight(1f))
            MinutesRow(route.state, route.etas, onHelp)
        }
        if (route.dest.isNotBlank()) {
            BasicText(route.dest, style = Ink.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CompactStop(stop: Stop, selected: Boolean, onClick: () -> Unit) {
    val chips = stop.routes.map { it.route }.distinct().take(6).joinToString("  ")
    if (Ink.isLiquidGlass) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp, tinted = selected) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Glyph(Glyphs.stopPole, null, if (selected) Color.White else Ink.mute, 14.dp)
                        Spacer(Modifier.width(6.dp))
                        BasicText(
                            stop.name,
                            style = Ink.body.copy(color = if (selected) Color.White else Ink.black),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (stop.meters > 0) BasicText(formatMeters(stop.meters), style = Ink.meta.copy(color = if (selected) Color.White.copy(alpha = 0.85f) else Ink.mute))
                    }
                    if (chips.isNotBlank()) BasicText(chips, style = Ink.meta.copy(color = if (selected) Color.White.copy(alpha = 0.85f) else Ink.mute), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .background(if (selected) Ink.wash else Ink.paper)
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick),
    ) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(if (selected) Ink.black else Ink.paper))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Glyph(Glyphs.stopPole, null, Ink.mute, 14.dp)
                Spacer(Modifier.width(6.dp))
                BasicText(stop.name, style = Ink.body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (stop.meters > 0) BasicText(formatMeters(stop.meters), style = Ink.meta)
            }
            if (chips.isNotBlank()) BasicText(chips, style = Ink.meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    Hair()
}

@Composable
private fun CompactMtr(station: MtrStop, onClick: () -> Unit) {
    val rowBody: @Composable () -> Unit = {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph(Glyphs.mtr, null, Ink.black, 16.dp)
            Spacer(Modifier.width(8.dp))
            BasicText(station.name, style = Ink.body, modifier = Modifier.weight(1f))
            BasicText(station.lines.joinToString(" ") { it.name }, style = Ink.meta, maxLines = 1)
            if (station.meters > 0) {
                Spacer(Modifier.width(8.dp))
                BasicText(formatMeters(station.meters), style = Ink.meta)
            }
        }
    }
    if (Ink.isLiquidGlass) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) { rowBody() }
        }
        return
    }
    rowBody()
    Hair()
}

@Composable
private fun MtrBoard(station: MtrStop, onHelp: (Help) -> Unit) {
    val body: @Composable () -> Unit = {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Glyph(Glyphs.mtr, null, Ink.black, 18.dp)
                Spacer(Modifier.width(8.dp))
                BasicText(station.name, style = Ink.title, modifier = Modifier.weight(1f))
                if (station.meters > 0) BasicText(formatMeters(station.meters), style = Ink.meta)
                Spacer(Modifier.width(4.dp))
                HelpMark { onHelp(Help.MtrGeo) }
            }
            station.lines.forEach { line -> LineBoard(line, onHelp) }
        }
    }
    if (Ink.isLiquidGlass) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp)) {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) { body() }
        }
        return
    }
    body()
    Hair()
}

@Composable
private fun LineBoard(line: MtrLine, onHelp: (Help) -> Unit) {
    Column(Modifier.padding(top = 6.dp)) {
        BasicText(line.name, style = Ink.small)
        SideRow(stringResource(R.string.up), line.up, onHelp)
        SideRow(stringResource(R.string.down), line.down, onHelp)
    }
}

@Composable
private fun SideRow(label: String, trains: List<com.wusper.eta.data.MtrTrain>, onHelp: (Help) -> Unit) {
    if (trains.isEmpty()) return
    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText(label, style = Ink.meta)
        Spacer(Modifier.width(4.dp))
        HelpMark { onHelp(Help.MtrSide) }
        Spacer(Modifier.width(8.dp))
        BasicText(trains.first().dest, style = Ink.body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        trains.take(3).forEach { train ->
            Spacer(Modifier.width(8.dp))
            BasicText(if (train.minutes == null) "–" else "${train.minutes}′", style = Ink.minute)
        }
    }
}

@Composable
private fun SavedRow(saved: SavedStop, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = if (Ink.isLiquidGlass) rememberLiquidPress(pressed, 0.985f) else rememberPressScale(pressed, 0.98f)
    val bg by animateColorAsState(if (pressed) Ink.surface else Ink.wash, tween(if (Ink.reduceMotion) 0 else 130), label = "savedBg")
    val rowInner: @Composable () -> Unit = {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(source, null, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph(Glyphs.stopPole, null, Ink.black, 16.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                BasicText(saved.name, style = Ink.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (saved.label.isNotBlank()) BasicText(saved.label, style = Ink.meta)
            }
            Glyph(Glyphs.chevronRight, null, Ink.mute, 15.dp)
        }
    }
    if (Ink.isLiquidGlass) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
        ) {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp, interactive = true) { rowInner() }
        }
        return
    }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(FieldShape14)
            .background(bg)
            .border(Ink.lineWidth, Ink.line, FieldShape14),
    ) { rowInner() }
}

@Composable
private fun FailRow(onRetry: () -> Unit) {
    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Glyph(Glyphs.info, null, Ink.black, 16.dp)
        Spacer(Modifier.width(8.dp))
        BasicText(stringResource(R.string.fail), style = Ink.body)
        Spacer(Modifier.width(8.dp))
        InkButton(Glyphs.retry, stringResource(R.string.cd_retry), label = stringResource(R.string.label_retry), onClick = onRetry)
    }
}

private fun visibleStops(model: AppModel): List<Stop> {
    if (model.filter == Filter.Mtr) return emptyList()
    return model.stops.mapNotNull { stop ->
        val routes = stop.routes.filter { model.filter.accepts(it.co) }
        if (routes.isEmpty()) null else stop.copy(routes = routes)
    }
}

private fun opIcon(co: String): ImageVector = when (co) {
    "KMB" -> Glyphs.kmb
    "GMB" -> Glyphs.gmb
    "LRT" -> Glyphs.lightRail
    "MTR" -> Glyphs.mtr
    else -> Glyphs.ctb
}

private fun SavedStop.asStop(): Stop = Stop(key, co, id, name, 0, lat, lng, emptyList())
