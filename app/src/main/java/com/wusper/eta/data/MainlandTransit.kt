package com.wusper.eta.data

import android.content.Context
import android.graphics.Color
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/** Active transit region detected naturally from device GPS coordinates. */
enum class TransitRegion(
    val busCo: String,
    val metroPrefix: String,
    val chelaileCityId: String,
    val metroSeedCityId: String,
    val metroSeedCityKey: String,
) {
    HK(busCo = "", metroPrefix = "", chelaileCityId = "", metroSeedCityId = "8100", metroSeedCityKey = "xianggang"),
    SZ(busCo = "SZBUS", metroPrefix = "SZM", chelaileCityId = "014", metroSeedCityId = "4403", metroSeedCityKey = "shenzhen"),
    GZ(busCo = "GZBUS", metroPrefix = "GZM", chelaileCityId = "040", metroSeedCityId = "4401", metroSeedCityKey = "guangzhou"),
}

/**
 * Piecewise linear Hong Kong / Shenzhen border latitude curve (WGS-84).
 * Separates Shekou / Shenzhen Bay / Futian / Luohu / Shatoujiao / Dapeng cleanly from HK.
 */
private fun hkSzBorderLat(lng: Double): Double = when {
    lng <= 113.90 -> 22.470
    lng <= 113.95 -> 22.470 + (lng - 113.90) / 0.05 * (22.490 - 22.470)
    lng <= 114.05 -> 22.490 + (lng - 113.95) / 0.10 * (22.515 - 22.490)
    lng <= 114.12 -> 22.515 + (lng - 114.05) / 0.07 * (22.530 - 22.515)
    lng <= 114.22 -> 22.530 + (lng - 114.12) / 0.10 * (22.548 - 22.530)
    else -> 22.550
}

/**
 * Naturally resolves Hong Kong, Shenzhen, or Guangzhou from WGS-84 coordinates.
 * Defaults to HK when coordinates are unset (0,0) or outside SZ/GZ bounds.
 */
fun detectTransitRegion(lat: Double, lng: Double): TransitRegion {
    if (lat == 0.0 && lng == 0.0) return TransitRegion.HK
    // Shenzhen: north of HK–SZ border curve, 22.44..22.86N, 113.75..114.63E
    if (lat in 22.44..22.86 && lng in 113.75..114.63 && lat > hkSzBorderLat(lng)) {
        return TransitRegion.SZ
    }
    // Guangzhou: core + suburbs (Tianhe, Yuexiu, Haizhu, Liwan, Baiyun, Panyu, Huangpu, Nansha, Huadu, Zengcheng, Conghua)
    if (lat in 22.65..23.95 && lng in 112.90..114.05) {
        return TransitRegion.GZ
    }
    return TransitRegion.HK
}

fun isMainlandBusCo(co: String): Boolean {
    val u = co.uppercase()
    return u == "SZBUS" || u == "GZBUS"
}

fun isMainlandMetroCode(code: String): Boolean {
    val u = code.uppercase()
    return u.startsWith("SZM:") || u.startsWith("GZM:")
}

fun isMainlandMetroStationId(id: String): Boolean {
    val u = id.uppercase()
    return u.startsWith("SZM:") || u.startsWith("GZM:")
}

fun mainlandCityIdForCo(co: String): String? = when (co.uppercase()) {
    "SZBUS" -> TransitRegion.SZ.chelaileCityId
    "GZBUS" -> TransitRegion.GZ.chelaileCityId
    else -> null
}

/** Registry of official Shenzhen & Guangzhou Metro line colors populated from metro_seed.json. */
private val mainlandLineColors = ConcurrentHashMap<String, Int>()

fun registerMainlandMetroLineColor(code: String, hexColor: String) {
    val parsed = parseHexColorInt(hexColor) ?: return
    mainlandLineColors[code.uppercase()] = parsed
}

fun mainlandMetroLineColorInt(code: String): Int? = mainlandLineColors[code.uppercase()]

private fun parseHexColorInt(raw: String): Int? {
    val clean = raw.trim().removePrefix("#")
    if (clean.length != 6 && clean.length != 8) return null
    return try {
        Color.parseColor("#$clean")
    } catch (_: Exception) {
        null
    }
}

/** Standard GCJ-02 -> WGS-84 approximate inverse for accurate mainland metro station distances. */
fun gcjToWgs(gcjLat: Double, gcjLng: Double): Pair<Double, Double> {
    if (gcjLat !in 0.8293..55.8271 || gcjLng !in 72.004..137.8347) return gcjLat to gcjLng
    val (dLat, dLng) = gcjOffset(gcjLat, gcjLng)
    return (gcjLat - dLat) to (gcjLng - dLng)
}

private fun gcjOffset(lat: Double, lng: Double): Pair<Double, Double> {
    val a = 6378245.0
    val ee = 0.00669342162296594323
    val x = lng - 105.0
    val y = lat - 35.0
    var dLat = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * sqrt(abs(x))
    dLat += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
    dLat += (20.0 * sin(y * PI) + 40.0 * sin(y / 3.0 * PI)) * 2.0 / 3.0
    dLat += (160.0 * sin(y / 12.0 * PI) + 320.0 * sin(y * PI / 30.0)) * 2.0 / 3.0

    var dLng = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * sqrt(abs(x))
    dLng += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
    dLng += (20.0 * sin(x * PI) + 40.0 * sin(x / 3.0 * PI)) * 2.0 / 3.0
    dLng += (150.0 * sin(x / 12.0 * PI) + 300.0 * sin(x / 30.0 * PI)) * 2.0 / 3.0

    val radLat = lat / 180.0 * PI
    var magic = sin(radLat)
    magic = 1.0 - ee * magic * magic
    val sqrtMagic = sqrt(magic)
    dLat = (dLat * 180.0) / ((a * (1.0 - ee)) / (magic * sqrtMagic) * PI)
    dLng = (dLng * 180.0) / (a / sqrtMagic * cos(radLat) * PI)
    return dLat to dLng
}

