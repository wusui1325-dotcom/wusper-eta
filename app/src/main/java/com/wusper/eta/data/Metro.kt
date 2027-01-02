package com.wusper.eta.data

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONArray
import org.json.JSONObject

data class MetroCity(
    val id: String,
    val key: String,
    val name: String,
    val nameSc: String = "",
    val nameEn: String = "",
    val pinyin: String = "",
    val initials: String = "",
) {
    fun displayName(lang: String = TransitLocale.currentLang): String =
        TransitLocale.pick(name, nameSc, nameEn, lang)
}

data class MetroNames(val zh: String, val hant: String, val en: String) {
    fun pick(lang: String): String = when (lang) {
        UiPrefs.EN -> en.ifBlank { zh.ifBlank { hant } }
        UiPrefs.HANS -> zh.ifBlank { hant }
        else -> hant.ifBlank { zh }
    }.ifBlank { zh }
}

data class MetroStation(
    val name: String,
    val names: MetroNames,
    val transfer: Boolean,
    val x: Double?,
    val y: Double?,
)

data class MetroLine(
    val id: String,
    val name: String,
    val names: MetroNames,
    val stations: List<MetroStation>,
    val path: List<Pair<Double, Double>>,
    val color: String = "#5B7CFA",
)

data class MetroNetwork(
    val id: String,
    val key: String,
    val city: String,
    val lines: List<MetroLine>,
)

data class MetroSeg(
    val lineId: String,
    val lineName: String,
    val from: String,
    val to: String,
    val path: List<String>,
)

data class MetroRide(val transfers: Int, val stops: Int, val segments: List<MetroSeg>)

data class MetroCache(val savedAt: Long, val network: MetroNetwork)

const val METRO_CACHE_MS: Long = 30L * 24 * 60 * 60 * 1000

fun metroCacheFresh(savedAt: Long, now: Long): Boolean =
    savedAt > 0L && now >= savedAt && now - savedAt < METRO_CACHE_MS

data class MetroBounds(val minX: Float, val minY: Float, val width: Float, val height: Float)

/** Bounds of the tools/metro schematic, padded the same way as that page. */
fun metroBounds(network: MetroNetwork): MetroBounds? {
    var minX = Double.POSITIVE_INFINITY
    var minY = Double.POSITIVE_INFINITY
    var maxX = Double.NEGATIVE_INFINITY
    var maxY = Double.NEGATIVE_INFINITY
    fun consider(x: Double?, y: Double?) {
        if (x == null || y == null || x.isNaN() || y.isNaN()) return
        if (x < minX) minX = x
        if (y < minY) minY = y
        if (x > maxX) maxX = x
        if (y > maxY) maxY = y
    }
    for (line in network.lines) {
        for ((x, y) in line.path) consider(x, y)
        for (station in line.stations) consider(station.x, station.y)
    }
    if (minX == Double.POSITIVE_INFINITY) return null
    val pad = 40.0
    return MetroBounds(
        (minX - pad).toFloat(),
        (minY - pad).toFloat(),
        ((maxX - minX) + pad * 2).toFloat(),
        ((maxY - minY) + pad * 2).toFloat(),
    )
}

/** Label size in schematic units. Same clamp as tools/metro: never zero, never dropped. */
fun metroLabelUserSize(worldWidth: Float, scale: Float): Float {
    val zoomLevel = worldWidth / scale.coerceAtLeast(0.05f)
    return (2000f / zoomLevel.coerceAtLeast(120f)).coerceIn(12f, 20f)
}

fun planMetro(network: MetroNetwork, fromName: String, toName: String): MetroRide? {
    if (fromName.isBlank() || fromName == toName) return null
    val lines = network.lines
    val lineById = lines.associateBy { it.id }
    val linesAt = HashMap<String, ArrayList<Pair<String, Int>>>()
    for (line in lines) {
        line.stations.forEachIndexed { index, station ->
            linesAt.getOrPut(station.name) { ArrayList() }.add(line.id to index)
        }
    }
    val starts = linesAt[fromName] ?: return null
    if (toName !in linesAt) return null
    data class Cost(val transfers: Int, val stops: Int)
    data class Step(val prevKey: String?, val via: String, val fromSt: String, val toSt: String, val lineId: String)
    fun keyOf(station: String, lineId: String) = "$station\u0000$lineId"
    val best = HashMap<String, Cost>()
    val prev = HashMap<String, Step>()
    val heap = ArrayList<Quad>()
    fun push(transfers: Int, stops: Int, station: String, lineId: String, meta: Step?) {
        val key = keyOf(station, lineId)
        val current = best[key]
        if (current != null && (current.transfers < transfers || (current.transfers == transfers && current.stops <= stops))) return
        best[key] = Cost(transfers, stops)
        if (meta != null) prev[key] = meta
        heap.add(Quad(transfers, stops, station, lineId))
    }
    for ((lineId, _) in starts) push(0, 0, fromName, lineId, null)
    var goalKey: String? = null
    var goal: Cost? = null
    while (heap.isNotEmpty()) {
        var bestIndex = 0
        for (i in 1 until heap.size) {
            val a = heap[i]
            val b = heap[bestIndex]
            if (a.transfers < b.transfers || (a.transfers == b.transfers && a.stops < b.stops)) bestIndex = i
        }
        val node = heap.removeAt(bestIndex)
        val key = keyOf(node.station, node.lineId)
        val current = best[key] ?: continue
        if (current.transfers != node.transfers || current.stops != node.stops) continue
        if (node.station == toName) {
            goalKey = key
            goal = current
            break
        }
        val line = lineById[node.lineId] ?: continue
        val indexes = linesAt[node.station].orEmpty().filter { it.first == node.lineId }
        for ((_, index) in indexes) {
            for (dir in intArrayOf(-1, 1)) {
                val next = index + dir
                if (next !in line.stations.indices) continue
                val nextName = line.stations[next].name
                push(
                    node.transfers,
                    node.stops + 1,
                    nextName,
                    node.lineId,
                    Step(key, "ride", node.station, nextName, node.lineId),
                )
            }
        }
        for ((other, _) in linesAt[node.station].orEmpty()) {
            if (other == node.lineId) continue
            push(node.transfers + 1, node.stops, node.station, other, Step(key, "xfer", node.station, node.station, other))
        }
    }
    val found = goal ?: return null
    val goalAt = goalKey ?: return null
    val steps = ArrayList<Step>()
    var cursor: String? = goalAt
    while (cursor != null && prev.containsKey(cursor)) {
        val step = prev.getValue(cursor)
        steps.add(step)
        cursor = step.prevKey
    }
    steps.reverse()
    val segments = ArrayList<MetroSeg>()
    var current: MetroSeg? = null
    for (step in steps) {
        if (step.via == "xfer") {
            current?.let { segments.add(it) }
            current = null
            continue
        }
        val riding = current
        if (riding == null || riding.lineId != step.lineId) {
            riding?.let { segments.add(it) }
            val line = lineById[step.lineId] ?: continue
            current = MetroSeg(step.lineId, line.names.pick(TransitLocale.currentLang).ifBlank { line.name }, step.fromSt, step.toSt, listOf(step.fromSt, step.toSt))
        } else {
            current = riding.copy(to = step.toSt, path = riding.path + step.toSt)
        }
    }
    current?.let { segments.add(it) }
    if (segments.isEmpty()) return null
    return MetroRide(found.transfers, found.stops, segments)
}

