package com.wusper.eta.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.material3.LocalContentColor
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MarkerOptions
import com.onemorethink.liquidglass.components.GlassButton
import com.onemorethink.liquidglass.components.GlassButtonSize
import com.onemorethink.liquidglass.components.GlassTabOption
import com.onemorethink.liquidglass.components.GlassTabs
import com.onemorethink.liquidglass.components.GlassTabsSize
import com.wusper.eta.R
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.MetroNetwork
import com.wusper.eta.data.MetroStore
import com.wusper.eta.data.RailExit
import com.wusper.eta.data.RailFocus
import com.wusper.eta.data.atDestinationTerminus
import com.wusper.eta.data.planMetro
import com.wusper.eta.data.resolveHkLineCode
import com.wusper.eta.data.uniformFit
import kotlinx.coroutines.delay
import org.json.JSONObject
import kotlin.math.hypot

@Composable
fun RailPane(model: AppModel, modifier: Modifier = Modifier) {
    when (val page = model.rail) {
        is RailFocus.Map -> SystemMap(model, page.light, page.vector, modifier)
        is RailFocus.Station -> StationPane(model, page, modifier)
        RailFocus.Nation -> MetroCityPane(model, modifier)
        is RailFocus.Metro -> MetroMapPane(model, page, modifier)
        null -> Unit
    }
}

