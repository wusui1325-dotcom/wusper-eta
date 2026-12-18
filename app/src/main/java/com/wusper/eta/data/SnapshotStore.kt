package com.wusper.eta.data

import android.content.Context
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import org.json.JSONArray
import org.json.JSONObject

object SnapshotStore {
    private const val BIN_FILE = "board.bin"
    private const val FILE = "board.json"
    private const val MAX_BYTES = 100_000
    /** Kept for docs/tests: boot UI never restores ETA values from disk. */
    internal const val FRESH_MS = 180_000L
    private const val BIN_MAGIC = 0x57535032 // "WSP2"
    private const val BIN_VERSION = 1

    fun clear(context: Context) {
        try {
            File(context.filesDir, BIN_FILE).delete()
            File(context.filesDir, FILE).delete()
            com.wusper.eta.boot.FastBoot.clearForLanguage(context)
            UiPrefs.setSnapshotLang(context, "")
        } catch (_: Exception) {
        }
    }

    fun hasCache(context: Context): Boolean {
        val savedLang = UiPrefs.snapshotLang(context)
        if (savedLang != null && savedLang != TransitLocale.currentLang) return false
        val bin = File(context.filesDir, BIN_FILE)
        if (bin.isFile && bin.length() in 16..MAX_BYTES) return true
        val json = File(context.filesDir, FILE)
        return json.isFile && json.length() in 32..MAX_BYTES
    }

    fun read(context: Context): Snapshot {
        val savedLang = UiPrefs.snapshotLang(context)
        if (savedLang != null && savedLang != TransitLocale.currentLang) {
            return centralBoard()
        }
        val bin = File(context.filesDir, BIN_FILE)
        if (bin.isFile && bin.length() in 16..MAX_BYTES) {
            readBinary(bin)?.let { return paint(it) }
        }
        val file = File(context.filesDir, FILE)
        if (file.isFile && file.length() in 32..MAX_BYTES) {
            parse(readText(file))?.let { return paint(it) }
        }
        return centralBoard()
    }

    fun write(context: Context, snapshot: Snapshot, savedRoutes: List<FavRoute> = emptyList()) {
        val dir = context.filesDir
        if (!dir.exists()) dir.mkdirs()
        val tmp = File(dir, "$BIN_FILE.tmp")
        try {
            writeBinary(tmp, snapshot)
            val dest = File(dir, BIN_FILE)
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
            UiPrefs.setSnapshotLang(context, TransitLocale.currentLang)
            val homeFrame = HomeFrameBuilder.build(snapshot, savedRoutes)
            com.wusper.eta.boot.HomeFrameCache.writeAtomic(context, homeFrame)
            com.wusper.eta.boot.FastBoot.homeFrame = homeFrame
            if (com.wusper.eta.boot.FastBoot.meta.lastTabOrd != snapshot.tab.ordinal) {
                com.wusper.eta.boot.FastBoot.updateMeta(context) { it.copy(lastTabOrd = snapshot.tab.ordinal) }
            }
        } catch (_: Exception) {
            tmp.delete()
        }
    }

    private fun readText(file: File): String = file.readText()

    /**
     * First paint must show the real board layout (stops/routes) with Loading ETAs,
     * never leftover arrival times from the previous session — even if the cache is fresh.
     */
    private fun paint(snapshot: Snapshot): Snapshot = snapshot.cleared()