private data class Quad(val transfers: Int, val stops: Int, val station: String, val lineId: String)

/**
 * Cleans raw schematic polylines (e.g. Amap SVG vertices) for international transit map rendering:
 * removes duplicate/micro-jitter vertices, eliminates 180-degree backtracking spikes, and collapses
 * redundant collinear points while preserving endpoints and every genuine schematic bend.
 */
fun simplifyMetroPolyline(
    raw: List<Pair<Double, Double>>,
    minDist: Double = 2.4,
    colinearEps: Double = 0.75,
): List<Pair<Double, Double>> {
    if (raw.size <= 2) return raw
    // Pass 1: distance deduplication preserving endpoints
    val dedup = ArrayList<Pair<Double, Double>>(raw.size)
    dedup.add(raw.first())
    for (i in 1 until raw.lastIndex) {
        val prev = dedup.last()
        val curr = raw[i]
        if (kotlin.math.hypot(curr.first - prev.first, curr.second - prev.second) >= minDist) {
            dedup.add(curr)
        }
    }
    val tail = raw.last()
    if (dedup.size == 1 || kotlin.math.hypot(tail.first - dedup.last().first, tail.second - dedup.last().second) >= 0.5) {
        dedup.add(tail)
    } else {
        dedup[dedup.lastIndex] = tail
    }
    if (dedup.size <= 2) return dedup

    // Pass 2: remove sharp micro backtracking zigzags (e.g. [734,1073] -> [734,1071] -> [734,1070])
    val unspiked = ArrayList<Pair<Double, Double>>(dedup.size)
    unspiked.add(dedup.first())
    for (i in 1 until dedup.lastIndex) {
        val a = unspiked.last()
        val b = dedup[i]
        val c = dedup[i + 1]
        val v1x = b.first - a.first
        val v1y = b.second - a.second
        val v2x = c.first - b.first
        val v2y = c.second - b.second
        val l1 = kotlin.math.hypot(v1x, v1y)
        val l2 = kotlin.math.hypot(v2x, v2y)
        if (l1 < 0.001 || l2 < 0.001) continue
        val dot = (v1x * v2x + v1y * v2y) / (l1 * l2)
        if (dot < -0.80 && (l1 < 18.0 || l2 < 18.0)) {
            continue
        }
        unspiked.add(b)
    }
    unspiked.add(dedup.last())
    if (unspiked.size <= 2) return unspiked

    // Pass 3: collapse near-collinear interior vertices
    val out = ArrayList<Pair<Double, Double>>(unspiked.size)
    out.add(unspiked.first())
    for (i in 1 until unspiked.lastIndex) {
        val a = out.last()
        val b = unspiked[i]
        val c = unspiked[i + 1]
        val acx = c.first - a.first
        val acy = c.second - a.second
        val acLen = kotlin.math.hypot(acx, acy)
        if (acLen < 0.001) continue
        val perpDist = kotlin.math.abs((b.first - a.first) * acy - (b.second - a.second) * acx) / acLen
        val v1x = b.first - a.first
        val v1y = b.second - a.second
        val v2x = c.first - b.first
        val v2y = c.second - b.second
        val l1 = kotlin.math.hypot(v1x, v1y)
        val l2 = kotlin.math.hypot(v2x, v2y)
        val dot = if (l1 > 0.001 && l2 > 0.001) (v1x * v2x + v1y * v2y) / (l1 * l2) else 1.0
        if (perpDist <= colinearEps && dot > 0.992) {
            continue
        }
        out.add(b)
    }
    out.add(unspiked.last())
    return out
}

/**
 * Generates an SVG path `d` string with uniform geometric tangent fillets at every bend,
 * matching Harry Beck / Hong Kong MTR / London Underground schematic curve conventions.
 */