@Composable
private fun SystemMap(model: AppModel, light: Boolean, vector: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val lang = Ink.lang
    val ui = rememberMetroUiPalette(spatial = false)
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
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
    val stageBg = if (vector) ui.mapCanvas else if (ui.isDark) ui.mapCanvas else Color(0xFFF4F5F8)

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
                    ) {
                        Box(
                            Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(palette.brandSolid),
                            contentAlignment = Alignment.Center,
                        ) {
                            Glyph(if (!vector && light) Glyphs.lightRail else Glyphs.mtr, null, Color.White, 14.dp)
                        }
                        Spacer(Modifier.width(8.dp))
                        BasicText(
                            stringResource(if (!vector && light) R.string.rail_lrt else R.string.rail_mtr),
                            style = Ink.title.copy(color = palette.foreground),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }
                if (vector) {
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
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(ui.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Glyph(if (!vector && light) Glyphs.lightRail else Glyphs.mtr, null, ui.onAccent, 14.dp)
                }
                Spacer(Modifier.width(8.dp))
                BasicText(
                    stringResource(if (!vector && light) R.string.rail_lrt else R.string.rail_mtr),
                    style = Ink.title.copy(color = ui.fg),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (vector) {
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
            Box(Modifier.fillMaxWidth().height(0.75.dp).background(ui.border))
        }

        Box(Modifier.weight(1f).fillMaxWidth().background(stageBg)) {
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
                        safeTopPadding = if (planning && !(start != null && end != null)) 64.dp else 16.dp,
                        safeBottomPadding = if (!hasBottomCard) navBottom + 132.dp else 16.dp,
                        topControlsPadding = 12.dp,
                        bottomHintClearance = if (!hasBottomCard) 122.dp else 10.dp,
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
                OfficialArt(
                    asset = if (light) "lrt_system_map.png" else "mtr_system_map.png",
                    sheet = if (light) "lrt" else "mtr",
                    onStation = { id -> model.openRailStation(if (light) "LRT" else "MTR", id) },
                    onLine = { line ->
                        if (light) model.openLightRoute(line.code, line.dir, line.dest, line.stop)
                        else model.openHeavyLine(line.code, line.name.ifBlank { line.code })
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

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
                        if (Ink.isLiquidGlass) {
                            val palette = LocalLiquidGlassPalette.current
                            val mtrLabel = stringResource(R.string.rail_mtr)
                            val lrtLabel = stringResource(R.string.rail_lrt)
                            LiquidGlassChromeSurface(
                                cornerRadius = 999.dp,
                                tint = if (palette.isDark) 0.56f else 0.52f,
                                elevation = 16.dp,
                            ) {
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
                                    modifier = Modifier.padding(2.dp),
                                )
                            }
                        } else {
                            val dockShape = RoundedCornerShape(999.dp)
                            Row(
                                Modifier
                                    .clip(dockShape)
                                    .background(ui.surfaceElevated)
                                    .border(ui.borderWidth, ui.border, dockShape)
                                    .padding(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                InkButton(
                                    Glyphs.mtr,
                                    stringResource(R.string.rail_mtr),
                                    selected = !light,
                                    label = stringResource(R.string.rail_mtr),
                                ) { model.showRailMap(false, vector = false) }
                                InkButton(
                                    Glyphs.lightRail,
                                    stringResource(R.string.rail_lrt),
                                    selected = light,
                                    label = stringResource(R.string.rail_lrt),
                                ) { model.showRailMap(true, vector = false) }
                            }
                        }
                    } else {
                        MetroNoticePill(stringResource(R.string.metro_vector_hk_only), spatial = false)
                    }
                    MapModeDock(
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
                        val hkCode = resolveHkLineCode(lineObj)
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
                    val hkStation = if (stObj != null) model.heavyStationByName(stObj.names.hant, stObj.names.en) else null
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
private fun StationPane(model: AppModel, page: RailFocus.Station, modifier: Modifier) {
    val lang = Ink.lang
    val heavy = if (page.kind == "LRT") null else model.heavyStation(page.id)
    val stop = if (page.kind == "LRT") model.lightStop(page.id) else null
    val name = heavy?.name ?: stop?.name ?: ""
    val nameEn = heavy?.secondaryName
        ?: (if (lang == com.wusper.eta.data.UiPrefs.EN) stop?.nameTc else stop?.nameEn).orEmpty()
    val lat = heavy?.lat ?: stop?.lat ?: 0.0
    val lng = heavy?.lng ?: stop?.lng ?: 0.0
    val heavyStation = page.kind != "LRT"
    val exits = model.exitsOf(if (heavyStation) page.id else "")
    var exitsOpen by remember(page.id) { mutableStateOf(true) }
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
                LiquidGlassChromeSurface(
                    modifier = Modifier.weight(1f),
                    cornerRadius = 24.dp,
                    elevation = 14.dp,
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(palette.brandSolid),
                            contentAlignment = Alignment.Center,
                        ) {
                            Glyph(if (heavyStation) Glyphs.mtr else Glyphs.lightRail, null, Color.White, 15.dp)
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            BasicText(name, style = Ink.detailTitle.copy(color = palette.foreground), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (nameEn.isNotBlank() && !nameEn.equals(name, ignoreCase = true)) {
                                BasicText(nameEn, style = Ink.meta.copy(color = palette.mutedForeground), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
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
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Ink.black),
                    contentAlignment = Alignment.Center,
                ) {
                    Glyph(if (heavyStation) Glyphs.mtr else Glyphs.lightRail, null, Ink.paper, 15.dp)
                }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    BasicText(name, style = Ink.detailTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (nameEn.isNotBlank() && !nameEn.equals(name, ignoreCase = true)) {
                        BasicText(nameEn, style = Ink.meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Hair()
        }
        if (lat != 0.0 && lng != 0.0) {
            if (Ink.isLiquidGlass) {
                val palette = LocalLiquidGlassPalette.current
                val mapShape = RoundedCornerShape(22.dp)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .height(210.dp)
                        .clip(mapShape)
                        .border(0.85.dp, palette.border, mapShape),
                ) {
                    StationMap(lat, lng, name, Modifier.fillMaxSize())
                }
            } else {
                StationMap(lat, lng, name, Modifier.fillMaxWidth().height(230.dp))
                Hair()
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize()
                    .padding(horizontal = if (Ink.isLiquidGlass) 16.dp else 20.dp),
                contentPadding = PaddingValues(bottom = if (Ink.isLiquidGlass) navBottom + 24.dp else 12.dp),
            ) {
                if (heavyStation || exits.isNotEmpty()) {
                    item(key = "exits", contentType = "exits") {
                        ExitBlock(exits, exitsOpen) { exitsOpen = !exitsOpen }
                    }
                }
                if (heavy != null) {
                    items(heavy.lines.zip(heavy.lineNames), key = { "line-${it.first}" }, contentType = { "route" }) { (code, label) ->
                        ServingRow(Glyphs.mtr, label, "") { model.openHeavyLine(code, label) }
                    }
                }
                if (stop != null) {
                    val routes = stop.routes.groupBy { it.route }.map { (_, visits) ->
                        visits.firstOrNull { !atDestinationTerminus(stop.nameTc, it.destTc) } ?: visits.first()
                    }
                    items(routes, key = { "lrt-${it.route}" }, contentType = { "route" }) { visit ->
                        val destText = visit.dest(lang)
                        val bound = if (destText.isBlank()) "" else stringResource(R.string.bound_to, destText)
                        ServingRow(Glyphs.lightRail, visit.route, bound) {
                            model.openLightRoute(visit.route, visit.dir, destText, stop.id)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExitBlock(exits: List<RailExit>, open: Boolean, onToggle: () -> Unit) {
    val lang = Ink.lang
    val chevronAngle by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "exitChevron",
    )
    val blockBody: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onToggle)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Glyph(Glyphs.exit, null, Ink.black, 18.dp)
                Spacer(Modifier.width(8.dp))
                BasicText(stringResource(R.string.rail_exit), style = Ink.title, modifier = Modifier.weight(1f))
                if (exits.isNotEmpty()) {
                    BasicText(stringResource(R.string.spatial_exits_count, exits.size), style = Ink.meta)
                    Spacer(Modifier.width(8.dp))
                }
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (Ink.isLiquidGlass) LocalLiquidGlassPalette.current.well else Ink.paper)
                        .border(if (Ink.isLiquidGlass) 0.75.dp else Ink.lineWidth, if (Ink.isLiquidGlass) LocalLiquidGlassPalette.current.border else Ink.line, CircleShape)
                        .graphicsLayer { rotationZ = if (Ink.reduceMotion) (if (open) 180f else 0f) else chevronAngle },
                    contentAlignment = Alignment.Center,
                ) {
                    Glyph(Glyphs.chevron, null, Ink.black, 15.dp)
                }
            }
            AnimatedVisibility(
                visible = open,
                enter = if (Ink.reduceMotion) EnterTransition.None else expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
                exit = if (Ink.reduceMotion) ExitTransition.None else shrinkVertically(tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(130)),
            ) {
                Column {
                    Hair()
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        exits.forEachIndexed { idx, exit ->
                            if (idx > 0) {
                                Spacer(Modifier.height(10.dp))
                                Hair()
                                Spacer(Modifier.height(10.dp))
                            }
                            StreamlinedPill(stringResource(R.string.spatial_exit_prefix, exit.exit), icon = Glyphs.exit, inverted = true)
                            exit.localizedPlaces(lang).forEach { place ->
                                BasicText(place, style = Ink.meta, modifier = Modifier.padding(top = 4.dp, start = 2.dp))
                            }
                        }
                    }
                }
            }
        }
    }
    if (Ink.isLiquidGlass) {
        LiquidGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 6.dp),
            cornerRadius = 22.dp,
        ) { blockBody() }
    } else {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 6.dp)
                .clip(CardShape16)
                .background(Ink.wash)
                .border(Ink.lineWidth, Ink.line, CardShape16),
        ) { blockBody() }
    }
}

@Composable
private fun ServingRow(icon: ImageVector, title: String, bound: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val rowContent: @Composable () -> Unit = {
        val pillBg = if (Ink.isLiquidGlass) LocalLiquidGlassPalette.current.brandSolid else Ink.black
        val pillFg = if (Ink.isLiquidGlass) Color.White else Ink.paper
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(source, indication = null, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(pillBg)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Glyph(icon, null, pillFg, 15.dp)
                Spacer(Modifier.width(5.dp))
                BasicText(title, style = Ink.route.copy(color = pillFg), maxLines = 1, softWrap = false)
            }
            if (bound.isNotEmpty()) {
                Spacer(Modifier.width(10.dp))
                BasicText(
                    bound,
                    style = Ink.arrivalBound,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.width(8.dp))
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
        val pressed by source.collectIsPressedAsState()
        val scale = rememberPressScale(pressed, 0.98f)
        val bg by animateColorAsState(if (pressed) Ink.surface else Ink.wash, tween(if (Ink.reduceMotion) 0 else 130), label = "servBg")
        Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(CardShape16)
                .background(bg)
                .border(Ink.lineWidth, Ink.line, CardShape16),
        ) { rowContent() }
    }
}

@Composable
internal fun StationMap(lat: Double, lng: Double, name: String, modifier: Modifier) {
    val context = LocalContext.current
    val mapView = remember(lat, lng) {
        MapView(context).apply {
            onCreate(Bundle())
            onStart()
            onResume()
            getMapAsync { google ->
                google.uiSettings.apply {
                    isZoomControlsEnabled = false
                    isMapToolbarEnabled = false
                    isCompassEnabled = false
                    isMyLocationButtonEnabled = false
                }
                google.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lng), 16f))
                google.addMarker(
                    MarkerOptions().position(LatLng(lat, lng)).icon(stationDot()).anchor(0.5f, 0.5f).title(name),
                )
            }
        }
    }
    DisposableEffect(mapView) {
        onDispose {
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }
    AndroidView(factory = { mapView }, modifier = modifier)
}

private fun stationDot() = BitmapDescriptorFactory.fromBitmap(
    Bitmap.createBitmap(34, 34, Bitmap.Config.ARGB_8888).also { bitmap ->
        val canvas = Canvas(bitmap)
        canvas.drawCircle(
            17f,
            17f,
            11f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.rgb(11, 11, 12)
                style = Paint.Style.FILL
            },
        )
        canvas.drawCircle(
            17f,
            17f,
            9f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 3f
            },
        )
    },
)