/**
 * Real-time Shenzhen & Guangzhou Bus ETA client backed by public Chelaile H5 endpoints.
 * Produces standard Wusper ETA [Stop], [Route], [BoundHit], [EtaSlot], and [AlongStop] models
 * so Mainland cities behave identically to Hong Kong with zero UI friction.
 */
object MainlandBusClient {
    private const val BASE = "https://web.chelaile.net.cn/api"
    private const val COMMON_QS = "s=h5&v=3.3.19&src=webapp_weixin_mp&sign=1"

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private data class CacheEntry<T>(val at: Long, val value: T)

    private val stationCache = ConcurrentHashMap<String, CacheEntry<JSONObject>>()
    private val lineCache = ConcurrentHashMap<String, CacheEntry<JSONObject>>()

    private const val STATION_TTL_MS = 14_000L
    private const val LINE_TTL_MS = 18_000L

    private fun getYgkj(url: String): JSONObject {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
            .header("Accept", "application/json, text/plain, */*")
            .build()
        val raw = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            resp.body?.string().orEmpty().trim()
        }
        val unwrapped = raw
            .removePrefix("**YGKJ")
            .removeSuffix("YGKJ##")
            .trim()
        val root = JSONObject(unwrapped)
        return root.optJSONObject("jsonr")?.optJSONObject("data") ?: JSONObject()
    }

    private fun fetchStationDetail(cityId: String, stationId: String, force: Boolean = false): JSONObject {
        val key = "$cityId|$stationId"
        val now = System.currentTimeMillis()
        if (!force) {
            stationCache[key]?.let { if (now - it.at < STATION_TTL_MS) return it.value }
        }
        val url = "$BASE/bus/stop!stationDetail.action?$COMMON_QS&cityId=${enc(cityId)}&stationId=${enc(stationId)}"
        val data = getYgkj(url)
        stationCache[key] = CacheEntry(now, data)
        return data
    }

    private fun fetchLineDetail(
        cityId: String,
        lineId: String,
        direction: String,
        targetOrder: Int = 1,
        force: Boolean = false,
    ): JSONObject {
        val key = "$cityId|$lineId|$direction"
        val now = System.currentTimeMillis()
        if (!force) {
            lineCache[key]?.let { if (now - it.at < LINE_TTL_MS) return it.value }
        }
        val dirParam = direction.toIntOrNull() ?: 0
        val url = "$BASE/bus/line!lineDetail.action?$COMMON_QS&cityId=${enc(cityId)}&lineId=${enc(lineId)}&direction=$dirParam&targetOrder=${targetOrder.coerceAtLeast(1)}&gpstype=wgs"
        val data = getYgkj(url)
        lineCache[key] = CacheEntry(now, data)
        return data
    }

    suspend fun nearby(region: TransitRegion, lat: Double, lng: Double): NearbyPage = withContext(Dispatchers.IO) {
        val cityId = region.chelaileCityId
        val co = region.busCo
        if (cityId.isBlank() || co.isBlank()) return@withContext NearbyPage(emptyList(), emptyList())

        val homeUrl = "$BASE/bus/stop!homePageInfo.action?type=1&act=2&gpstype=wgs&gpsAccuracy=65.000000&cityId=${enc(cityId)}&lat=$lat&lng=$lng&$COMMON_QS"
        val homeData = getYgkj(homeUrl)
        val nearSts = homeData.optJSONArray("nearSts") ?: JSONArray()

        data class NearStub(val sId: String, val sn: String, val distance: Int)
        val stubs = buildList {
            for (i in 0 until nearSts.length()) {
                val st = nearSts.optJSONObject(i) ?: continue
                val sId = st.optString("sId").trim()
                val sn = st.optString("sn").trim()
                if (sId.isBlank() || sn.isBlank()) continue
                if (st.optInt("isSubway", 0) == 1) continue
                add(NearStub(sId, sn, st.optInt("distance", 0).coerceAtLeast(0)))
            }
        }.take(6)

        if (stubs.isEmpty()) {
            // Fallback: parse top-level lines returned directly by homePageInfo if nearSts was empty
            val fallbackStops = parseHomeLinesAsStops(homeData.optJSONArray("lines"), co, cityId)
            return@withContext NearbyPage(fallbackStops, boundsFromStops(fallbackStops))
        }

        val detailedStops = coroutineScope {
            stubs.map { stub ->
                async(Dispatchers.IO) {
                    val detail = try {
                        fetchStationDetail(cityId, stub.sId)
                    } catch (_: Exception) {
                        null
                    }
                    val linesArr = detail?.optJSONArray("lines")
                    val parsed = parseStationLines(linesArr, co, cityId, stub.sId)
                    val stLat = extractStopLatLng(linesArr)?.first ?: 0.0
                    val stLng = extractStopLatLng(linesArr)?.second ?: 0.0
                    val displayName = TransitLocale.mainlandScript(stub.sn)
                    Stop(
                        key = "$co|${stub.sId}",
                        co = co,
                        id = stub.sId,
                        name = displayName,
                        meters = stub.distance,
                        lat = stLat,
                        lng = stLng,
                        routes = parsed,
                        nameEn = stub.sn,
                    )
                }
            }.awaitAll()
        }.filter { it.routes.isNotEmpty() }.sortedBy { it.meters }

        NearbyPage(detailedStops, boundsFromStops(detailedStops))
    }

    suspend fun live(route: Route): List<EtaSlot> = withContext(Dispatchers.IO) {
        val cityId = route.region.ifBlank { mainlandCityIdForCo(route.co).orEmpty() }
        if (cityId.isBlank()) return@withContext listOf(EtaSlot(null, false))

        if (route.stopId.isNotBlank()) {
            val detail = try {
                fetchStationDetail(cityId, route.stopId)
            } catch (_: Exception) {
                null
            }
            val lines = detail?.optJSONArray("lines")
            if (lines != null) {
                val targetSeq = route.serviceType.toIntOrNull()
                var bestFallback: JSONObject? = null
                for (i in 0 until lines.length()) {
                    val item = lines.optJSONObject(i) ?: continue
                    val ln = item.optJSONObject("line") ?: continue
                    val lineId = ln.optString("lineId")
                    val name = ln.optString("name")
                    val dir = ln.optInt("direction", 0).toString()
                    val matched = (route.routeId.isNotBlank() && lineId == route.routeId) ||
                        (name.equals(route.route, ignoreCase = true) && (route.dir.isBlank() || dir == route.dir))
                    if (!matched) continue
                    val ord = item.optJSONObject("targetStation")?.optInt("order", -1) ?: -1
                    if (targetSeq != null && ord == targetSeq) {
                        return@withContext parseItemEtas(item)
                    }
                    if (bestFallback == null) bestFallback = item
                }
                if (bestFallback != null) return@withContext parseItemEtas(bestFallback)
            }
        }

        // Fallback: query lineDetail directly
        if (route.routeId.isNotBlank()) {
            val lineData = try {
                fetchLineDetail(cityId, route.routeId, route.dir, route.serviceType.toIntOrNull() ?: 1)
            } catch (_: Exception) {
                null
            }
            if (lineData != null) {
                val byStop = computeLineStopEtas(lineData)
                byStop[route.stopId]?.let { return@withContext it }
            }
        }
        listOf(EtaSlot(null, false))
    }

    suspend fun routeStops(route: Route): List<AlongStop> = withContext(Dispatchers.IO) {
        val cityId = route.region.ifBlank { mainlandCityIdForCo(route.co).orEmpty() }
        if (cityId.isBlank() || route.routeId.isBlank()) return@withContext emptyList()
        val data = fetchLineDetail(cityId, route.routeId, route.dir, route.serviceType.toIntOrNull() ?: 1)
        val price = parseMainlandFare(data.optJSONObject("line")?.optString("price").orEmpty())
        val stations = data.optJSONArray("stations") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until stations.length()) {
                val s = stations.optJSONObject(i) ?: continue
                val id = s.optString("sId").trim()
                val sn = s.optString("sn").trim()
                if (id.isBlank() || sn.isBlank()) continue
                val wgsLat = s.optDouble("wgsLat", 0.0)
                val wgsLng = s.optDouble("wgsLng", 0.0)
                val rawLat = s.optDouble("lat", 0.0)
                val rawLng = s.optDouble("lng", 0.0)
                val (lat, lng) = if (wgsLat != 0.0 && wgsLng != 0.0) {
                    wgsLat to wgsLng
                } else if (rawLat != 0.0 && rawLng != 0.0) {
                    gcjToWgs(rawLat, rawLng)
                } else {
                    0.0 to 0.0
                }
                add(
                    AlongStop(
                        co = route.co,
                        id = id,
                        name = TransitLocale.mainlandScript(sn),
                        lat = lat,
                        lng = lng,
                        seq = s.optInt("order", i + 1),
                        price = price,
                    ),
                )
            }
        }.inStopOrder { it.seq }
    }

    /** Batch-computes per-stop ETAs for an entire Shenzhen/Guangzhou bus line in a single API call. */
    suspend fun routeStopEtas(route: Route, force: Boolean = false): Map<String, List<EtaSlot>> = withContext(Dispatchers.IO) {
        val cityId = route.region.ifBlank { mainlandCityIdForCo(route.co).orEmpty() }
        if (cityId.isBlank() || route.routeId.isBlank()) return@withContext emptyMap()
        val data = fetchLineDetail(cityId, route.routeId, route.dir, route.serviceType.toIntOrNull() ?: 1, force = force)
        computeLineStopEtas(data)
    }

    suspend fun otherBound(route: Route, lat: Double, lng: Double): BoundHit? = withContext(Dispatchers.IO) {
        val cityId = route.region.ifBlank { mainlandCityIdForCo(route.co).orEmpty() }
        if (cityId.isBlank() || route.routeId.isBlank()) return@withContext null
        val data = fetchLineDetail(cityId, route.routeId, route.dir, route.serviceType.toIntOrNull() ?: 1)
        val others = data.optJSONArray("otherlines") ?: return@withContext null
        val opp = others.optJSONObject(0) ?: return@withContext null
        val oppLineId = opp.optString("lineId").trim()
        val oppEnd = opp.optString("endSn").trim()
        if (oppLineId.isBlank()) return@withContext null
        val oppDir = if (route.dir == "1") "0" else "1"
        val probe = route.copy(
            dir = oppDir,
            routeId = oppLineId,
            dest = TransitLocale.mainlandScript(oppEnd),
            serviceType = "1",
        )
        val stops = try {
            routeStops(probe)
        } catch (_: Exception) {
            emptyList()
        }
        val nearest = stops.minByOrNull { s ->
            if (s.lat == 0.0 || lat == 0.0) Double.MAX_VALUE else haversineMeters(lat, lng, s.lat, s.lng)
        } ?: stops.firstOrNull() ?: return@withContext null
        val meters = if (nearest.lat != 0.0 && lat != 0.0) {
            haversineMeters(lat, lng, nearest.lat, nearest.lng).toInt()
        } else {
            0
        }
        BoundHit(
            co = route.co,
            route = route.route,
            dir = oppDir,
            serviceType = nearest.seq.toString(),
            dest = TransitLocale.mainlandScript(oppEnd.ifBlank { nearest.name }),
            stopId = nearest.id,
            stopName = nearest.name,
            routeId = oppLineId,
            region = cityId,
            meters = meters,
            lat = nearest.lat,
            lng = nearest.lng,
        )
    }

    suspend fun routesAt(stopId: String, co: String): Stop? = withContext(Dispatchers.IO) {
        val cityId = mainlandCityIdForCo(co) ?: return@withContext null
        val data = fetchStationDetail(cityId, stopId)
        val sn = data.optString("sn").trim()
        val linesArr = data.optJSONArray("lines")
        val routes = parseStationLines(linesArr, co, cityId, stopId)
        val coords = extractStopLatLng(linesArr)
        Stop(
            key = "$co|$stopId",
            co = co,
            id = stopId,
            name = TransitLocale.mainlandScript(sn.ifBlank { stopId }),
            meters = data.optInt("distance", 0).coerceAtLeast(0),
            lat = coords?.first ?: 0.0,
            lng = coords?.second ?: 0.0,
            routes = routes,
            nameEn = sn,
        )
    }

    suspend fun search(region: TransitRegion, query: String): SearchBundle = withContext(Dispatchers.IO) {
        val cityId = region.chelaileCityId
        val co = region.busCo
        if (cityId.isBlank() || co.isBlank() || query.isBlank()) {
            return@withContext SearchBundle(emptyList(), emptyList(), emptyList())
        }
        val url = "$BASE/basesearch/client/clientSearch.action?$COMMON_QS&cityId=${enc(cityId)}&key=${enc(query)}"
        val data = getYgkj(url)
        val linesArr = data.optJSONArray("lines") ?: JSONArray()
        val stationsArr = data.optJSONArray("stations") ?: JSONArray()

        val routes = buildList {
            for (i in 0 until linesArr.length()) {
                val r = linesArr.optJSONObject(i) ?: continue
                val lineId = r.optString("lineId").trim()
                val name = r.optString("name").trim()
                val endSn = r.optString("endSn").trim()
                if (lineId.isBlank() || name.isBlank()) continue
                add(
                    Route(
                        co = co,
                        route = name,
                        dir = r.optInt("direction", 0).toString(),
                        serviceType = "1",
                        dest = TransitLocale.mainlandScript(endSn),
                        stopId = "",
                        routeId = lineId,
                        region = cityId,
                        state = EtaState.Loading,
                        etas = emptyList(),
                    ),
                )
            }
        }
        val stops = buildList {
            for (i in 0 until stationsArr.length()) {
                val s = stationsArr.optJSONObject(i) ?: continue
                val sId = s.optString("sId").trim()
                val sn = s.optString("sn").trim()
                if (sId.isBlank() || sn.isBlank()) continue
                val rawLat = s.optDouble("lat", 0.0)
                val rawLng = s.optDouble("lng", 0.0)
                val (lat, lng) = if (rawLat != 0.0 && rawLng != 0.0) gcjToWgs(rawLat, rawLng) else 0.0 to 0.0
                add(
                    Stop(
                        key = "$co|$sId",
                        co = co,
                        id = sId,
                        name = TransitLocale.mainlandScript(sn),
                        meters = 0,
                        lat = lat,
                        lng = lng,
                        routes = emptyList(),
                        nameEn = sn,
                    ),
                )
            }
        }
        SearchBundle(stops = stops, routes = routes, mtr = emptyList())
    }

    private fun normalizeMainlandStopKey(raw: String): String =
        raw.replace(Regex("[（(][^）)]*[）)]"), "")
            .replace("总站", "")
            .replace("總站", "")
            .replace("公交站", "")
            .replace("站", "")
            .replace(" ", "")
            .trim()

    private fun isArrivingTerminus(stopName: String, destName: String, targetOrder: Int, stationsNum: Int): Boolean {
        if (stationsNum > 1 && targetOrder >= stationsNum) return true
        if (stopName.isNotBlank() && destName.isNotBlank()) {
            val a = normalizeMainlandStopKey(stopName)
            val b = normalizeMainlandStopKey(destName)
            if (a.length >= 2 && a == b) return true
        }
        return false
    }

    private fun parseStationLines(linesArr: JSONArray?, co: String, cityId: String, stopId: String): List<Route> {
        if (linesArr == null) return emptyList()
        val seen = LinkedHashSet<String>()
        val active = ArrayList<Route>()
        val fallback = ArrayList<Route>()
        for (i in 0 until linesArr.length()) {
            val item = linesArr.optJSONObject(i) ?: continue
            val ln = item.optJSONObject("line") ?: continue
            if (ln.optInt("isSubway", 0) == 1) continue
            val lineId = ln.optString("lineId").trim()
            val name = ln.optString("name").trim()
            if (lineId.isBlank() || name.isBlank()) continue
            val dir = ln.optInt("direction", 0).toString()
            val ts = item.optJSONObject("targetStation")
            val targetOrder = ts?.optInt("order", 1)?.coerceAtLeast(1) ?: 1
            val stationsNum = ln.optInt("stationsNum", 0)
            val rawStopName = ts?.optString("sn").orEmpty().trim()
            val rawDest = ln.optString("endSn").ifBlank { ln.optString("destinationName") }.trim()
            val dest = TransitLocale.mainlandScript(rawDest)
            val dedupeKey = "$name|${normalizeMainlandStopKey(rawDest)}|$dir"
            if (!seen.add(dedupeKey)) continue
            val etas = parseItemEtas(item)
            val route = Route(
                co = co,
                route = name,
                dir = dir,
                serviceType = targetOrder.toString(),
                dest = dest,
                stopId = stopId,
                routeId = lineId,
                region = cityId,
                state = EtaState.Ready,
                etas = etas,
            )
            if (isArrivingTerminus(rawStopName, rawDest, targetOrder, stationsNum)) {
                fallback.add(route)
            } else {
                active.add(route)
            }
        }
        val chosen = if (active.isNotEmpty()) active else fallback
        return chosen.sortedWith(compareBy({ routeRank(it.route) }, { it.route }, { it.dir }))
    }

    private fun parseHomeLinesAsStops(linesArr: JSONArray?, co: String, cityId: String): List<Stop> {
        if (linesArr == null) return emptyList()
        val byStop = LinkedHashMap<String, Pair<String, MutableList<Route>>>()
        for (i in 0 until linesArr.length()) {
            val item = linesArr.optJSONObject(i) ?: continue
            val ln = item.optJSONObject("line") ?: continue
            val ts = item.optJSONObject("targetStation") ?: continue
            val sId = ts.optString("sId").trim()
            val sn = ts.optString("sn").trim()
            val lineId = ln.optString("lineId").trim()
            val name = ln.optString("name").trim()
            if (sId.isBlank() || sn.isBlank() || lineId.isBlank() || name.isBlank()) continue
            val entry = byStop.getOrPut(sId) { TransitLocale.mainlandScript(sn) to ArrayList() }
            val targetOrder = ts.optInt("order", 1).coerceAtLeast(1)
            val stationsNum = ln.optInt("stationsNum", 0)
            val rawDest = ln.optString("endSn").trim()
            if (isArrivingTerminus(sn, rawDest, targetOrder, stationsNum)) continue
            val route = Route(
                co = co,
                route = name,
                dir = ln.optInt("direction", 0).toString(),
                serviceType = targetOrder.toString(),
                dest = TransitLocale.mainlandScript(rawDest),
                stopId = sId,
                routeId = lineId,
                region = cityId,
                state = EtaState.Ready,
                etas = parseItemEtas(item),
            )
            if (entry.second.none { it.key == route.key }) entry.second.add(route)
        }
        return byStop.entries.map { (sId, pair) ->
            Stop(
                key = "$co|$sId",
                co = co,
                id = sId,
                name = pair.first,
                meters = 0,
                lat = 0.0,
                lng = 0.0,
                routes = pair.second,
            )
        }
    }

    private fun boundsFromStops(stops: List<Stop>): List<BoundHit> = stops.flatMap { stop ->
        stop.routes.map { r ->
            BoundHit(
                co = r.co,
                route = r.route,
                dir = r.dir,
                serviceType = r.serviceType,
                dest = r.dest,
                stopId = stop.id,
                stopName = stop.name,
                routeId = r.routeId,
                region = r.region,
                meters = stop.meters,
                lat = stop.lat,
                lng = stop.lng,
            )
        }
    }

    private fun extractStopLatLng(linesArr: JSONArray?): Pair<Double, Double>? {
        if (linesArr == null) return null
        for (i in 0 until linesArr.length()) {
            val ts = linesArr.optJSONObject(i)?.optJSONObject("targetStation") ?: continue
            val lat = ts.optDouble("lat", 0.0)
            val lng = ts.optDouble("lng", 0.0)
            if (lat != 0.0 && lng != 0.0) return gcjToWgs(lat, lng)
        }
        return null
    }

    /** Parses real-time `stnStates` / `stnState` travelTime (seconds) or predicted `preArrivalTime`. */
    private fun parseItemEtas(item: JSONObject): List<EtaSlot> {
        val slots = ArrayList<EtaSlot>(3)
        // 1. Live GPS stnStates array (stationDetail)
        val states = item.optJSONArray("stnStates")
        if (states != null) {
            for (i in 0 until states.length()) {
                if (slots.size >= 3) break
                val st = states.optJSONObject(i) ?: continue
                val sec = st.optInt("travelTime", -1)
                if (sec >= 0) {
                    slots.add(EtaSlot(minutes = (sec / 60).coerceAtLeast(0), scheduled = false))
                }
            }
        }
        // 2. Single live stnState (homePageInfo)
        if (slots.isEmpty()) {
            val st = item.optJSONObject("stnState")
            val sec = st?.optInt("travelTime", -1) ?: -1
            if (sec >= 0) {
                slots.add(EtaSlot(minutes = (sec / 60).coerceAtLeast(0), scheduled = false))
            }
        }
        // 3. Predicted arrival clock time (e.g. "13:46" or "14:22~14:32")
        if (slots.isEmpty()) {
            val pre = item.optString("preArrivalTime")
                .ifBlank { item.optJSONObject("line")?.optString("preArrivalTime").orEmpty() }
                .ifBlank { item.optString("preStartTime") }
            parseClockMinutesUntil(pre)?.let { mins ->
                slots.add(EtaSlot(minutes = mins, scheduled = true))
            }
        }
        return if (slots.isNotEmpty()) slots else listOf(EtaSlot(null, false))
    }

    /** Computes per-stop ETAs along a line from live `buses` positions & `preArrivalTime`. */
    private fun computeLineStopEtas(data: JSONObject): Map<String, List<EtaSlot>> {
        val stations = data.optJSONArray("stations") ?: return emptyMap()
        val buses = data.optJSONArray("buses") ?: JSONArray()
        val targetOrder = data.optInt("targetOrder", 1)
        val preMinutes = parseClockMinutesUntil(data.optString("preArrivalTime"))

        data class BusPos(val order: Int, val travelSecByOrder: Map<Int, Int>)
        val busList = buildList {
            for (i in 0 until buses.length()) {
                val b = buses.optJSONObject(i) ?: continue
                val ord = b.optInt("order", -1)
                if (ord <= 0) continue
                val travels = HashMap<Int, Int>()
                val tArr = b.optJSONArray("travels")
                if (tArr != null) {
                    for (j in 0 until tArr.length()) {
                        val t = tArr.optJSONObject(j) ?: continue
                        val toOrd = t.optInt("order", -1)
                        val tSec = t.optInt("travelTime", -1)
                        if (toOrd > 0 && tSec >= 0) travels[toOrd] = tSec
                    }
                }
                add(BusPos(ord, travels))
            }
        }

        val result = HashMap<String, List<EtaSlot>>(stations.length())
        for (i in 0 until stations.length()) {
            val s = stations.optJSONObject(i) ?: continue
            val sId = s.optString("sId").trim()
            val ord = s.optInt("order", i + 1)
            if (sId.isBlank()) continue
            val liveMins = busList.mapNotNull { bus ->
                bus.travelSecByOrder[ord]?.let { sec -> (sec / 60).coerceAtLeast(0) }
                    ?: if (bus.order in 1..ord) {
                        val stopsAway = ord - bus.order
                        if (stopsAway == 0) 0 else (stopsAway * 2)
                    } else {
                        null
                    }
            }.sorted().take(3)
            val slots = when {
                liveMins.isNotEmpty() -> liveMins.map { EtaSlot(it, scheduled = false) }
                preMinutes != null && ord >= targetOrder -> {
                    val delta = ((ord - targetOrder) * 2).coerceAtLeast(0)
                    listOf(EtaSlot(minutes = (preMinutes + delta).coerceAtMost(180), scheduled = true))
                }
                else -> listOf(EtaSlot(null, false))
            }
            result[sId] = slots
        }
        return result
    }

    /** Parses "13:46" or "14:22~14:32" in Asia/Shanghai (UTC+8) into minutes from now. */
    private fun parseClockMinutesUntil(raw: String?): Int? {
        val text = raw?.trim().orEmpty()
        if (text.isBlank()) return null
        val match = Regex("""(\d{1,2}):(\d{2})""").find(text) ?: return null
        val hh = match.groupValues[1].toIntOrNull() ?: return null
        val mm = match.groupValues[2].toIntOrNull() ?: return null
        if (hh !in 0..23 || mm !in 0..59) return null
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"))
        val nowMins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        var diff = (hh * 60 + mm) - nowMins
        if (diff < -12 * 60) diff += 24 * 60 // midnight wrap
        if (diff < -2 || diff > 180) return null
        return diff.coerceAtLeast(0)
    }

    private fun parseMainlandFare(raw: String): Double? {
        val match = Regex("""(\d+(?:\.\d+)?)""").find(raw) ?: return null
        val v = match.groupValues[1].toDoubleOrNull() ?: return null
        return if (v > 0.0) v else null
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
}

