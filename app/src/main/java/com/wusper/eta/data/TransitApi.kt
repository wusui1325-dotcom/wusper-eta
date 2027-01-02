package com.wusper.eta.data

import java.net.URLEncoder
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

class TransitApi {
    suspend fun nearby(lat: Double, lng: Double, radius: Int): NearbyPage = withContext(Dispatchers.IO) {
        val region = detectTransitRegion(lat, lng)
        if (region == TransitRegion.SZ || region == TransitRegion.GZ) {
            return@withContext MainlandBusClient.nearby(region, lat, lng)
        }
        BusLocale.ensureLoaded()
        val url = "$WUSPER/nearby-routes?lat=$lat&lng=$lng&radius_m=$radius&include_gmb=1"
        val rows = JSONObject(get(url)).optJSONArray("routes")
        BusLocale.warmNearbyRows(rows)
        NearbyPage(group(rows), boundsOf(rows))
    }

    suspend fun otherBound(route: Route, lat: Double, lng: Double): BoundHit? = withContext(Dispatchers.IO) {
        if (isMainlandBusCo(route.co)) {
            return@withContext MainlandBusClient.otherBound(route, lat, lng)
        }
        val dir = oppositeDir(route.dir) ?: return@withContext null
        val dest = try {
            when (route.co) {
                "KMB" -> kmbDest(route.route, dir, route.serviceType)
                "CTB", "NWFB" -> ctbDest(route)
                "GMB" -> gmbDest(route, dir)
                else -> ""
            }
        } catch (_: Exception) {
            ""
        }
        val probe = route.copy(dir = dir, dest = dest)
        val stops = try {
            routeStops(probe)
        } catch (_: Exception) {
            emptyList()
        }
        val stop = nearestAlong(stops, lat, lng)
        val name = dest.ifBlank { stop?.name.orEmpty() }
        if (stop == null || name.isBlank()) return@withContext null
        val meters = if (stop.lat != 0.0 && lat != 0.0) {
            haversineMeters(lat, lng, stop.lat, stop.lng).toInt()
        } else {
            0
        }
        BoundHit(
            co = route.co,
            route = route.route,
            dir = dir,
            serviceType = route.serviceType,
            dest = name,
            stopId = stop.id,
            stopName = stop.name,
            routeId = route.routeId,
            region = route.region,
            meters = meters,
            lat = stop.lat,
            lng = stop.lng,
        )
    }

    suspend fun search(q: String, lat: Double = 0.0, lng: Double = 0.0): SearchBundle = withContext(Dispatchers.IO) {
        val region = detectTransitRegion(lat, lng)
        if (region == TransitRegion.SZ || region == TransitRegion.GZ) {
            return@withContext MainlandBusClient.search(region, q)
        }
        val url = "$WUSPER/search?q=${enc(q)}&limit=60"
        val o = JSONObject(get(url, connectMs = 10_000, readMs = 20_000))
        SearchBundle(
            stops = (o.optJSONArray("stops") ?: JSONArray()).let { arr ->
                buildList {
                    for (i in 0 until arr.length()) {
                        val s = arr.optJSONObject(i) ?: continue
                        val co = s.str("co")
                        val id = s.str("stop_id")
                        val nameZh = s.str("name_tc")
                        val nameSc = s.str("name_sc")
                        val nameEn = s.str("name_en")
                        if (id.isBlank() || (nameZh.isBlank() && nameSc.isBlank() && nameEn.isBlank())) continue
                        add(
                            Stop(
                                key = "$co|$id",
                                co = co,
                                id = id,
                                name = TransitLocale.pick(nameZh, nameSc, nameEn).ifBlank { id },
                                meters = 0,
                                lat = s.dbl("lat"),
                                lng = s.dbl("lng"),
                                routes = emptyList(),
                                nameEn = if (TransitLocale.currentLang == UiPrefs.EN) nameZh else nameEn,
                            ),
                        )
                    }
                }
            },
            routes = (o.optJSONArray("routes") ?: JSONArray()).let { arr ->
                BusLocale.warmNearbyRows(arr)
                buildList {
                    for (i in 0 until arr.length()) {
                        val r = arr.optJSONObject(i) ?: continue
                        val code = r.str("route")
                        if (code.isBlank()) continue
                        add(
                            Route(
                                co = r.str("co"),
                                route = code,
                                dir = r.str("dir"),
                                serviceType = r.str("service_type").ifBlank { "1" },
                                dest = BusLocale.localizeDest(
                                    co = r.str("co"),
                                    route = code,
                                    dir = r.str("dir"),
                                    serviceType = r.str("service_type").ifBlank { "1" },
                                    fallbackTc = r.str("dest_tc").ifBlank { r.str("dest") },
                                    fallbackSc = r.str("dest_sc"),
                                    fallbackEn = r.str("dest_en"),
                                    routeId = r.str("route_id"),
                                ),
                                stopId = "",
                                routeId = r.str("route_id"),
                                region = r.str("region"),
                                state = EtaState.Loading,
                                etas = emptyList(),
                            ),
                        )
                    }
                }
            },
            mtr = (o.optJSONArray("mtr_stations") ?: JSONArray()).let { arr ->
                buildList {
                    for (i in 0 until arr.length()) {
                        val s = arr.optJSONObject(i) ?: continue
                        val sta = s.str("sta")
                        val nameZh = s.str("name_tc")
                        val nameSc = s.str("name_sc")
                        val nameEn = s.str("name_en")
                        if (sta.isBlank() || (nameZh.isBlank() && nameSc.isBlank() && nameEn.isBlank())) continue
                        val codes = s.optJSONArray("lines").textList()
                        val names = s.optJSONArray("line_names_tc").textList()
                        add(
                            MtrStop(
                                sta = sta,
                                name = TransitLocale.pick(nameZh, nameSc, nameEn).ifBlank { sta },
                                meters = 0,
                                lat = 0.0,
                                lng = 0.0,
                                lines = codes.mapIndexed { index, code ->
                                    MtrLine(
                                        code,
                                        TransitLocale.mtrLineName(code, names.getOrElse(index) { code }),
                                        emptyList(),
                                        emptyList(),
                                    )
                                },
                                nameEn = if (TransitLocale.currentLang == UiPrefs.EN) nameZh else nameEn,
                            ),
                        )
                    }
                }
            },
        )
    }