fun buildFilletedSvgPath(pts: List<Pair<Double, Double>>, filletRadius: Double = 14.0): String {
    if (pts.size < 2) return ""
    fun fmt(v: Double): String = String.format(java.util.Locale.US, "%.1f", v)
    return buildString {
        append("M").append(fmt(pts[0].first)).append(',').append(fmt(pts[0].second))
        for (i in 1 until pts.lastIndex) {
            val prev = pts[i - 1]
            val curr = pts[i]
            val next = pts[i + 1]
            val v1x = prev.first - curr.first
            val v1y = prev.second - curr.second
            val v2x = next.first - curr.first
            val v2y = next.second - curr.second
            val l1 = kotlin.math.hypot(v1x, v1y)
            val l2 = kotlin.math.hypot(v2x, v2y)
            if (l1 > 1.0 && l2 > 1.0) {
                val dot = (v1x * v2x + v1y * v2y) / (l1 * l2)
                if (dot > -0.995 && dot < 0.985) {
                    val r = minOf(filletRadius, l1 * 0.42, l2 * 0.42)
                    val inX = curr.first + (v1x / l1) * r
                    val inY = curr.second + (v1y / l1) * r
                    val outX = curr.first + (v2x / l2) * r
                    val outY = curr.second + (v2y / l2) * r
                    append(" L").append(fmt(inX)).append(',').append(fmt(inY))
                    append(" Q").append(fmt(curr.first)).append(',').append(fmt(curr.second))
                    append(' ').append(fmt(outX)).append(',').append(fmt(outY))
                    continue
                }
            }
            append(" L").append(fmt(curr.first)).append(',').append(fmt(curr.second))
        }
        val last = pts.last()
        append(" L").append(fmt(last.first)).append(',').append(fmt(last.second))
    }
}

/**
 * Extracts a concise international transit line code for terminus badges & legends
 * (e.g. "ISL", "TWL", "1", "2/8", "11", "APM", "GF", "S1", "F2").
 */
fun metroLineBadgeCode(line: MetroLine, lang: String): String {
    resolveHkLineCode(line)?.let { return it }
    val raw = line.name.ifBlank { line.names.zh }.trim()
    val norm = normalizeHkRailName(raw)
    if ("apm" in norm) return "APM"
    if ("广佛" in norm) return "GF"
    if ("磁浮" in norm) return "ML"
    Regex("""(?:^|[^a-z])s(\d+)""").find(norm)?.let { return "S${it.groupValues[1]}" }
    Regex("""(\d+)号线/(\d+)号线""").find(norm)?.let {
        return "${it.groupValues[1]}/${it.groupValues[2]}"
    }
    Regex("""云巴(\d+)""").find(norm)?.let { return "YB${it.groupValues[1]}" }
    Regex("""佛山(\d+)""").find(norm)?.let { return "F${it.groupValues[1]}" }
    Regex("""(\d+)号线支线""").find(norm)?.let {
        val n = it.groupValues[1]
        return if (lang == UiPrefs.EN) "${n}B" else "${n}支"
    }
    Regex("""有轨.*?(\d+)""").find(norm)?.let { return "T${it.groupValues[1]}" }
    Regex("""(\d+)""").find(norm)?.let { return it.groupValues[1] }
    if ("机场" in norm || "airport" in norm) return "AP"
    if ("环线" in norm || "loop" in norm) return if (lang == UiPrefs.EN) "LP" else "環"
    val picked = line.names.pick(lang).trim()
    return picked.take(3).uppercase()
}

/**
 * Axis of an international MTR / London Tube style elongated interchange capsule
 * spanning parallel multi-line corridors at a transfer station.
 */
data class InterchangeCapsule(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val span: Float,
)

/**
 * Detects whether a transfer station serves parallel offset tracks (e.g. Mong Kok, Prince Edward,
 * Admiralty, Kowloon, Hong Kong) and returns the capsule axis spanning those ribbons.
 */
fun computeInterchangeCapsule(
    stationX: Double,
    stationY: Double,
    linePathsByColor: List<Pair<String, List<Pair<Double, Double>>>>,
): InterchangeCapsule? {
    if (linePathsByColor.size < 2) return null
    val anchors = ArrayList<Pair<Double, Double>>(linePathsByColor.size)
    val seenColors = HashSet<String>()
    for ((colorKey, pts) in linePathsByColor) {
        if (!seenColors.add(colorKey.lowercase())) continue
        if (pts.size < 2) continue
        var bestDistSq = Double.MAX_VALUE
        var bestX = stationX
        var bestY = stationY
        for (i in 0 until pts.lastIndex) {
            val x1 = pts[i].first
            val y1 = pts[i].second
            val x2 = pts[i + 1].first
            val y2 = pts[i + 1].second
            val dx = x2 - x1
            val dy = y2 - y1
            val lenSq = dx * dx + dy * dy
            val t = if (lenSq > 1e-6) (((stationX - x1) * dx + (stationY - y1) * dy) / lenSq).coerceIn(0.0, 1.0) else 0.0
            val px = x1 + dx * t
            val py = y1 + dy * t
            val dSq = (px - stationX) * (px - stationX) + (py - stationY) * (py - stationY)
            if (dSq < bestDistSq) {
                bestDistSq = dSq
                bestX = px
                bestY = py
            }
        }
        if (bestDistSq <= 32.0 * 32.0) {
            anchors.add(bestX to bestY)
        }
    }
    if (anchors.size < 2) return null
    var maxDist = 0.0
    var pA = anchors[0]
    var pB = anchors[1]
    for (i in anchors.indices) {
        for (j in i + 1 until anchors.size) {
            val d = kotlin.math.hypot(anchors[i].first - anchors[j].first, anchors[i].second - anchors[j].second)
            if (d > maxDist) {
                maxDist = d
                pA = anchors[i]
                pB = anchors[j]
            }
        }
    }
    if (maxDist < 6.0 || maxDist > 34.0) return null
    return InterchangeCapsule(
        x1 = pA.first.toFloat(),
        y1 = pA.second.toFloat(),
        x2 = pB.first.toFloat(),
        y2 = pB.second.toFloat(),
        span = maxDist.toFloat(),
    )
}