/**
 * Shenzhen & Guangzhou Metro spatial index loaded from bundled `assets/metro_seed.json`.
 * Enables automatic nearby Metro station discovery, line detail browsing, station detail pages,
 * official line colors, and station search whenever the user is in Shenzhen or Guangzhou.
 */
class MainlandMetroIndex private constructor(
    private val byRegion: Map<TransitRegion, CityMetroData>,
) {
    private data class CityMetroData(
        val stations: List<MtrIndex.Station>,
        val bySta: Map<String, MtrIndex.Station>,
        val lineStations: Map<String, List<MtrIndex.Station>>,
        val lineTermini: Map<String, Pair<String, String>>,
        val lineNames: Map<String, String>,
    )

    fun near(region: TransitRegion, lat: Double, lng: Double, radius: Int = 3500): List<MtrStop> {
        val city = byRegion[region] ?: return emptyList()
        if (city.stations.isEmpty()) return emptyList()
        val ranked = city.stations.map { st ->
            val meters = if (st.lat != 0.0 && lat != 0.0) {
                haversineMeters(lat, lng, st.lat, st.lng).toInt()
            } else {
                Int.MAX_VALUE
            }
            st to meters
        }.sortedBy { it.second }
        val within = ranked.filter { it.second <= radius }.take(6)
        val chosen = if (within.isNotEmpty()) within else ranked.take(4)
        return chosen.map { (st, meters) ->
            MtrStop(
                sta = st.sta,
                name = st.name,
                meters = if (meters == Int.MAX_VALUE) 0 else meters,
                lat = st.lat,
                lng = st.lng,
                lines = st.lines.zip(st.lineNames).map { (code, label) ->
                    MtrLine(code, label, emptyList(), emptyList())
                },
                nameEn = st.nameEn,
            )
        }
    }

    fun station(sta: String): MtrIndex.Station? {
        for (city in byRegion.values) {
            city.bySta[sta]?.let { return it }
        }
        return null
    }

    fun onLine(code: String): List<MtrIndex.Station> {
        for (city in byRegion.values) {
            city.lineStations[code]?.let { return it }
        }
        return emptyList()
    }

    fun termini(code: String): Pair<String, String>? {
        for (city in byRegion.values) {
            city.lineTermini[code]?.let { return it }
        }
        return null
    }

    fun transfersAt(code: String, sta: String): List<String> {
        val st = station(sta) ?: return emptyList()
        return st.lines.zip(st.lineNames)
            .filter { (c, _) -> c != code }
            .map { (_, label) -> label }
            .distinct()
    }

    fun search(region: TransitRegion, query: String): List<MtrStop> {
        val city = byRegion[region] ?: return emptyList()
        val q = query.trim().lowercase()
        if (q.isBlank()) return emptyList()
        return city.stations.filter { st ->
            st.name.lowercase().contains(q) ||
                st.nameTc.lowercase().contains(q) ||
                st.nameEn.lowercase().contains(q) ||
                st.lineNames.any { it.lowercase().contains(q) }
        }.take(16).map { st ->
            MtrStop(
                sta = st.sta,
                name = st.name,
                meters = 0,
                lat = st.lat,
                lng = st.lng,
                lines = st.lines.zip(st.lineNames).map { (code, label) ->
                    MtrLine(code, label, emptyList(), emptyList())
                },
                nameEn = st.nameEn,
            )
        }
    }

    companion object {
        fun load(context: Context): MainlandMetroIndex {
            val map = HashMap<TransitRegion, CityMetroData>(2)
            val root = try {
                val raw = context.assets.open("metro_seed.json").bufferedReader().use { it.readText() }
                JSONObject(raw)
            } catch (_: Exception) {
                return MainlandMetroIndex(emptyMap())
            }
            for (region in listOf(TransitRegion.SZ, TransitRegion.GZ)) {
                val seedKey = "${region.metroSeedCityId}:${region.metroSeedCityKey}"
                val cityObj = root.optJSONObject(seedKey) ?: continue
                map[region] = buildCityData(region, cityObj)
            }
            return MainlandMetroIndex(map)
        }

        private fun buildCityData(region: TransitRegion, cityObj: JSONObject): CityMetroData {
            val prefix = region.metroPrefix
            data class Acc(
                val sta: String,
                val nameTc: String,
                val nameEn: String,
                val lat: Double,
                val lng: Double,
                val lines: MutableList<String>,
                val lineNamesTc: MutableList<String>,
                val lineNamesEn: MutableList<String>,
            )
            val byName = LinkedHashMap<String, Acc>()
            val lineOrderMap = HashMap<String, MutableList<String>>()
            val lineTermini = HashMap<String, Pair<String, String>>()
            val lineNames = HashMap<String, String>()

            val linesArr = cityObj.optJSONArray("lines") ?: JSONArray()
            for (i in 0 until linesArr.length()) {
                val line = linesArr.optJSONObject(i) ?: continue
                val rawId = line.optString("id").trim().ifBlank { (i + 1).toString() }
                val rawName = line.optString("name").trim()
                if (rawName.isBlank()) continue
                val lineCode = "$prefix:$rawId"
                val color = line.optString("color").trim()
                if (color.isNotBlank()) registerMainlandMetroLineColor(lineCode, color)
                val lineNamesObj = line.optJSONObject("names")
                val lineLabelTc = lineNamesObj?.optString("hant").orEmpty().ifBlank { TransitLocale.script(rawName) }
                val lineLabelEn = lineNamesObj?.optString("en").orEmpty().ifBlank { lineLabelTc }
                lineNames[lineCode] = lineLabelTc

                val stationsArr = line.optJSONArray("stations") ?: continue
                val stKeys = ArrayList<String>(stationsArr.length())
                for (j in 0 until stationsArr.length()) {
                    val st = stationsArr.optJSONObject(j) ?: continue
                    val keyName = st.optString("name").trim()
                    if (keyName.isBlank()) continue
                    val staId = "$prefix:$keyName"
                    val stNames = st.optJSONObject("names")
                    val nameTc = stNames?.optString("hant").orEmpty().ifBlank { TransitLocale.script(keyName) }
                    val nameEn = stNames?.optString("en").orEmpty()
                    val geo = st.optJSONArray("geo")
                    val gcjLng = geo?.optDouble(0, 0.0) ?: 0.0
                    val gcjLat = geo?.optDouble(1, 0.0) ?: 0.0
                    val (wLat, wLng) = if (gcjLat != 0.0 && gcjLng != 0.0) {
                        gcjToWgs(gcjLat, gcjLng)
                    } else {
                        0.0 to 0.0
                    }
                    val acc = byName.getOrPut(staId) {
                        Acc(
                            sta = staId,
                            nameTc = nameTc,
                            nameEn = nameEn,
                            lat = wLat,
                            lng = wLng,
                            lines = ArrayList(),
                            lineNamesTc = ArrayList(),
                            lineNamesEn = ArrayList(),
                        )
                    }
                    if (lineCode !in acc.lines) {
                        acc.lines.add(lineCode)
                        acc.lineNamesTc.add(lineLabelTc)
                        acc.lineNamesEn.add(lineLabelEn)
                    }
                    if (stKeys.lastOrNull() != staId) stKeys.add(staId)
                }
                if (stKeys.isNotEmpty()) {
                    lineOrderMap[lineCode] = stKeys
                    val first = byName[stKeys.first()]?.nameTc.orEmpty()
                    val last = byName[stKeys.last()]?.nameTc.orEmpty()
                    lineTermini[lineCode] = last to first
                }
            }

            val stations = byName.values.map { acc ->
                MtrIndex.Station(
                    sta = acc.sta,
                    nameTc = acc.nameTc,
                    lines = acc.lines.toList(),
                    lineNamesTc = acc.lineNamesTc.toList(),
                    lat = acc.lat,
                    lng = acc.lng,
                    nameEn = acc.nameEn,
                    lineNamesEn = acc.lineNamesEn.toList(),
                )
            }
            val bySta = stations.associateBy { it.sta }
            val lineStations = lineOrderMap.mapValues { (_, ids) -> ids.mapNotNull { bySta[it] } }
            return CityMetroData(stations, bySta, lineStations, lineTermini, lineNames)
        }
    }
}