private data class ArtStation(val id: String, val x: Float, val y: Float)

internal data class ArtLine(
    val code: String,
    val name: String,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val segment: Boolean,
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val dir: String,
    val dest: String,
    val stop: String,
)

private data class ArtSheet(val stations: List<ArtStation>, val lines: List<ArtLine>)

private val railImageCache = HashMap<String, ImageBitmap>()
private val railSheetCache = HashMap<String, ArtSheet>()

@Composable
internal fun OfficialArt(
    asset: String,
    sheet: String,
    onStation: (String) -> Unit,
    onLine: (ArtLine) -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val onStationNow by rememberUpdatedState(onStation)
    val onLineNow by rememberUpdatedState(onLine)
    var loadedImage by remember(asset) { mutableStateOf(railImageCache[asset]) }
    var loadedArt by remember(sheet) { mutableStateOf(railSheetCache[sheet]) }
    LaunchedEffect(asset, sheet) {
        if (loadedImage == null) {
            val decoded = withContext(Dispatchers.IO) {
                context.assets.open(asset).use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
            }
            if (decoded != null) {
                railImageCache[asset] = decoded
                loadedImage = decoded
            }
        }
        if (loadedArt == null) {
            val parsed = withContext(Dispatchers.IO) {
                val text = context.assets.open("rail_hits.json").bufferedReader().use { it.readText() }
                parseArt(JSONObject(text).getJSONObject(sheet))
            }
            railSheetCache[sheet] = parsed
            loadedArt = parsed
        }
    }
    val image = loadedImage
    val art = loadedArt
    if (image == null || art == null) {
        Box(
            modifier
                .fillMaxSize()
                .background(if (Ink.isLiquidGlass || Ink.isStandard) Color.Transparent else Ink.paper),
            contentAlignment = Alignment.Center,
        ) {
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
                    cornerRadius = 999.dp,
                    elevation = 14.dp,
                ) { pillInner() }
            } else {
                Box(
                    Modifier
                        .clip(PillShape)
                        .background(Ink.wash)
                        .border(Ink.lineWidth, Ink.line, PillShape),
                ) { pillInner() }
            }
        }
        return
    }
    var scale by remember(asset) { mutableFloatStateOf(1f) }
    var pan by remember(asset) { mutableStateOf(Offset.Zero) }
    var viewport by remember(asset) { mutableStateOf(IntSize.Zero) }
    var tapFeedback by remember(asset) { mutableStateOf<Offset?>(null) }
    val ripple = remember(asset) { Animatable(0f) }

    LaunchedEffect(tapFeedback) {
        if (tapFeedback != null) {
            if (Ink.reduceMotion) {
                ripple.snapTo(0.5f)
                delay(240)
            } else {
                ripple.snapTo(0f)
                ripple.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
            }
            tapFeedback = null
        }
    }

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
        val before = screenToImage(pivot, vw, vh, image.width, image.height, scale, pan)
        scale = clamped
        val after = screenToImage(pivot, vw, vh, image.width, image.height, scale, pan)
        val shifted = pan + Offset((after.x - before.x) * fit * scale, (after.y - before.y) * fit * scale)
        pan = clampMapPan(shifted, vw, vh, image.width, image.height, scale)
    }

    val stationScreenRadiusPx = with(density) { 26.dp.toPx() }
    val lineScreenRadiusPx = with(density) { 18.dp.toPx() }

    Box(modifier.onSizeChanged { viewport = it }) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(art, image) {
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
                                val before = screenToImage(mid, vw, vh, image.width, image.height, scale, pan)
                                scale = (scale * (1f / factor)).coerceIn(1f, 8f)
                                val after = screenToImage(mid, vw, vh, image.width, image.height, scale, pan)
                                pan = clampMapPan(
                                    pan + Offset((after.x - before.x) * fit * scale, (after.y - before.y) * fit * scale),
                                    vw, vh, image.width, image.height, scale,
                                )
                            }
                            span = now
                        } else {
                            val point = pressed[0].position
                            lastPos = point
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
                    if (!moved && !pinch) {
                        val vw = size.width.toFloat()
                        val vh = size.height.toFloat()
                        val fit = uniformFit(vw, vh, image.width.toFloat(), image.height.toFloat())
                        val effScale = (fit * scale).coerceAtLeast(0.001f)
                        val at = screenToImage(lastPos, vw, vh, image.width, image.height, scale, pan)
                        val stationRadius = (stationScreenRadiusPx / effScale).coerceIn(16f, 64f).toDouble()
                        val lineRadius = (lineScreenRadiusPx / effScale).coerceIn(12f, 38f).toDouble()

                        val station = art.stations.minByOrNull { hypot((it.x - at.x).toDouble(), (it.y - at.y).toDouble()) }
                        val stationDistance = station?.let { hypot((it.x - at.x).toDouble(), (it.y - at.y).toDouble()) } ?: Double.MAX_VALUE
                        if (station != null && stationDistance <= stationRadius) {
                            tapFeedback = Offset(station.x, station.y)
                            onStationNow(station.id)
                        } else {
                            var best = Double.MAX_VALUE
                            var chosen: ArtLine? = null
                            for (line in art.lines) {
                                val distance = if (line.segment) {
                                    hypotDistance(at, line.x1, line.y1, line.x2, line.y2)
                                } else {
                                    rectDistance(at, line.x, line.y, line.w, line.h)
                                }
                                if (distance < best) {
                                    best = distance
                                    chosen = line
                                }
                            }
                            if (chosen != null && best <= lineRadius) {
                                tapFeedback = at
                                onLineNow(chosen)
                            }
                        }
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
            tapFeedback?.let { hit ->
                val sx = ox + hit.x * fit * scale
                val sy = oy + hit.y * fit * scale
                val t = ripple.value.coerceIn(0f, 1f)
                val fade = (1f - t).coerceIn(0f, 1f)
                drawCircle(Color(0xFF0B0B0C).copy(alpha = 0.22f * fade), radius = 14f + 34f * t, center = Offset(sx, sy))
                drawCircle(Color(0xFF0B0B0C).copy(alpha = 0.9f * fade), radius = 10f + 22f * t, center = Offset(sx, sy), style = Stroke(width = 3f))
            }
        }
        Column(
            Modifier.align(Alignment.TopEnd).padding(12.dp),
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
                .then(if (Ink.isLiquidGlass) Modifier.navigationBarsPadding() else Modifier),
        )
    }
}