fun metroSvg(network: MetroNetwork, lang: String): String {
    val points = ArrayList<Pair<Double, Double>>()
    for (line in network.lines) {
        if (line.path.size >= 2) points.addAll(line.path) else {
            line.stations.forEach { station ->
                if (station.x != null && station.y != null) points.add(station.x to station.y)
            }
        }
    }
    if (points.isEmpty()) return ""
    var minX = Double.POSITIVE_INFINITY
    var minY = Double.POSITIVE_INFINITY
    var maxX = Double.NEGATIVE_INFINITY
    var maxY = Double.NEGATIVE_INFINITY
    for ((x, y) in points) {
        if (x < minX) minX = x
        if (y < minY) minY = y
        if (x > maxX) maxX = x
        if (y > maxY) maxY = y
    }
    val pad = 56.0
    val vb = "${minX - pad} ${minY - pad} ${(maxX - minX) + pad * 2} ${(maxY - minY) + pad * 2}"
    val fontStack = "'Barlow Semi Condensed', 'Noto Sans TC', 'Noto Sans SC', 'Helvetica Neue', sans-serif"
    val body = buildString {
        // 1. Filleted international transit ribbons with clean overpass bridge casings
        for (line in network.lines) {
            val rawPts = if (line.path.size >= 2) line.path else line.stations.mapNotNull { station ->
                if (station.x == null || station.y == null) null else station.x to station.y
            }
            val pts = simplifyMetroPolyline(rawPts)
            if (pts.size < 2) continue
            val d = buildFilletedSvgPath(pts, filletRadius = 14.0)
            val strokeColor = xml(line.color.ifBlank { "#5B7CFA" })
            append("<path d=\"$d\" fill=\"none\" stroke=\"#F8F7F4\" stroke-width=\"11.5\" stroke-linecap=\"round\" stroke-linejoin=\"round\"/>")
            append("<path data-line=\"${xml(line.id)}\" d=\"$d\" fill=\"none\" stroke=\"$strokeColor\" stroke-width=\"7.5\" stroke-linecap=\"round\" stroke-linejoin=\"round\"/>")
        }
        // 2. Station nodes & transit typography
        val seen = HashSet<String>()
        for (line in network.lines) {
            val strokeColor = xml(line.color.ifBlank { "#5B7CFA" })
            for (station in line.stations) {
                if (station.x == null || station.y == null) continue
                if (!seen.add(station.name)) continue
                val label = xml(station.names.pick(lang))
                if (station.transfer) {
                    append("<circle data-station=\"${xml(station.name)}\" cx=\"${station.x}\" cy=\"${station.y}\" r=\"7.5\" fill=\"#ffffff\" stroke=\"#1C1F26\" stroke-width=\"2.6\"/>")
                    append("<circle cx=\"${station.x}\" cy=\"${station.y}\" r=\"2.3\" fill=\"#1C1F26\"/>")
                } else {
                    append("<circle data-station=\"${xml(station.name)}\" cx=\"${station.x}\" cy=\"${station.y}\" r=\"4.8\" fill=\"#ffffff\" stroke=\"$strokeColor\" stroke-width=\"2.2\"/>")
                }
                val fw = if (station.transfer) "700" else "500"
                val fs = if (station.transfer) "14" else "12.5"
                append("<text x=\"${station.x + 10}\" y=\"${station.y - 8}\" font-family=\"$fontStack\" font-weight=\"$fw\" font-size=\"$fs\" fill=\"#181B22\" paint-order=\"stroke\" stroke=\"#F8F7F4\" stroke-width=\"3.5\" stroke-linejoin=\"round\">$label</text>")
            }
        }
    }
    return """<svg xmlns="http://www.w3.org/2000/svg" viewBox="$vb" style="background:#F8F7F4">$body</svg>"""
}

private fun xml(value: String): String = value
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")

data class MetroPoster(val url: String?, val asset: String?, val source: String)

fun blockedMapUrl(url: String): Boolean {
    val host = url.substringAfter("://", "").substringBefore("/").substringBefore("?").lowercase()
    return "amap." in host || host.endsWith("googleapis.com")
}

fun isRasterImage(bytes: ByteArray): Boolean {
    if (bytes.size < 12) return false
    val png = bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte()
    val jpeg = bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
    val webp = bytes[0] == 0x52.toByte() && bytes[1] == 0x49.toByte() && bytes[8] == 0x57.toByte() && bytes[9] == 0x45.toByte()
    return png || jpeg || webp
}

fun parsePosters(text: String): Map<String, MetroPoster> {
    val root = JSONObject(text)
    val out = HashMap<String, MetroPoster>()
    val keys = root.keys()
    while (keys.hasNext()) {
        val id = keys.next()
        val row = root.optJSONObject(id) ?: continue
        val url = row.optString("url").ifBlank { null }
        val asset = row.optString("asset").ifBlank { null }
        val source = row.optString("source")
        if (url == null && asset == null) continue
        if (url != null && blockedMapUrl(url)) continue
        out[id] = MetroPoster(url, asset, source)
    }
    return out
}