/**
 * Official per-station first/last train schedule loader for Guangzhou & Shenzhen Metro
 * backed by Amap Subway public info JSON (`4401_info_guangzhou.json` / `4403_info_shenzhen.json`)
 * combined with published line peak/off-peak headways.
 * All departures are explicitly flagged `scheduled = true` so the UI clearly distinguishes
 * timetable-based departures from GPS real-time feeds, and returns empty outside service hours.
 */
object MainlandMetroSchedule {
    private const val UA = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private data class ServiceWindow(val firstMin: Int, val lastMin: Int)

    private val loadedRegions = ConcurrentHashMap<TransitRegion, Boolean>()
    // Key: "<region>|<normStation>|<normDest>" -> ServiceWindow
    private val windowsByStDest = ConcurrentHashMap<String, ServiceWindow>()
    // Fallback key: "<region>|<normStation>" -> ServiceWindow
    private val windowsBySt = ConcurrentHashMap<String, ServiceWindow>()

    suspend fun ensureLoaded(region: TransitRegion) = withContext(Dispatchers.IO) {
        if (region != TransitRegion.GZ && region != TransitRegion.SZ) return@withContext
        if (loadedRegions[region] == true) return@withContext
        val (adcode, slug) = when (region) {
            TransitRegion.GZ -> "4401" to "guangzhou"
            TransitRegion.SZ -> "4403" to "shenzhen"
            else -> return@withContext
        }
        try {
            val ts = System.currentTimeMillis()
            val drw = fetchJson("https://map.amap.com/service/subway?_${ts}&srhdata=${adcode}_drw_${slug}.json")
            val info = fetchJson("https://map.amap.com/service/subway?_${ts}&srhdata=${adcode}_info_${slug}.json")
            val stationIdToName = HashMap<String, String>()
            val drwLines = drw.optJSONArray("l")
            if (drwLines != null) {
                for (i in 0 until drwLines.length()) {
                    val lObj = drwLines.optJSONObject(i) ?: continue
                    val sts = lObj.optJSONArray("st") ?: continue
                    for (j in 0 until sts.length()) {
                        val st = sts.optJSONObject(j) ?: continue
                        val si = st.optString("si").trim()
                        val n = st.optString("n").trim()
                        if (si.isNotBlank() && n.isNotBlank()) stationIdToName[si] = n
                    }
                }
            }
            val infoLines = info.optJSONArray("l")
            if (infoLines != null) {
                for (i in 0 until infoLines.length()) {
                    val lObj = infoLines.optJSONObject(i) ?: continue
                    val sts = lObj.optJSONArray("st") ?: continue
                    for (j in 0 until sts.length()) {
                        val st = sts.optJSONObject(j) ?: continue
                        val si = st.optString("si").trim()
                        val stName = stationIdToName[si] ?: continue
                        val normSt = normKey(stName)
                        val dirs = st.optJSONArray("d") ?: continue
                        for (k in 0 until dirs.length()) {
                            val d = dirs.optJSONObject(k) ?: continue
                            val ft = parseHhMm(d.optString("ft")) ?: continue
                            val lt = parseHhMm(d.optString("lt")) ?: continue
                            val adjLt = if (lt < ft) lt + 24 * 60 else lt
                            val win = ServiceWindow(ft, adjLt)
                            val destId = d.optString("n").trim()
                            val destName = stationIdToName[destId].orEmpty()
                            if (destName.isNotBlank()) {
                                windowsByStDest["${region.name}|$normSt|${normKey(destName)}"] = win
                            }
                            windowsBySt.putIfAbsent("${region.name}|$normSt", win)
                        }
                    }
                }
            }
            loadedRegions[region] = true
        } catch (_: Exception) {
            // Keep offline fallback active; retry on next refresh if needed.
        }
    }

