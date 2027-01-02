package com.wusper.eta.widget

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.wusper.eta.MainActivity
import com.wusper.eta.R
import com.wusper.eta.data.ColorTheme
import com.wusper.eta.data.DesignStyle
import com.wusper.eta.data.DetailStop
import com.wusper.eta.data.LiquidBgMode
import com.wusper.eta.data.LightRailIndex
import com.wusper.eta.data.lrtDestMatch
import com.wusper.eta.data.FavRoute
import com.wusper.eta.data.MtrIndex
import com.wusper.eta.data.RouteUsage
import com.wusper.eta.data.SnapshotStore
import com.wusper.eta.data.TransitApi
import com.wusper.eta.data.UiPrefs
import com.wusper.eta.data.WidgetChoice
import com.wusper.eta.data.WidgetFace
import com.wusper.eta.data.WidgetPrefs
import com.wusper.eta.data.chooseSecondWidgetRoute
import com.wusper.eta.data.chooseWidgetRoute
import com.wusper.eta.data.nearestStop
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking

object EtaWidgets {
    const val EXTRA = "wusper_widget"

    private val sizes = listOf(
        Triple(EtaWidgetTiny::class.java, "1x1", R.layout.widget_1x1),
        Triple(EtaWidgetWide::class.java, "2x1", R.layout.widget_2x1),
        Triple(EtaWidgetSquare::class.java, "2x2", R.layout.widget_2x2),
    )

    fun pin(activity: Activity, size: String) {
        val manager = AppWidgetManager.getInstance(activity)
        if (Build.VERSION.SDK_INT < 26 || !manager.isRequestPinAppWidgetSupported) return
        val provider = ComponentName(activity, provider(size))
        manager.requestPinAppWidget(provider, null, null)
    }

    fun pinSupported(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        return Build.VERSION.SDK_INT >= 26 && manager.isRequestPinAppWidgetSupported
    }

    fun placed(context: Context): List<PlacedWidget> {
        val manager = AppWidgetManager.getInstance(context)
        return sizes.flatMap { (cls, size, _) ->
            manager.getAppWidgetIds(ComponentName(context, cls)).map { PlacedWidget(it, size, cls) }
        }
    }

    /** Immediately repaints every placed widget with the active app style/theme (zero network I/O). */
    fun applyStyleToAll(context: Context) {
        val appCtx = context.applicationContext
        runCatching {
            val manager = AppWidgetManager.getInstance(appCtx)
            placed(appCtx).forEach { item ->
                push(appCtx, manager, item.id, item.size, item.cls, WidgetPrefs.face(appCtx, item.id))
            }
        }
    }

    fun refreshAll(context: Context) {
        val appCtx = context.applicationContext
        val items = runCatching { placed(appCtx) }.getOrDefault(emptyList())
        if (items.isEmpty()) return
        val manager = AppWidgetManager.getInstance(appCtx)
        items.forEach { item ->
            runCatching { push(appCtx, manager, item.id, item.size, item.cls, WidgetPrefs.face(appCtx, item.id)) }
        }
        Thread({
            try {
                runBlocking {
                    coroutineScope {
                        items.map { item ->
                            async(kotlinx.coroutines.Dispatchers.IO) {
                                runCatching { refreshOne(appCtx, item.id, item.size, item.cls) }
                            }
                        }.forEach { it.await() }
                    }
                }
            } catch (_: Throwable) {
            }
        }, "wusper-widget-refresh").apply {
            isDaemon = true
            start()
        }
    }

    fun pushCached(context: Context, manager: AppWidgetManager, id: Int, size: String, cls: Class<*>) {
        push(context, manager, id, size, cls, WidgetPrefs.face(context, id))
    }

    fun refreshOne(context: Context, id: Int, size: String, cls: Class<*>) {
        val previous = WidgetPrefs.face(context, id)
        val face = try {
            runBlocking { resolve(context, id, size, previous) }
        } catch (_: Exception) {
            previous.copy(settled = false, minutes = if (previous.settled) previous.minutes else "")
        }
        WidgetPrefs.saveFace(context, id, face)
        val manager = AppWidgetManager.getInstance(context)
        push(context, manager, id, size, cls, face)
    }

