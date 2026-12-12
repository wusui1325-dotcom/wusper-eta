package com.wusper.eta.data

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/**
 * Offline-friendly bus name catalog. The Wusper nearby-routes API only returns
 * `*_tc` fields, so English / official Simplified names for bus stops and
 * destinations must be resolved client-side from government open data.
 *
 * Bulk catalogs cover KMB routes/stops and Citybus routes. Citybus stops and
 * green-minibus names have no usable bulk dump, so [warmNearbyRows] / [warmFavorites]
 * fetch the missing rows on demand without blocking cold start on a full download.
 */
object BusLocale {
    private data class Tri(val tc: String, val sc: String, val en: String)

    private val routeDest = ConcurrentHashMap<String, Tri>()
    private val stopById = ConcurrentHashMap<String, Tri>()
    private val textByTc = ConcurrentHashMap<String, Tri>()
    private val inFlightStops = ConcurrentHashMap.newKeySet<String>()
    private val inFlightGmbRoutes = ConcurrentHashMap.newKeySet<String>()
    private val failedStops = ConcurrentHashMap.newKeySet<String>()
    private val failedGmbRoutes = ConcurrentHashMap.newKeySet<String>()

    private val baseLoaded = AtomicBoolean(false)

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val gmbHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    /** Warm KMB + Citybus bulk catalogs on a background thread (safe to call repeatedly). */
    fun ensureLoaded() {
        if (baseLoaded.get()) return
        synchronized(this) {
            if (baseLoaded.get()) return
            try {
                loadKmbRoutes()
                loadCtbRoutes()
                loadKmbStops()
            } catch (_: Throwable) {
            } finally {
                baseLoaded.set(true)
            }
        }
    }