    private fun writeBinary(file: File, snapshot: Snapshot) {
        val buf = ByteArrayOutputStream(4096)
        DataOutputStream(buf).use { out ->
            out.writeInt(BIN_MAGIC)
            out.writeByte(BIN_VERSION)
            out.writeLong(snapshot.at)
            out.writeByte(snapshot.tab.ordinal)
            out.writeDouble(snapshot.lat)
            out.writeDouble(snapshot.lng)
            out.writeInt(snapshot.radius)
            out.writeUTF(snapshot.openKey)

            val stops = snapshot.stops.take(10)
            out.writeShort(stops.size)
            for (s in stops) {
                out.writeUTF(s.key)
                out.writeUTF(s.co)
                out.writeUTF(s.id)
                out.writeUTF(s.name)
                out.writeInt(s.meters)
                out.writeDouble(s.lat)
                out.writeDouble(s.lng)
                val routes = s.routes.take(6)
                out.writeShort(routes.size)
                for (r in routes) {
                    out.writeUTF(r.co)
                    out.writeUTF(r.route)
                    out.writeUTF(r.dir)
                    out.writeUTF(r.serviceType)
                    out.writeUTF(r.dest)
                    out.writeUTF(r.stopId)
                    out.writeUTF(r.routeId)
                    out.writeUTF(r.region)
                    out.writeByte(r.state.ordinal)
                    val etas = r.etas.take(3)
                    out.writeByte(etas.size)
                    for (e in etas) {
                        out.writeInt(e.minutes ?: Int.MIN_VALUE)
                        out.writeBoolean(e.scheduled)
                    }
                }
            }

            val mtr = snapshot.mtr.take(4)
            out.writeShort(mtr.size)
            for (m in mtr) {
                out.writeUTF(m.sta)
                out.writeUTF(m.name)
                out.writeInt(m.meters)
                out.writeDouble(m.lat)
                out.writeDouble(m.lng)
                out.writeShort(m.lines.size)
                for (l in m.lines) {
                    out.writeUTF(l.code)
                    out.writeUTF(l.name)
                    val up = l.up.take(3)
                    out.writeByte(up.size)
                    for (t in up) {
                        out.writeInt(t.minutes ?: Int.MIN_VALUE)
                        out.writeUTF(t.dest)
                        out.writeBoolean(t.scheduled)
                        out.writeUTF(t.platform)
                    }
                    val down = l.down.take(3)
                    out.writeByte(down.size)
                    for (t in down) {
                        out.writeInt(t.minutes ?: Int.MIN_VALUE)
                        out.writeUTF(t.dest)
                        out.writeBoolean(t.scheduled)
                        out.writeUTF(t.platform)
                    }
                }
            }

            writeSavedList(out, snapshot.fav.take(12))
            writeSavedList(out, snapshot.recent.take(8))
            writePlace(out, snapshot.origin)
            writePlace(out, snapshot.dest)
            out.writeUTF(snapshot.planMode)
            val plan = snapshot.plan
            out.writeBoolean(plan != null)
            if (plan != null) {
                out.writeBoolean(plan.mock)
                out.writeInt(plan.minutes)
                out.writeInt(plan.minutesMax)
                out.writeInt(plan.walkMinutes)
                out.writeDouble(plan.fare ?: Double.NaN)
                out.writeInt(plan.meters)
                out.writeUTF(plan.poly)
                val steps = plan.steps.take(12)
                out.writeShort(steps.size)
                for (st in steps) {
                    out.writeUTF(st.mode)
                    out.writeUTF(st.title)
                    out.writeUTF(st.detail)
                    out.writeInt(st.minutes)
                }
                val rides = plan.rides.take(12)
                out.writeShort(rides.size)
                for (rd in rides) {
                    out.writeUTF(rd.kind)
                    out.writeUTF(rd.name)
                    out.writeUTF(rd.board)
                    out.writeUTF(rd.alight)
                    out.writeInt(rd.minutes)
                    out.writeInt(rd.minutesMax)
                    out.writeDouble(rd.fare ?: Double.NaN)
                }
            }
        }
        FileOutputStream(file).use { it.write(buf.toByteArray()) }
    }