    private suspend fun resolve(context: Context, id: Int, size: String, previous: WidgetFace): WidgetFace {
        val choice = WidgetPrefs.choice(context, id)
        val primary = fillSlot(
            context,
            choice.manual,
            choice.route,
            choice.stopId,
            choice.stopName,
            except = null,
            previousRoute = previous.route,
            previousStop = previous.stop,
            previousMinutes = previous.minutes,
            previousSettled = previous.settled,
        )
        if (size != "2x2") {
            return WidgetFace(
                route = primary.route,
                bound = primary.bound,
                stop = primary.stop,
                minutes = primary.minutes,
                settled = primary.settled,
            )
        }
        val second = fillSlot(
            context,
            choice.manualB,
            choice.routeB,
            choice.stopIdB,
            choice.stopNameB,
            except = primary.id,
            previousRoute = previous.routeB,
            previousStop = previous.stopB,
            previousMinutes = previous.minutesB,
            previousSettled = previous.settledB,
        )
        return WidgetFace(
            route = primary.route,
            bound = primary.bound,
            stop = primary.stop,
            minutes = primary.minutes,
            settled = primary.settled,
            routeB = second.route,
            boundB = second.bound,
            stopB = second.stop,
            minutesB = second.minutes,
            settledB = second.settled,
        )
    }

    private data class SlotFace(
        val id: String,
        val route: String,
        val bound: String,
        val stop: String,
        val minutes: String,
        val settled: Boolean,
    )

    private suspend fun fillSlot(
        context: Context,
        manual: Boolean,
        chosen: FavRoute?,
        stopId: String,
        stopName: String,
        except: String?,
        previousRoute: String,
        previousStop: String,
        previousMinutes: String,
        previousSettled: Boolean,
    ): SlotFace {
        val route = if (manual && chosen != null) {
            chosen
        } else if (except == null) {
            chooseWidgetRoute(
                UiPrefs.savedRoutes(context),
                RouteUsage.read(context),
                RouteUsage.last(context),
                fallbackRoutes(context).firstOrNull(),
            )
        } else {
            chooseSecondWidgetRoute(
                UiPrefs.savedRoutes(context),
                RouteUsage.read(context),
                RouteUsage.last(context),
                fallbackRoutes(context).firstOrNull { it.id != except },
                except,
            )
        } ?: return SlotFace("", previousRoute, "", previousStop, if (previousSettled) previousMinutes else "", false)
        val here = lastFix(context)
        val lat = here?.first ?: 0.0
        val lng = here?.second ?: 0.0
        val api = TransitApi()
        val none = UiPrefs.wrap(context).getString(R.string.none)
        val title = route.title.ifBlank { route.route.ifBlank { route.line } }
        val kept = if (previousSettled) previousMinutes else ""
        if (route.co == "LRT") {
            val index = LightRailIndex.load(context)
            val onRoute = index.stops.filter { stop -> stop.routes.any { it.route == route.route } }
            val targetLrtStopId = stopId.ifBlank { route.stopId }
            val stop = when {
                targetLrtStopId.isNotBlank() -> index.byId(targetLrtStopId) ?: onRoute.firstOrNull { it.id == targetLrtStopId }
                else -> {
                    val placed = onRoute.filter { it.lat != 0.0 && it.lng != 0.0 }
                    val nearest = nearestStop(
                        placed.map { DetailStop(it.id, it.name, it.lat, it.lng, 1) },
                        lat,
                        lng,
                    )
                    placed.firstOrNull { it.id == nearest?.id }
                }
            } ?: return SlotFace(route.id, title, route.dest, stopName.ifBlank { previousStop }, "", false)
            val calls = api.lrt(stop.id) ?: return SlotFace(route.id, title, route.dest, stop.name, kept, false)
            val directed = calls.filter { it.route == route.route && (route.dest.isBlank() || lrtDestMatch(it.dest, route.dest)) }
            val times = (directed.ifEmpty { calls.filter { it.route == route.route } }).mapNotNull { it.minutes }
            val label = if (times.isEmpty()) none else "${times.first()}′"
            return SlotFace(route.id, title, route.dest, stop.name, label, true)
        }
        return if (route.line.isNotBlank()) {
            if (com.wusper.eta.data.isMainlandMetroCode(route.line)) {
                val reg = if (route.line.startsWith("SZM:", ignoreCase = true)) {
                    com.wusper.eta.data.TransitRegion.SZ
                } else {
                    com.wusper.eta.data.TransitRegion.GZ
                }
                val mm = com.wusper.eta.data.MainlandMetroIndex.load(context)
                com.wusper.eta.data.MainlandMetroSchedule.ensureLoaded(reg)
                val rawStations = mm.onLine(route.line)
                val ordered = if (route.side == "down") rawStations.reversed() else rawStations
                val stations = ordered.mapIndexed { i, st -> DetailStop(st.sta, st.name, st.lat, st.lng, i + 1) }
                val targetId = stopId.ifBlank { route.stopId }
                val stop = if (targetId.isNotBlank()) stations.firstOrNull { it.id == targetId } else nearestStop(stations, lat, lng)
                if (stop == null) return SlotFace(route.id, title, route.dest, stopName.ifBlank { previousStop }, "", false)
                val destName = route.dest.ifBlank { ordered.lastOrNull()?.name.orEmpty() }
                val stIdx = ordered.indexOfFirst { it.sta == stop.id }.coerceAtLeast(0)
                val slots = com.wusper.eta.data.MainlandMetroSchedule.scheduledSlots(reg, route.line, title, stop.name, destName, stIdx)
                val minute = slots.firstOrNull { it.minutes != null }?.minutes
                return SlotFace(route.id, title, destName, stop.name, if (minute == null) none else "$minute′", true)
            }
            val index = MtrIndex.load(context)
            val stations = index.onLine(route.line).mapIndexed { i, station ->
                DetailStop(station.sta, station.name, station.lat, station.lng, i + 1)
            }
            val stop = if (stopId.isNotBlank()) stations.firstOrNull { it.id == stopId } else nearestStop(stations, lat, lng)
            if (stop == null) return SlotFace(route.id, title, route.dest, stopName.ifBlank { previousStop }, "", false)
            val board = api.mtrReady(route.line, stop.id, index::name)
                ?: return SlotFace(route.id, title, route.dest, stop.name, kept, false)
            val trains = if (route.side == "down") board.second else board.first
            val minute = trains.firstOrNull { it.minutes != null }?.minutes
            SlotFace(route.id, title, route.dest, stop.name, if (minute == null) none else "$minute′", true)
        } else {
            val stops = try {
                api.routeStops(route.asRoute()).map { DetailStop(it.id, it.name, it.lat, it.lng, it.seq) }
            } catch (_: Exception) {
                emptyList()
            }
            val targetBusStopId = stopId.ifBlank { route.stopId }
            val stop = if (targetBusStopId.isNotBlank()) {
                stops.firstOrNull { it.id == targetBusStopId }
                    ?: DetailStop(targetBusStopId, stopName.ifBlank { route.stopName }, 0.0, 0.0, 0)
            } else {
                nearestStop(stops, lat, lng) ?: stops.firstOrNull()
            }
            if (stop == null || stop.id.isBlank()) {
                return SlotFace(route.id, title, route.dest, stopName.ifBlank { previousStop }, "", false)
            }
            val slots = try {
                api.live(route.asRoute().copy(stopId = stop.id))
            } catch (_: Exception) {
                null
            }
            if (slots == null) {
                SlotFace(route.id, title, route.dest, stop.name, kept, false)
            } else {
                val minute = slots.firstOrNull { it.minutes != null }?.minutes
                SlotFace(route.id, title, route.dest, stop.name, if (minute == null) none else "$minute′", true)
            }
        }
    }