    suspend fun routesAt(lat: Double, lng: Double, stopId: String, co: String): Stop? =
        withContext(Dispatchers.IO) {
            if (isMainlandBusCo(co)) {
                return@withContext MainlandBusClient.routesAt(stopId, co)
            }
            val gmb = if (co == "GMB") "1" else "0"
            val url = "$WUSPER/routes-at?lat=$lat&lng=$lng&stop_id=${enc(stopId)}&co=${enc(co)}&include_gmb=$gmb"
            val o = JSONObject(get(url))
            val stop = o.optJSONObject("stop")
            val routeRows = o.optJSONArray("routes")
            BusLocale.warmNearbyRows(routeRows)
            val routes = parseRouteArray(routeRows, stopId)
            val nameTc = stop?.str("name_tc").orEmpty()
            val nameEn = stop?.str("name_en").orEmpty()
            Stop(
                key = "$co|$stopId",
                co = co,
                id = stopId,
                name = TransitLocale.pickJson(stop, "name", fallback = stopId),
                meters = 0,
                lat = stop?.dbl("lat") ?: lat,
                lng = stop?.dbl("lng") ?: lng,
                routes = routes,
                nameEn = if (TransitLocale.currentLang == UiPrefs.EN) nameTc else nameEn,
            )
        }