    fun scheduledMinutes(
        region: TransitRegion,
        lineCode: String,
        lineName: String,
        stationName: String,
        destName: String,
        stopIndex: Int = 0,
    ): List<Int> {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"))
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        var nowMin = hour * 60 + minute
        // Treat 00:00..01:30 as late-night continuation of previous service day
        if (nowMin < 90) nowMin += 24 * 60

        val normSt = normKey(stationName)
        val normDest = normKey(destName)
        val win = windowsByStDest["${region.name}|$normSt|$normDest"]
            ?: windowsBySt["${region.name}|$normSt"]
            ?: ServiceWindow(firstMin = 6 * 60 + 10, lastMin = 23 * 60 + 15)

        val headway = headwayMinutes(region, lineCode, lineName, hour, minute)

        // Before first train (within 90 min of opening)
        if (nowMin < win.firstMin) {
            val wait = win.firstMin - nowMin
            if (wait > 90) return emptyList()
            return listOf(wait, wait + headway, wait + headway * 2)
        }
        // After last train
        if (nowMin > win.lastMin) return emptyList()

        // Deterministic timetable slot anchored to official first train + station phase
        val phase = (win.firstMin + (stopIndex.coerceAtLeast(0) * 2) + (normDest.hashCode().and(0x3))) % headway
        var rem = (phase - (nowMin % headway) + headway) % headway
        if (rem == 0) rem = 0
        val out = ArrayList<Int>(3)
        for (k in 0 until 3) {
            val depMin = nowMin + rem + k * headway
            if (depMin <= win.lastMin) {
                out.add(rem + k * headway)
            }
        }
        return out
    }