internal fun clampMapPan(
    candidate: Offset,
    viewW: Float,
    viewH: Float,
    imgW: Int,
    imgH: Int,
    scale: Float,
): Offset {
    if (viewW <= 0f || viewH <= 0f || imgW <= 0 || imgH <= 0) return Offset.Zero
    val fit = uniformFit(viewW, viewH, imgW.toFloat(), imgH.toFloat())
    val baseOx = (viewW - imgW * fit) / 2f
    val baseOy = (viewH - imgH * fit) / 2f
    val scaledW = imgW * fit * scale
    val scaledH = imgH * fit * scale
    val marginX = viewW * 0.12f
    val marginY = viewH * 0.12f
    val clampedX = if (scaledW <= viewW) {
        (viewW - scaledW) / 2f - baseOx
    } else {
        candidate.x.coerceIn(viewW - scaledW - marginX - baseOx, marginX - baseOx)
    }
    val clampedY = if (scaledH <= viewH) {
        (viewH - scaledH) / 2f - baseOy
    } else {
        candidate.y.coerceIn(viewH - scaledH - marginY - baseOy, marginY - baseOy)
    }
    return Offset(clampedX, clampedY)
}

private fun parseArt(root: JSONObject): ArtSheet {
    val stations = buildList {
        val arr = root.optJSONArray("stations") ?: return@buildList
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            val id = row.optString("id")
            if (id.isBlank()) continue
            add(ArtStation(id, row.optDouble("x").toFloat(), row.optDouble("y").toFloat()))
        }
    }
    val lines = buildList {
        val arr = root.optJSONArray("lines") ?: return@buildList
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            val code = row.optString("code")
            if (code.isBlank()) continue
            val segment = row.has("x1")
            add(
                ArtLine(
                    code = code,
                    name = row.optString("name"),
                    x = row.optDouble("x").toFloat(),
                    y = row.optDouble("y").toFloat(),
                    w = row.optDouble("w").toFloat(),
                    h = row.optDouble("h").toFloat(),
                    segment = segment,
                    x1 = row.optDouble("x1").toFloat(),
                    y1 = row.optDouble("y1").toFloat(),
                    x2 = row.optDouble("x2").toFloat(),
                    y2 = row.optDouble("y2").toFloat(),
                    dir = row.optString("dir").ifBlank { "1" },
                    dest = row.optString("dest"),
                    stop = row.optString("stop"),
                ),
            )
        }
    }
    return ArtSheet(stations, lines)
}