    suspend fun routeStops(route: Route): List<AlongStop> = withContext(Dispatchers.IO) {
        if (isMainlandBusCo(route.co)) {
            return@withContext MainlandBusClient.routeStops(route)
        }
        val url = buildString {
            append("$WUSPER/route-stops?co=${enc(route.co)}&route=${enc(route.route)}")
            append("&dir=${enc(route.dir)}&service_type=${enc(route.serviceType)}&limit=80")
            if (route.routeId.isNotBlank()) append("&route_id=${enc(route.routeId)}")
        }
        val arr = JSONObject(get(url)).optJSONArray("stops") ?: JSONArray()
        buildList {
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                val id = s.str("stop_id")
                if (id.isBlank()) continue
                add(
                    AlongStop(
                        co = s.str("co").ifBlank { route.co },
                        id = id,
                        name = TransitLocale.pickJson(s, "name", fallback = id),
                        lat = s.dbl("lat"),
                        lng = s.dbl("lng"),
                        seq = readSeq(s, i + 1),
                        price = readPrice(s),
                    ),
                )
            }
        }.inStopOrder { it.seq }
    }

    suspend fun fares(route: Route): Map<Int, Double> = withContext(Dispatchers.IO) {
        if (isMainlandBusCo(route.co)) return@withContext emptyMap()
        val url = buildString {
            append("$WUSPER/fares?co=${enc(route.co)}&route=${enc(route.route)}")
            append("&dir=${enc(route.dir)}&service_type=${enc(route.serviceType)}")
            if (route.routeId.isNotBlank()) append("&route_id=${enc(route.routeId)}")
        }
        try {
            val root = JSONObject(get(url))
            if (!root.optBoolean("ok")) return@withContext emptyMap()
            val arr = root.optJSONArray("fares") ?: return@withContext emptyMap()
            buildMap {
                for (i in 0 until arr.length()) {
                    val row = arr.optJSONObject(i) ?: continue
                    val seq = readSeq(row, 0)
                    val price = readPrice(row) ?: continue
                    if (seq > 0) put(seq, price)
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    data class LrtCall(
        val route: String,
        val dest: String,
        val minutes: Int?,
        val destTc: String = dest,
        val destEn: String = dest,
    )

    suspend fun lrt(stationId: String): List<LrtCall>? = withContext(Dispatchers.IO) {
        try {
            lrtCache.getOrFetch("${TransitLocale.currentLang}:$stationId") {
                val root = JSONObject(get("https://rt.data.gov.hk/v1/transport/mtr/lrt/getSchedule?station_id=${enc(stationId)}&with_special=1"))
                if (root.optInt("status", 0) != 1) error("LRT status != 1")
                if (root.optInt("end_service_status", 0) == 1) return@getOrFetch emptyList()
                val platforms = root.optJSONArray("platform_list") ?: return@getOrFetch emptyList()
                buildList {
                    for (p in 0 until platforms.length()) {
                        val platform = platforms.optJSONObject(p) ?: continue
                        val routes = platform.optJSONArray("route_list") ?: continue
                        for (i in 0 until routes.length()) {
                            val row = routes.optJSONObject(i) ?: continue
                            if (row.optInt("stop", 0) == 1) continue
                            if (row.optInt("end_service_status", 0) == 1) continue
                            val code = row.optString("route_no")
                            if (code.isBlank()) continue
                            val destTc = row.optString("dest_ch")
                            val destEn = row.optString("dest_en")
                            val dest = TransitLocale.pick(destTc, "", destEn)
                            val minutes = lrtMinutes(row.optString("time_ch")) ?: lrtMinutes(row.optString("time_en"))
                            add(LrtCall(code, dest, minutes, destTc = destTc, destEn = destEn))
                        }
                    }
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun live(route: Route): List<EtaSlot> = withContext(Dispatchers.IO) {
        when {
            isMainlandBusCo(route.co) -> MainlandBusClient.live(route)
            route.co == "KMB" -> kmb(route)
            route.co == "CTB" || route.co == "NWFB" -> ctb(route)
            route.co == "GMB" -> gmb(route)
            else -> listOf(EtaSlot(null, false))
        }
    }

    suspend fun mtrReady(line: String, sta: String, names: (String) -> String): Pair<List<MtrTrain>, List<MtrTrain>>? =
        withContext(Dispatchers.IO) {
            val url = "https://rt.data.gov.hk/v1/transport/mtr/getSchedule.php?line=${enc(line)}&sta=${enc(sta)}"
            val root = JSONObject(get(url))
            if (root.optInt("status", 0) != 1) return@withContext null
            val block = root.optJSONObject("data")?.optJSONObject("$line-$sta") ?: return@withContext null
            block.optJSONArray("UP").trains(names) to block.optJSONArray("DOWN").trains(names)
        }

    suspend fun mtr(line: String, sta: String, names: (String) -> String): Pair<List<MtrTrain>, List<MtrTrain>> =
        withContext(Dispatchers.IO) {
            val url = "https://rt.data.gov.hk/v1/transport/mtr/getSchedule.php?line=${enc(line)}&sta=${enc(sta)}"
            val root = JSONObject(get(url))
            if (root.optInt("status", 0) != 1) return@withContext emptyList<MtrTrain>() to emptyList()
            val block = root.optJSONObject("data")?.optJSONObject("$line-$sta")
                ?: return@withContext emptyList<MtrTrain>() to emptyList()
            block.optJSONArray("UP").trains(names) to block.optJSONArray("DOWN").trains(names)
        }

    private fun kmb(route: Route): List<EtaSlot> {
        val url = "https://data.etabus.gov.hk/v1/transport/kmb/eta/${enc(route.stopId)}/${enc(route.route)}/${enc(route.serviceType)}"
        val data = JSONObject(get(url)).optJSONArray("data") ?: JSONArray()
        return busSlots(data, route.dir)
    }

    private fun ctb(route: Route): List<EtaSlot> {
        val url = "https://rt.data.gov.hk/v2/transport/citybus/eta/CTB/${enc(route.stopId)}/${enc(route.route)}"
        val data = JSONObject(get(url)).optJSONArray("data") ?: JSONArray()
        return busSlots(data, route.dir)
    }

    private fun gmb(route: Route): List<EtaSlot> {
        if (route.routeId.isBlank()) return listOf(EtaSlot(null, false))
        val body = gmbStopCache.getOrFetch(route.stopId) {
            val url = "https://data.etagmb.gov.hk/eta/stop/${enc(route.stopId)}"
            get(url, gmb = true)
        }
        val data = JSONObject(body).optJSONArray("data") ?: JSONArray()
        val seq = route.dir.toIntOrNull()
        for (i in 0 until data.length()) {
            val row = data.optJSONObject(i) ?: continue
            if (row.optLong("route_id").toString() != route.routeId && row.str("route_id") != route.routeId) continue
            if (seq != null && row.optInt("route_seq", -1) != seq) continue
            if (!row.optBoolean("enabled", true)) return listOf(EtaSlot(null, false))
            val etas = row.optJSONArray("eta") ?: JSONArray()
            if (etas.length() == 0) return listOf(EtaSlot(null, false))
            return buildList {
                for (j in 0 until etas.length()) {
                    if (size >= 3) break
                    val e = etas.optJSONObject(j) ?: continue
                    val remark = e.str("remarks_tc")
                    val minutes = if (e.has("diff") && !e.isNull("diff")) e.optInt("diff") else minutesUntil(e.str("timestamp"))
                    if (minutes != null && minutes < 0) continue
                    add(EtaSlot(minutes, isScheduledRemark(remark)))
                }
                if (isEmpty()) add(EtaSlot(null, false))
            }
        }
        return listOf(EtaSlot(null, false))
    }

    private fun busSlots(data: JSONArray, dir: String): List<EtaSlot> {
        val rows = buildList {
            for (i in 0 until data.length()) {
                val row = data.optJSONObject(i) ?: continue
                val rowDir = row.str("dir")
                if (dir.isNotBlank() && rowDir.isNotBlank() && rowDir != dir) continue
                add(row)
            }
        }
        val slots = rows.mapNotNull { row ->
            val minutes = minutesUntil(row.str("eta")) ?: return@mapNotNull null
            EtaSlot(minutes, isScheduledRemark(row.str("rmk_tc")))
        }.take(3)
        if (slots.isNotEmpty()) return slots
        return listOf(EtaSlot(null, rows.any { isScheduledRemark(it.str("rmk_tc")) }))
    }

    private fun kmbDest(route: String, dir: String, serviceType: String): String {
        val word = if (dir == "I") "inbound" else "outbound"
        val url = "https://data.etabus.gov.hk/v1/transport/kmb/route/${enc(route)}/$word/${enc(serviceType.ifBlank { "1" })}"
        val data = JSONObject(get(url)).optJSONObject("data") ?: return ""
        return TransitLocale.pickJson(data, "dest")
    }

    private fun ctbDest(route: Route): String {
        val url = "https://rt.data.gov.hk/v2/transport/citybus/route/CTB/${enc(route.route)}"
        val data = JSONObject(get(url)).optJSONObject("data") ?: return ""
        return citybusOppositeDest(
            route.dir,
            route.dest,
            TransitLocale.pickJson(data, "orig"),
            TransitLocale.pickJson(data, "dest"),
        )
    }

    private fun gmbDest(route: Route, dir: String): String {
        val regions = if (route.region.isNotBlank()) listOf(route.region) else listOf("HKI", "KLN", "NT")
        val seq = dir.toIntOrNull() ?: return ""
        for (region in regions) {
            val body = try {
                get("https://data.etagmb.gov.hk/route/${enc(region)}/${enc(route.route)}", gmb = true)
            } catch (_: Exception) {
                continue
            }
            val rows = JSONObject(body).optJSONArray("data") ?: continue
            for (i in 0 until rows.length()) {
                val item = rows.optJSONObject(i) ?: continue
                val id = item.optLong("route_id").toString()
                if (route.routeId.isNotBlank() && id != route.routeId && item.str("route_id") != route.routeId) continue
                val directions = item.optJSONArray("directions") ?: continue
                for (j in 0 until directions.length()) {
                    val bound = directions.optJSONObject(j) ?: continue
                    if (bound.optInt("route_seq", -1) != seq) continue
                    val dest = TransitLocale.pickJson(bound, "dest")
                    if (dest.isNotBlank()) return dest
                }
            }
        }
        return ""
    }

    private fun boundsOf(rows: JSONArray?): List<BoundHit> {
        if (rows == null) return emptyList()
        val out = ArrayList<BoundHit>(rows.length())
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            val co = row.str("co")
            val id = row.str("stop_id")
            val code = row.str("route")
            val dir = row.str("dir")
            if (co.isBlank() || id.isBlank() || code.isBlank() || dir.isBlank()) continue
            val meters = if (row.has("distance_m") && !row.isNull("distance_m")) row.optDouble("distance_m").toInt() else 0
            out.add(
                BoundHit(
                    co = co,
                    route = code,
                    dir = dir,
                    serviceType = row.str("service_type").ifBlank { "1" },
                    dest = BusLocale.localizeDest(
                        co = co,
                        route = code,
                        dir = dir,
                        serviceType = row.str("service_type").ifBlank { "1" },
                        fallbackTc = row.str("dest_tc").ifBlank { row.str("dest") },
                        fallbackSc = row.str("dest_sc"),
                        fallbackEn = row.str("dest_en"),
                        routeId = row.str("route_id"),
                    ),
                    stopId = id,
                    stopName = BusLocale.localizeStop(
                        co = co,
                        stopId = id,
                        fallbackTc = row.str("stop_name_tc").ifBlank { row.str("stop_name") },
                        fallbackSc = row.str("stop_name_sc"),
                        fallbackEn = row.str("stop_name_en"),
                    ),
                    routeId = row.str("route_id"),
                    region = row.str("region"),
                    meters = meters,
                    lat = row.dbl("lat"),
                    lng = row.dbl("lng"),
                ),
            )
        }
        return out
    }

    private fun group(rows: JSONArray?): List<Stop> {
        if (rows == null) return emptyList()
        val order = LinkedHashMap<String, StopBuilder>()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            val co = row.str("co")
            val id = row.str("stop_id")
            val code = row.str("route")
            if (co.isBlank() || id.isBlank() || code.isBlank()) continue
            val key = "$co|$id"
            val meters = if (row.has("distance_m") && !row.isNull("distance_m")) row.optDouble("distance_m").toInt() else 0
            val stop = order.getOrPut(key) {
                StopBuilder(
                    key = key,
                    co = co,
                    id = id,
                    name = BusLocale.localizeStop(
                        co = co,
                        stopId = id,
                        fallbackTc = row.str("stop_name_tc").ifBlank { row.str("stop_name") },
                        fallbackSc = row.str("stop_name_sc"),
                        fallbackEn = row.str("stop_name_en"),
                    ),
                    meters = meters,
                    nameEn = row.str("stop_name_en").ifBlank { row.str("stop_name_tc") },
                )
            }
            val route = Route(
                co = co,
                route = code,
                dir = row.str("dir"),
                serviceType = row.str("service_type").ifBlank { "1" },
                dest = BusLocale.localizeDest(
                    co = co,
                    route = code,
                    dir = row.str("dir"),
                    serviceType = row.str("service_type").ifBlank { "1" },
                    fallbackTc = row.str("dest_tc").ifBlank { row.str("dest") },
                    fallbackSc = row.str("dest_sc"),
                    fallbackEn = row.str("dest_en"),
                    routeId = row.str("route_id"),
                ),
                stopId = id,
                routeId = row.str("route_id"),
                region = row.str("region"),
                state = EtaState.Loading,
                etas = emptyList(),
            )
            if (stop.routes.none { it.key == route.key }) stop.routes.add(route)
        }
        return order.values.map { builder ->
            Stop(
                key = builder.key,
                co = builder.co,
                id = builder.id,
                name = builder.name,
                meters = builder.meters,
                lat = 0.0,
                lng = 0.0,
                routes = builder.routes.sortedWith(compareBy({ routeRank(it.route) }, { it.route }, { it.serviceType })),
                nameEn = builder.nameEn,
            )
        }.sortedBy { it.meters }.take(16)
    }

    private fun parseRouteArray(rows: JSONArray?, fallbackStop: String): List<Route> {
        if (rows == null) return emptyList()
        val out = ArrayList<Route>()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            val code = row.str("route")
            val co = row.str("co")
            if (code.isBlank() || co.isBlank()) continue
            val stopId = row.str("stop_id").ifBlank { fallbackStop }
            val route = Route(
                co = co,
                route = code,
                dir = row.str("dir"),
                serviceType = row.str("service_type").ifBlank { "1" },
                dest = BusLocale.localizeDest(
                    co = co,
                    route = code,
                    dir = row.str("dir"),
                    serviceType = row.str("service_type").ifBlank { "1" },
                    fallbackTc = row.str("dest_tc").ifBlank { row.str("dest") },
                    fallbackSc = row.str("dest_sc"),
                    fallbackEn = row.str("dest_en"),
                    routeId = row.str("route_id"),
                ),
                stopId = stopId,
                routeId = row.str("route_id"),
                region = row.str("region"),
                state = EtaState.Loading,
                etas = emptyList(),
            )
            if (out.none { it.key == route.key }) out.add(route)
        }
        return out.sortedWith(compareBy({ routeRank(it.route) }, { it.route }))
    }


    data class RouteGeometry(
        val polyline: String,
        val points: List<Pair<Double, Double>>,
        val source: String,
        val mode: String,
    )

    /** Real route path for detail-page map, from eta-route-geometry Worker (Google cached 30d). */
    suspend fun routeGeometry(
        co: String,
        route: String,
        dir: String,
        serviceType: String,
        routeId: String,
        side: String,
        stops: List<AlongStop>,
    ): RouteGeometry? = withContext(Dispatchers.IO) {
        if (isMainlandBusCo(co) && routeId.isNotBlank()) {
            val pts = MainlandBusClient.routeGeometry(co, routeId)
            if (pts.size >= 2) {
                return@withContext RouteGeometry(polyline = "", points = pts, source = "chelaile", mode = "bus")
            }
        }
        if (stops.count { it.lat != 0.0 && it.lng != 0.0 } < 2) return@withContext null
        val payload = JSONObject()
            .put("co", co)
            .put("route", route)
            .put("dir", dir)
            .put("service_type", serviceType)
            .put("route_id", routeId)
            .put("side", side)
            .put(
                "stops",
                JSONArray().also { arr ->
                    stops.forEach { s ->
                        if (s.lat == 0.0 && s.lng == 0.0) return@forEach
                        arr.put(
                            JSONObject()
                                .put("lat", s.lat)
                                .put("lng", s.lng)
                                .put("seq", s.seq),
                        )
                    }
                },
            )
        val raw = try {
            post(ROUTE_GEO_URL, payload.toString(), connectMs = 8000, readMs = 45000)
        } catch (_: Exception) {
            return@withContext null
        }
        val o = try { JSONObject(raw) } catch (_: Exception) { return@withContext null }
        if (!o.optBoolean("ok", false)) return@withContext null
        val poly = o.optString("polyline")
        if (poly.isBlank()) return@withContext null
        val pts = buildList {
            val arr = o.optJSONArray("points")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val row = arr.optJSONArray(i) ?: continue
                    if (row.length() >= 2) add(row.optDouble(0) to row.optDouble(1))
                }
            }
            if (isEmpty()) addAll(decodePolyline(poly))
        }
        if (pts.size < 2) return@withContext null
        RouteGeometry(poly, pts, o.optString("source"), o.optString("mode"))
    }

    suspend fun computeRoute(origin: Place, dest: Place, mode: String): TripPlan? = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("origin", endpoint(origin))
            .put("destination", endpoint(dest))
            .put("mode", if (mode == "walk") "walk" else "transit")
        val text = try {
            post("$WUSPER/compute-routes", body.toString())
        } catch (_: Exception) {
            return@withContext null
        }
        val root = try {
            JSONObject(text)
        } catch (_: Exception) {
            return@withContext null
        }
        if (!root.optBoolean("ok")) return@withContext null
        val duration = root.optDouble("duration_s", 0.0)
        val span = minuteSpan(root.optDouble("duration_min_s", duration), root.optDouble("duration_max_s", duration))
        val meters = root.optInt("distance_m", root.optDouble("distance_m", 0.0).toInt())
        val rides = ArrayList<RideLeg>()
        var walkSeconds = 0.0
        val arr = root.optJSONArray("steps") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val step = arr.optJSONObject(i) ?: continue
            if (step.optString("type") == "transit") {
                val route = step.optString("route").trim()
                val instruction = step.optString("instruction")
                val name = route.ifBlank { instruction.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().trim() }
                val board = stopName(step, boardKeys)
                val alight = stopName(step, alightKeys)
                if (name.isBlank() && board.isBlank() && alight.isBlank()) continue
                val legSpan = minuteSpan(
                    step.optDouble("duration_min_s", step.optDouble("duration_s", 0.0)),
                    step.optDouble("duration_max_s", step.optDouble("duration_s", 0.0)),
                )
                rides.add(
                    RideLeg(
                        kind = vehicleKind(route, instruction, step.optString("vehicle").ifBlank { step.optString("vehicle_type") }, step.optString("co")),
                        name = name,
                        board = board,
                        alight = alight,
                        minutes = legSpan.first,
                        minutesMax = legSpan.second,
                        fare = quotedFare(step),
                    ),
                )
            } else {
                walkSeconds += step.optDouble("duration_s", 0.0)
            }
        }
        TripPlan(false, span.first, meters, emptyList(), "", span.second, rides, roundedMinutes(walkSeconds))
    }

    private val boardKeys = listOf(
        "board", "board_stop", "board_name", "boarding", "boarding_stop",
        "from", "from_stop", "departure_stop", "origin_stop",
    )

    private val alightKeys = listOf(
        "alight", "alight_stop", "alight_name", "alighting", "alighting_stop",
        "to", "to_stop", "arrival_stop", "destination_stop",
    )

    private fun stopName(step: JSONObject, keys: List<String>): String {
        fun from(obj: JSONObject): String {
            for (key in keys) {
                val value = namedStop(obj, key)
                if (value.isNotBlank() && !exitLabel(value)) return value
            }
            return ""
        }
        from(step).takeIf { it.isNotBlank() }?.let { return it }
        val nested = step.optJSONObject("transit") ?: step.optJSONObject("transit_details") ?: return ""
        return from(nested)
    }

    private fun namedStop(obj: JSONObject, key: String): String {
        if (!obj.has(key) || obj.isNull(key)) return ""
        return when (val raw = obj.opt(key)) {
            is String -> TransitLocale.script(raw.trim())
            is JSONObject -> TransitLocale.pickJson(raw, "name").ifBlank { TransitLocale.script(raw.optString("text")) }.trim()
            else -> ""
        }
    }

    private fun readSeq(row: JSONObject, fallback: Int): Int {
        if (!row.has("seq") || row.isNull("seq")) return fallback
        val raw = row.opt("seq")
        val text = when (raw) {
            is Number -> raw.toInt().toString()
            else -> raw?.toString().orEmpty()
        }
        return parseStopSeq(text, fallback)
    }

    private fun quotedFare(step: JSONObject): Double? {
        for (key in listOf("price", "fare", "adult_fare")) {
            if (!step.has(key) || step.isNull(key)) continue
            val value = when (val raw = step.opt(key)) {
                is Number -> raw.toDouble()
                is String -> raw.trim().toDoubleOrNull()
                is JSONObject -> {
                    val nested = if (raw.has("price")) raw.opt("price") else raw.opt("amount")
                    when (nested) {
                        is Number -> nested.toDouble()
                        is String -> nested.trim().toDoubleOrNull()
                        else -> null
                    }
                }
                else -> null
            }
            if (value != null && !value.isNaN() && value > 0.0) return value
        }
        return null
    }

    private fun readPrice(row: JSONObject): Double? {
        if (!row.has("price") || row.isNull("price")) return null
        val amount = when (val raw = row.opt("price")) {
            is Number -> raw.toDouble()
            is String -> raw.trim().toDoubleOrNull()
            else -> null
        } ?: return null
        if (amount.isNaN() || amount <= 0.0) return null
        return amount
    }

    private fun endpoint(place: Place): JSONObject {
        return if (place.lat != 0.0 || place.lng != 0.0) {
            JSONObject().put("lat", place.lat).put("lng", place.lng)
        } else {
            JSONObject().put("query", place.name)
        }
    }

    private fun post(url: String, json: String, connectMs: Int = 4000, readMs: Int = 8000): String {
        val client = clientFor(connectMs, readMs)
        val body = json.toRequestBody(JSON_MEDIA)
        val request = Request.Builder()
            .url(url)
            .post(body)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .header("Accept-Language", TransitLocale.acceptLanguageHeader())
            .header("User-Agent", USER_AGENT)
            .build()
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("HTTP ${response.code}")
            return text
        }
    }

    private fun get(url: String, gmb: Boolean = false, connectMs: Int = 2500, readMs: Int = 3500): String {
        val client = clientFor(connectMs, readMs)
        val builder = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/json")
            .header("Accept-Language", TransitLocale.acceptLanguageHeader())
            .header("User-Agent", USER_AGENT)
        if (gmb || url.contains("etagmb.gov.hk")) {
            builder.header("Referer", "https://www.etagmb.gov.hk/")
            builder.header("Origin", "https://www.etagmb.gov.hk")
        }
        client.newCall(builder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("HTTP ${response.code}")
            return text
        }
    }

    private class StopBuilder(
        val key: String,
        val co: String,
        val id: String,
        val name: String,
        val meters: Int,
        val nameEn: String = "",
        val routes: MutableList<Route> = mutableListOf(),
    )

    private class CoalescedCache<T>(
        private val ttlMs: Long,
        private val maxEntries: Int = 32,
    ) {
        private class Entry<T>(val value: T, val atMs: Long)

        private val entries = ConcurrentHashMap<String, Entry<T>>()
        private val inFlight = ConcurrentHashMap<String, CompletableFuture<T>>()

        fun getOrFetch(key: String, fetch: () -> T): T {
            val now = System.nanoTime() / 1_000_000L
            entries[key]?.let { cached ->
                if (now - cached.atMs <= ttlMs) return cached.value
            }
            val mine = CompletableFuture<T>()
            val existing = inFlight.putIfAbsent(key, mine)
            if (existing != null) {
                return try {
                    existing.get()
                } catch (e: java.util.concurrent.ExecutionException) {
                    throw (e.cause ?: e)
                }
            }
            return try {
                val value = fetch()
                val doneAt = System.nanoTime() / 1_000_000L
                if (entries.size >= maxEntries) {
                    entries.entries.removeIf { doneAt - it.value.atMs > ttlMs }
                    if (entries.size >= maxEntries) entries.clear()
                }
                entries[key] = Entry(value, doneAt)
                mine.complete(value)
                value
            } catch (t: Throwable) {
                mine.completeExceptionally(t)
                throw t
            } finally {
                inFlight.remove(key, mine)
            }
        }
    }

    companion object {
        private const val WUSPER = "https://wusper.com/api/eta"
        private const val ROUTE_GEO_URL = "https://eta.wusper.com/api/v1/maps/real/draw/routes/"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; WusperETA) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        // Shared client keeps HTTP/2 + generous keep-alive pool across concurrent ETA waves.
        private val httpClient: OkHttpClient = OkHttpClient.Builder()
            .connectionPool(ConnectionPool(16, 2, TimeUnit.MINUTES))
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
        private val fastClient: OkHttpClient = httpClient.newBuilder()
            .connectTimeout(2500, TimeUnit.MILLISECONDS)
            .readTimeout(3500, TimeUnit.MILLISECONDS)
            .build()
        private val searchClient: OkHttpClient = httpClient.newBuilder()
            .connectTimeout(10_000, TimeUnit.MILLISECONDS)
            .readTimeout(20_000, TimeUnit.MILLISECONDS)
            .build()
        private val geoClient: OkHttpClient = httpClient.newBuilder()
            .connectTimeout(8_000, TimeUnit.MILLISECONDS)
            .readTimeout(45_000, TimeUnit.MILLISECONDS)
            .build()

        private val lrtCache = CoalescedCache<List<LrtCall>>(ttlMs = 4_000L, maxEntries = 32)
        private val gmbStopCache = CoalescedCache<String>(ttlMs = 4_000L, maxEntries = 48)

        private fun clientFor(connectMs: Int, readMs: Int): OkHttpClient = when {
            connectMs == 2500 && readMs == 3500 -> fastClient
            connectMs == 4000 && readMs == 8000 -> httpClient
            connectMs == 10_000 && readMs == 20_000 -> searchClient
            connectMs == 8000 && readMs == 45_000 -> geoClient
            else -> httpClient.newBuilder()
                .connectTimeout(connectMs.toLong(), TimeUnit.MILLISECONDS)
                .readTimeout(readMs.toLong(), TimeUnit.MILLISECONDS)
                .build()
        }

        /** Pre-initializes OkHttp Dispatcher/SSL/ConnectionPool off the main thread during cold boot. */
        fun warmClient() {
            fastClient.connectionPool
        }
    }
}

private fun JSONArray?.trains(names: (String) -> String): List<MtrTrain> {
    val arr = this ?: return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            if (size >= 3) break
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("valid", "Y") == "N") continue
            val minutes = o.optString("ttnt").toIntOrNull()
            val dest = o.optString("dest")
            add(MtrTrain(minutes, names(dest), false, o.optString("plat")))
        }
    }
}

private fun JSONArray?.textList(): List<String> {
    val arr = this ?: return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            val s = arr.optString(i)
            if (s.isNotBlank()) add(s)
        }
    }
}

private fun JSONObject.str(key: String): String = if (!has(key) || isNull(key)) "" else optString(key, "")

private fun JSONObject.dbl(key: String): Double {
    if (!has(key) || isNull(key)) return 0.0
    val n = optDouble(key, 0.0)
    return if (n.isNaN()) 0.0 else n
}

private fun enc(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")
