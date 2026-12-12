package com.wusper.eta.data

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * Offline-friendly bus name catalog. The Wusper nearby-routes API only returns
 * `*_tc` fields, so English / official Simplified names for bus stops and
 * destinations must be resolved client-side from government open data.
 */
object BusLocale {
    private data class Tri(val tc: String, val sc: String, val en: String)

    private val routeDest = ConcurrentHashMap<String, Tri>()
    private val stopById = ConcurrentHashMap<String, Tri>()
    private val textByTc = ConcurrentHashMap<String, Tri>()

    @Volatile
    private var attempted = false

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    /** Warm catalogs on a background thread (safe to call repeatedly). */
    fun ensureLoaded() {
        if (attempted) return
        synchronized(this) {
            if (attempted) return
            try {
                loadKmbRoutes()
                loadCtbRoutes()
                loadKmbStops()
            } catch (_: Throwable) {
            } finally {
                attempted = true
            }
        }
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
        routeKeys.forEach { (k, v) -> rememberRoute(k, Tri(v.first, v.second, v.third)) }
        stops.forEach { (k, v) -> rememberStop(k, Tri(v.first, v.second, v.third)) }
        texts.forEach { (k, v) -> rememberText(k, Tri(v.first, v.second, v.third)) }
        attempted = true
    }

    internal fun resetForTest() {
        routeDest.clear()
        stopById.clear()
        textByTc.clear()
        attempted = false
    }

    fun localizeText(tc: String, sc: String = "", en: String = ""): String {
        if (tc.isBlank() && sc.isBlank() && en.isBlank()) return ""
        val hit = if (attempted) tc.takeIf { it.isNotBlank() }?.let { textByTc[it] } else null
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
    ): String {
        if (attempted) {
            val hit = routeDest[routeKey(co, route, dir, serviceType)]
                ?: routeDest[routeKey(co, route, dir, "")]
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
        if (attempted) {
            val id = stopId.trim()
            if (id.isNotBlank()) {
                val coKey = co.trim().uppercase()
                val hit = stopById["$coKey|$id"]
                    ?: stopById["KMB|$id"]
                    ?: stopById["CTB|$id"]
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
                localizeDest(fav.co, fav.route, fav.dir, fav.serviceType, fav.dest)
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

    private fun routeKey(co: String, route: String, dir: String, serviceType: String): String {
        val c = co.trim().uppercase()
        val r = route.trim().uppercase()
        val d = normalizeDir(dir)
        val s = serviceType.trim().ifBlank { "1" }
        return if (c == "CTB" || c == "NWFB") "$c|$r|$d" else "$c|$r|$d|$s"
    }

    private fun normalizeDir(dir: String): String = when (dir.trim().uppercase()) {
        "OUTBOUND", "O", "1" -> "O"
        "INBOUND", "I", "2" -> "I"
        else -> dir.trim().uppercase()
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

    private fun loadKmbRoutes() {
        val root = JSONObject(httpGet("https://data.etabus.gov.hk/v1/transport/kmb/route/"))
        val data = root.optJSONArray("data") ?: return
        for (i in 0 until data.length()) {
            val row = data.optJSONObject(i) ?: continue
            val route = row.optString("route").trim()
            if (route.isBlank()) continue
            val bound = normalizeDir(row.optString("bound"))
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

    private fun httpGet(url: String): String {
        val request = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/json")
            .header("User-Agent", "WusperETA/1.0 (BusLocale)")
            .build()
        http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("HTTP ${response.code} for $url")
            return text
        }
    }
}
