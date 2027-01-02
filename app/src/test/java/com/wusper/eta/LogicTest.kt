package com.wusper.eta

import androidx.compose.ui.graphics.vector.VectorPath
import com.wusper.eta.ui.Glyphs
import com.wusper.eta.ui.capsuleDragPageOffset

import com.wusper.eta.data.BusLocale
import com.wusper.eta.data.UiPrefs
import com.wusper.eta.data.TransitLocale
import com.wusper.eta.data.AlongStop
import com.wusper.eta.data.Stop
import com.wusper.eta.data.resolveStopFares
import com.wusper.eta.data.detailStopKey
import com.wusper.eta.data.filterNearbyRoutes
import com.wusper.eta.data.busStopFavId
import com.wusper.eta.data.mtrStopFavId
import com.wusper.eta.data.DetailStop
import com.wusper.eta.data.BoundHit
import com.wusper.eta.data.EtaState
import com.wusper.eta.data.MtrTrain
import com.wusper.eta.data.Route
import com.wusper.eta.data.citybusOppositeDest
import com.wusper.eta.data.decodePolyline
import com.wusper.eta.data.haversineMeters
import com.wusper.eta.data.isScheduledRemark
import com.wusper.eta.data.dedupeRouteHits
import com.wusper.eta.data.matchesRouteQuery
import com.wusper.eta.data.mergeRouteMemory
import com.wusper.eta.data.routeSearchRank
import com.wusper.eta.data.matchesStopName
import com.wusper.eta.data.lrtMinutes
import com.wusper.eta.data.minutesUntil
import com.wusper.eta.data.atDestinationTerminus
import com.wusper.eta.data.boardingFare
import com.wusper.eta.data.fareBetween
import com.wusper.eta.data.railStopKey
import com.wusper.eta.data.rideFareKind
import com.wusper.eta.data.RideFareKind
import com.wusper.eta.data.tripFare
import com.wusper.eta.data.MetroLine
import com.wusper.eta.data.MetroNames
import com.wusper.eta.data.MetroNetwork
import com.wusper.eta.data.MetroStation
import com.wusper.eta.data.isRasterImage
import com.wusper.eta.data.metroBounds
import com.wusper.eta.data.metroCacheFresh
import com.wusper.eta.data.metroLabelUserSize
import com.wusper.eta.data.metroSvg
import com.wusper.eta.data.planMetro
import com.wusper.eta.data.uniformFit
import com.wusper.eta.data.METRO_CACHE_MS
import com.wusper.eta.data.mtrLineOrder
import com.wusper.eta.data.FavRoute
import com.wusper.eta.data.chooseSecondWidgetRoute
import com.wusper.eta.data.chooseWidgetRoute
import com.wusper.eta.data.exitLabel
import com.wusper.eta.data.minuteSpan
import com.wusper.eta.data.stationHits
import com.wusper.eta.data.vehicleKind
import com.wusper.eta.data.fallbackPlanTitle
import com.wusper.eta.data.inStopOrder
import com.wusper.eta.data.nearestStop
import com.wusper.eta.data.parseStopSeq
import com.wusper.eta.data.planCopy
import com.wusper.eta.data.usefulMtrSide
import com.wusper.eta.data.oppositeDir
import com.wusper.eta.data.otherBound
import com.wusper.eta.data.preferredMtrSide
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    private fun hit(dir: String, dest: String, meters: Int) = BoundHit(
        co = "KMB",
        route = "101",
        dir = dir,
        serviceType = "1",
        dest = dest,
        stopId = "s$meters",
        stopName = "站",
        routeId = "",
        region = "",
        meters = meters,
        lat = 0.0,
        lng = 0.0,
    )

    @Test
    fun minutesRoundToNearest() {
        val now = Instant.parse("2026-11-25T02:00:00Z")
        assertEquals(7, minutesUntil("2026-11-25T02:07:20Z", now))
        assertEquals(0, minutesUntil("2026-11-25T01:59:40Z", now))
        assertNull(minutesUntil("2026-11-25T01:50:00Z", now))
        assertNull(minutesUntil(null, now))
    }

    @Test
    fun scheduledRemarks() {
        assertTrue(isScheduledRemark("預定班次"))
        assertTrue(isScheduledRemark("未開出"))
        assertTrue(isScheduledRemark("Scheduled"))
        assertFalse(isScheduledRemark(""))
        assertFalse(isScheduledRemark("客滿"))
    }

    @Test
    fun haversineAbout111mPerThousandthDegree() {
        val d = haversineMeters(22.28, 114.15, 22.281, 114.15)
        assertTrue(d in 100.0..120.0)
    }

    @Test
    fun stopSearchUsesNamesOnly() {
        assertTrue(matchesStopName("中環", "中環街市", "CENTRAL MARKET"))
        assertTrue(matchesStopName("admiralty", "金鐘站", "Admiralty Station"))
        assertFalse(matchesStopName("001050", "歷山大廈", "Alexandra House"))
        assertFalse(matchesStopName("A5BF", "置地廣場", "LANDMARK"))
        assertFalse(matchesStopName("  ", "中環", "Central"))
    }

    @Test
    fun routeSearchMatchesCodeOrDest() {
        assertTrue(matchesRouteQuery("12A", "12A", "麥當勞道"))
        assertTrue(matchesRouteQuery("北角", "10", "北角碼頭"))
        assertFalse(matchesRouteQuery("001024", "12A", "麥當勞道"))
        assertEquals(0, routeSearchRank("24", "24", "旺角(循環線)"))
        assertEquals(1, routeSearchRank("24", "24X", "大埔"))
        assertTrue(routeSearchRank("24", "24", "旺角")!! < routeSearchRank("24", "240X", "葵興")!!)
        val routes = listOf(
            Route("KMB", "24", "O", "1", "旺角(循環線)", "", "", "", EtaState.Loading, emptyList()),
            Route("KMB", "24", "O", "2", "旺角(循環線)", "", "", "", EtaState.Loading, emptyList()),
            Route("KMB", "24", "I", "1", "啟業", "", "", "", EtaState.Loading, emptyList()),
        )
        val unique = dedupeRouteHits(routes)
        assertEquals(2, unique.size)
        assertEquals("啟業", unique[1].dest)
    }

    @Test
    fun citybus20xSurvivesTheLiveSearchShape() {
        val rows = listOf(
            Route("CTB", "20X", "", "1", "佐敦及尖沙咀", "", "", "", EtaState.Loading, emptyList()),
            Route("GMB", "20X", "2", "1", "大埔墟站專線小巴總站", "", "2001392", "NT", EtaState.Loading, emptyList()),
            Route("GMB", "20X", "1", "1", "大埔墟站專線小巴總站", "", "2005221", "NT", EtaState.Loading, emptyList()),
            Route("CTB", "720X", "", "1", "中環(林士街)", "", "", "", EtaState.Loading, emptyList()),
        )
        val ranked = rows.mapNotNull { route ->
            routeSearchRank("20X", route.route, route.dest)?.let { rank -> rank to route }
        }.sortedWith(compareBy({ it.first }, { it.second.route.length }, { it.second.route }))
        assertEquals(4, ranked.size)
        assertEquals(0, ranked[0].first)
        assertEquals("CTB", ranked[0].second.co)
        assertEquals("20X", ranked[0].second.route)
        assertEquals("佐敦及尖沙咀", ranked[0].second.dest)
        assertEquals("720X", ranked.last().second.route)
        val kept = mergeRouteMemory(emptyList(), rows)
        assertEquals(4, kept.size)
        val again = mergeRouteMemory(kept, listOf(rows[0]))
        assertEquals(4, again.size)
        assertEquals("CTB", again[0].co)
    }

    @Test
    fun oppositeBoundIsNearestOtherDirection() {
        val route = Route("KMB", "101", "O", "1", "堅尼地城", "A", "", "", EtaState.Loading, emptyList())
        val far = hit("I", "觀塘(裕民坊)", 220)
        val near = hit("I", "觀塘(裕民坊)", 80)
        val same = hit("O", "堅尼地城", 12)
        val picked = otherBound(listOf(far, same, near), route)
        assertEquals("觀塘(裕民坊)", picked?.dest)
        assertEquals(80, picked?.meters)
        assertEquals("O", oppositeDir("I"))
        assertEquals("2", oppositeDir("1"))
        assertEquals("堅尼地城", citybusOppositeDest("O", "跑馬地 (上)", "堅尼地城", "跑馬地 (上)"))
        assertEquals("down", preferredMtrSide(listOf(MtrTrain(6, "柴灣", false, "1")), listOf(MtrTrain(1, "堅尼地城", false, "2"))))
    }

    @Test
    fun destinationTerminusMatchesTheBoundName() {
        assertTrue(atDestinationTerminus("堅尼地城巴士總站", "堅尼地城"))
        assertTrue(atDestinationTerminus("中環(港澳碼頭)", "中環(港澳碼頭)"))
        assertFalse(atDestinationTerminus("置地廣場", "堅尼地城"))
        assertEquals("down", usefulMtrSide("ISL", "CHW", "up"))
        assertEquals("up", usefulMtrSide("ISL", "KET", "down"))
        assertEquals("up", usefulMtrSide("ISL", "CEN", "up"))
    }

    @Test
    fun eastRailRunsAdmiraltyToLoWu() {
        val order = mtrLineOrder("EAL")
        assertEquals("ADM", order.first())
        assertTrue(order.indexOf("ADM") < order.indexOf("TAW"))
        assertTrue(order.indexOf("TAW") < order.indexOf("LOW"))
        assertTrue(order.contains("LMC"))
    }

    @Test
    fun detailMapOpensOnTheNearestStop() {
        val far = DetailStop("far", "遠", 22.30, 114.20, 1)
        val near = DetailStop("near", "近", 22.2820, 114.1582, 4)
        val blank = DetailStop("none", "無", 0.0, 0.0, 2)
        val hit = nearestStop(listOf(far, blank, near), 22.2819, 114.1580)
        assertEquals("near", hit?.id)
        assertTrue(haversineMeters(22.2819, 114.1580, hit!!.lat, hit.lng) < haversineMeters(22.2819, 114.1580, far.lat, far.lng))
        val first = nearestStop(listOf(near, far), 0.0, 0.0)
        assertEquals("far", first?.id)
    }

    @Test
    fun metroPlanCountsOneTransfer() {
        val names = MetroNames("甲", "甲", "A")
        fun stop(name: String, x: Double) = MetroStation(name, names.copy(zh = name, hant = name, en = name), false, x, 0.0)
        val a = MetroLine("a", "1号线", MetroNames("1号线", "1號綫", "Line 1"), listOf(stop("S1", 0.0), stop("S2", 1.0), stop("S3", 2.0)), emptyList())
        val b = MetroLine("b", "2号线", MetroNames("2号线", "2號綫", "Line 2"), listOf(stop("S3", 2.0), stop("S4", 3.0)), emptyList())
        val ride = planMetro(MetroNetwork("1", "t", "測試", listOf(a, b)), "S1", "S4")
        assertEquals(1, ride?.transfers)
        assertEquals(listOf("a", "b"), ride?.segments?.map { it.lineId })
        assertNull(planMetro(MetroNetwork("1", "t", "測試", listOf(a)), "S1", "S9"))
        val svg = metroSvg(MetroNetwork("1", "t", "測試", listOf(a.copy(color = "#E94E1B"))), "zh-TW")
        assertTrue(svg.contains("<svg"))
        assertTrue(svg.contains("#E94E1B"))
        assertTrue(!svg.contains("stroke=\"#111111\""))
        assertTrue(metroCacheFresh(1_000L, 1_000L + METRO_CACHE_MS - 1))
        assertTrue(!metroCacheFresh(1_000L, 1_000L + METRO_CACHE_MS))
        val fit = uniformFit(1000f, 500f, 2000f, 1172f)
        assertEquals(2000f / 1172f, (2000f * fit) / (1172f * fit), 0.0001f)
        assertEquals(minOf(1000f / 2000f, 500f / 1172f), fit, 0.0001f)
        val tall = uniformFit(400f, 900f, 2000f, 1000f)
        assertEquals(0.2f, tall, 0.0001f)
        assertEquals(2f, (2000f * tall) / (1000f * tall), 0.0001f)
        assertTrue(isRasterImage(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0, 0, 0, 0, 0, 0, 0, 0)))
        assertTrue(!isRasterImage("{\"ok\":true}".toByteArray()))
        val bounds = metroBounds(MetroNetwork("1", "t", "測試", listOf(a.copy(color = "#E94E1B"), b)))
        assertTrue(bounds != null && bounds.width > 0f && bounds.height > 0f)
        val mapFit = uniformFit(360f, 640f, bounds!!.width, bounds.height)
        assertEquals(bounds.width / bounds.height, (bounds.width * mapFit) / (bounds.height * mapFit), 0.0001f)
        assertTrue(metroLabelUserSize(3000f, 1f) >= 12f)
        assertTrue(metroLabelUserSize(400f, 4f) >= 12f)
    }

    @Test
    fun tripFareNeedsEveryPaidLeg() {
        assertEquals(10.0, tripFare(listOf(4.9, 5.1))!!, 0.001)
        assertNull(tripFare(listOf(4.9, null)))
        assertNull(tripFare(emptyList()))
        assertNull(tripFare(listOf(0.0)))
        assertEquals("金鐘", railStopKey("金鐘站"))
        assertEquals("Admiralty", railStopKey("Admiralty Station"))
        assertEquals(4.9, fareBetween(mapOf("CEN|ADM" to 4.9), "CEN", "ADM")!!, 0.001)
        assertNull(fareBetween(mapOf("CEN|ADM" to 4.9), "CEN", "CEN"))
        assertEquals(RideFareKind.Light, rideFareKind("rail", "610"))
        assertEquals(RideFareKind.Heavy, rideFareKind("rail", "港島綫"))
        assertEquals(RideFareKind.Airport, rideFareKind("rail", "機場快線"))
        assertEquals(RideFareKind.Bus, rideFareKind("bus", "71K"))
    }

    @Test
    fun lightRailTimesStayOfficial() {
        assertEquals(9, lrtMinutes("9 分鐘"))
        assertEquals(11, lrtMinutes("11 mins"))
        assertEquals(0, lrtMinutes("即將抵達"))
        assertEquals(0, lrtMinutes("正在離開"))
        assertEquals(null, lrtMinutes("-"))
        assertEquals(null, lrtMinutes(""))
        assertEquals(false, matchesStopName("600", "元朗", "Yuen Long"))
        assertEquals(true, matchesStopName("元朗", "元朗", "Yuen Long"))
        assertEquals(true, matchesStopName("yuen", "元朗", "Yuen Long"))
    }

    @Test
    fun boardingFareOmitsMissingAndZero() {
        assertEquals("$6.7", boardingFare(6.7))
        assertEquals("$12", boardingFare(12.0))
        assertEquals("$4.25", boardingFare(4.25))
        assertEquals(null, boardingFare(null))
        assertEquals(null, boardingFare(0.0))
        assertEquals(null, boardingFare(-1.0))
    }

    @Test
    fun stopListFollowsNumericSequence() {
        val apiOrder = listOf("1", "10", "11", "12", "13", "14", "2", "3", "4", "5", "6", "7", "8", "9")
        val ordered = apiOrder
            .mapIndexed { index, raw -> parseStopSeq(raw, index + 1) to raw }
            .inStopOrder { it.first }
            .map { it.first }
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14), ordered)
    }

    @Test
    fun widgetDefaultsToFrequentFavorite() {
        val fav = FavRoute(id = "a", title = "71K", dest = "太和", stopName = "")
        val other = FavRoute(id = "b", title = "72", dest = "大埔", stopName = "")
        val picked = chooseWidgetRoute(
            favorites = listOf(fav, other),
            usage = listOf(fav to 1, other to 9),
            last = null,
            nearby = null,
        )
        assertEquals("72", picked?.title)
        val fresh = chooseWidgetRoute(listOf(fav, other), emptyList(), null, null)
        assertEquals("71K", fresh?.title)
        val overall = chooseWidgetRoute(emptyList(), listOf(other to 4), fav, null)
        assertEquals("72", overall?.title)
        val fallback = chooseWidgetRoute(emptyList(), emptyList(), null, fav)
        assertEquals("71K", fallback?.title)
        val second = chooseSecondWidgetRoute(listOf(fav, other), listOf(other to 9), null, null, fav.id)
        assertEquals("72", second?.title)
    }

    @Test
    fun stationSearchUsesNamesNotStopIds() {
        val stop = Stop(
            key = "CTB|001050",
            co = "CTB",
            id = "001050",
            name = "歷山大廈, 德輔道中",
            meters = 0,
            lat = 22.28,
            lng = 114.15,
            routes = emptyList(),
            nameEn = "Alexandra House",
        )
        assertTrue(stationHits("001050", listOf(stop), emptyList()) { null }.isEmpty())
        assertEquals("歷山大廈, 德輔道中", stationHits("Alexandra", listOf(stop), emptyList()) { null }.first().name)
        assertEquals("rail", vehicleKind("東鐵綫", "地下鐵 開往金鐘", "", ""))
        assertEquals("gmb", vehicleKind("20C", "", "", "GMB"))
        assertEquals("bus", vehicleKind("71K", "", "", "KMB"))
        assertEquals(45 to 60, minuteSpan(2700.0, 3600.0))
    }

    @Test
    fun planKeepsGoogleWordingAndExitLetters() {
        val spoken = planCopy(
            listOf("乘坐港鐵東鐵綫往羅湖方向", "在大埔墟站下車", "從出口 F 離開"),
            transit = true,
            route = "東鐵綫",
            towards = "F",
        )
        assertEquals("乘坐港鐵東鐵綫往羅湖方向", spoken.first)
        assertEquals("在大埔墟站下車\n從出口 F 離開", spoken.second)
        assertFalse(spoken.second.contains("往 F"))
        assertTrue(exitLabel("出口 F"))
        assertTrue(exitLabel("F"))
        assertFalse(exitLabel("羅湖"))
        assertEquals("東鐵綫 往 羅湖", fallbackPlanTitle(true, "東鐵綫", "羅湖"))
        assertEquals("東鐵綫", fallbackPlanTitle(true, "東鐵綫", "出口 F"))
    }

    @Test
    fun polylineDecodesGoogleSample() {
        val pts = decodePolyline("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(3, pts.size)
        assertEquals(38.5, pts[0].first, 0.01)
        assertEquals(-120.2, pts[0].second, 0.01)
        assertEquals(43.252, pts[2].first, 0.01)
    }

    @Test
    fun `resolveStopFares fills intermediate gaps and keys by seq and stopId`() {
        val stops = listOf(
            AlongStop("CTB", "S1", "中環", 22.28, 114.15, 1, 4.8),
            AlongStop("CTB", "S2", "歷山大廈", 22.28, 114.16, 2, null),
            AlongStop("CTB", "S3", "遮打花園", 22.28, 114.16, 3, null),
            AlongStop("CTB", "S1", "中環(回程)", 22.28, 114.15, 4, 3.6),
            AlongStop("CTB", "S5", "跑馬地(上)", 22.27, 114.18, 5, null),
        )
        val fares = resolveStopFares(stops, mapOf(4 to 3.6))
        assertEquals(4.8, fares[detailStopKey(1, "S1")]!!, 0.001)
        assertEquals(4.8, fares[detailStopKey(2, "S2")]!!, 0.001)
        assertEquals(4.8, fares[detailStopKey(3, "S3")]!!, 0.001)
        assertEquals(3.6, fares[detailStopKey(4, "S1")]!!, 0.001)
        assertNull(fares[detailStopKey(5, "S5")])
    }

    @Test
    fun `filterNearbyRoutes hides alighting terminus when origin boarding stop is nearby`() {
        val originRoute = Route("KMB", "101", "O", "1", "堅尼地城", "STOP_A", "", "", EtaState.Ready, emptyList())
        val terminusRoute = Route("KMB", "101", "I", "1", "觀塘(裕民坊)", "STOP_A", "", "", EtaState.Ready, emptyList())
        val stop = Stop("KMB|STOP_A", "KMB", "STOP_A", "觀塘(裕民坊)總站", 10, 22.31, 114.22, listOf(originRoute, terminusRoute))
        val filtered = filterNearbyRoutes(listOf(stop to originRoute, stop to terminusRoute))
        assertEquals(1, filtered.size)
        assertEquals("O", filtered.first().second.dir)
        assertEquals("堅尼地城", filtered.first().second.dest)
    }

    @Test
    fun `stop-level favorite ids distinguish different stops on same route`() {
        val a = busStopFavId("KMB", "101", "O", "1", "", "STOP_1")
        val b = busStopFavId("KMB", "101", "O", "1", "", "STOP_2")
        assertTrue(a != b)
        assertTrue(a.startsWith("stop|bus|"))
        val m = mtrStopFavId("KTL", "up", "KWT")
        assertEquals("stop|mtr|KTL|up|KWT", m)
    }

    @Test
    fun `glyphs vector icons contain non-empty path data`() {
        val sample = listOf(
            Glyphs.bus, Glyphs.saved, Glyphs.mtr, Glyphs.search, Glyphs.back,
            Glyphs.swap, Glyphs.refresh, Glyphs.map, Glyphs.settings, Glyphs.sparkle,
        )
        for (icon in sample) {
            assertTrue("Icon ${icon.name} has no nodes", icon.root.size > 0)
            for (i in 0 until icon.root.size) {
                val node = icon.root[i]
                if (node is VectorPath) {
                    assertTrue("Icon ${icon.name} path $i is empty", node.pathData.isNotEmpty())
                }
            }
        }
    }

    @Test
    fun capsuleDragOffset_staysOnPageBeforeHalfway() {
        val (page, offset) = capsuleDragPageOffset(2.4f, 4)
        assertEquals(2, page)
        assertEquals(0.4f, offset, 1e-5f)
    }

    @Test
    fun capsuleDragOffset_foldsPastHalfwayIntoNextPage() {
        val (page, offset) = capsuleDragPageOffset(2.6f, 4)
        assertEquals(3, page)
        assertEquals(-0.4f, offset, 1e-5f)
    }

    @Test
    fun capsuleDragOffset_clampsAtLastPage() {
        // Position is coerced into 0..lastIndex first, so 4.9 → 4.0 → page 4 offset 0.
        val (page, offset) = capsuleDragPageOffset(4.9f, 4)
        assertEquals(4, page)
        assertEquals(0f, offset, 1e-5f)
    }

    @Test
    fun capsuleDragOffset_lastPageHalfFromPrevious() {
        val (page, offset) = capsuleDragPageOffset(3.6f, 4)
        assertEquals(4, page)
        assertEquals(-0.4f, offset, 1e-5f)
    }

    @Test
    fun capsuleDragOffset_clampsAtFirstPage() {
        val (page, offset) = capsuleDragPageOffset(-0.2f, 4)
        assertEquals(0, page)
        assertEquals(0f, offset, 1e-5f)
    }


    @Test
    fun snapshotClearedStripsArrivalTimes() {
        val ready = Route(
            co = "KMB",
            route = "101",
            dir = "O",
            serviceType = "1",
            dest = "堅尼地城",
            stopId = "s1",
            routeId = "",
            region = "",
            state = EtaState.Ready,
            etas = listOf(com.wusper.eta.data.EtaSlot(3, false), com.wusper.eta.data.EtaSlot(12, false)),
        )
        val snap = com.wusper.eta.data.Snapshot(
            at = System.currentTimeMillis(),
            tab = com.wusper.eta.data.Tab.Bus,
            lat = 22.3,
            lng = 114.1,
            radius = 400,
            openKey = "KMB|s1",
            stops = listOf(
                Stop("KMB|s1", "KMB", "s1", "測試站", 10, 22.3, 114.1, listOf(ready)),
            ),
            mtr = listOf(
                com.wusper.eta.data.MtrStop(
                    "TST",
                    "尖沙咀",
                    20,
                    22.3,
                    114.1,
                    listOf(
                        com.wusper.eta.data.MtrLine(
                            "TWL",
                            "荃灣線",
                            listOf(MtrTrain(2, "中環", false, "1")),
                            listOf(MtrTrain(5, "荃灣", false, "2")),
                        ),
                    ),
                ),
            ),
            fav = emptyList(),
            recent = emptyList(),
            origin = null,
            dest = null,
            planMode = "transit",
            plan = null,
        )
        val clean = snap.cleared()
        assertEquals(0L, clean.at)
        assertEquals(1, clean.stops.size)
        assertEquals("測試站", clean.stops[0].name)
        assertEquals("101", clean.stops[0].routes[0].route)
        assertEquals(EtaState.Loading, clean.stops[0].routes[0].state)
        assertTrue(clean.stops[0].routes[0].etas.isEmpty())
        assertTrue(clean.mtr[0].lines[0].up.isEmpty())
        assertTrue(clean.mtr[0].lines[0].down.isEmpty())
    }

    @Test
    fun busLocaleResolvesEnglishFromCatalog() {
        BusLocale.resetForTest()
        BusLocale.seedForTest(
            routeKeys = mapOf(
                "KMB|101|O|1" to Triple("堅尼地城", "坚尼地城", "KENNEDY TOWN"),
            ),
            stops = mapOf(
                "KMB|STOP1" to Triple("置地廣場", "置地广场", "THE LANDMARK"),
            ),
            texts = mapOf(
                "德輔道中" to Triple("德輔道中", "德辅道中", "DES VOEUX ROAD CENTRAL"),
            ),
        )
        val prev = TransitLocale.currentLang
        try {
            TransitLocale.currentLang = UiPrefs.EN
            assertEquals("KENNEDY TOWN", BusLocale.localizeDest("KMB", "101", "O", "1", "堅尼地城"))
            assertEquals("THE LANDMARK", BusLocale.localizeStop("KMB", "STOP1", "置地廣場"))
            assertEquals("DES VOEUX ROAD CENTRAL", BusLocale.localizeText("德輔道中"))

            TransitLocale.currentLang = UiPrefs.HANS
            assertEquals("坚尼地城", BusLocale.localizeDest("KMB", "101", "O", "1", "堅尼地城"))
            assertEquals("置地广场", BusLocale.localizeStop("KMB", "STOP1", "置地廣場"))

            TransitLocale.currentLang = UiPrefs.HANT
            assertEquals("堅尼地城", BusLocale.localizeDest("KMB", "101", "O", "1", "堅尼地城"))
        } finally {
            TransitLocale.currentLang = prev
            BusLocale.resetForTest()
        }
    }

    @Test
    fun busLocaleRelocalizesFavoriteHeadsigns() {
        BusLocale.resetForTest()
        BusLocale.seedForTest(
            routeKeys = mapOf("KMB|101|O|1" to Triple("堅尼地城", "坚尼地城", "KENNEDY TOWN")),
            stops = mapOf("KMB|S1" to Triple("置地廣場", "置地广场", "THE LANDMARK")),
        )
        val fav = FavRoute(
            id = "stop|bus|KMB|101|O|1||S1",
            title = "101",
            dest = "堅尼地城",
            stopName = "置地廣場",
            co = "KMB",
            route = "101",
            dir = "O",
            serviceType = "1",
            stopId = "S1",
        )
        val prev = TransitLocale.currentLang
        try {
            TransitLocale.currentLang = UiPrefs.EN
            val en = BusLocale.localizeFav(fav)
            assertEquals("KENNEDY TOWN", en.dest)
            assertEquals("THE LANDMARK", en.stopName)
        } finally {
            TransitLocale.currentLang = prev
            BusLocale.resetForTest()
        }
    }


    @Test
    fun busLocaleResolvesCtbAndGmbNames() {
        BusLocale.resetForTest()
        BusLocale.seedForTest(
            routeKeys = mapOf(
                "CTB|12A|O" to Triple("麥當勞道", "麦当劳道", "MacDonnell Road"),
                "CTB|11|I" to Triple("中環碼頭", "中环码头", "Central (Ferry Piers)"),
                "GMB|2006474|1" to Triple("舊山頂道(循環線)", "旧山顶道(循环线)", "Old Peak Road (Circular)"),
                "GMB|2000997|1" to Triple("中環(交易廣場)", "中环(交易广场)", "Central (Exchange Square)"),
            ),
            stops = mapOf(
                "CTB|001024" to Triple("遮打大廈, 遮打道", "遮打大厦, 遮打道", "Chater House, Chater Road"),
                "GMB|20000296" to Triple("畢打街環球大廈外", "毕打街环球大厦外", "Pedder Street outside World Wide House"),
                "GMB|20000024" to Triple("畢打街, 近中環站 D1 出口", "毕打街, 近中环站 D1 出口", "Pedder Street, near Central Station Exit D1"),
            ),
        )
        val prev = TransitLocale.currentLang
        try {
            TransitLocale.currentLang = UiPrefs.EN
            assertEquals(
                "MacDonnell Road",
                BusLocale.localizeDest("CTB", "12A", "O", "1", "麥當勞道"),
            )
            assertEquals(
                "Central (Ferry Piers)",
                BusLocale.localizeDest("CTB", "11", "I", "1", "中環碼頭"),
            )
            assertEquals(
                "Chater House, Chater Road",
                BusLocale.localizeStop("CTB", "001024", "遮打大廈, 遮打道"),
            )
            assertEquals(
                "Old Peak Road (Circular)",
                BusLocale.localizeDest("GMB", "2", "1", "1", "舊山頂道(循環線)", routeId = "2006474"),
            )
            assertEquals(
                "Central (Exchange Square)",
                BusLocale.localizeDest("GMB", "22", "1", "1", "中環(交易廣場)", routeId = "2000997"),
            )
            assertEquals(
                "Pedder Street outside World Wide House",
                BusLocale.localizeStop("GMB", "20000296", "畢打街環球大廈外"),
            )

            TransitLocale.currentLang = UiPrefs.HANS
            assertEquals("麦当劳道", BusLocale.localizeDest("CTB", "12A", "O", "1", "麥當勞道"))
            assertEquals("旧山顶道(循环线)", BusLocale.localizeDest("GMB", "2", "1", "1", "舊山頂道(循環線)", routeId = "2006474"))
            assertEquals("遮打大厦, 遮打道", BusLocale.localizeStop("CTB", "001024", "遮打大廈, 遮打道"))
            assertEquals("毕打街环球大厦外", BusLocale.localizeStop("GMB", "20000296", "畢打街環球大廈外"))
        } finally {
            TransitLocale.currentLang = prev
            BusLocale.resetForTest()
        }
    }

    @Test
    fun busLocaleRelocalizesGmbFavoriteWithRouteId() {
        BusLocale.resetForTest()
        BusLocale.seedForTest(
            routeKeys = mapOf(
                "GMB|2002283|1" to Triple("寶雲道(循環線)", "宝云道(循环线)", "Bowen Road (Circular)"),
            ),
            stops = mapOf(
                "GMB|20000024" to Triple("畢打街, 近中環站 D1 出口", "毕打街, 近中环站 D1 出口", "Pedder Street, near Central Station Exit D1"),
            ),
        )
        val fav = FavRoute(
            id = "stop|bus|GMB|9|1|1|2002283|20000024",
            title = "9",
            dest = "寶雲道(循環線)",
            stopName = "畢打街, 近中環站 D1 出口",
            co = "GMB",
            route = "9",
            dir = "1",
            serviceType = "1",
            routeId = "2002283",
            region = "HKI",
            stopId = "20000024",
        )
        val prev = TransitLocale.currentLang
        try {
            TransitLocale.currentLang = UiPrefs.EN
            val en = BusLocale.localizeFav(fav)
            assertEquals("Bowen Road (Circular)", en.dest)
            assertEquals("Pedder Street, near Central Station Exit D1", en.stopName)
        } finally {
            TransitLocale.currentLang = prev
            BusLocale.resetForTest()
        }
    }

    @Test
    fun metroCitySearchSupportsScriptsPinyinInitialsAndFuzzy() {
        val cities = listOf(
            com.wusper.eta.data.MetroCity("8100", "xianggang", "香港", "香港", "Hong Kong", "xianggang", "xg"),
            com.wusper.eta.data.MetroCity("4401", "guangzhou", "廣州", "广州", "Guangzhou", "guangzhou", "gz"),
            com.wusper.eta.data.MetroCity("4403", "shenzhen", "深圳", "深圳", "Shenzhen", "shenzhen", "sz"),
            com.wusper.eta.data.MetroCity("1501", "huhehaote", "呼和浩特", "呼和浩特", "Hohhot", "huhehaote", "hhht"),
            com.wusper.eta.data.MetroCity("6501", "wulumuqi", "烏魯木齊", "乌鲁木齐", "Urumqi", "wulumuqi", "wlmq"),
            com.wusper.eta.data.MetroCity("1100", "beijing", "北京", "北京", "Beijing", "beijing", "bj"),
        )
        assertEquals("4401", com.wusper.eta.data.filterMetroCities(cities, "廣州").firstOrNull()?.id)
        assertEquals("4401", com.wusper.eta.data.filterMetroCities(cities, "广州").firstOrNull()?.id)
        assertEquals("8100", com.wusper.eta.data.filterMetroCities(cities, "Hong Kong").firstOrNull()?.id)
        assertEquals("1501", com.wusper.eta.data.filterMetroCities(cities, "hhht").firstOrNull()?.id)
        assertEquals("6501", com.wusper.eta.data.filterMetroCities(cities, "wlmq").firstOrNull()?.id)
        assertEquals("4401", com.wusper.eta.data.filterMetroCities(cities, "guangzhou").firstOrNull()?.id)
        // Subsequence fuzzy match
        assertEquals("4401", com.wusper.eta.data.filterMetroCities(cities, "gzh").firstOrNull()?.id)
        // Typo tolerance
        assertEquals("4403", com.wusper.eta.data.filterMetroCities(cities, "shenzen").firstOrNull()?.id)
        assertEquals("1100", com.wusper.eta.data.filterMetroCities(cities, "beijng").firstOrNull()?.id)
        // Empty query returns all
        assertEquals(cities.size, com.wusper.eta.data.filterMetroCities(cities, "   ").size)
    }

    @Test
    fun hkVectorLineAndSegmentSlicingResolveCleanly() {
        val names = MetroNames("東鐵線", "東鐵線", "East Rail Line")
        val s1 = MetroStation("A", MetroNames("A", "A", "A"), false, 0.0, 0.0)
        val s2 = MetroStation("B", MetroNames("B", "B", "B"), false, 10.0, 0.0)
        val s3 = MetroStation("C", MetroNames("C", "C", "C"), false, 10.0, 10.0)
        val line = MetroLine(
            id = "810000020810",
            name = "东铁线",
            names = names,
            stations = listOf(s1, s2, s3),
            path = listOf(0.0 to 0.0, 5.0 to 0.0, 10.0 to 0.0, 10.0 to 5.0, 10.0 to 10.0),
            color = "#53B7E8",
        )
        assertEquals("EAL", com.wusper.eta.data.resolveHkLineCode(line))
        assertEquals("isl", com.wusper.eta.data.resolveHkLineCode(line.copy(names = MetroNames("港岛线", "港島綫", "Island Line")))?.lowercase())
        val slice = com.wusper.eta.data.metroSegmentPoints(line, listOf("A", "B"))
        assertEquals(listOf(0.0 to 0.0, 5.0 to 0.0, 10.0 to 0.0), slice)
        val revSlice = com.wusper.eta.data.metroSegmentPoints(line, listOf("C", "B"))
        assertEquals(listOf(10.0 to 10.0, 10.0 to 5.0, 10.0 to 0.0), revSlice)
    }

    @Test
    fun placeMetroLabelsAvoidsCollisionsRespectsTracksAndClampsPriorityZero() {
        val tight = listOf(
            com.wusper.eta.data.MetroLabelRequest("s1", 100f, 100f, 5f, 48f, 16f, priority = 0),
            com.wusper.eta.data.MetroLabelRequest("s2", 108f, 100f, 5f, 48f, 16f, priority = 2),
            com.wusper.eta.data.MetroLabelRequest("s3", 104f, 104f, 5f, 48f, 16f, priority = 3),
            com.wusper.eta.data.MetroLabelRequest("s4", 104f, 102f, 5f, 48f, 16f, priority = 4),
            com.wusper.eta.data.MetroLabelRequest("s5", 104f, 98f, 5f, 48f, 16f, priority = 4),
            com.wusper.eta.data.MetroLabelRequest("s6", 102f, 102f, 5f, 48f, 16f, priority = 4),
        )
        val placed = com.wusper.eta.data.placeMetroLabels(
            requests = tight,
            safeLeft = 10f,
            safeTop = 10f,
            safeRight = 300f,
            safeBottom = 200f,
            gapPx = 4f,
            padX = 3f,
            padY = 2f,
            dotObstacles = tight.map { Triple(it.cx, it.cy, it.dotRadius) },
        )
        // Priority-0 must always survive
        assertTrue(placed.any { it.id == "s1" })
        // Every placed pair must be non-overlapping
        for (i in placed.indices) {
            for (j in i + 1 until placed.size) {
                assertFalse(
                    "Labels ${placed[i].id} and ${placed[j].id} overlap",
                    placed[i].box.intersects(placed[j].box, padX = 0f, padY = 0f),
                )
            }
        }

        // Horizontal track: label should prefer vertical (top/bottom) rather than riding the track horizontally
        val horiz = com.wusper.eta.data.placeMetroLabels(
            requests = listOf(
                com.wusper.eta.data.MetroLabelRequest(
                    id = "h",
                    cx = 150f,
                    cy = 100f,
                    dotRadius = 5f,
                    width = 40f,
                    height = 16f,
                    priority = 2,
                    trackDirs = listOf(1f to 0f, -1f to 0f),
                ),
            ),
            safeLeft = 0f,
            safeTop = 0f,
            safeRight = 300f,
            safeBottom = 200f,
            gapPx = 4f,
            padX = 3f,
            padY = 2f,
        ).single()
        val horizLabelCenterY = (horiz.box.top + horiz.box.bottom) / 2f
        assertTrue("Expected perpendicular placement above/below horizontal track, got cy=$horizLabelCenterY", kotlin.math.abs(horizLabelCenterY - 100f) > 8f)

        // Vertical track: label should prefer horizontal (left/right)
        val vert = com.wusper.eta.data.placeMetroLabels(
            requests = listOf(
                com.wusper.eta.data.MetroLabelRequest(
                    id = "v",
                    cx = 150f,
                    cy = 100f,
                    dotRadius = 5f,
                    width = 40f,
                    height = 16f,
                    priority = 2,
                    trackDirs = listOf(0f to 1f, 0f to -1f),
                ),
            ),
            safeLeft = 0f,
            safeTop = 0f,
            safeRight = 300f,
            safeBottom = 200f,
            gapPx = 4f,
            padX = 3f,
            padY = 2f,
        ).single()
        val vertLabelCenterX = (vert.box.left + vert.box.right) / 2f
        assertTrue("Expected perpendicular placement beside vertical track, got cx=$vertLabelCenterX", kotlin.math.abs(vertLabelCenterX - 150f) > 8f)

        // Priority-0 station near edge must clamp inside safe bounds instead of disappearing
        val clamped = com.wusper.eta.data.placeMetroLabels(
            requests = listOf(
                com.wusper.eta.data.MetroLabelRequest("edge", 295f, 195f, 6f, 60f, 18f, priority = 0),
            ),
            safeLeft = 10f,
            safeTop = 10f,
            safeRight = 300f,
            safeBottom = 200f,
            gapPx = 4f,
            padX = 3f,
            padY = 2f,
        ).single()
        assertTrue(clamped.box.left >= 10f && clamped.box.right <= 300f)
        assertTrue(clamped.box.top >= 10f && clamped.box.bottom <= 200f)
    }

    @Test
    fun mainlandTransitRegionAccuratelySeparatesHkSzAndGz() {
        // Shenzhen border ports and downtown must resolve to SZ
        assertEquals(com.wusper.eta.data.TransitRegion.SZ, com.wusper.eta.data.detectTransitRegion(22.4737, 113.9114)) // Shekou Port
        assertEquals(com.wusper.eta.data.TransitRegion.SZ, com.wusper.eta.data.detectTransitRegion(22.5164, 114.0696)) // Futian Port
        assertEquals(com.wusper.eta.data.TransitRegion.SZ, com.wusper.eta.data.detectTransitRegion(22.5313, 114.1173)) // Luohu Port
        assertEquals(com.wusper.eta.data.TransitRegion.SZ, com.wusper.eta.data.detectTransitRegion(22.5431, 114.0579)) // Civic Center

        // Hong Kong downtown and northern New Territories must stay HK
        assertEquals(com.wusper.eta.data.TransitRegion.HK, com.wusper.eta.data.detectTransitRegion(22.2819, 114.1580)) // Central
        assertEquals(com.wusper.eta.data.TransitRegion.HK, com.wusper.eta.data.detectTransitRegion(22.5015, 114.1277)) // Sheung Shui
        assertEquals(com.wusper.eta.data.TransitRegion.HK, com.wusper.eta.data.detectTransitRegion(22.4445, 114.0222)) // Yuen Long

        // Guangzhou urban core & Nansha must resolve to GZ
        assertEquals(com.wusper.eta.data.TransitRegion.GZ, com.wusper.eta.data.detectTransitRegion(23.1291, 113.2644)) // Yuexiu
        assertEquals(com.wusper.eta.data.TransitRegion.GZ, com.wusper.eta.data.detectTransitRegion(23.1065, 113.3245)) // Canton Tower
        assertEquals(com.wusper.eta.data.TransitRegion.GZ, com.wusper.eta.data.detectTransitRegion(22.8017, 113.5250)) // Nansha
    }

    @Test
    fun transitSpeechFormatsLocalizedAnnouncements() {
        val en = com.wusper.eta.data.TransitSpeech.formatEtaAnnouncement(
            routeLabel = "1A",
            stopName = "Central",
            dest = "Sau Mau Ping",
            minutes = listOf(0, 6),
            scheduled = false,
            langTag = UiPrefs.EN,
        )
        assertTrue(en.contains("Route 1A"))
        assertTrue(en.contains("arriving now"))
        assertTrue(en.contains("6 minutes"))

        val hant = com.wusper.eta.data.TransitSpeech.formatEtaAnnouncement(
            routeLabel = "204",
            stopName = "市民中心東",
            dest = "福田口岸",
            minutes = listOf(3, 10),
            scheduled = true,
            langTag = UiPrefs.HANT,
        )
        assertTrue(hant.contains("204號線"))
        assertTrue(hant.contains("預定班次"))
        assertTrue(hant.contains("3分鐘"))

        val hans = com.wusper.eta.data.TransitSpeech.formatEtaAnnouncement(
            routeLabel = "102",
            stopName = "财厅",
            dest = "文化公园",
            minutes = emptyList(),
            scheduled = false,
            langTag = UiPrefs.HANS,
        )
        assertTrue(hans.contains("102路"))
        assertTrue(hans.contains("暂无班次"))
    }

    @Test
    fun editorialPaperAndColorVisionModelsAndGlyphsExist() {
        assertEquals(com.wusper.eta.data.DesignStyle.EditorialPaper, com.wusper.eta.data.DesignStyle.fromKey("editorial_paper"))
        assertEquals(com.wusper.eta.data.ColorVisionMode.RedGreen, com.wusper.eta.data.ColorVisionMode.fromKey("red_green"))
        assertEquals(com.wusper.eta.data.ColorVisionMode.BlueYellow, com.wusper.eta.data.ColorVisionMode.fromKey("blue_yellow"))
        assertEquals(com.wusper.eta.data.ColorVisionMode.Standard, com.wusper.eta.data.ColorVisionMode.fromKey("unknown"))

        val newGlyphs = listOf(
            com.wusper.eta.ui.Glyphs.editorialPaper,
            com.wusper.eta.ui.Glyphs.voice,
            com.wusper.eta.ui.Glyphs.haptic,
            com.wusper.eta.ui.Glyphs.boldType,
            com.wusper.eta.ui.Glyphs.touchTarget,
            com.wusper.eta.ui.Glyphs.colorVision,
        )
        newGlyphs.forEach { vec ->
            assertTrue("Glyph vector must contain path nodes", vec.root.size > 0)
        }
    }

    @Test
    fun internationalMetroGeometrySimplifiesFilletedPathsAndBadges() {
        // 1. simplifyMetroPolyline strips duplicates, 180-degree backtracking spikes, and collinear noise
        val noisy = listOf(
            0.0 to 0.0,
            0.5 to 0.0,       // micro-duplicate
            40.0 to 0.0,      // collinear interior
            80.0 to 0.0,      // true 90-degree bend
            80.0 to 6.0,      // backtracking spike tip
            80.0 to 3.0,      // reversal
            80.0 to 80.0,     // endpoint
        )
        val clean = com.wusper.eta.data.simplifyMetroPolyline(noisy)
        assertEquals(0.0 to 0.0, clean.first())
        assertEquals(80.0 to 80.0, clean.last())
        assertTrue("Expected compact 3-vertex L-bend, got $clean", clean.size == 3)
        assertEquals(80.0 to 0.0, clean[1])

        // 2. buildFilletedSvgPath produces smooth M / L / Q tangent arcs at bends
        val svgD = com.wusper.eta.data.buildFilletedSvgPath(clean, filletRadius = 14.0)
        assertTrue("Expected M command in $svgD", svgD.startsWith("M0.0,0.0"))
        assertTrue("Expected quadratic fillet Q command in $svgD", " Q80.0,0.0 " in svgD)
        assertTrue("Expected endpoint L80.0,80.0 in $svgD", svgD.endsWith(" L80.0,80.0"))

        // 3. metroLineBadgeCode resolves international line codes across HK, SZ, GZ, and mainland lines
        fun dummyLine(name: String, en: String = name) = MetroLine(
            id = name,
            name = name,
            names = MetroNames(name, name, en),
            stations = emptyList(),
            path = emptyList(),
            color = "#0075C2",
        )
        assertEquals("ISL", com.wusper.eta.data.metroLineBadgeCode(dummyLine("港岛线", "Island Line"), UiPrefs.HANT))
        assertEquals("TWL", com.wusper.eta.data.metroLineBadgeCode(dummyLine("荃湾线", "Tsuen Wan Line"), UiPrefs.EN))
        assertEquals("1", com.wusper.eta.data.metroLineBadgeCode(dummyLine("1号线", "Line 1"), UiPrefs.HANT))
        assertEquals("2/8", com.wusper.eta.data.metroLineBadgeCode(dummyLine("2号线/8号线"), UiPrefs.HANT))
        assertEquals("APM", com.wusper.eta.data.metroLineBadgeCode(dummyLine("APM线"), UiPrefs.EN))
        assertEquals("GF", com.wusper.eta.data.metroLineBadgeCode(dummyLine("广佛线"), UiPrefs.HANT))
        assertEquals("F2", com.wusper.eta.data.metroLineBadgeCode(dummyLine("佛山2号线"), UiPrefs.HANT))
        assertEquals("YB1", com.wusper.eta.data.metroLineBadgeCode(dummyLine("云巴1号线"), UiPrefs.HANT))
        assertEquals("S1", com.wusper.eta.data.metroLineBadgeCode(dummyLine("S1线"), UiPrefs.HANT))
    }

    @Test
    fun interchangeCapsuleAndReservedLabelBoxesConformToStandards() {
        // Parallel tracks 16 units apart (like HK Mong Kok / Prince Edward) yield a capsule spanning both ribbons
        val parallel = listOf(
            "#E2231A" to listOf(914.0 to 100.0, 914.0 to 300.0),
            "#00A040" to listOf(930.0 to 100.0, 930.0 to 300.0),
        )
        val cap = com.wusper.eta.data.computeInterchangeCapsule(922.0, 200.0, parallel)
        assertNotNull("Expected parallel interchange capsule", cap)
        assertTrue("Expected capsule span ~16, got ${cap!!.span}", cap.span in 15.5f..16.5f)

        // Coincident crossing at same point returns null (uses concentric hub instead of capsule)
        val crossing = listOf(
            "#E2231A" to listOf(0.0 to 100.0, 200.0 to 100.0),
            "#00A040" to listOf(100.0 to 0.0, 100.0 to 200.0),
        )
        assertNull(com.wusper.eta.data.computeInterchangeCapsule(100.0, 100.0, crossing))

        // placeMetroLabels respects reservedBoxes (e.g. terminus badges)
        val reserved = listOf(com.wusper.eta.data.MetroLabelBox(105f, 90f, 165f, 110f))
        val placed = com.wusper.eta.data.placeMetroLabels(
            requests = listOf(
                com.wusper.eta.data.MetroLabelRequest("term", 100f, 100f, 5f, 44f, 16f, priority = 2),
            ),
            safeLeft = 0f,
            safeTop = 0f,
            safeRight = 300f,
            safeBottom = 200f,
            gapPx = 4f,
            padX = 3f,
            padY = 2f,
            reservedBoxes = reserved,
        ).single()
        assertFalse(
            "Station label must not intersect reserved terminus badge box",
            placed.box.intersects(reserved.first(), padX = 0f, padY = 0f),
        )

        // Upgraded metroSvg emits filleted paths, bridge casings, and Barlow Semi Condensed transit font stack
        val net = MetroNetwork(
            id = "8100",
            key = "xianggang",
            city = "香港",
            lines = listOf(
                MetroLine(
                    id = "isl",
                    name = "港岛线",
                    names = MetroNames("港岛线", "港島綫", "Island Line"),
                    stations = listOf(
                        MetroStation("中环", MetroNames("中环", "中環", "Central"), true, 0.0, 0.0),
                        MetroStation("金钟", MetroNames("金钟", "金鐘", "Admiralty"), true, 80.0, 0.0),
                        MetroStation("湾仔", MetroNames("湾仔", "灣仔", "Wan Chai"), false, 80.0, 80.0),
                    ),
                    path = listOf(0.0 to 0.0, 80.0 to 0.0, 80.0 to 80.0),
                    color = "#0075C2",
                ),
            ),
        )
        val svg = com.wusper.eta.data.metroSvg(net, UiPrefs.HANT)
        assertTrue(svg.contains("<path "))
        assertTrue(svg.contains("Q80.0,0.0"))
        assertTrue(svg.contains("stroke=\"#F8F7F4\""))
        assertTrue(svg.contains("Barlow Semi Condensed"))
    }

}