    private fun readBinary(file: File): Snapshot? = try {
        val bytes = file.readBytes()
        DataInputStream(ByteArrayInputStream(bytes)).use { inp ->
            if (inp.readInt() != BIN_MAGIC) return null
            if (inp.readUnsignedByte() != BIN_VERSION) return null
            val at = inp.readLong()
            val tabIdx = inp.readUnsignedByte()
            val tab = Tab.entries.getOrElse(tabIdx) { Tab.Bus }
            val lat = inp.readDouble()
            val lng = inp.readDouble()
            val radius = inp.readInt().coerceIn(200, 1200)
            val openKey = inp.readUTF()

            val stopCount = inp.readUnsignedShort()
            val stops = ArrayList<Stop>(stopCount)
            repeat(stopCount) {
                val key = inp.readUTF()
                val co = inp.readUTF()
                val id = inp.readUTF()
                val name = inp.readUTF()
                val meters = inp.readInt()
                val sLat = inp.readDouble()
                val sLng = inp.readDouble()
                val routeCount = inp.readUnsignedShort()
                val routes = ArrayList<Route>(routeCount)
                repeat(routeCount) {
                    val rCo = inp.readUTF()
                    val code = inp.readUTF()
                    val dir = inp.readUTF()
                    val st = inp.readUTF()
                    val dest = inp.readUTF()
                    val stopId = inp.readUTF()
                    val routeId = inp.readUTF()
                    val region = inp.readUTF()
                    val stateOrd = inp.readUnsignedByte()
                    val state = EtaState.entries.getOrElse(stateOrd) { EtaState.Loading }
                    val etaCount = inp.readUnsignedByte()
                    val etas = ArrayList<EtaSlot>(etaCount)
                    repeat(etaCount) {
                        val m = inp.readInt()
                        val sch = inp.readBoolean()
                        etas.add(EtaSlot(if (m == Int.MIN_VALUE) null else m, sch))
                    }
                    routes.add(
                        Route(
                            co = rCo,
                            route = code,
                            dir = dir,
                            serviceType = st.ifBlank { "1" },
                            dest = dest,
                            stopId = stopId.ifBlank { id },
                            routeId = routeId,
                            region = region,
                            state = if (etas.isEmpty() && state == EtaState.Ready) EtaState.Loading else state,
                            etas = etas,
                        ),
                    )
                }
                stops.add(Stop(key, co, id, name, meters, sLat, sLng, routes))
            }

            val mtrCount = inp.readUnsignedShort()
            val mtr = ArrayList<MtrStop>(mtrCount)
            repeat(mtrCount) {
                val sta = inp.readUTF()
                val name = inp.readUTF()
                val meters = inp.readInt()
                val mLat = inp.readDouble()
                val mLng = inp.readDouble()
                val lineCount = inp.readUnsignedShort()
                val lines = ArrayList<MtrLine>(lineCount)
                repeat(lineCount) {
                    val code = inp.readUTF()
                    val lName = inp.readUTF()
                    val upCount = inp.readUnsignedByte()
                    val up = ArrayList<MtrTrain>(upCount)
                    repeat(upCount) {
                        val m = inp.readInt()
                        up.add(MtrTrain(if (m == Int.MIN_VALUE) null else m, inp.readUTF(), inp.readBoolean(), inp.readUTF()))
                    }
                    val downCount = inp.readUnsignedByte()
                    val down = ArrayList<MtrTrain>(downCount)
                    repeat(downCount) {
                        val m = inp.readInt()
                        down.add(MtrTrain(if (m == Int.MIN_VALUE) null else m, inp.readUTF(), inp.readBoolean(), inp.readUTF()))
                    }
                    lines.add(MtrLine(code, lName, up, down))
                }
                mtr.add(MtrStop(sta, name, meters, mLat, mLng, lines))
            }

            val fav = readSavedList(inp)
            val recent = readSavedList(inp)
            val origin = readPlace(inp)
            val dest = readPlace(inp)
            val planMode = inp.readUTF().ifBlank { "transit" }
            val plan = if (inp.readBoolean()) {
                val mock = inp.readBoolean()
                val mins = inp.readInt()
                val max = inp.readInt()
                val walk = inp.readInt()
                val fareRaw = inp.readDouble()
                val meters = inp.readInt()
                val poly = inp.readUTF()
                val stepCount = inp.readUnsignedShort()
                val steps = ArrayList<PlanStep>(stepCount)
                repeat(stepCount) {
                    steps.add(PlanStep(inp.readUTF(), inp.readUTF(), inp.readUTF(), inp.readInt()))
                }
                val rideCount = inp.readUnsignedShort()
                val rides = ArrayList<RideLeg>(rideCount)
                repeat(rideCount) {
                    val kind = inp.readUTF()
                    val name = inp.readUTF()
                    val board = inp.readUTF()
                    val alight = inp.readUTF()
                    val rMin = inp.readInt()
                    val rMax = inp.readInt()
                    val rFare = inp.readDouble()
                    rides.add(
                        RideLeg(
                            kind,
                            name,
                            board,
                            alight,
                            rMin,
                            rMax,
                            rFare.takeIf { !it.isNaN() && it > 0.0 },
                        ),
                    )
                }
                TripPlan(
                    mock,
                    mins,
                    meters,
                    steps,
                    poly,
                    max,
                    rides,
                    walk,
                    fareRaw.takeIf { !it.isNaN() && it > 0.0 },
                )
            } else {
                null
            }

            Snapshot(
                at = at,
                tab = tab,
                lat = lat,
                lng = lng,
                radius = radius,
                openKey = openKey,
                stops = stops,
                mtr = mtr,
                fav = fav,
                recent = recent,
                origin = origin,
                dest = dest,
                planMode = planMode,
                plan = plan,
            )
        }
    } catch (_: Exception) {
        null
    }