object MetroStore {
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; WusperETA) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    fun bundledCities(context: Context): List<MetroCity> {
        val text = context.assets.open("metro_cities.json").bufferedReader().use { it.readText() }
        return parseCities(text)
    }

    @Volatile
    private var officialIdsCache: Set<String>? = null

    @Volatile
    private var seedRootCache: JSONObject? = null
    private val seedLock = Any()
    private val seedNetworkCache = ConcurrentHashMap<String, MetroNetwork>()

    fun cachedOfficialCityIds(): Set<String>? = officialIdsCache

    /** City ids that have a verified official poster. */
    fun officialCityIds(context: Context): Set<String> {
        officialIdsCache?.let { return it }
        val text = context.assets.open("metro_maps.json").bufferedReader().use { it.readText() }
        return parsePosters(text).keys.also { officialIdsCache = it }
    }

    /**
     * Lazily reads one city's schematic network from the bundled offline asset
     * (`assets/metro_seed.json`). Stored as plain JSON so `aapt2` never strips
     * a `.gz` suffix (APK/AAB still DEFLATE-compresses it to ~340 KB).
     * Never called during app cold start.
     */
    fun readSeed(context: Context, id: String, key: String): MetroNetwork? {
        if (id.isBlank() || key.isBlank()) return null
        val ck = "$id:$key"
        seedNetworkCache[ck]?.let { return it }
        val root = seedRootCache ?: synchronized(seedLock) {
            seedRootCache ?: runCatching {
                val text = context.assets.open("metro_seed.json")
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                JSONObject(text)
            }.getOrNull()?.also { seedRootCache = it }
        } ?: return null
        val entry = root.optJSONObject(ck) ?: return null
        val parsed = parseNetwork(entry)?.copy(id = id, key = key) ?: return null
        seedNetworkCache[ck] = parsed
        return parsed
    }

    fun cities(): List<MetroCity>? = try {
        parseCities(get("https://wusper.com/api/metro/cities"))
    } catch (_: Exception) {
        null
    }

    fun read(context: Context, id: String, key: String, now: Long): MetroNetwork? {
        val file = file(context, id, key)
        if (!file.isFile) return null
        return try {
            val root = JSONObject(file.readText())
            val saved = root.optLong("savedAt", 0L)
            if (!metroCacheFresh(saved, now)) return null
            parseNetwork(root.optJSONObject("network") ?: return null)
        } catch (_: Exception) {
            null
        }
    }

    fun write(context: Context, network: MetroNetwork, now: Long) {
        val file = file(context, network.id, network.key)
        file.parentFile?.mkdirs()
        val root = JSONObject()
            .put("savedAt", now)
            .put("network", network.json())
        file.writeText(root.toString())
    }

    fun poster(context: Context, id: String): MetroPoster? {
        val text = context.assets.open("metro_maps.json").bufferedReader().use { it.readText() }
        return parsePosters(text)[id]
    }

    fun readPoster(context: Context, id: String, key: String, now: Long): ByteArray? {
        val meta = posterMeta(context, id, key)
        val bin = posterBin(context, id, key)
        if (!meta.isFile || !bin.isFile) return null
        return try {
            val saved = meta.readText().trim().toLongOrNull() ?: return null
            if (!metroCacheFresh(saved, now)) return null
            val bytes = bin.readBytes()
            if (!isRasterImage(bytes)) null else bytes
        } catch (_: Exception) {
            null
        }
    }

    fun writePoster(context: Context, id: String, key: String, bytes: ByteArray, now: Long) {
        if (!isRasterImage(bytes)) return
        val bin = posterBin(context, id, key)
        bin.parentFile?.mkdirs()
        bin.writeBytes(bytes)
        posterMeta(context, id, key).writeText(now.toString())
    }

    fun fetchPoster(url: String): ByteArray? {
        if (blockedMapUrl(url)) return null
        return try {
            val bytes = getBytes(url)
            if (isRasterImage(bytes)) bytes else null
        } catch (_: Exception) {
            null
        }
    }

    fun fetch(id: String, key: String): MetroNetwork? = try {
        val url = "https://wusper.com/api/metro/network?id=${enc(id)}&key=${enc(key)}"
        val root = JSONObject(get(url))
        if (!root.optBoolean("ok")) null else parseNetwork(root)?.takeIf { it.lines.isNotEmpty() }
    } catch (_: Exception) {
        null
    }

    private fun file(context: Context, id: String, key: String): File {
        val safe = "${id}_${key}".replace(Regex("[^A-Za-z0-9_-]"), "")
        return File(File(context.filesDir, "metro"), "$safe.json")
    }

    private fun posterBin(context: Context, id: String, key: String): File {
        val safe = "${id}_${key}".replace(Regex("[^A-Za-z0-9_-]"), "")
        return File(File(context.filesDir, "metro"), "${safe}.img")
    }

    private fun posterMeta(context: Context, id: String, key: String): File {
        val safe = "${id}_${key}".replace(Regex("[^A-Za-z0-9_-]"), "")
        return File(File(context.filesDir, "metro"), "${safe}.imgat")
    }

    private fun get(url: String): String {
        val conn = open(url, "application/json", 4_000, 8_000)
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("HTTP $code")
            return body
        } finally {
            conn.disconnect()
        }
    }

    private fun getBytes(url: String): ByteArray {
        val conn = open(url, "image/png,image/jpeg,image/webp,*/*", 8_000, 25_000)
        try {
            val code = conn.responseCode
            if (code !in 200..299) error("HTTP $code")
            return conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    private fun open(url: String, accept: String, connectMs: Int, readMs: Int): HttpURLConnection {
        return (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = connectMs
            readTimeout = readMs
            requestMethod = "GET"
            setRequestProperty("Accept", accept)
            setRequestProperty("User-Agent", UA)
        }
    }

    private fun enc(value: String) = URLEncoder.encode(value, Charsets.UTF_8.name())
}

fun parseCities(text: String): List<MetroCity> {
    val root = JSONObject(text)
    if (root.has("ok") && !root.optBoolean("ok")) return emptyList()
    val arr = root.optJSONArray("cities") ?: return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            val id = row.optString("id")
            val key = row.optString("key")
            val name = row.optString("name_tc").ifBlank { row.optString("name") }
            val nameSc = row.optString("name_sc")
            val nameEn = row.optString("name_en")
            val pinyin = row.optString("pinyin").ifBlank { key }
            val initials = row.optString("initials")
            if (id.isBlank() || key.isBlank() || name.isBlank()) continue
            add(MetroCity(id, key, name, nameSc, nameEn, pinyin, initials))
        }
    }
}

