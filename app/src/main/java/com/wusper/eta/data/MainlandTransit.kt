package com.wusper.eta.data

import android.content.Context
import android.graphics.Color
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Base64
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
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
 * Calibrated along Shenzhen River and Deep Bay so Shekou Port (22.4737, 113.9114),
 * Shenzhen Bay Port (22.5039, 113.9445), Futian Port (22.5164, 114.0696),
 * Huanggang Port (22.5256, 114.0748), Luohu Port (22.5313, 114.1173),
 * Liantang Port (22.5535, 114.1558), and Shatoujiao (22.550, 114.225) classify as SZ
 * while Tuen Mun, Lau Fau Shan, Lok Ma Chau (HK side), Sheung Shui, and Sha Tau Kok stay HK.
 */
private fun hkSzBorderLat(lng: Double): Double = when {
    lng <= 113.90 -> 22.460
    lng <= 113.95 -> 22.460 + (lng - 113.90) / 0.05 * (22.478 - 22.460)
    lng <= 114.05 -> 22.478 + (lng - 113.95) / 0.10 * (22.508 - 22.478)
    lng <= 114.08 -> 22.508 + (lng - 114.05) / 0.03 * (22.5155 - 22.508)
    lng <= 114.12 -> 22.5155 + (lng - 114.08) / 0.04 * (22.529 - 22.5155)
    lng <= 114.16 -> 22.529 + (lng - 114.12) / 0.04 * (22.5515 - 22.529)
    lng <= 114.22 -> 22.5515 + (lng - 114.16) / 0.06 * (22.548 - 22.5515)
    else -> 22.548
}

/**
 * Naturally resolves Hong Kong, Shenzhen, or Guangzhou from WGS-84 coordinates.
 * Defaults to HK when coordinates are unset (0,0) or outside SZ/GZ bounds.
 */