    private fun writeSavedList(out: DataOutputStream, list: List<SavedStop>) {
        out.writeShort(list.size)
        for (s in list) {
            out.writeUTF(s.key)
            out.writeUTF(s.co)
            out.writeUTF(s.id)
            out.writeUTF(s.name)
            out.writeDouble(s.lat)
            out.writeDouble(s.lng)
            out.writeUTF(s.label)
        }
    }

    private fun readSavedList(inp: DataInputStream): List<SavedStop> {
        val n = inp.readUnsignedShort()
        return List(n) {
            SavedStop(inp.readUTF(), inp.readUTF(), inp.readUTF(), inp.readUTF(), inp.readDouble(), inp.readDouble(), inp.readUTF())
        }
    }

    private fun writePlace(out: DataOutputStream, p: Place?) {
        out.writeBoolean(p != null)
        if (p != null) {
            out.writeUTF(p.name)
            out.writeDouble(p.lat)
            out.writeDouble(p.lng)
        }
    }

    private fun readPlace(inp: DataInputStream): Place? =
        if (inp.readBoolean()) Place(inp.readUTF(), inp.readDouble(), inp.readDouble()) else null

    fun parse(text: String): Snapshot? = try {
        val o = JSONObject(text)
        Snapshot(
            at = o.optLong("at", 0),
            tab = tabOf(o.s("tab")),
            lat = o.d("lat"),
            lng = o.d("lng"),
            radius = o.optInt("radius", 400).coerceIn(200, 1200),
            openKey = o.s("open"),
            stops = o.optJSONArray("stops").stops(),
            mtr = o.optJSONArray("mtr").mtr(),
            fav = o.optJSONArray("fav").saved(),
            recent = o.optJSONArray("recent").saved(),
            origin = o.optJSONObject("origin")?.place(),
            dest = o.optJSONObject("dest")?.place(),
            planMode = o.s("planMode").ifBlank { "transit" },
            plan = o.optJSONObject("plan")?.plan(),
        )
    } catch (_: Exception) {
        null
    }

    fun toJson(snapshot: Snapshot): JSONObject = JSONObject().apply {
        put("v", 1)
        put("at", snapshot.at)
        put("tab", snapshot.tab.name.lowercase())
        put("lat", snapshot.lat)
        put("lng", snapshot.lng)
        put("radius", snapshot.radius)
        put("open", snapshot.openKey)
        put("stops", JSONArray().apply { snapshot.stops.take(10).forEach { put(it.json()) } })
        put("mtr", JSONArray().apply { snapshot.mtr.take(4).forEach { put(it.json()) } })
        put("fav", JSONArray().apply { snapshot.fav.take(12).forEach { put(it.json()) } })
        put("recent", JSONArray().apply { snapshot.recent.take(8).forEach { put(it.json()) } })
        put("origin", snapshot.origin?.json() ?: JSONObject.NULL)
        put("dest", snapshot.dest?.json() ?: JSONObject.NULL)
        put("planMode", snapshot.planMode)
        put("plan", snapshot.plan?.json() ?: JSONObject.NULL)
    }
}

private fun tabOf(raw: String): Tab = when (raw.lowercase()) {
    "saved", "fav" -> Tab.Saved
    "mtr" -> Tab.Mtr
    "search" -> Tab.Search
    "plan", "nav" -> Tab.Nav
    else -> Tab.Bus
}

private fun JSONArray?.stops(): List<Stop> {
    val arr = this ?: return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val co = o.s("co")
            val id = o.s("id")
            if (co.isBlank() || id.isBlank()) continue
            val routes = o.optJSONArray("routes").routes(id)
            add(
                Stop(
                    key = o.s("key").ifBlank { "$co|$id" },
                    co = co,
                    id = id,
                    name = o.s("name").ifBlank { id },
                    meters = o.optInt("m", 0),
                    lat = o.d("lat"),
                    lng = o.d("lng"),
                    routes = routes,
                ),
            )
        }
    }
}