/**
 * Matches metro cities by Traditional/Simplified Chinese name, English name,
 * full pinyin, pinyin initials, subsequence fuzzy match, or minor typos.
 */
fun filterMetroCities(cities: List<MetroCity>, rawQuery: String): List<MetroCity> {
    val q = rawQuery.trim().lowercase().replace(Regex("[\\s'\\-]+"), "")
    if (q.isEmpty()) return cities
    val qSc = ZhConvert.toSimplified(q)
    return cities.mapIndexedNotNull { idx, city ->
        val score = cityMatchScore(city, q, qSc)
        if (score == Int.MAX_VALUE) null else Triple(score, idx, city)
    }.sortedWith(compareBy({ it.first }, { it.second })).map { it.third }
}

private fun cityMatchScore(city: MetroCity, q: String, qSc: String): Int {
    val tc = city.name.lowercase().replace(Regex("[\\s'\\-]+"), "")
    val sc = city.nameSc.ifBlank { ZhConvert.toSimplified(city.name) }.lowercase().replace(Regex("[\\s'\\-]+"), "")
    val tcAsSc = ZhConvert.toSimplified(tc)
    val en = city.nameEn.lowercase().replace(Regex("[\\s'\\-]+"), "")
    val py = city.pinyin.ifBlank { city.key }.lowercase().replace(Regex("[\\s'\\-]+"), "")
    val key = city.key.lowercase().replace(Regex("[\\s'\\-]+"), "")
    val ini = city.initials.lowercase().replace(Regex("[\\s'\\-]+"), "")

    val names = listOf(tc, sc, tcAsSc, en, py, key).filter { it.isNotEmpty() }
    val queries = if (qSc == q) listOf(q) else listOf(q, qSc)

    // Tier 0: Exact match
    for (qq in queries) {
        if (names.any { it == qq } || (ini.isNotEmpty() && ini == qq)) return 0
    }
    // Tier 1: Prefix match on Chinese / English / pinyin / initials
    for (qq in queries) {
        if (names.any { it.startsWith(qq) }) return 1
        if (ini.isNotEmpty() && ini.startsWith(qq)) return 2
    }
    // Tier 2: Substring match
    for (qq in queries) {
        if (names.any { qq in it }) return 3
        if (ini.isNotEmpty() && qq in ini) return 4
    }
    // Tier 3: Ordered subsequence fuzzy match (e.g. "gzh" -> "guangzhou", "hgk" -> "hongkong")
    if (q.length >= 2) {
        for (qq in queries) {
            if (isSubsequence(qq, py) || isSubsequence(qq, en) || isSubsequence(qq, sc) || isSubsequence(qq, tc)) {
                return 5
            }
        }
    }
    // Tier 4: Typo-tolerant Levenshtein match (e.g. "shenzen" -> "shenzhen", "beijng" -> "beijing")
    if (q.length >= 2) {
        val maxDist = if (q.length >= 6) 2 else 1
        val asciiTargets = listOf(py, key, en).filter { it.isNotEmpty() }
        var best = Int.MAX_VALUE
        for (target in asciiTargets) {
            val d = editDistance(q, target, maxDist)
            if (d <= maxDist) best = minOf(best, 10 + d)
            // Also check prefix window for partial mistyped query
            if (target.length > q.length) {
                val dp = editDistance(q, target.substring(0, q.length), maxDist)
                if (dp <= maxDist) best = minOf(best, 12 + dp)
            }
        }
        if (best != Int.MAX_VALUE) return best
        // Small edit tolerance on multi-char Chinese names
        if (qSc.length >= 2 && qSc.any { it.code > 127 }) {
            for (target in listOf(sc, tc)) {
                if (target.isEmpty()) continue
                if (editDistance(qSc, target, 1) <= 1) return 15
            }
        }
    }
    return Int.MAX_VALUE
}

private fun isSubsequence(needle: String, haystack: String): Boolean {
    if (needle.isEmpty()) return true
    if (needle.length > haystack.length) return false
    var i = 0
    var j = 0
    while (i < needle.length && j < haystack.length) {
        if (needle[i] == haystack[j]) i++
        j++
    }
    return i == needle.length
}

