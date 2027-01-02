package com.wusper.eta.data

import androidx.compose.runtime.Immutable

enum class Tab { Saved, Bus, Mtr, Search, Nav }

enum class SearchMode { Route, StopName }

enum class Filter { All, Kmb, Ctb, Gmb, Mtr }

enum class EtaState { Loading, Ready, Failed }

enum class ColorTheme(val key: String) {
    Mono("mono"),
    YellowPurple("yellow_purple"),
    GoogleAiEra("google_ai_era"),
    DreamyVioletBlue("dreamy_violet_blue"),
    ;

    companion object {
        fun fromKey(raw: String?): ColorTheme = entries.firstOrNull { it.key == raw } ?: Mono
    }
}

enum class DesignStyle(val key: String) {
    Standard("standard"),
    Frameless("frameless"),
    SimpleElder("simple_elder"),
    Material("material"),
    LiquidGlass("liquid_glass"),
    EditorialPaper("editorial_paper"),
    ;

    companion object {
        fun fromKey(raw: String?): DesignStyle = entries.firstOrNull { it.key == raw } ?: Standard
    }
}

enum class ColorVisionMode(val key: String) {
    Standard("standard"),
    RedGreen("red_green"),
    BlueYellow("blue_yellow"),
    ;

    companion object {
        fun fromKey(raw: String?): ColorVisionMode = entries.firstOrNull { it.key == raw } ?: Standard
    }
}

enum class LiquidBgMode(val key: String) {
    Random("random"),
    Crystal("crystal"),
    Obsidian("obsidian"),
    Custom("custom"),
    None("none"),
    ;

    companion object {
        fun fromKey(raw: String?): LiquidBgMode = entries.firstOrNull { it.key == raw } ?: Random
    }
}

enum class Help {
    Nearby, Gmb, Scheduled, None, MtrSide, Service, Minutes, Mock, Schematic, MtrGeo, A11y, WidgetAuto, WidgetPin,
}

@Immutable
data class EtaSlot(val minutes: Int?, val scheduled: Boolean)

@Immutable
data class BoundHit(
    val co: String,
    val route: String,
    val dir: String,
    val serviceType: String,
    val dest: String,
    val stopId: String,
    val stopName: String,
    val routeId: String,
    val region: String,
    val meters: Int,
    val lat: Double,
    val lng: Double,
) {
    fun asRoute(): Route = Route(
        co = co,
        route = route,
        dir = dir,
        serviceType = serviceType,
        dest = dest,
        stopId = stopId,
        routeId = routeId,
        region = region,
        state = EtaState.Loading,
        etas = emptyList(),
    )
}

@Immutable
data class NearbyPage(val stops: List<Stop>, val bounds: List<BoundHit>)

@Immutable
data class Route(
    val co: String,
    val route: String,
    val dir: String,
    val serviceType: String,
    val dest: String,
    val stopId: String,
    val routeId: String,
    val region: String,
    val state: EtaState,
    val etas: List<EtaSlot>,
) {
    val key: String get() = "$co|$route|$dir|$serviceType|$routeId|$stopId"
}

@Immutable
data class Stop(
    val key: String,
    val co: String,
    val id: String,
    val name: String,
    val meters: Int,
    val lat: Double,
    val lng: Double,
    val routes: List<Route>,
    val nameEn: String = "",
)

@Immutable
data class MtrTrain(val minutes: Int?, val dest: String, val scheduled: Boolean, val platform: String)

@Immutable
data class MtrLine(
    val code: String,
    val name: String,
    val up: List<MtrTrain>,
    val down: List<MtrTrain>,
)

@Immutable
data class TrainBoard(val up: List<MtrTrain>, val down: List<MtrTrain>)

@Immutable
data class MtrStop(
    val sta: String,
    val name: String,
    val meters: Int,
    val lat: Double,
    val lng: Double,
    val lines: List<MtrLine>,
    val nameEn: String = "",
)

@Immutable
data class FavRoute(
    val id: String,
    val title: String,
    val dest: String,
    val stopName: String,
    val co: String = "",
    val route: String = "",
    val dir: String = "",
    val serviceType: String = "1",
    val routeId: String = "",
    val region: String = "",
    val stopId: String = "",
    val line: String = "",
    val side: String = "",
) {
    fun asRoute(): Route = Route(co, route, dir, serviceType, dest, stopId, routeId, region, EtaState.Loading, emptyList())
}

fun busStopFavId(
    co: String,
    route: String,
    dir: String,
    serviceType: String,
    routeId: String,
    stopId: String,
): String = "stop|bus|$co|$route|$dir|$serviceType|$routeId|$stopId"