    private fun fallbackRoutes(context: Context): List<FavRoute> {
        val snap = SnapshotStore.read(context)
        val out = ArrayList<FavRoute>()
        snap.stops.forEach { stop ->
            stop.routes.take(2).forEach { route ->
                out.add(
                    FavRoute(
                        id = "bus|${route.co}|${route.route}|${route.dir}|${route.serviceType}|${route.routeId}",
                        title = route.route,
                        dest = route.dest,
                        stopName = stop.name,
                        co = route.co,
                        route = route.route,
                        dir = route.dir,
                        serviceType = route.serviceType,
                        routeId = route.routeId,
                        region = route.region,
                        stopId = route.stopId.ifBlank { stop.id },
                    ),
                )
            }
        }
        snap.mtr.take(2).forEach { station ->
            val line = station.lines.firstOrNull() ?: return@forEach
            out.add(
                FavRoute(
                    id = "mtr|${line.code}|up",
                    title = line.name.ifBlank { line.code },
                    dest = "",
                    stopName = station.name,
                    stopId = station.sta,
                    line = line.code,
                    side = "up",
                ),
            )
        }
        return out.distinctBy { it.id }
    }

    @SuppressLint("MissingPermission")
    private fun lastFix(context: Context): Pair<Double, Double>? {
        val fine = context.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = context.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)
        if (fine != android.content.pm.PackageManager.PERMISSION_GRANTED &&
            coarse != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val fix = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        ).mapNotNull { provider ->
            try {
                manager.getLastKnownLocation(provider)
            } catch (_: SecurityException) {
                null
            }
        }.maxByOrNull { it.time } ?: return null
        return fix.latitude to fix.longitude
    }

    private data class WidgetStyleSpec(
        val bgRes: Int,
        val ink: Int,
        val mute: Int,
        val accent: Int,
        val rule: Int,
        val textScale: Float,
    )

    private fun resolveWidgetStyle(context: Context): WidgetStyleSpec {
        val sysNight = (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val design = UiPrefs.designStyle(context)
        val colorTheme = UiPrefs.colorTheme(context)
        val isFocus = UiPrefs.uiReorg(context)
        val highContrast = UiPrefs.highContrast(context)
        val largeText = UiPrefs.largeText(context)
        val bgMode = UiPrefs.liquidBgMode(context)

        val dark = when {
            design == DesignStyle.LiquidGlass && bgMode == LiquidBgMode.Obsidian -> true
            design == DesignStyle.LiquidGlass && bgMode == LiquidBgMode.Crystal -> false
            else -> sysNight
        }

        val bgRes = when {
            design == DesignStyle.LiquidGlass -> if (dark) R.drawable.widget_bg_liquid_dark else R.drawable.widget_bg_liquid_light
            design == DesignStyle.SimpleElder || highContrast -> if (dark) R.drawable.widget_bg_elder_dark else R.drawable.widget_bg_elder_light
            design == DesignStyle.EditorialPaper -> if (dark) R.drawable.widget_bg_editorial_dark else R.drawable.widget_bg_editorial_light
            design == DesignStyle.Material -> if (dark) R.drawable.widget_bg_material_dark else R.drawable.widget_bg_material_light
            design == DesignStyle.Frameless -> if (dark) R.drawable.widget_bg_frameless_dark else R.drawable.widget_bg_frameless_light
            isFocus -> if (dark) R.drawable.widget_bg_focus_dark else R.drawable.widget_bg_focus_light
            else -> if (dark) R.drawable.widget_bg_standard_dark else R.drawable.widget_bg_standard_light
        }

        val ink = when {
            design == DesignStyle.LiquidGlass -> if (dark) 0xFFF5F8FF.toInt() else 0xFF0F172A.toInt()
            design == DesignStyle.EditorialPaper && colorTheme == ColorTheme.Mono -> if (dark) 0xFFEFEAE0.toInt() else 0xFF191714.toInt()
            colorTheme == ColorTheme.YellowPurple -> if (dark) 0xFFFFD54F.toInt() else 0xFF32185E.toInt()
            colorTheme == ColorTheme.DreamyVioletBlue -> if (dark) 0xFFE6E8FF.toInt() else 0xFF272A57.toInt()
            colorTheme == ColorTheme.GoogleAiEra -> if (dark) 0xFFF2F3F5.toInt() else 0xFF1F1F1F.toInt()
            else -> if (dark) 0xFFFFFFFF.toInt() else 0xFF0A0D14.toInt()
        }

        val mute = when {
            highContrast -> ink
            design == DesignStyle.LiquidGlass -> if (dark) 0xFFB7C4DC.toInt() else 0xFF475569.toInt()
            design == DesignStyle.EditorialPaper && colorTheme == ColorTheme.Mono -> if (dark) 0xFFA8A092.toInt() else 0xFF635B4E.toInt()
            colorTheme == ColorTheme.YellowPurple -> if (dark) 0xFFD9C27C.toInt() else 0xFF6B4E9B.toInt()
            colorTheme == ColorTheme.DreamyVioletBlue -> if (dark) 0xFFA6AED8.toInt() else 0xFF5D6396.toInt()
            else -> if (dark) 0xFFA3AEBF.toInt() else 0xFF5C6676.toInt()
        }

        val accent = when {
            design == DesignStyle.LiquidGlass -> if (dark) 0xFF60A5FA.toInt() else 0xFF007AFF.toInt()
            design == DesignStyle.EditorialPaper && colorTheme == ColorTheme.Mono -> if (dark) 0xFFD87A6A.toInt() else 0xFFB83B2A.toInt()
            colorTheme == ColorTheme.YellowPurple -> if (dark) 0xFFFFD54F.toInt() else 0xFF5623A8.toInt()
            colorTheme == ColorTheme.GoogleAiEra -> if (dark) 0xFF8AB4F8.toInt() else 0xFF0A4B78.toInt()
            colorTheme == ColorTheme.DreamyVioletBlue -> if (dark) 0xFF969FFF.toInt() else 0xFF5B66E0.toInt()
            isFocus -> if (dark) 0xFF0A84FF.toInt() else 0xFF007AFF.toInt()
            else -> ink
        }

        val rule = when {
            highContrast -> ink
            design == DesignStyle.EditorialPaper -> if (dark) 0xFF3A352E.toInt() else 0xFFD4C9B6.toInt()
            dark -> 0x30FFFFFF.toInt()
            else -> 0x1F0A0D14.toInt()
        }

        val scale = when {
            design == DesignStyle.SimpleElder -> 1.18f
            largeText -> 1.10f
            else -> 1f
        }
        return WidgetStyleSpec(bgRes = bgRes, ink = ink, mute = mute, accent = accent, rule = rule, textScale = scale)
    }

    private fun push(context: Context, manager: AppWidgetManager, id: Int, size: String, cls: Class<*>, face: WidgetFace) {
        val layout = sizes.first { it.second == size }.third
        val views = RemoteViews(context.packageName, layout)
        val style = resolveWidgetStyle(context)
        val localized = UiPrefs.wrap(context)
        // Resolve click targets once — also provides non-blank fallback route on first pin before network settles.
        val routes = activeRoutes(context, id, dual = size == "2x2")
        val fallbackA = routes.first
        val routeTextA = face.route.ifBlank {
            fallbackA?.let { it.title.ifBlank { it.route.ifBlank { it.line } } }
                ?: localized.getString(R.string.app_name)
        }
        val boundTextA = boundText(localized, face.bound.ifBlank { fallbackA?.dest.orEmpty() })
        val stopTextA = face.stop.ifBlank { fallbackA?.stopName.orEmpty() }
        val minTextA = face.minutes.ifBlank { if (fallbackA != null) "…" else "" }

        views.setInt(R.id.widget_root, "setBackgroundResource", style.bgRes)
        paintBlock(
            views, R.id.widget_route, R.id.widget_minutes, R.id.widget_bound,
            style.ink, style.accent, style.mute, routeTextA, minTextA, boundTextA,
            size = size, textScale = style.textScale,
        )
        if (size == "1x1") {
            views.setTextColor(R.id.widget_nearest, style.mute)
            views.setTextViewText(R.id.widget_nearest, localized.getString(R.string.widget_nearest))
        } else {
            views.setTextColor(R.id.widget_stop, style.mute)
            views.setTextViewText(R.id.widget_stop, stopTextA)
            views.setViewVisibility(R.id.widget_stop, if (stopTextA.isBlank()) View.GONE else View.VISIBLE)
        }

        if (size == "2x2") {
            val fallbackB = routes.second
            val routeTextB = face.routeB.ifBlank {
                fallbackB?.let { it.title.ifBlank { it.route.ifBlank { it.line } } }.orEmpty()
            }
            val boundTextB = boundText(localized, face.boundB.ifBlank { fallbackB?.dest.orEmpty() })
            val stopTextB = face.stopB.ifBlank { fallbackB?.stopName.orEmpty() }
            val minTextB = face.minutesB.ifBlank { if (fallbackB != null) "…" else "" }
            paintBlock(
                views, R.id.widget_route_b, R.id.widget_minutes_b, R.id.widget_bound_b,
                style.ink, style.accent, style.mute, routeTextB, minTextB, boundTextB,
                size = size, textScale = style.textScale,
            )
            views.setTextColor(R.id.widget_stop_b, style.mute)
            views.setTextViewText(R.id.widget_stop_b, stopTextB)
            views.setViewVisibility(R.id.widget_stop_b, if (stopTextB.isBlank()) View.GONE else View.VISIBLE)
            views.setInt(R.id.widget_rule, "setBackgroundColor", style.rule)
            views.setOnClickPendingIntent(R.id.widget_top, openIntent(context, id * 2, routes.first))
            views.setOnClickPendingIntent(R.id.widget_bottom, openIntent(context, id * 2 + 1, routes.second))
        } else {
            views.setOnClickPendingIntent(R.id.widget_root, openIntent(context, id, routes.first))
        }
        manager.updateAppWidget(id, views)
    }

    private fun paintBlock(
        views: RemoteViews,
        routeId: Int,
        minutesId: Int,
        boundId: Int,
        ink: Int,
        accent: Int,
        mute: Int,
        route: String,
        minutes: String,
        bound: String,
        size: String,
        textScale: Float,
    ) {
        views.setTextColor(routeId, ink)
        views.setTextColor(minutesId, accent)
        views.setTextColor(boundId, mute)
        views.setTextViewText(routeId, route)
        views.setTextViewText(minutesId, minutes)
        views.setTextViewText(boundId, bound)
        views.setViewVisibility(boundId, if (bound.isBlank()) View.GONE else View.VISIBLE)
        val (baseRoute, baseMin, baseBound) = when (size) {
            "1x1" -> Triple(16f, 13f, 11f)
            "2x1" -> Triple(18f, 16f, 13f)
            else -> Triple(20f, 18f, 14f)
        }
        views.setTextViewTextSize(routeId, TypedValue.COMPLEX_UNIT_SP, baseRoute * textScale)
        views.setTextViewTextSize(minutesId, TypedValue.COMPLEX_UNIT_SP, baseMin * textScale)
        views.setTextViewTextSize(boundId, TypedValue.COMPLEX_UNIT_SP, baseBound * textScale)
    }

    private fun boundText(context: Context, dest: String): String {
        if (dest.isBlank()) return ""
        return context.getString(R.string.bound_to, dest)
    }

    private fun openIntent(context: Context, request: Int, route: FavRoute?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (route != null) {
                putExtra(EXTRA, route.id)
                putExtra("id", route.id)
                putExtra("title", route.title)
                putExtra("dest", route.dest)
                putExtra("co", route.co)
                putExtra("route", route.route)
                putExtra("dir", route.dir)
                putExtra("st", route.serviceType)
                putExtra("rid", route.routeId)
                putExtra("region", route.region)
                putExtra("sid", route.stopId)
                putExtra("line", route.line)
                putExtra("side", route.side)
            }
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getActivity(context, request, intent, flags)
    }

    fun activeRoute(context: Context, id: Int, slot: Int = 0): FavRoute? {
        val pair = activeRoutes(context, id, dual = slot != 0)
        return if (slot == 0) pair.first else pair.second
    }

    /** Parses widget choice / favorites / usage / board.bin at most once per widget update. */
    fun activeRoutes(context: Context, id: Int, dual: Boolean): Pair<FavRoute?, FavRoute?> {
        val choice = WidgetPrefs.choice(context, id)
        val favorites = UiPrefs.savedRoutes(context)
        val usage = RouteUsage.read(context)
        val last = RouteUsage.last(context)
        val fallback = fallbackRoutes(context)
        val first = if (choice.manual && choice.route != null) {
            choice.route
        } else {
            chooseWidgetRoute(favorites, usage, last, fallback.firstOrNull())
        }
        if (!dual) return first to null
        val second = if (choice.manualB && choice.routeB != null) {
            choice.routeB
        } else {
            val except = first?.id.orEmpty()
            chooseSecondWidgetRoute(
                favorites,
                usage,
                last,
                fallback.firstOrNull { it.id != except },
                except,
            )
        }
        return first to second
    }

    fun provider(size: String): Class<*> = sizes.first { it.second == size }.first

    data class PlacedWidget(val id: Int, val size: String, val cls: Class<*>)
}