private fun editDistance(a: String, b: String, limit: Int): Int {
    if (kotlin.math.abs(a.length - b.length) > limit) return limit + 1
    var prev = IntArray(b.length + 1) { it }
    var curr = IntArray(b.length + 1)
    for (i in 1..a.length) {
        curr[0] = i
        var rowMin = curr[0]
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            val v = minOf(curr[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            curr[j] = v
            if (v < rowMin) rowMin = v
        }
        if (rowMin > limit) return limit + 1
        val tmp = prev
        prev = curr
        curr = tmp
    }
    return prev[b.length]
}

/** Normalizes MTR line/station variants (e.g. 綫 vs 線) for exact lookup against bundled MTR catalog. */
fun normalizeHkRailName(raw: String): String =
    ZhConvert.toSimplified(raw.trim().replace("綫", "线")).lowercase()

fun resolveHkStation(nameTc: String, nameEn: String, index: MtrIndex): MtrIndex.Station? {
    val normTc = normalizeHkRailName(nameTc)
    val normEn = nameEn.trim().lowercase()
    return index.stations.firstOrNull { st ->
        (normTc.isNotEmpty() && normalizeHkRailName(st.nameTc) == normTc) ||
            (normEn.isNotEmpty() && st.nameEn.trim().lowercase() == normEn)
    }
}

fun resolveHkLineCode(line: MetroLine): String? {
    val candidates = listOf(line.names.hant, line.names.zh, line.name, line.names.en)
    for (raw in candidates) {
        val norm = normalizeHkRailName(raw)
        when {
            "港岛" in norm || "island line" == norm -> return "ISL"
            "荃湾" in norm || "tsuen wan" in norm -> return "TWL"
            "观塘" in norm || "kwun tong" in norm -> return "KTL"
            "将军澳" in norm || "tseung kwan o" in norm -> return "TKL"
            "东铁" in norm || "east rail" in norm -> return "EAL"
            "屯马" in norm || "tuen ma" in norm -> return "TML"
            "东涌" in norm || "tung chung" in norm -> return "TCL"
            "机场快" in norm || "airport express" in norm -> return "AEL"
            "南港岛" in norm || "south island" in norm -> return "SIL"
            "迪士尼" in norm || "disneyland" in norm -> return "DRL"
        }
    }
    return null
}

/**
 * Extracts the exact schematic polyline slice for a transfer segment along a line,
 * following all intermediate polyline bends when available.
 */
fun metroSegmentPoints(line: MetroLine, segPath: List<String>): List<Pair<Double, Double>> {
    if (segPath.size < 2) return emptyList()
    val stByName = line.stations.associateBy { it.name }
    val stationPts = segPath.mapNotNull { name ->
        val s = stByName[name]
        if (s?.x != null && s.y != null) s.x to s.y else null
    }
    val pts = line.path
    if (pts.size < 2 || stationPts.size < 2) return stationPts
    fun nearestIndex(p: Pair<Double, Double>): Int {
        var best = 0
        var bestDist = Double.MAX_VALUE
        for (i in pts.indices) {
            val dx = pts[i].first - p.first
            val dy = pts[i].second - p.second
            val d = dx * dx + dy * dy
            if (d < bestDist) {
                bestDist = d
                best = i
            }
        }
        return best
    }
    val startIdx = nearestIndex(stationPts.first())
    val endIdx = nearestIndex(stationPts.last())
    val slice = if (startIdx <= endIdx) {
        pts.subList(startIdx, endIdx + 1)
    } else {
        pts.subList(endIdx, startIdx + 1).reversed()
    }
    return if (slice.size >= 2) {
        buildList {
            add(stationPts.first())
            if (slice.size > 2) addAll(slice.subList(1, slice.lastIndex))
            add(stationPts.last())
        }
    } else {
        stationPts
    }
}

data class MetroLabelBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun intersects(other: MetroLabelBox, padX: Float = 0f, padY: Float = 0f): Boolean =
        left - padX < other.right &&
            right + padX > other.left &&
            top - padY < other.bottom &&
            bottom + padY > other.top
}

data class MetroLabelRequest(
    val id: String,
    val cx: Float,
    val cy: Float,
    val dotRadius: Float,
    val width: Float,
    val height: Float,
    /** Lower value = higher priority (0 = selected/start/end, 1 = route/focus, 2 = terminus, 3 = transfer, 4 = regular). */
    val priority: Int,
    /** Unit vectors pointing along tracks leaving this station so labels prefer perpendicular slots. */
    val trackDirs: List<Pair<Float, Float>> = emptyList(),
)

data class MetroLabelPlacement(val id: String, val left: Float, val top: Float, val box: MetroLabelBox)

/**
 * Pure greedy 8-direction label placement engine with track-angle avoidance,
 * dot-overlap rejection, and safe-rect clamping. Ensures priority-0 labels
 * (start/end/selected) always remain visible without overlapping other labels.
 */