private fun JSONArray?.routes(parentStop: String): List<Route> {
    val arr = this ?: return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val code = o.s("r")
            if (code.isBlank()) continue
            val state = when (o.s("state")) {
                "ready" -> EtaState.Ready
                "failed" -> EtaState.Failed
                else -> if (o.isNull("etas") || !o.has("etas")) EtaState.Loading else EtaState.Ready
            }
            val etas = if (o.isNull("etas")) emptyList() else o.optJSONArray("etas").etas()
            add(
                Route(
                    co = o.s("co"),
                    route = code,
                    dir = o.s("dir"),
                    serviceType = o.s("st").ifBlank { "1" },
                    dest = o.s("dest"),
                    stopId = o.s("stopId").ifBlank { parentStop },
                    routeId = o.s("rid"),
                    region = o.s("region"),
                    state = if (etas.isEmpty() && state == EtaState.Ready) EtaState.Loading else state,
                    etas = etas,
                ),
            )
        }
    }
}

private fun JSONArray?.etas(): List<EtaSlot> {
    val arr = this ?: return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val minutes = if (!o.has("min") || o.isNull("min")) null else o.optInt("min")
            add(EtaSlot(minutes, o.optBoolean("sch", false)))
        }
    }
}

private fun JSONArray?.mtr(): List<MtrStop> {
    val arr = this ?: return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val sta = o.s("sta")
            if (sta.isBlank()) continue
            val codes = o.optJSONArray("lines").strings()
            val names = o.optJSONArray("lineNames").strings()
            val lines = if (o.has("boards")) {
                o.optJSONArray("boards").boards()
            } else {
                codes.mapIndexed { index, code ->
                    MtrLine(code, names.getOrElse(index) { code }, emptyList(), emptyList())
                }
            }
            add(
                MtrStop(
                    sta = sta,
                    name = o.s("name").ifBlank { sta },
                    meters = o.optInt("m", 0),
                    lat = o.d("lat"),
                    lng = o.d("lng"),
                    lines = lines,
                ),
            )
        }
    }
}

private fun JSONArray?.boards(): List<MtrLine> {
    val arr = this ?: return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            add(
                MtrLine(
                    code = o.s("code"),
                    name = o.s("name"),
                    up = o.optJSONArray("up").trains(),
                    down = o.optJSONArray("down").trains(),
                ),
            )
        }
    }
}

private fun JSONArray?.trains(): List<MtrTrain> {
    val arr = this ?: return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val minutes = if (!o.has("min") || o.isNull("min")) null else o.optInt("min")
            add(MtrTrain(minutes, o.s("dest"), o.optBoolean("sch", false), o.s("plat")))
        }
    }
}

private fun JSONArray?.saved(): List<SavedStop> {
    val arr = this ?: return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val key = o.s("key")
            if (key.isBlank()) continue
            add(
                SavedStop(
                    key = key,
                    co = o.s("co"),
                    id = o.s("id"),
                    name = o.s("name"),
                    lat = o.d("lat"),
                    lng = o.d("lng"),
                    label = o.s("label"),
                ),
            )
        }
    }
}

private fun JSONArray?.strings(): List<String> {
    val arr = this ?: return emptyList()
    return buildList {
        for (i in 0 until arr.length()) add(arr.optString(i))
    }
}

private fun JSONObject.place(): Place? {
    val name = s("name")
    if (name.isBlank()) return null
    return Place(name, d("lat"), d("lng"))
}