fun detectTransitRegion(lat: Double, lng: Double): TransitRegion {
    if (lat == 0.0 && lng == 0.0) return TransitRegion.HK
    // Shenzhen: north of HK-SZ border curve, 22.44..22.86N, 113.75..114.63E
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
 * Real-time Shenzhen & Guangzhou Bus ETA client backed by the signed & AES-encrypted
 * Chelaile MiniProgram live GPS endpoints (`encryptedHomePage`, `encryptedPhyStnDetail`,
 * `encryptedLineDetail`, `lineRoute`, `preStartTimetableNew`, and `query!nSearch`),
 * with automatic legacy fallback for maximum resilience.
 */
object MainlandBusClient {
    private const val BASE = "https://web.chelaile.net.cn/api"
    private const val LEGACY_QS = "s=h5&v=3.3.19&src=webapp_weixin_mp&sign=1"
    private const val SIGN_SALT = "qwihrnbtmj"
    private const val AES_KEY = "FF32AE65FBFD19414EAAFF6291A54B42"
    private const val MP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/132.0.0.0 Safari/537.36 MicroMessenger/7.0.20.1781(0x6700143B) NetType/WIFI " +
            "MiniProgramEnv/Windows WindowsWechat/WMPF WindowsWechat(0x63090a13) UnifiedPCWindowsWechat(0xf254160a) XWEB/18055"
    private const val MP_REFERER = "https://servicewechat.com/wx71d589ea01ce3321/814/page-frame.html"

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(10, 5, TimeUnit.MINUTES))
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private data class CacheEntry<T>(val at: Long, val value: T)
    private data class StopMeta(val physicalStId: String, val namesakeStId: String, val lat: Double = 0.0, val lng: Double = 0.0)

    private val stationCache = ConcurrentHashMap<String, CacheEntry<JSONObject>>()
    private val lineCache = ConcurrentHashMap<String, CacheEntry<JSONObject>>()
    private val timetableCache = ConcurrentHashMap<String, CacheEntry<List<Int>>>()
    private val routeGeoCache = ConcurrentHashMap<String, CacheEntry<List<Pair<Double, Double>>>>()
    private val stopMetaCache = ConcurrentHashMap<String, StopMeta>()

    private const val STATION_TTL_MS = 14_000L
    private const val LINE_TTL_MS = 15_000L
    private const val TIMETABLE_TTL_MS = 300_000L
    private const val GEO_TTL_MS = 1_800_000L

    internal fun cryptoSign(params: LinkedHashMap<String, String>): String {
        val sb = StringBuilder(params.size * 24 + SIGN_SALT.length)
        var first = true
        for ((k, v) in params) {
            if (!first) sb.append('&')
            first = false
            sb.append('"').append(k).append("\"=\"").append(v).append('"')
        }
        sb.append(SIGN_SALT)
        val digest = MessageDigest.getInstance("MD5").digest(sb.toString().toByteArray(Charsets.UTF_8))
        val hex = StringBuilder(32)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            hex.append("0123456789abcdef"[v ushr 4])
            hex.append("0123456789abcdef"[v and 0x0F])
        }
        return hex.toString()
    }

    internal fun decryptEnvelopeResult(ciphertextBase64: String): String {
        val raw = Base64.getDecoder().decode(ciphertextBase64.trim())
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(AES_KEY.toByteArray(Charsets.UTF_8), "AES"))
        return String(cipher.doFinal(raw), Charsets.UTF_8)
    }

    private fun defaultMpParams(): LinkedHashMap<String, String> = linkedMapOf(
        "s" to "h5",
        "wxs" to "wx_app",
        "sign" to "1",
        "h5RealData" to "1",
        "v" to "3.11.28",
        "src" to "weixinapp_cx",
        "ctm_mp" to "mp_wx",
        "vc" to "2",
        "favoriteGray" to "1",
        "gpstype" to "wgs",
        "geo_type" to "wgs",
        "scene" to "1256",
    )

    private fun getSigned(path: String, extra: Map<String, String>): JSONObject {
        val params = defaultMpParams()
        for ((k, v) in extra) params[k] = v
        val sig = cryptoSign(params)
        params["cryptoSign"] = sig
        val qs = params.entries.joinToString("&") { (k, v) -> "${enc(k)}=${enc(v)}" }
        val url = "$BASE/$path?$qs"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", MP_UA)
            .header("xweb_xhr", "1")
            .header("Content-Type", "text")
            .header("Accept", "*/*")
            .header("Sec-Fetch-Site", "cross-site")
            .header("Sec-Fetch-Mode", "cors")
            .header("Sec-Fetch-Dest", "empty")
            .header("Referer", MP_REFERER)
            .header("Accept-Language", "zh-CN,zh;q=0.9")
            .build()
        val raw = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            resp.body?.string().orEmpty().trim()
        }
        return parseEncryptedEnvelope(raw)
    }

    internal fun parseEncryptedEnvelope(raw: String): JSONObject {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) error("Not JSON envelope")
        val root = JSONObject(raw.substring(start, end + 1))
        val data = root.optJSONObject("jsonr")?.optJSONObject("data") ?: root
        val enc = data.optString("encryptResult").trim()
        if (enc.isNotEmpty()) {
            return JSONObject(decryptEnvelopeResult(enc))
        }
        return data
    }

    private fun getLegacyYgkj(url: String): JSONObject {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
            .header("Accept", "application/json, text/plain, */*")
            .build()
        val raw = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            resp.body?.string().orEmpty().trim()
        }
        val unwrapped = raw.removePrefix("**YGKJ").removeSuffix("YGKJ##").trim()
        val root = JSONObject(unwrapped)
        return root.optJSONObject("jsonr")?.optJSONObject("data") ?: JSONObject()
    }

    private fun fetchPhyStationDetail(
        cityId: String,
        stationId: String,
        physicalStId: String = "",
        namesakeStId: String = "",
        lat: Double = 0.0,
        lng: Double = 0.0,
        force: Boolean = false,
    ): JSONObject {
        val key = "$cityId|$stationId|$physicalStId"
        val now = System.currentTimeMillis()
        if (!force) {
            stationCache[key]?.let { if (now - it.at < STATION_TTL_MS) return it.value }
        }
        val cachedMeta = stopMetaCache["$cityId|$stationId"]
        val phy = physicalStId.ifBlank { cachedMeta?.physicalStId.orEmpty() }
        val nameId = namesakeStId.ifBlank { cachedMeta?.namesakeStId.orEmpty() }
        val latStr = if (lat != 0.0) lat.toString() else ""
        val lngStr = if (lng != 0.0) lng.toString() else ""
        val data = try {
            val resp = getSigned(
                "bus/stop!encryptedPhyStnDetail.action",
                linkedMapOf(
                    "cityId" to cityId,
                    "localCityId" to cityId,
                    "physicalStId" to phy,
                    "namesakeStId" to nameId,
                    "firstLineId" to "",
                    "stationId" to stationId,
                    "lat" to latStr,
                    "lng" to lngStr,
                    "geo_lat" to latStr,
                    "geo_lng" to lngStr,
                    "actionState" to "1",
                    "permission" to "0",
                ),
            )
            // Select the station inside stationList matching stationId (or first non-empty entry)
            val list = resp.optJSONArray("stationList")
            if (list != null && list.length() > 0) {
                var matched: JSONObject? = null
                for (i in 0 until list.length()) {
                    val s = list.optJSONObject(i) ?: continue
                    if (s.optString("sId") == stationId) {
                        matched = s
                        break
                    }
                    if (matched == null && (s.optJSONArray("lines")?.length() ?: 0) > 0) {
                        matched = s
                    }
                }
                matched ?: list.optJSONObject(0) ?: resp
            } else {
                resp
            }
        } catch (_: Exception) {
            val url = "$BASE/bus/stop!stationDetail.action?$LEGACY_QS&cityId=${enc(cityId)}&stationId=${enc(stationId)}"
            getLegacyYgkj(url)
        }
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
        val dirParam = direction.toIntOrNull() ?: 0
        val orderParam = targetOrder.coerceAtLeast(1)
        val key = "$cityId|$lineId|$dirParam|$orderParam"
        val now = System.currentTimeMillis()
        if (!force) {
            lineCache[key]?.let { if (now - it.at < LINE_TTL_MS) return it.value }
        }
        val data = try {
            getSigned(
                "bus/line!encryptedLineDetail.action",
                linkedMapOf(
                    "cityId" to cityId,
                    "localCityId" to cityId,
                    "lineId" to lineId,
                    "lat" to "",
                    "lng" to "",
                    "geo_lat" to "",
                    "geo_lng" to "",
                    "targetOrder" to orderParam.toString(),
                    "direction" to dirParam.toString(),
                    "specialType" to "undefined",
                    "cshow" to "lineDetail",
                ),
            )
        } catch (_: Exception) {
            val url = "$BASE/bus/line!lineDetail.action?$LEGACY_QS&cityId=${enc(cityId)}&lineId=${enc(lineId)}&direction=$dirParam&targetOrder=$orderParam&gpstype=wgs"
            getLegacyYgkj(url)
        }
        lineCache[key] = CacheEntry(now, data)
        return data
    }

    private fun fetchTimetableMinutesUntil(
        cityId: String,
        lineId: String,
        lineNo: String,
        direction: String,
    ): List<Int> {
        if (lineId.isBlank()) return emptyList()
        val key = "$cityId|$lineId|$direction"
        val now = System.currentTimeMillis()
        timetableCache[key]?.let { entry ->
            if (now - entry.at < TIMETABLE_TTL_MS) {
                return upcomingClockMinutes(entry.value)
            }
        }
        return try {
            val data = getSigned(
                "bus/line!preStartTimetableNew.action",
                linkedMapOf(
                    "cityId" to cityId,
                    "lineId" to lineId,
                    "lineNo" to lineNo,
                    "direction" to (direction.toIntOrNull() ?: 0).toString(),
                    "tabType" to "0",
                ),
            )
            val allMins = ArrayList<Int>()
            val ttObj = data.optJSONObject("timetable")
            val blocks = ttObj?.optJSONArray("timetable")
            if (blocks != null) {
                for (i in 0 until blocks.length()) {
                    val blk = blocks.optJSONObject(i) ?: continue
                    val scheds = blk.optJSONArray("schedules")
                    if (scheds != null && scheds.length() > 0) {
                        for (j in 0 until scheds.length()) {
                            val tStr = scheds.optJSONObject(j)?.optString("time").orEmpty()
                            parseMinutesOfDay(tStr)?.let { allMins.add(it) }
                        }
                    } else {
                        val fMin = parseMinutesOfDay(blk.optString("fTime"))
                        val eMin = parseMinutesOfDay(blk.optString("eTime"))
                        val interval = blk.optInt("depInterval", -1)
                        if (fMin != null && eMin != null && interval in 1..60) {
                            val endAdj = if (eMin < fMin) eMin + 24 * 60 else eMin
                            var cur = fMin
                            while (cur <= endAdj && allMins.size < 200) {
                                allMins.add(cur % (24 * 60))
                                cur += interval
                            }
                        }
                    }
                }
            }
            val sorted = allMins.distinct().sorted()
            timetableCache[key] = CacheEntry(now, sorted)
            upcomingClockMinutes(sorted)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun upcomingClockMinutes(sortedClockMins: List<Int>): List<Int> {
        if (sortedClockMins.isEmpty()) return emptyList()
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"))
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return sortedClockMins
            .map { m ->
                var diff = m - nowMin
                if (diff < -12 * 60) diff += 24 * 60
                diff
            }
            .filter { it in 0..180 }
            .sorted()
            .take(3)
    }

    suspend fun routeGeometry(co: String, routeId: String): List<Pair<Double, Double>> = withContext(Dispatchers.IO) {
        val cityId = mainlandCityIdForCo(co) ?: return@withContext emptyList()
        if (routeId.isBlank()) return@withContext emptyList()
        val key = "$cityId|$routeId"
        val now = System.currentTimeMillis()
        routeGeoCache[key]?.let { if (now - it.at < GEO_TTL_MS) return@withContext it.value }
        val pts = try {
            val data = getSigned(
                "bus/line!lineRoute.action",
                linkedMapOf(
                    "cityId" to cityId,
                    "localCityId" to cityId,
                    "lineId" to routeId,
                ),
            )
            val arr = data.optJSONArray("route") ?: JSONArray()
            val out = ArrayList<Pair<Double, Double>>(arr.length())
            // Decimate gently if very dense (> 400 vertices) while preserving turns
            val step = if (arr.length() > 420) (arr.length() / 240).coerceAtLeast(1) else 1
            for (i in 0 until arr.length() step step) {
                val p = arr.optJSONObject(i) ?: continue
                val lat = p.optDouble("lat", 0.0)
                val lng = p.optDouble("lng", 0.0)
                if (lat != 0.0 && lng != 0.0) out.add(lat to lng)
            }
            if (arr.length() > 1 && (arr.length() - 1) % step != 0) {
                arr.optJSONObject(arr.length() - 1)?.let { last ->
                    val lat = last.optDouble("lat", 0.0)
                    val lng = last.optDouble("lng", 0.0)
                    if (lat != 0.0 && lng != 0.0) out.add(lat to lng)
                }
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
        if (pts.size >= 2) routeGeoCache[key] = CacheEntry(now, pts)
        pts
    }

    suspend fun nearby(region: TransitRegion, lat: Double, lng: Double): NearbyPage = withContext(Dispatchers.IO) {
        val cityId = region.chelaileCityId
        val co = region.busCo
        if (cityId.isBlank() || co.isBlank()) return@withContext NearbyPage(emptyList(), emptyList())

        val homeData = try {
            getSigned(
                "bus/stop!encryptedHomePage.action",
                linkedMapOf(
                    "cityId" to cityId,
                    "localCityId" to "undefined",
                    "lat" to lat.toString(),
                    "lng" to lng.toString(),
                    "geo_lat" to lat.toString(),
                    "geo_lng" to lng.toString(),
                    "type" to "5",
                    "permission" to "0",
                ),
            )
        } catch (_: Exception) {
            val homeUrl = "$BASE/bus/stop!homePageInfo.action?type=1&act=2&gpstype=wgs&gpsAccuracy=65.000000&cityId=${enc(cityId)}&lat=$lat&lng=$lng&$LEGACY_QS"
            getLegacyYgkj(homeUrl)
        }

        val nearSts = homeData.optJSONArray("nearSts") ?: JSONArray()

        data class NearStub(
            val sId: String,
            val sn: String,
            val distance: Int,
            val physicalStId: String,
            val namesakeStId: String,
            val inlineLines: JSONArray?,
        )

        val stubs = buildList {
            for (i in 0 until nearSts.length()) {
                val st = nearSts.optJSONObject(i) ?: continue
                val sId = st.optString("sId").trim()
                val sn = st.optString("sn").trim()
                if (sId.isBlank() || sn.isBlank()) continue
                if (st.optInt("isSubway", 0) == 1) {
                    // Feed live Chelaile subway first/last train schedules into MainlandMetroSchedule!
                    MainlandMetroSchedule.ingestChelaileSubway(region, sn, st.optJSONArray("subwayV2Lines"))
                    continue
                }
                val phy = st.optString("physicalStId").trim()
                val nameId = st.optString("namesakeStId").trim()
                if (phy.isNotBlank() || nameId.isNotBlank()) {
                    stopMetaCache["$cityId|$sId"] = StopMeta(phy, nameId)
                }
                add(
                    NearStub(
                        sId = sId,
                        sn = sn,
                        distance = st.optInt("distance", 0).coerceAtLeast(0),
                        physicalStId = phy,
                        namesakeStId = nameId,
                        inlineLines = st.optJSONArray("lines"),
                    ),
                )
            }
        }.take(8)

        if (stubs.isEmpty()) {
            val fallbackStops = parseHomeLinesAsStops(homeData.optJSONArray("lines"), co, cityId)
            return@withContext NearbyPage(fallbackStops, boundsFromStops(fallbackStops))
        }

        val detailedStops = coroutineScope {
            stubs.map { stub ->
                async(Dispatchers.IO) {
                    // Check if inline lines already have live stnStates or preArrivalTime; otherwise fetch full phyStnDetail!
                    val inlineHasEta = hasAnyLiveOrPredictedEta(stub.inlineLines)
                    val detail = if (inlineHasEta && (stub.inlineLines?.length() ?: 0) > 0) {
                        null
                    } else {
                        try {
                            fetchPhyStationDetail(
                                cityId = cityId,
                                stationId = stub.sId,
                                physicalStId = stub.physicalStId,
                                namesakeStId = stub.namesakeStId,
                                lat = lat,
                                lng = lng,
                            )
                        } catch (_: Exception) {
                            null
                        }
                    }
                    val linesArr = detail?.optJSONArray("lines") ?: stub.inlineLines
                    val parsed = parseStationLines(linesArr, co, cityId, stub.sId)
                    val rawLat = detail?.optDouble("lat", 0.0) ?: 0.0
                    val rawLng = detail?.optDouble("lng", 0.0) ?: 0.0
                    val coords = if (rawLat != 0.0 && rawLng != 0.0) {
                        rawLat to rawLng
                    } else {
                        extractStopLatLng(linesArr)
                    }
                    if (coords != null && coords.first != 0.0) {
                        stopMetaCache["$cityId|${stub.sId}"] = StopMeta(stub.physicalStId, stub.namesakeStId, coords.first, coords.second)
                    }
                    val displayName = TransitLocale.mainlandScript(stub.sn)
                    Stop(
                        key = "$co|${stub.sId}",
                        co = co,
                        id = stub.sId,
                        name = displayName,
                        meters = stub.distance,
                        lat = coords?.first ?: 0.0,
                        lng = coords?.second ?: 0.0,
                        routes = parsed,
                        nameEn = stub.sn,
                    )
                }
            }.awaitAll()
        }.filter { it.routes.isNotEmpty() }.sortedBy { it.meters }

        NearbyPage(detailedStops, boundsFromStops(detailedStops))
    }

    private fun hasAnyLiveOrPredictedEta(linesArr: JSONArray?): Boolean {
        if (linesArr == null || linesArr.length() == 0) return false
        for (i in 0 until linesArr.length()) {
            val item = linesArr.optJSONObject(i) ?: continue
            val states = item.optJSONArray("stnStates")
            if (states != null && states.length() > 0) return true
            if (item.optString("preArrivalTime").isNotBlank()) return true
            val ln = item.optJSONObject("line")
            if (ln?.optString("preArrivalTime").orEmpty().isNotBlank()) return true
        }
        return false
    }

    suspend fun live(route: Route, force: Boolean = false): List<EtaSlot> = withContext(Dispatchers.IO) {
        val cityId = route.region.ifBlank { mainlandCityIdForCo(route.co).orEmpty() }
        if (cityId.isBlank()) return@withContext listOf(EtaSlot(null, false))

        // 1. Live encrypted physical station detail (fastest & server-predicted exact ETA)
        if (route.stopId.isNotBlank()) {
            val detail = try {
                fetchPhyStationDetail(cityId, route.stopId, force = force)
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
                        val parsed = parseItemEtas(item)
                        if (parsed.any { it.minutes != null }) return@withContext parsed
                    }
                    if (bestFallback == null) bestFallback = item
                }
                if (bestFallback != null) {
                    val parsed = parseItemEtas(bestFallback)
                    if (parsed.any { it.minutes != null }) return@withContext parsed
                }
            }
        }

        // 2. Live encrypted lineDetail (full GPS bus list on route + exact travelTime to targetOrder)
        if (route.routeId.isNotBlank()) {
            val targetOrder = route.serviceType.toIntOrNull() ?: 1
            val lineData = try {
                fetchLineDetail(cityId, route.routeId, route.dir, targetOrder, force = force)
            } catch (_: Exception) {
                null
            }
            if (lineData != null) {
                val byStop = computeLineStopEtas(lineData, cityId, route.routeId, route.dir)
                byStop[route.stopId]?.takeIf { it.any { s -> s.minutes != null } }?.let { return@withContext it }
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
                    // encryptedLineDetail with gpstype=wgs returns WGS-84 in lat/lng when wgsLat is absent
                    rawLat to rawLng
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

    /** Batch-computes real-time per-stop ETAs for an entire Shenzhen/Guangzhou bus line in ONE API call. */
    suspend fun routeStopEtas(route: Route, targetOrder: Int = 1, force: Boolean = false): Map<String, List<EtaSlot>> = withContext(Dispatchers.IO) {
        val cityId = route.region.ifBlank { mainlandCityIdForCo(route.co).orEmpty() }
        if (cityId.isBlank() || route.routeId.isBlank()) return@withContext emptyMap()
        val data = fetchLineDetail(
            cityId = cityId,
            lineId = route.routeId,
            direction = route.dir,
            targetOrder = targetOrder.coerceAtLeast(1),
            force = force,
        )
        computeLineStopEtas(data, cityId, route.routeId, route.dir)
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
        val data = fetchPhyStationDetail(cityId, stopId)
        val sn = data.optString("sn").trim()
        val linesArr = data.optJSONArray("lines")
        val routes = parseStationLines(linesArr, co, cityId, stopId)
        val rawLat = data.optDouble("lat", 0.0)
        val rawLng = data.optDouble("lng", 0.0)
        val coords = if (rawLat != 0.0 && rawLng != 0.0) rawLat to rawLng else extractStopLatLng(linesArr)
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
        val data = try {
            val resp = getSigned(
                "bus/query!nSearch.action",
                linkedMapOf(
                    "cityId" to cityId,
                    "localCityId" to cityId,
                    "key" to query,
                    "supportPhyStn" to "true",
                ),
            )
            resp.optJSONObject("result") ?: resp
        } catch (_: Exception) {
            val url = "$BASE/basesearch/client/clientSearch.action?$LEGACY_QS&cityId=${enc(cityId)}&key=${enc(query)}"
            getLegacyYgkj(url)
        }
        val linesArr = data.optJSONArray("lines") ?: JSONArray()
        val stationsArr = data.optJSONArray("stations") ?: JSONArray()

        val routes = buildList {
            for (i in 0 until linesArr.length()) {
                val r = linesArr.optJSONObject(i) ?: continue
                if (r.optInt("subwayV2", 0) == 1 || r.optInt("isSubway", 0) == 1) continue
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
                val phy = s.optString("physicalStId").trim()
                val nameId = s.optString("namesakeStId").trim()
                if (phy.isNotBlank() || nameId.isNotBlank()) {
                    stopMetaCache["$cityId|$sId"] = StopMeta(phy, nameId)
                }
                val rawLat = s.optDouble("lat", 0.0)
                val rawLng = s.optDouble("lng", 0.0)
                val (lat, lng) = if (rawLat != 0.0 && rawLng != 0.0) rawLat to rawLng else 0.0 to 0.0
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
            if (lat != 0.0 && lng != 0.0) return lat to lng
        }
        return null
    }

    /**
     * Parses real-time `stnStates` / `stnState` (up to 3 buses, calibrating 2nd/3rd bus ETAs from
     * live GPS `distanceToDest` when Chelaile omits `travelTime` on trailing vehicles) or
     * predicted `preArrivalTime` / `preStartTime`.
     */
    internal fun parseItemEtas(item: JSONObject): List<EtaSlot> {
        val slots = ArrayList<EtaSlot>(3)
        val states = item.optJSONArray("stnStates")
        if (states != null && states.length() > 0) {
            var calibratedSpeedMps = 4.2 // ~15 km/h urban bus average
            var lastMin = -1
            for (i in 0 until states.length()) {
                if (slots.size >= 3) break
                val st = states.optJSONObject(i) ?: continue
                val sec = st.optInt("travelTime", -1)
                val distM = st.optInt("distanceToDest", -1)
                val stopsRem = st.optInt("value", -1)
                val mins = when {
                    sec >= 0 -> {
                        if (sec >= 30 && distM > 120) {
                            calibratedSpeedMps = (distM.toDouble() / sec.toDouble()).coerceIn(2.4, 8.5)
                        }
                        ((sec + 25) / 60).coerceAtLeast(0)
                    }
                    distM >= 0 -> {
                        val estSec = (distM.toDouble() / calibratedSpeedMps) + (stopsRem.coerceAtLeast(0) * 18.0)
                        ((estSec + 25.0) / 60.0).roundToInt().coerceIn(0, 120)
                    }
                    stopsRem >= 0 -> (stopsRem * 2).coerceIn(0, 90)
                    else -> null
                }
                if (mins != null) {
                    val monotonic = if (lastMin >= 0) maxOf(mins, lastMin + 1) else mins
                    lastMin = monotonic
                    slots.add(EtaSlot(minutes = monotonic, scheduled = false))
                }
            }
        }
        if (slots.isEmpty()) {
            val st = item.optJSONObject("stnState")
            val sec = st?.optInt("travelTime", -1) ?: -1
            if (sec >= 0) {
                slots.add(EtaSlot(minutes = ((sec + 25) / 60).coerceAtLeast(0), scheduled = false))
            }
        }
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

    /**
     * Computes live per-stop ETAs along an entire Shenzhen/Guangzhou bus line from:
     * 1. Exact server-predicted `travels[]` where present.
     * 2. Live GPS bus positions (`order`, `distanceToSc`, `speed`, `lat`/`lng`) combined with
     *    cumulative inter-stop distances along `stations[]`.
     * 3. Scheduled `preArrivalTime` or `preStartTimetableNew.action` fallback when no live buses are en route.
     */
    internal fun computeLineStopEtas(
        data: JSONObject,
        cityId: String = "",
        lineId: String = "",
        direction: String = "0",
    ): Map<String, List<EtaSlot>> {
        val stations = data.optJSONArray("stations") ?: return emptyMap()
        val buses = data.optJSONArray("buses") ?: JSONArray()
        val targetOrder = data.optInt("targetOrder", 1)
        val preMinutes = parseClockMinutesUntil(
            data.optString("preArrivalTime")
                .ifBlank { data.optJSONObject("line")?.optString("preArrivalTime").orEmpty() },
        )

        data class StInfo(val sId: String, val order: Int, val lat: Double, val lng: Double, val cumDistM: Double)
        val stList = ArrayList<StInfo>(stations.length())
        var cumM = 0.0
        var prevLat = 0.0
        var prevLng = 0.0
        for (i in 0 until stations.length()) {
            val s = stations.optJSONObject(i) ?: continue
            val sId = s.optString("sId").trim()
            if (sId.isBlank()) continue
            val ord = s.optInt("order", i + 1)
            val lat = s.optDouble("wgsLat", 0.0).takeIf { it != 0.0 } ?: s.optDouble("lat", 0.0)
            val lng = s.optDouble("wgsLng", 0.0).takeIf { it != 0.0 } ?: s.optDouble("lng", 0.0)
            val segM = s.optDouble("distanceToSp", -1.0)
            if (i > 0) {
                cumM += when {
                    segM > 10.0 -> segM
                    lat != 0.0 && lng != 0.0 && prevLat != 0.0 && prevLng != 0.0 ->
                        (haversineMeters(prevLat, prevLng, lat, lng) * 1.24).coerceAtLeast(150.0)
                    else -> 520.0
                }
            }
            if (lat != 0.0 && lng != 0.0) {
                prevLat = lat
                prevLng = lng
            }
            stList.add(StInfo(sId, ord, lat, lng, cumM))
        }
        val stByOrder = stList.associateBy { it.order }

        data class BusPos(
            val order: Int,
            val distToNextStopM: Double,
            val speedMps: Double,
            val state: Int,
            val travelSecByOrder: Map<Int, Int>,
        )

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
                val distSc = b.optDouble("distanceToSc", 0.0).coerceAtLeast(0.0)
                val rawSpd = b.optDouble("speed", 0.0)
                // Blend live GPS speed with typical urban bus speed (4.6 m/s) for stable multi-stop projection
                val effSpd = if (rawSpd in 1.5..18.0) (rawSpd * 0.45 + 4.6 * 0.55).coerceIn(2.8, 8.5) else 4.6
                add(BusPos(ord, distSc, effSpd, b.optInt("state", 0), travels))
            }
        }

        // If no live GPS buses are currently running on the route, pull next scheduled departures from timetable
        val scheduledOriginMins = if (busList.isEmpty() && preMinutes == null && cityId.isNotBlank() && lineId.isNotBlank()) {
            val lineNo = data.optJSONObject("line")?.optString("lineNo").orEmpty()
            fetchTimetableMinutesUntil(cityId, lineId, lineNo, direction)
        } else {
            emptyList()
        }

        val result = HashMap<String, List<EtaSlot>>(stList.size)
        for (st in stList) {
            val ord = st.order
            val liveMins = busList.mapNotNull { bus ->
                bus.travelSecByOrder[ord]?.let { sec -> ((sec + 25) / 60).coerceAtLeast(0) }
                    ?: if (bus.order in 1..ord) {
                        val stopsAway = ord - bus.order
                        if (stopsAway == 0) {
                            if (bus.state == 1 || bus.distToNextStopM < 90.0) 0
                            else ((bus.distToNextStopM / bus.speedMps + 20.0) / 60.0).roundToInt().coerceAtLeast(1)
                        } else {
                            val busStopCum = stByOrder[bus.order]?.cumDistM ?: 0.0
                            val remainingM = (st.cumDistM - busStopCum + bus.distToNextStopM).coerceAtLeast(stopsAway * 220.0)
                            val dwellSec = stopsAway * 22.0
                            val sec = remainingM / bus.speedMps + dwellSec
                            ((sec + 25.0) / 60.0).roundToInt().coerceIn(1, 150)
                        }
                    } else {
                        null
                    }
            }.sorted().take(3)

            val slots = when {
                liveMins.isNotEmpty() -> liveMins.map { EtaSlot(it, scheduled = false) }
                preMinutes != null && ord >= targetOrder -> {
                    val baseCum = stByOrder[targetOrder]?.cumDistM ?: 0.0
                    val extraM = (st.cumDistM - baseCum).coerceAtLeast(0.0)
                    val extraStops = (ord - targetOrder).coerceAtLeast(0)
                    val deltaMin = ((extraM / 4.6 + extraStops * 22.0) / 60.0).roundToInt()
                    listOf(EtaSlot(minutes = (preMinutes + deltaMin).coerceAtMost(180), scheduled = true))
                }
                scheduledOriginMins.isNotEmpty() -> {
                    val travelFromOriginMin = ((st.cumDistM / 4.6 + (ord - 1).coerceAtLeast(0) * 20.0) / 60.0).roundToInt()
                    scheduledOriginMins.map { dep ->
                        EtaSlot(minutes = (dep + travelFromOriginMin).coerceAtMost(180), scheduled = true)
                    }
                }
                else -> listOf(EtaSlot(null, false))
            }
            result[st.sId] = slots
        }
        return result
    }

    private fun parseMinutesOfDay(raw: String?): Int? {
        val text = raw?.trim().orEmpty()
        val match = Regex("""(\d{1,2}):(\d{2})""").find(text) ?: return null
        val hh = match.groupValues[1].toIntOrNull() ?: return null
        val mm = match.groupValues[2].toIntOrNull() ?: return null
        if (hh !in 0..25 || mm !in 0..59) return null
        return hh * 60 + mm
    }

    /** Parses "13:46" or "14:22~14:32" in Asia/Shanghai (UTC+8) into minutes from now. */
    internal fun parseClockMinutesUntil(raw: String?): Int? {
        val text = raw?.trim().orEmpty()
        if (text.isBlank()) return null
        val matches = Regex("""(\d{1,2}):(\d{2})""").findAll(text).toList()
        if (matches.isEmpty()) return null
        val targetMin = if (matches.size >= 2) {
            val m1 = (matches[0].groupValues[1].toIntOrNull() ?: return null) * 60 +
                (matches[0].groupValues[2].toIntOrNull() ?: return null)
            val m2 = (matches[1].groupValues[1].toIntOrNull() ?: return null) * 60 +
                (matches[1].groupValues[2].toIntOrNull() ?: return null)
            val m2Adj = if (m2 < m1) m2 + 24 * 60 else m2
            ((m1 + m2Adj) / 2) % (24 * 60)
        } else {
            val hh = matches[0].groupValues[1].toIntOrNull() ?: return null
            val mm = matches[0].groupValues[2].toIntOrNull() ?: return null
            if (hh !in 0..23 || mm !in 0..59) return null
            hh * 60 + mm
        }
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"))
        val nowMins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        var diff = targetMin - nowMins
        if (diff < -12 * 60) diff += 24 * 60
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

    fun lineName(code: String): String {
        for (city in byRegion.values) {
            city.lineNames[code]?.let { return it }
        }
        return code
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
        val qSimp = ZhConvert.toSimplified(q)
        return city.stations.filter { st ->
            st.name.lowercase().contains(q) ||
                st.nameTc.lowercase().contains(q) ||
                ZhConvert.toSimplified(st.nameTc).lowercase().contains(qSimp) ||
                st.nameEn.lowercase().contains(q) ||
                st.lineNames.any { it.lowercase().contains(q) || ZhConvert.toSimplified(it).lowercase().contains(qSimp) }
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
 * Official per-line, per-station, per-direction first/last train schedule engine for
 * Guangzhou & Shenzhen Metro backed by:
 * 1. Live Amap Subway official JSON (`4401_info_guangzhou.json` / `4403_info_shenzhen.json`),
 *    indexed by exact Amap line ID (`ls` matching `metro_seed.json`) so interchange stations
 *    never mix schedules across lines.
 * 2. Live Chelaile `subwayV2Lines` data ingested opportunistically from `encryptedHomePage`.
 * 3. Line-specific published weekday/weekend peak, off-peak, and late-night headways anchored
 *    directly to each station's official first train departure time.
 */
object MainlandMetroSchedule {
    private const val UA = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    internal data class ServiceWindow(val firstMin: Int, val lastMin: Int)

    private val loadedRegions = ConcurrentHashMap<TransitRegion, Boolean>()
    // Most-specific: "<region>|<lineId>|<normStation>|<normDest>" -> ServiceWindow
    private val windowsByLineStDest = ConcurrentHashMap<String, ServiceWindow>()
    // Line-scoped: "<region>|<lineId>|<normStation>" -> ServiceWindow
    private val windowsByLineSt = ConcurrentHashMap<String, ServiceWindow>()
    // Cross-line fallback: "<region>|<normStation>|<normDest>" -> ServiceWindow
    private val windowsByStDest = ConcurrentHashMap<String, ServiceWindow>()
    // Station fallback: "<region>|<normStation>" -> ServiceWindow
    private val windowsBySt = ConcurrentHashMap<String, ServiceWindow>()

    /** Opportunistically ingests live first/last train windows from Chelaile `subwayV2Lines`. */
    internal fun ingestChelaileSubway(region: TransitRegion, stationName: String, subwayLines: JSONArray?) {
        if (subwayLines == null || stationName.isBlank()) return
        val normSt = normKey(stationName)
        for (i in 0 until subwayLines.length()) {
            val item = subwayLines.optJSONObject(i) ?: continue
            val sublines = item.optJSONArray("sublines") ?: continue
            for (j in 0 until sublines.length()) {
                val sub = sublines.optJSONObject(j) ?: continue
                val ft = parseHhMm(sub.optString("firstTime")) ?: continue
                val lt = parseHhMm(sub.optString("lastTime")) ?: continue
                val adjLt = if (lt < ft) lt + 24 * 60 else lt
                val win = ServiceWindow(ft, adjLt)
                val destName = sub.optString("destName").trim()
                if (destName.isNotBlank()) {
                    windowsByStDest.putIfAbsent("${region.name}|$normSt|${normKey(destName)}", win)
                }
                windowsBySt.putIfAbsent("${region.name}|$normSt", win)
            }
        }
    }

    suspend fun ensureLoaded(region: TransitRegion) = withContext(Dispatchers.IO) {
        if (region != TransitRegion.GZ && region != TransitRegion.SZ) return@withContext
        if (loadedRegions[region] == true) return@withContext
        val (adcode, slug) = when (region) {
            TransitRegion.GZ -> "4401" to "guangzhou"
            TransitRegion.SZ -> "4403" to "shenzhen"
            TransitRegion.HK -> return@withContext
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
                            val lineId = d.optString("ls").trim()
                            val destId = d.optString("n").trim()
                            val destName = stationIdToName[destId].orEmpty()
                            val normDest = if (destName.isNotBlank()) normKey(destName) else ""
                            if (lineId.isNotBlank() && normDest.isNotBlank()) {
                                windowsByLineStDest["${region.name}|$lineId|$normSt|$normDest"] = win
                            }
                            if (lineId.isNotBlank()) {
                                windowsByLineSt.putIfAbsent("${region.name}|$lineId|$normSt", win)
                            }
                            if (normDest.isNotBlank()) {
                                windowsByStDest["${region.name}|$normSt|$normDest"] = win
                            }
                            windowsBySt.putIfAbsent("${region.name}|$normSt", win)
                        }
                    }
                }
            }
            loadedRegions[region] = true
        } catch (_: Exception) {
            // Keep Chelaile / offline fallback active; retry on next refresh if needed.
        }
    }

    internal fun seedWindowForTest(
        region: TransitRegion,
        lineId: String,
        stationName: String,
        destName: String,
        firstMin: Int,
        lastMin: Int,
    ) {
        val win = ServiceWindow(firstMin, if (lastMin < firstMin) lastMin + 24 * 60 else lastMin)
        val normSt = normKey(stationName)
        val normDest = normKey(destName)
        windowsByLineStDest["${region.name}|$lineId|$normSt|$normDest"] = win
        windowsByLineSt["${region.name}|$lineId|$normSt"] = win
    }

    internal fun resolveWindow(
        region: TransitRegion,
        lineCode: String,
        stationName: String,
        destName: String,
    ): ServiceWindow {
        val lineId = lineCode.substringAfter(":", "").trim()
        val normSt = normKey(stationName)
        val normDest = normKey(destName)
        if (lineId.isNotBlank()) {
            windowsByLineStDest["${region.name}|$lineId|$normSt|$normDest"]?.let { return it }
            windowsByLineSt["${region.name}|$lineId|$normSt"]?.let { return it }
        }
        windowsByStDest["${region.name}|$normSt|$normDest"]?.let { return it }
        windowsBySt["${region.name}|$normSt"]?.let { return it }
        return ServiceWindow(firstMin = 6 * 60 + 10, lastMin = 23 * 60 + 15)
    }

    fun scheduledMinutes(
        region: TransitRegion,
        lineCode: String,
        lineName: String,
        stationName: String,
        destName: String,
        stopIndex: Int = 0,
        calendar: Calendar = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")),
    ): List<Int> {
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val minute = calendar.get(Calendar.MINUTE)
        val dow = calendar.get(Calendar.DAY_OF_WEEK)
        val isWeekend = dow == Calendar.SATURDAY || dow == Calendar.SUNDAY
        var nowMin = hour * 60 + minute
        // Treat 00:00..01:30 as late-night continuation of previous service day
        if (nowMin < 90) nowMin += 24 * 60

        val win = resolveWindow(region, lineCode, stationName, destName)
        val headway = headwayMinutes(region, lineCode, lineName, hour, minute, isWeekend)

        // Before first train (within 90 min of opening)
        if (nowMin < win.firstMin) {
            val wait = win.firstMin - nowMin
            if (wait > 90) return emptyList()
            return listOf(wait, wait + headway, wait + headway * 2)
        }
        // After last train
        if (nowMin > win.lastMin) return emptyList()

        // Anchor directly to this station's official first train time (win.firstMin)
        val elapsed = nowMin - win.firstMin
        val rem = (headway - (elapsed % headway)) % headway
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

    private fun headwayMinutes(
        region: TransitRegion,
        lineCode: String,
        lineName: String,
        hour: Int,
        minute: Int,
        isWeekend: Boolean,
    ): Int {
        val minsOfDay = hour * 60 + minute
        val isPeak = !isWeekend && (
            (minsOfDay in (7 * 60 + 30)..(9 * 60 + 30)) ||
                (minsOfDay in (17 * 60 + 30)..(19 * 60 + 30))
            )
        val isLate = minsOfDay >= 21 * 60 + 30 || minsOfDay < 6 * 60
        val num = Regex("""(\d+)""").find(lineName)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val upper = "$lineCode $lineName".uppercase()
        return when (region) {
            TransitRegion.GZ -> when {
                upper.contains("APM") -> if (isPeak) 4 else if (isLate) 7 else 5
                upper.contains("广佛") || upper.contains("廣佛") -> if (isPeak) 4 else if (isLate) 7 else 5
                num in setOf(1, 2, 3, 5, 8) -> if (isPeak) 3 else if (isLate) 6 else 4
                num in setOf(4, 6, 7, 9, 11, 13) -> if (isPeak) 4 else if (isLate) 8 else 6
                num in setOf(14, 18, 21, 22) -> if (isPeak) 5 else if (isLate) 9 else 7
                else -> if (isPeak) 5 else if (isLate) 9 else 7
            }
            TransitRegion.SZ -> when {
                upper.contains("云巴") || upper.contains("雲巴") -> if (isPeak) 6 else if (isLate) 10 else 8
                num in setOf(1, 3, 4, 5) -> if (isPeak) 3 else if (isLate) 6 else 4
                num in setOf(2, 7, 8, 9, 10, 11, 12, 14) -> if (isPeak) 4 else if (isLate) 7 else 5
                num in setOf(6, 13, 16, 20) -> if (isPeak) 5 else if (isLate) 8 else 6
                else -> if (isPeak) 5 else if (isLate) 8 else 6
            }
            TransitRegion.HK -> 4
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
