package com.wusper.eta.data

import com.wusper.eta.boot.BootMeta
import com.wusper.eta.boot.HomeFrame
import com.wusper.eta.boot.HomeRow

/**
 * Builds the compact ~1.5 KB [HomeFrame] binary payload from the live [Snapshot] and [savedRoutes],
 * applying the exact same nearby-route filtering, deduplication, and distance sorting as the Compose UI
 * so Frame 0 matches Compose row-for-row with zero jump.
 */
object HomeFrameBuilder {
    fun build(snapshot: Snapshot, savedRoutes: List<FavRoute>): HomeFrame {
        val langCode = BootMeta.langCodeOf(TransitLocale.currentLang)
        val busRows = buildBusRows(snapshot.stops, snapshot.lat, snapshot.lng)
        val mtrRows = buildMtrRows(snapshot.mtr, snapshot.lat, snapshot.lng)
        val saved = savedRoutes.take(8).map { fav ->
            HomeRow(
                key = fav.id,
                route = fav.title,
                co = if (fav.line.isNotBlank()) "MTR" else fav.co,
                dest = fav.dest,
                stop = fav.stopName,
                meters = 0,
                lineCode = fav.line,
            )
        }
        val nearest = busRows.firstOrNull()?.stop.orEmpty()
        return HomeFrame(
            langCode = langCode,
            tabOrd = snapshot.tab.ordinal,
            totalBusRoutes = busRows.size,
            nearestStop = nearest,
            busRows = busRows.take(12),
            mtrRows = mtrRows.take(10),
            savedRows = saved,
        )
    }

    private fun buildBusRows(stops: List<Stop>, userLat: Double, userLng: Double): List<HomeRow> {
        val ranked = stops
            .filter { it.co != "MTR" && it.routes.isNotEmpty() }
            .map { stop ->
                val m = if (stop.lat != 0.0 && stop.lng != 0.0 && userLat != 0.0 && userLng != 0.0) {
                    haversineMeters(userLat, userLng, stop.lat, stop.lng).toInt()
                } else {
                    stop.meters
                }
                stop.copy(meters = m)
            }
            .sortedBy { it.meters }

        val rawPairs = ranked.flatMap { stop -> stop.routes.map { route -> stop to route } }
        val filteredPairs = filterNearbyRoutes(rawPairs)
        val deduped = dedupeDisplayedRoutes(filteredPairs)
        val seenKeys = HashSet<String>(deduped.size)
        val out = ArrayList<HomeRow>(deduped.size)
        for ((stop, route) in deduped) {
            if (!seenKeys.add(route.key)) continue
            out.add(
                HomeRow(
                    key = route.key,
                    route = route.route,
                    co = route.co,
                    dest = route.dest,
                    stop = stop.name,
                    meters = stop.meters,
                ),
            )
        }
        return out.sortedBy { it.meters }
    }

    private fun buildMtrRows(stations: List<MtrStop>, userLat: Double, userLng: Double): List<HomeRow> {
        val ranked = stations.sortedBy { s ->
            if (s.lat != 0.0 && s.lng != 0.0 && userLat != 0.0 && userLng != 0.0) {
                haversineMeters(userLat, userLng, s.lat, s.lng).toInt()
            } else {
                s.meters
            }
        }
        val out = ArrayList<HomeRow>()
        for (st in ranked) {
            val meters = if (st.lat != 0.0 && st.lng != 0.0 && userLat != 0.0 && userLng != 0.0) {
                haversineMeters(userLat, userLng, st.lat, st.lng).toInt()
            } else {
                st.meters
            }
            for (line in st.lines) {
                val pref = preferredMtrSide(line.up, line.down)
                val side = usefulMtrSide(line.code, st.sta, pref)
                val trains = if (side == "down") line.down else line.up
                out.add(
                    HomeRow(
                        key = "${st.sta}-${line.code}",
                        route = line.name,
                        co = "MTR",
                        dest = trains.firstOrNull()?.dest.orEmpty(),
                        stop = st.name,
                        meters = meters,
                        lineCode = line.code,
                    ),
                )
            }
        }
        return out
    }
}