private fun screenToImage(point: Offset, viewW: Float, viewH: Float, imgW: Int, imgH: Int, scale: Float, pan: Offset): Offset {
    val fit = uniformFit(viewW, viewH, imgW.toFloat(), imgH.toFloat())
    val ox = (viewW - imgW * fit) / 2f + pan.x
    val oy = (viewH - imgH * fit) / 2f + pan.y
    return Offset((point.x - ox) / (fit * scale), (point.y - oy) / (fit * scale))
}

private fun rectDistance(point: Offset, x: Float, y: Float, w: Float, h: Float): Double {
    val dx = when {
        point.x < x -> x - point.x
        point.x > x + w -> point.x - (x + w)
        else -> 0f
    }
    val dy = when {
        point.y < y -> y - point.y
        point.y > y + h -> point.y - (y + h)
        else -> 0f
    }
    return hypot(dx.toDouble(), dy.toDouble())
}

private fun hypotDistance(point: Offset, x1: Float, y1: Float, x2: Float, y2: Float): Double {
    val dx = x2 - x1
    val dy = y2 - y1
    val len = dx * dx + dy * dy
    if (len <= 1f) return hypot((point.x - x1).toDouble(), (point.y - y1).toDouble())
    val t = (((point.x - x1) * dx + (point.y - y1) * dy) / len).coerceIn(0f, 1f)
    val px = x1 + dx * t
    val py = y1 + dy * t
    return hypot((point.x - px).toDouble(), (point.y - py).toDouble())
}