fun mtrStopFavId(code: String, side: String, stopId: String): String = "stop|mtr|$code|$side|$stopId"

@Immutable
data class SavedStop(
    val key: String,
    val co: String,
    val id: String,
    val name: String,
    val lat: Double,
    val lng: Double,
    val label: String,
)

@Immutable
data class Place(val name: String, val lat: Double, val lng: Double)

@Immutable
data class NavHit(val name: String, val nameEn: String, val lat: Double, val lng: Double)

@Immutable
data class PlanStep(val mode: String, val title: String, val detail: String, val minutes: Int)

@Immutable
data class RideLeg(
    val kind: String,
    val name: String,
    val board: String,
    val alight: String,
    val minutes: Int,
    val minutesMax: Int = minutes,
    val fare: Double? = null,
)

@Immutable
data class TripPlan(
    val mock: Boolean,
    val minutes: Int,
    val meters: Int,
    val steps: List<PlanStep>,
    val poly: String,
    val minutesMax: Int = minutes,
    val rides: List<RideLeg> = emptyList(),
    val walkMinutes: Int = 0,
    val fare: Double? = null,
)

@Immutable
sealed class RailFocus {
    @Immutable
    data class Map(val light: Boolean = false, val vector: Boolean = false) : RailFocus()
    @Immutable
    data object Nation : RailFocus()
    @Immutable
    data class Metro(val id: String, val key: String, val name: String, val vector: Boolean = false) : RailFocus()
    @Immutable
    data class Station(val kind: String, val id: String, val lightMap: Boolean) : RailFocus()
}

@Immutable
sealed class RouteFocus {
    abstract val favId: String
    abstract val focusStopId: String
    abstract fun stopFavId(stopId: String): String

    @Immutable
    data class Bus(val route: Route, override val focusStopId: String = route.stopId) : RouteFocus() {
        override val favId: String = "bus|${route.co}|${route.route}|${route.dir}|${route.serviceType}|${route.routeId}"
        override fun stopFavId(stopId: String): String =
            busStopFavId(route.co, route.route, route.dir, route.serviceType, route.routeId, stopId)
    }

    @Immutable
    data class Mtr(val code: String, val name: String, val side: String, override val focusStopId: String = "") : RouteFocus() {
        override val favId: String = "mtr|$code|$side"
        override fun stopFavId(stopId: String): String = mtrStopFavId(code, side, stopId)
    }
}

@Immutable
data class DetailStop(
    val id: String,
    val name: String,
    val lat: Double,
    val lng: Double,
    val seq: Int,
)

@Immutable
data class AlongStop(
    val co: String,
    val id: String,
    val name: String,
    val lat: Double,
    val lng: Double,
    val seq: Int,
    val price: Double? = null,
)

@Immutable
data class SearchBundle(
    val stops: List<Stop>,
    val routes: List<Route>,
    val mtr: List<MtrStop>,
)

@Immutable
data class Snapshot(
    val at: Long,
    val tab: Tab,
    val lat: Double,
    val lng: Double,
    val radius: Int,
    val openKey: String,
    val stops: List<Stop>,
    val mtr: List<MtrStop>,
    val fav: List<SavedStop>,
    val recent: List<SavedStop>,
    val origin: Place?,
    val dest: Place?,
    val planMode: String,
    val plan: TripPlan?,
) {
    fun cleared(): Snapshot {
        val alreadyClean = at == 0L &&
            stops.all { s -> s.routes.all { it.state == EtaState.Loading && it.etas.isEmpty() } } &&
            mtr.all { m -> m.lines.all { it.up.isEmpty() && it.down.isEmpty() } }
        if (alreadyClean) return this
        return copy(
            at = 0,
            stops = stops.map { stop ->
                stop.copy(routes = stop.routes.map { it.copy(state = EtaState.Loading, etas = emptyList()) })
            },
            mtr = mtr.map { station ->
                station.copy(lines = station.lines.map { it.copy(up = emptyList(), down = emptyList()) })
            },
        )
    }
}

fun Stop.toSaved(): SavedStop = SavedStop(
    key = key,
    co = co,
    id = id,
    name = name,
    lat = lat,
    lng = lng,
    label = routes.map { it.route }.distinct().take(4).joinToString("  "),
)

fun Filter.accepts(co: String): Boolean = when (this) {
    Filter.All -> true
    Filter.Kmb -> co == "KMB"
    Filter.Ctb -> co == "CTB" || co == "NWFB"
    Filter.Gmb -> co == "GMB"
    Filter.Mtr -> false
}