class EtaWidgetTiny : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        deliver(context, appWidgetManager, appWidgetIds, "1x1")
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { WidgetPrefs.remove(context, it) }
    }
}

class EtaWidgetWide : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        deliver(context, appWidgetManager, appWidgetIds, "2x1")
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { WidgetPrefs.remove(context, it) }
    }
}

class EtaWidgetSquare : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        deliver(context, appWidgetManager, appWidgetIds, "2x2")
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { WidgetPrefs.remove(context, it) }
    }
}

private fun AppWidgetProvider.deliver(context: Context, manager: AppWidgetManager, ids: IntArray, size: String) {
    val cls = EtaWidgets.provider(size)
    ids.forEach { EtaWidgets.pushCached(context, manager, it, size, cls) }
    val pending = goAsync()
    Thread {
        try {
            // Fetch widget faces in parallel so multiple widgets don't serialize past the ANR budget.
            kotlinx.coroutines.runBlocking {
                kotlinx.coroutines.coroutineScope {
                    ids.map { id ->
                        async(kotlinx.coroutines.Dispatchers.IO) {
                            EtaWidgets.refreshOne(context, id, size, cls)
                        }
                    }.forEach { it.await() }
                }
            }
        } finally {
            pending.finish()
        }
    }.start()
}