    /**
     * Fetch missing Citybus / GMB stop names and GMB destinations referenced by a
     * nearby-routes (or similar) JSON array before localizing UI strings.
     */
    fun warmNearbyRows(rows: JSONArray?) {
        if (rows == null || rows.length() == 0) return
        ensureLoaded()
        val stopRefs = LinkedHashSet<String>()
        val gmbRefs = LinkedHashSet<String>()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            val co = row.optString("co").trim().uppercase()
            val stopId = row.optString("stop_id").trim()
            if (stopId.isNotBlank() && (co == "CTB" || co == "NWFB" || co == "GMB")) {
                stopRefs.add("$co|$stopId")
            }
            if (co == "GMB") {
                val routeId = row.optString("route_id").trim()
                val region = row.optString("region").trim()
                val code = row.optString("route").ifBlank { row.optString("route_code") }.trim()
                if (routeId.isNotBlank() || (region.isNotBlank() && code.isNotBlank())) {
                    gmbRefs.add(gmbFetchKey(region, code, routeId))
                }
            }
        }
        warmStops(stopRefs)
        warmGmbRoutes(gmbRefs)
    }

    /** Warm catalogs needed to re-localize saved / recent favourites after language change. */
    fun warmFavorites(rows: List<FavRoute>) {
        if (rows.isEmpty()) return
        ensureLoaded()
        val stopRefs = LinkedHashSet<String>()
        val gmbRefs = LinkedHashSet<String>()
        for (fav in rows) {
            val co = fav.co.trim().uppercase()
            if (fav.stopId.isNotBlank() && (co == "CTB" || co == "NWFB" || co == "GMB")) {
                stopRefs.add("$co|${fav.stopId.trim()}")
            }
            if (co == "GMB") {
                gmbRefs.add(gmbFetchKey(fav.region, fav.route, fav.routeId))
            }
        }
        warmStops(stopRefs)
        warmGmbRoutes(gmbRefs)
    }

    /** Test-only: seed catalogs without network. */
    internal fun seedForTest(
        routeKeys: Map<String, Triple<String, String, String>> = emptyMap(),
        stops: Map<String, Triple<String, String, String>> = emptyMap(),
        texts: Map<String, Triple<String, String, String>> = emptyMap(),
    ) {
        routeDest.clear()
        stopById.clear()
        textByTc.clear()
        inFlightStops.clear()
        inFlightGmbRoutes.clear()
        failedStops.clear()
        failedGmbRoutes.clear()
        routeKeys.forEach { (k, v) -> rememberRoute(k, Tri(v.first, v.second, v.third)) }
        stops.forEach { (k, v) -> rememberStop(k, Tri(v.first, v.second, v.third)) }
        texts.forEach { (k, v) -> rememberText(k, Tri(v.first, v.second, v.third)) }
        baseLoaded.set(true)
    }

    internal fun resetForTest() {
        routeDest.clear()
        stopById.clear()
        textByTc.clear()
        inFlightStops.clear()
        inFlightGmbRoutes.clear()
        failedStops.clear()
        failedGmbRoutes.clear()
        baseLoaded.set(false)
    }

    fun localizeText(tc: String, sc: String = "", en: String = ""): String {
        if (tc.isBlank() && sc.isBlank() && en.isBlank()) return ""
        val hit = if (baseLoaded.get()) tc.takeIf { it.isNotBlank() }?.let { textByTc[it] } else null
        return TransitLocale.pick(
            tc = tc.ifBlank { hit?.tc.orEmpty() },
            sc = sc.ifBlank { hit?.sc.orEmpty() },
            en = en.ifBlank { hit?.en.orEmpty() },
        )
    }

    fun localizeDest(
        co: String,
        route: String,
        dir: String,
        serviceType: String,
        fallbackTc: String,
        fallbackSc: String = "",
        fallbackEn: String = "",
        routeId: String = "",
    ): String {
        if (baseLoaded.get()) {
            val hit = lookupRoute(co, route, dir, serviceType, routeId)
            if (hit != null) {
                return TransitLocale.pick(hit.tc, hit.sc, hit.en)
            }
        }
        return localizeText(fallbackTc, fallbackSc, fallbackEn)
    }

    fun localizeStop(
        co: String,
        stopId: String,
        fallbackTc: String,
        fallbackSc: String = "",
        fallbackEn: String = "",
    ): String {
        if (baseLoaded.get()) {
            val id = stopId.trim()
            if (id.isNotBlank()) {
                val coKey = co.trim().uppercase()
                val hit = stopById["$coKey|$id"]
                    ?: stopById["KMB|$id"]
                    ?: stopById["CTB|$id"]
                    ?: stopById["GMB|$id"]
                if (hit != null) {
                    return TransitLocale.pick(hit.tc, hit.sc, hit.en)
                }
            }
        }
        return localizeText(fallbackTc, fallbackSc, fallbackEn)
    }

    fun localizeFav(fav: FavRoute): FavRoute {
        if (fav.line.isNotBlank()) return fav
        val dest = when {
            fav.co.isNotBlank() && fav.route.isNotBlank() ->
                localizeDest(
                    fav.co,
                    fav.route,
                    fav.dir,
                    fav.serviceType,
                    fav.dest,
                    routeId = fav.routeId,
                )
            else -> localizeText(fav.dest)
        }
        val stop = when {
            fav.stopId.isNotBlank() -> localizeStop(fav.co, fav.stopId, fav.stopName)
            else -> localizeText(fav.stopName)
        }
        if (dest == fav.dest && stop == fav.stopName) return fav
        return fav.copy(dest = dest, stopName = stop)
    }

    fun localizeFavs(rows: List<FavRoute>): List<FavRoute> =
        if (rows.isEmpty()) rows else rows.map { localizeFav(it) }

    private fun lookupRoute(
        co: String,
        route: String,
        dir: String,
        serviceType: String,
        routeId: String,
    ): Tri? {
        val c = co.trim().uppercase()
        if (c == "GMB") {
            val id = routeId.trim()
            val seq = gmbSeq(dir)
            if (id.isNotBlank()) {
                routeDest["GMB|$id|$seq"]?.let { return it }
            }
            val code = route.trim().uppercase()
            if (code.isNotBlank()) {
                routeDest["GMB|$code|$seq"]?.let { return it }
            }
            return null
        }
        return routeDest[routeKey(co, route, dir, serviceType)]
            ?: routeDest[routeKey(co, route, dir, "")]
    }

    private fun routeKey(co: String, route: String, dir: String, serviceType: String): String {
        val c = co.trim().uppercase()
        val r = route.trim().uppercase()
        val d = normalizeBusDir(dir)
        val s = serviceType.trim().ifBlank { "1" }
        return if (c == "CTB" || c == "NWFB") "$c|$r|$d" else "$c|$r|$d|$s"
    }

    private fun normalizeBusDir(dir: String): String = when (dir.trim().uppercase()) {
        "OUTBOUND", "O" -> "O"
        "INBOUND", "I" -> "I"
        "1" -> "O"
        "2" -> "I"
        else -> dir.trim().uppercase()
    }

    private fun gmbSeq(dir: String): String {
        val raw = dir.trim()
        return when (raw.uppercase()) {
            "O", "OUTBOUND" -> "1"
            "I", "INBOUND" -> "2"
            else -> raw.ifBlank { "1" }
        }
    }

    private fun gmbFetchKey(region: String, code: String, routeId: String): String {
        val id = routeId.trim()
        val r = region.trim().uppercase().ifBlank { "_" }
        val c = code.trim().uppercase().ifBlank { "_" }
        return "$r|$c|$id"
    }

    private fun rememberRoute(key: String, tri: Tri) {
        if (tri.tc.isBlank() && tri.en.isBlank()) return
        routeDest[key] = tri
        rememberText(tri.tc, tri)
    }

    private fun rememberStop(key: String, tri: Tri) {
        if (tri.tc.isBlank() && tri.en.isBlank()) return
        stopById[key] = tri
        rememberText(tri.tc, tri)
    }

    private fun rememberText(tc: String, tri: Tri) {
        if (tc.isBlank()) return
        val prev = textByTc[tc]
        if (prev == null ||
            (prev.en.isBlank() && tri.en.isNotBlank()) ||
            (prev.sc.isBlank() && tri.sc.isNotBlank())
        ) {
            textByTc[tc] = tri
        }
    }

    private fun warmStops(refs: Set<String>) {
        val missing = refs.filter { ref ->
            val parts = ref.split("|", limit = 2)
            if (parts.size < 2) return@filter false
            val co = parts[0]
            val id = parts[1]
            if (id.isBlank()) return@filter false
            if (stopById.containsKey("$co|$id")) return@filter false
            if (co == "CTB" || co == "NWFB") {
                if (stopById.containsKey("CTB|$id")) return@filter false
            }
            if (failedStops.contains(ref)) return@filter false
            inFlightStops.add(ref)
        }
        if (missing.isEmpty()) return
        parallelForEach(missing, workers = 8) { ref ->
            try {
                val parts = ref.split("|", limit = 2)
                val co = parts[0]
                val id = parts[1]
                when (co) {
                    "CTB", "NWFB" -> fetchCtbStop(id)
                    "GMB" -> fetchGmbStop(id)
                }
            } catch (_: Throwable) {
                failedStops.add(ref)
            } finally {
                inFlightStops.remove(ref)
            }
        }
    }

    private fun warmGmbRoutes(refs: Set<String>) {
        val missing = refs.filter { ref ->
            val parts = ref.split("|")
            if (parts.size < 3) return@filter false
            val routeId = parts[2]
            if (routeId.isNotBlank()) {
                if (routeDest.keys.any { it.startsWith("GMB|$routeId|") }) return@filter false
            }
            if (failedGmbRoutes.contains(ref)) return@filter false
            inFlightGmbRoutes.add(ref)
        }
        if (missing.isEmpty()) return
        parallelForEach(missing, workers = 6) { ref ->
            try {
                val parts = ref.split("|")
                val region = parts.getOrNull(0).orEmpty()
                val code = parts.getOrNull(1).orEmpty()
                val routeId = parts.getOrNull(2).orEmpty()
                fetchGmbRoute(region, code, routeId)
            } catch (_: Throwable) {
                failedGmbRoutes.add(ref)
            } finally {
                inFlightGmbRoutes.remove(ref)
            }
        }
    }

    private fun fetchCtbStop(stopId: String) {
        val root = JSONObject(httpGet("https://rt.data.gov.hk/v2/transport/citybus/stop/$stopId"))
        val data = root.optJSONObject("data") ?: return
        val id = data.optString("stop").ifBlank { stopId }.trim()
        if (id.isBlank()) return
        val tri = Tri(
            tc = data.optString("name_tc").trim(),
            sc = data.optString("name_sc").trim(),
            en = data.optString("name_en").trim(),
        )
        rememberStop("CTB|$id", tri)
        rememberStop("NWFB|$id", tri)
    }

    private fun fetchGmbStop(stopId: String) {
        val root = JSONObject(
            httpGet(
                "https://data.etagmb.gov.hk/stop-route/$stopId",
                gmb = true,
            ),
        )
        val data = root.optJSONArray("data") ?: return
        for (i in 0 until data.length()) {
            val row = data.optJSONObject(i) ?: continue
            val tri = Tri(
                tc = row.optString("name_tc").trim(),
                sc = row.optString("name_sc").trim(),
                en = row.optString("name_en").trim(),
            )
            if (tri.tc.isBlank() && tri.en.isBlank()) continue
            rememberStop("GMB|$stopId", tri)
            return
        }
    }

    private fun fetchGmbRoute(region: String, code: String, routeId: String) {
        val regions = buildList {
            val primary = region.trim().uppercase()
            if (primary.isNotBlank() && primary != "_") add(primary)
            addAll(listOf("HKI", "KLN", "NT").filter { it != primary })
        }
        val codes = buildList {
            val primary = code.trim()
            if (primary.isNotBlank() && primary != "_") add(primary)
        }
        for (reg in regions) {
            for (routeCode in codes) {
                val body = try {
                    httpGet(
                        "https://data.etagmb.gov.hk/route/$reg/${enc(routeCode)}",
                        gmb = true,
                    )
                } catch (_: Throwable) {
                    continue
                }
                val data = JSONObject(body).optJSONArray("data") ?: continue
                var matched = false
                for (i in 0 until data.length()) {
                    val item = data.optJSONObject(i) ?: continue
                    val id = item.optLong("route_id").takeIf { it != 0L }?.toString()
                        ?: item.optString("route_id").trim()
                    val itemCode = item.optString("route_code").ifBlank { routeCode }.trim()
                    rememberGmbDirections(item, id, itemCode)
                    if (routeId.isBlank() || id == routeId) matched = true
                }
                if (matched || routeId.isBlank()) return
            }
        }
        if (routeId.isNotBlank()) {
            failedGmbRoutes.add(gmbFetchKey(region, code, routeId))
        }
    }

    private fun rememberGmbDirections(item: JSONObject, routeId: String, routeCode: String) {
        val directions = item.optJSONArray("directions") ?: return
        for (j in 0 until directions.length()) {
            val bound = directions.optJSONObject(j) ?: continue
            val seq = bound.optInt("route_seq", -1).takeIf { it > 0 }?.toString()
                ?: gmbSeq(bound.optString("route_seq"))
            val tri = Tri(
                tc = bound.optString("dest_tc").trim(),
                sc = bound.optString("dest_sc").trim(),
                en = bound.optString("dest_en").trim(),
            )
            if (routeId.isNotBlank()) {
                rememberRoute("GMB|$routeId|$seq", tri)
            }
            if (routeCode.isNotBlank()) {
                val weakKey = "GMB|${routeCode.uppercase()}|$seq"
                if (!routeDest.containsKey(weakKey)) {
                    rememberRoute(weakKey, tri)
                }
            }
            val orig = Tri(
                tc = bound.optString("orig_tc").trim(),
                sc = bound.optString("orig_sc").trim(),
                en = bound.optString("orig_en").trim(),
            )
            rememberText(orig.tc, orig)
        }
    }

    private fun loadKmbRoutes() {
        val root = JSONObject(httpGet("https://data.etabus.gov.hk/v1/transport/kmb/route/"))
        val data = root.optJSONArray("data") ?: return
        for (i in 0 until data.length()) {
            val row = data.optJSONObject(i) ?: continue
            val route = row.optString("route").trim()
            if (route.isBlank()) continue
            val bound = normalizeBusDir(row.optString("bound"))
            val st = row.optString("service_type").ifBlank { "1" }
            val tri = Tri(
                tc = row.optString("dest_tc").trim(),
                sc = row.optString("dest_sc").trim(),
                en = row.optString("dest_en").trim(),
            )
            rememberRoute(routeKey("KMB", route, bound, st), tri)
            rememberText(
                row.optString("orig_tc").trim(),
                Tri(
                    tc = row.optString("orig_tc").trim(),
                    sc = row.optString("orig_sc").trim(),
                    en = row.optString("orig_en").trim(),
                ),
            )
        }
    }

    private fun loadCtbRoutes() {
        val root = JSONObject(httpGet("https://rt.data.gov.hk/v2/transport/citybus/route/CTB"))
        val data = root.optJSONArray("data") ?: return
        for (i in 0 until data.length()) {
            val row = data.optJSONObject(i) ?: continue
            val route = row.optString("route").trim()
            if (route.isBlank()) continue
            val dest = Tri(
                tc = row.optString("dest_tc").trim(),
                sc = row.optString("dest_sc").trim(),
                en = row.optString("dest_en").trim(),
            )
            val orig = Tri(
                tc = row.optString("orig_tc").trim(),
                sc = row.optString("orig_sc").trim(),
                en = row.optString("orig_en").trim(),
            )
            rememberRoute(routeKey("CTB", route, "O", "1"), dest)
            rememberRoute(routeKey("CTB", route, "I", "1"), orig)
            rememberText(dest.tc, dest)
            rememberText(orig.tc, orig)
        }
    }

    private fun loadKmbStops() {
        val root = JSONObject(httpGet("https://data.etabus.gov.hk/v1/transport/kmb/stop"))
        val data = root.optJSONArray("data") ?: return
        for (i in 0 until data.length()) {
            val row = data.optJSONObject(i) ?: continue
            val id = row.optString("stop").trim()
            if (id.isBlank()) continue
            val tri = Tri(
                tc = row.optString("name_tc").trim(),
                sc = row.optString("name_sc").trim(),
                en = row.optString("name_en").trim(),
            )
            rememberStop("KMB|$id", tri)
        }
    }

    private fun httpGet(url: String, gmb: Boolean = false): String {
        val client = if (gmb) gmbHttp else http
        val builder = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/json")
            .header("User-Agent", "WusperETA/1.0 (BusLocale)")
        if (gmb) {
            builder.header("Referer", "https://www.etagmb.gov.hk/")
            builder.header("Origin", "https://www.etagmb.gov.hk")
        }
        client.newCall(builder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("HTTP ${response.code} for $url")
            return text
        }
    }

    private fun enc(value: String): String =
        java.net.URLEncoder.encode(value, Charsets.UTF_8.name())

    private fun <T> parallelForEach(items: List<T>, workers: Int, block: (T) -> Unit) {
        if (items.isEmpty()) return
        if (items.size == 1) {
            block(items[0])
            return
        }
        val pool = Executors.newFixedThreadPool(workers.coerceAtMost(items.size).coerceAtLeast(1))
        try {
            val futures = items.map { item ->
                pool.submit {
                    try {
                        block(item)
                    } catch (_: Throwable) {
                    }
                }
            }
            for (future in futures) {
                try {
                    future.get(25, TimeUnit.SECONDS)
                } catch (_: Throwable) {
                }
            }
        } finally {
            pool.shutdownNow()
        }
    }
}