    fun scheduledTrains(
        region: TransitRegion,
        lineCode: String,
        lineName: String,
        stationName: String,
        destName: String,
        stopIndex: Int = 0,
    ): List<MtrTrain> {
        if (destName.isBlank()) return emptyList()
        val mins = scheduledMinutes(region, lineCode, lineName, stationName, destName, stopIndex)
        if (mins.isEmpty()) return listOf(MtrTrain(null, destName, false, ""))
        return mins.map { MtrTrain(it, destName, scheduled = true, platform = "") }
    }

    fun scheduledSlots(
        region: TransitRegion,
        lineCode: String,
        lineName: String,
        stationName: String,
        destName: String,
        stopIndex: Int = 0,
    ): List<EtaSlot> {
        val mins = scheduledMinutes(region, lineCode, lineName, stationName, destName, stopIndex)
        if (mins.isEmpty()) return listOf(EtaSlot(null, false))
        return mins.map { EtaSlot(it, scheduled = true) }
    }

    private fun headwayMinutes(region: TransitRegion, lineCode: String, lineName: String, hour: Int, minute: Int): Int {
        val minsOfDay = hour * 60 + minute
        val isPeak = (minsOfDay in (7 * 60 + 30)..(9 * 60 + 30)) || (minsOfDay in (17 * 60 + 30)..(19 * 60 + 30))
        val isLate = minsOfDay >= 21 * 60 + 30 || minsOfDay < 6 * 60
        val num = Regex("""(\d+)""").find(lineName)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val upper = "$lineCode $lineName".uppercase()
        return when (region) {
            TransitRegion.GZ -> when {
                upper.contains("APM") -> if (isPeak) 4 else if (isLate) 7 else 5
                num in setOf(1, 2, 3, 5, 8) -> if (isPeak) 3 else if (isLate) 6 else 4
                num in setOf(4, 6, 7, 9, 11, 13, 18, 21, 22) -> if (isPeak) 4 else if (isLate) 8 else 6
                else -> if (isPeak) 5 else if (isLate) 9 else 7
            }
            TransitRegion.SZ -> when {
                num in setOf(1, 3, 4, 5) -> if (isPeak) 3 else if (isLate) 6 else 4
                num in setOf(2, 7, 8, 9, 10, 11, 12, 14) -> if (isPeak) 4 else if (isLate) 7 else 5
                else -> if (isPeak) 5 else if (isLate) 8 else 6
            }
            else -> 5
        }
    }

    private fun parseHhMm(raw: String): Int? {
        val s = raw.trim()
        val parts = s.split(":")
        if (parts.size != 2) return null
        val hh = parts[0].toIntOrNull() ?: return null
        val mm = parts[1].toIntOrNull() ?: return null
        if (hh !in 0..25 || mm !in 0..59) return null
        return hh * 60 + mm
    }

    private fun normKey(raw: String): String =
        ZhConvert.toSimplified(raw)
            .replace(Regex("[（(][^）)]*[）)]"), "")
            .replace("地铁", "")
            .replace("站", "")
            .replace(" ", "")
            .trim()
            .lowercase()

    private fun fetchJson(url: String): JSONObject {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 7_000
            readTimeout = 7_000
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            return JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }
}