private fun JSONObject.plan(): TripPlan {
    val steps = optJSONArray("steps")
    val parsed = buildList {
        if (steps != null) {
            for (i in 0 until steps.length()) {
                val s = steps.optJSONObject(i) ?: continue
                add(PlanStep(s.s("mode"), s.s("title"), s.s("detail"), s.optInt("min", 0)))
            }
        }
    }
    val rides = buildList {
        val arr = optJSONArray("rides")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val r = arr.optJSONObject(i) ?: continue
                val min = r.optInt("min", 0)
                val quoted = if (r.has("fare") && !r.isNull("fare")) r.optDouble("fare", Double.NaN) else Double.NaN
                add(
                    RideLeg(
                        kind = r.s("kind"),
                        name = r.s("name"),
                        board = r.s("board"),
                        alight = r.s("alight"),
                        minutes = min,
                        minutesMax = r.optInt("max", min),
                        fare = quoted.takeIf { !it.isNaN() && it > 0.0 },
                    ),
                )
            }
        }
    }
    val minutes = optInt("min", 0)
    val quoted = if (has("fare") && !isNull("fare")) optDouble("fare", Double.NaN) else Double.NaN
    return TripPlan(
        optBoolean("mock", false),
        minutes,
        optInt("m", 0),
        parsed,
        s("poly"),
        optInt("max", minutes),
        rides,
        optInt("walk", 0),
        quoted.takeIf { !it.isNaN() && it > 0.0 },
    )
}

private fun Stop.json(): JSONObject = JSONObject().apply {
    put("key", key)
    put("co", co)
    put("id", id)
    put("name", name)
    put("m", meters)
    put("lat", lat)
    put("lng", lng)
    put("routes", JSONArray().apply { routes.take(6).forEach { put(it.json()) } })
}

private fun Route.json(): JSONObject = JSONObject().apply {
    put("co", co)
    put("r", route)
    put("dir", dir)
    put("st", serviceType)
    put("dest", dest)
    put("stopId", stopId)
    put("rid", routeId)
    put("region", region)
    put("state", state.name.lowercase())
    put(
        "etas",
        JSONArray().apply {
            etas.take(3).forEach { slot ->
                put(
                    JSONObject()
                        .put("min", slot.minutes ?: JSONObject.NULL)
                        .put("sch", slot.scheduled),
                )
            }
        },
    )
}

private fun MtrStop.json(): JSONObject = JSONObject().apply {
    put("sta", sta)
    put("name", name)
    put("m", meters)
    put("lat", lat)
    put("lng", lng)
    put("lines", JSONArray().apply { lines.forEach { put(it.code) } })
    put("lineNames", JSONArray().apply { lines.forEach { put(it.name) } })
    put("boards", JSONArray().apply { lines.forEach { put(it.json()) } })
}

private fun MtrLine.json(): JSONObject = JSONObject().apply {
    put("code", code)
    put("name", name)
    put("up", JSONArray().apply { up.take(3).forEach { put(it.json()) } })
    put("down", JSONArray().apply { down.take(3).forEach { put(it.json()) } })
}

private fun MtrTrain.json(): JSONObject = JSONObject()
    .put("min", minutes ?: JSONObject.NULL)
    .put("dest", dest)
    .put("sch", scheduled)
    .put("plat", platform)

private fun SavedStop.json(): JSONObject = JSONObject()
    .put("key", key)
    .put("co", co)
    .put("id", id)
    .put("name", name)
    .put("lat", lat)
    .put("lng", lng)
    .put("label", label)

private fun Place.json(): JSONObject = JSONObject().put("name", name).put("lat", lat).put("lng", lng)

private fun TripPlan.json(): JSONObject = JSONObject().apply {
    put("mock", mock)
    put("min", minutes)
    put("max", minutesMax)
    put("walk", walkMinutes)
    fare?.let { put("fare", it) }
    put("m", meters)
    put("poly", poly)
    put(
        "steps",
        JSONArray().apply {
            steps.take(12).forEach { step ->
                put(
                    JSONObject()
                        .put("mode", step.mode)
                        .put("title", step.title)
                        .put("detail", step.detail)
                        .put("min", step.minutes),
                )
            }
        },
    )
    put(
        "rides",
        JSONArray().apply {
            rides.take(12).forEach { ride ->
                put(
                    JSONObject()
                        .put("kind", ride.kind)
                        .put("name", ride.name)
                        .put("board", ride.board)
                        .put("alight", ride.alight)
                        .put("min", ride.minutes)
                        .put("max", ride.minutesMax)
                        .apply { ride.fare?.let { put("fare", it) } },
                )
            }
        },
    )
}

private fun JSONObject.s(key: String): String {
    if (!has(key) || isNull(key)) return ""
    return optString(key, "")
}

private fun JSONObject.d(key: String): Double {
    if (!has(key) || isNull(key)) return 0.0
    val n = optDouble(key, 0.0)
    return if (n.isNaN()) 0.0 else n
}