fun placeMetroLabels(
    requests: List<MetroLabelRequest>,
    safeLeft: Float,
    safeTop: Float,
    safeRight: Float,
    safeBottom: Float,
    gapPx: Float,
    padX: Float,
    padY: Float,
    dotObstacles: List<Triple<Float, Float, Float>> = emptyList(),
    reservedBoxes: List<MetroLabelBox> = emptyList(),
): List<MetroLabelPlacement> {
    if (requests.isEmpty()) return emptyList()
    val sorted = requests.sortedBy { it.priority }
    val placed = ArrayList<MetroLabelPlacement>(sorted.size)
    val placedBoxes = ArrayList<MetroLabelBox>(sorted.size + reservedBoxes.size)
    placedBoxes.addAll(reservedBoxes)

    for (req in sorted) {
        val r = req.dotRadius + gapPx
        val d = r * 0.78f
        val w = req.width
        val h = req.height
        val candidates = listOf(
            // Cardinal & diagonal anchors: (left, top, unit vector from dot center to label center)
            Triple(req.cx + r, req.cy - h / 2f, 1f to 0f),                // Right
            Triple(req.cx - r - w, req.cy - h / 2f, -1f to 0f),           // Left
            Triple(req.cx - w / 2f, req.cy + r, 0f to 1f),                // Bottom
            Triple(req.cx - w / 2f, req.cy - r - h, 0f to -1f),           // Top
            Triple(req.cx + d, req.cy - d - h, 0.707f to -0.707f),        // TopRight
            Triple(req.cx + d, req.cy + d, 0.707f to 0.707f),             // BottomRight
            Triple(req.cx - d - w, req.cy - d - h, -0.707f to -0.707f),   // TopLeft
            Triple(req.cx - d - w, req.cy + d, -0.707f to 0.707f),        // BottomLeft
        )

        // Score candidates by how perpendicular they are to tracks leaving this station.
        val scored = candidates.mapIndexed { idx, (left, top, dir) ->
            val align = if (req.trackDirs.isEmpty()) {
                0f
            } else {
                req.trackDirs.maxOf { (tx, ty) ->
                    val dot = dir.first * tx + dir.second * ty
                    if (dot < 0f) -dot else dot
                }
            }
            // Small natural preference order tie-break: horizontal cardinals first.
            val tie = idx * 0.02f
            val box = MetroLabelBox(left, top, left + w, top + h)
            Triple(align + tie, box, left to top)
        }.sortedBy { it.first }

        var chosen: MetroLabelPlacement? = null
        for ((_, box, pos) in scored) {
            if (box.left < safeLeft || box.right > safeRight || box.top < safeTop || box.bottom > safeBottom) {
                continue
            }
            var collides = false
            for (existing in placedBoxes) {
                if (box.intersects(existing, padX, padY)) {
                    collides = true
                    break
                }
            }
            if (collides) continue
            for ((ox, oy, orad) in dotObstacles) {
                if (ox == req.cx && oy == req.cy) continue
                val nearestX = ox.coerceIn(box.left, box.right)
                val nearestY = oy.coerceIn(box.top, box.bottom)
                val dx = ox - nearestX
                val dy = oy - nearestY
                val minClear = orad + padY
                if (dx * dx + dy * dy < minClear * minClear) {
                    collides = true
                    break
                }
            }
            if (!collides) {
                chosen = MetroLabelPlacement(req.id, pos.first, pos.second, box)
                break
            }
        }

        if (chosen == null && req.priority == 0) {
            // Forced label (start/end/picked): pick best angle and clamp inside safe rect.
            val fallback = scored.first().third
            val clampedLeft = fallback.first.coerceIn(safeLeft, (safeRight - w).coerceAtLeast(safeLeft))
            val clampedTop = fallback.second.coerceIn(safeTop, (safeBottom - h).coerceAtLeast(safeTop))
            val box = MetroLabelBox(clampedLeft, clampedTop, clampedLeft + w, clampedTop + h)
            chosen = MetroLabelPlacement(req.id, clampedLeft, clampedTop, box)
        }
        if (chosen != null) {
            placed.add(chosen)
            placedBoxes.add(chosen.box)
        }
    }
    return placed
}

fun parseNetwork(root: JSONObject): MetroNetwork? {
    if (root.has("ok") && !root.optBoolean("ok")) return null
    val lines = root.optJSONArray("lines") ?: return null
    val parsed = buildList {
        for (i in 0 until lines.length()) {
            val row = lines.optJSONObject(i) ?: continue
            val stations = row.optJSONArray("stations").stations()
            if (stations.size < 2) continue
            add(
                MetroLine(
                    id = row.optString("id").ifBlank { row.optString("name") },
                    name = row.optString("name"),
                    names = row.optJSONObject("names").names(row.optString("name")),
                    stations = stations,
                    path = row.optJSONArray("path").path(),
                    color = row.optString("color").ifBlank { "#5B7CFA" }.let { if (it.startsWith("#")) it else "#$it" },
                ),
            )
        }
    }
    if (parsed.isEmpty()) return null
    return MetroNetwork(
        id = root.optString("id"),
        key = root.optString("key"),
        city = root.optString("city"),
        lines = parsed,
    )
}

private fun JSONArray?.stations(): List<MetroStation> {
    val arr = this ?: return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            val name = row.optString("name")
            if (name.isBlank()) continue
            val pos = row.optJSONArray("pos")
            val x = pos?.optDouble(0, Double.NaN)
            val y = pos?.optDouble(1, Double.NaN)
            add(
                MetroStation(
                    name = name,
                    names = row.optJSONObject("names").names(name),
                    transfer = row.optBoolean("transfer"),
                    x = x?.takeIf { !it.isNaN() },
                    y = y?.takeIf { !it.isNaN() },
                ),
            )
        }
    }
}

private fun JSONArray?.path(): List<Pair<Double, Double>> {
    val arr = this ?: return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            val pt = arr.optJSONArray(i) ?: continue
            val x = pt.optDouble(0, Double.NaN)
            val y = pt.optDouble(1, Double.NaN)
            if (!x.isNaN() && !y.isNaN()) add(x to y)
        }
    }
}

private fun JSONObject?.names(fallback: String): MetroNames {
    val obj = this
    val zh = obj?.optString("zh").orEmpty().ifBlank { fallback }
    val hant = obj?.optString("hant").orEmpty().ifBlank { zh }
    val en = obj?.optString("en").orEmpty().ifBlank { zh }
    return MetroNames(zh, hant, en)
}

private fun MetroNetwork.json(): JSONObject = JSONObject()
    .put("ok", true)
    .put("id", id)
    .put("key", key)
    .put("city", city)
    .put(
        "lines",
        JSONArray().apply {
            lines.forEach { line ->
                put(
                    JSONObject()
                        .put("id", line.id)
                        .put("name", line.name)
                        .put("color", line.color)
                        .put("names", line.names.json())
                        .put(
                            "stations",
                            JSONArray().apply {
                                line.stations.forEach { station ->
                                    val row = JSONObject()
                                        .put("name", station.name)
                                        .put("names", station.names.json())
                                        .put("transfer", station.transfer)
                                    if (station.x != null && station.y != null) {
                                        row.put("pos", JSONArray().put(station.x).put(station.y))
                                    }
                                    put(row)
                                }
                            },
                        )
                        .put(
                            "path",
                            JSONArray().apply {
                                line.path.forEach { (x, y) -> put(JSONArray().put(x).put(y)) }
                            },
                        ),
                )
            }
        },
    )

private fun MetroNames.json(): JSONObject = JSONObject().put("zh", zh).put("hant", hant).put("en", en)
