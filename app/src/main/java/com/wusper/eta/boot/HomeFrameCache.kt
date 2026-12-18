package com.wusper.eta.boot

import android.content.Context
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Compact pre-computed display row rendered directly on Frame 0 by [com.wusper.eta.boot.InstantHomeView]
 * with ZERO Compose / Coroutines / Models.kt / Logic.kt class loading.
 */
data class HomeRow(
    val key: String,
    val route: String,
    val co: String,
    val dest: String,
    val stop: String,
    val meters: Int,
    val lineCode: String = "",
)

/**
 * Exact pre-filtered, pre-sorted, pre-localized homepage frame persisted alongside `board.bin`
 * (~1–2 KB total, reads in ~0.2ms) so Frame 0 immediately shows the user's real stops and routes
 * with ZERO Central-to-real-location jump.
 */
data class HomeFrame(
    val langCode: Int,
    val tabOrd: Int,
    val totalBusRoutes: Int,
    val nearestStop: String,
    val busRows: List<HomeRow>,
    val mtrRows: List<HomeRow>,
    val savedRows: List<HomeRow>,
)

object HomeFrameCache {
    private const val FILE_NAME = "home_frame.bin"
    private const val MAGIC = 0x57484631 // "WHF1"
    private const val VERSION = 1
    private const val MAX_BYTES = 32_768

    fun encode(frame: HomeFrame): ByteArray {
        val baos = ByteArrayOutputStream(2048)
        DataOutputStream(baos).use { out ->
            out.writeInt(MAGIC)
            out.writeByte(VERSION)
            out.writeByte(frame.langCode)
            out.writeByte(frame.tabOrd)
            out.writeShort(frame.totalBusRoutes.coerceIn(0, 500))
            out.writeUTF(frame.nearestStop)
            writeRows(out, frame.busRows.take(12))
            writeRows(out, frame.mtrRows.take(10))
            writeRows(out, frame.savedRows.take(8))
        }
        return baos.toByteArray()
    }

    fun decode(bytes: ByteArray): HomeFrame? {
        if (bytes.size < 12 || bytes.size > MAX_BYTES) return null
        return try {
            DataInputStream(ByteArrayInputStream(bytes)).use { inp ->
                if (inp.readInt() != MAGIC) return null
                if (inp.readUnsignedByte() != VERSION) return null
                val lang = inp.readUnsignedByte().coerceIn(0, 2)
                val tab = inp.readUnsignedByte().coerceIn(0, 4)
                val totalBus = inp.readUnsignedShort()
                val nearest = inp.readUTF()
                val bus = readRows(inp, 16)
                val mtr = readRows(inp, 12)
                val saved = readRows(inp, 12)
                HomeFrame(
                    langCode = lang,
                    tabOrd = tab,
                    totalBusRoutes = totalBus,
                    nearestStop = nearest,
                    busRows = bus,
                    mtrRows = mtr,
                    savedRows = saved,
                )
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun readSync(context: Context, expectedLangCode: Int): HomeFrame? {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.isFile) return null
        val len = file.length()
        if (len < 12L || len > MAX_BYTES.toLong()) return null
        return try {
            val frame = decode(file.readBytes()) ?: return null
            if (frame.langCode != expectedLangCode) null else frame
        } catch (_: Throwable) {
            null
        }
    }

    fun writeAtomic(context: Context, frame: HomeFrame) {
        try {
            val dir = context.filesDir
            if (!dir.exists()) dir.mkdirs()
            val tmp = File(dir, "$FILE_NAME.tmp")
            val dst = File(dir, FILE_NAME)
            val bytes = encode(frame)
            FileOutputStream(tmp).use { it.write(bytes) }
            if (!tmp.renameTo(dst)) {
                FileOutputStream(dst).use { it.write(bytes) }
                tmp.delete()
            }
        } catch (_: Throwable) {
        }
    }

    fun clear(context: Context) {
        try {
            File(context.filesDir, FILE_NAME).delete()
        } catch (_: Throwable) {
        }
    }

    /** Zero-dependency fallback matching [com.wusper.eta.data.centralBoard] for brand-new installs. */
    fun defaultCentral(langCode: Int, tabOrd: Int = BootMeta.TAB_BUS): HomeFrame {
        fun t(tc: String, sc: String, en: String): String = when (langCode) {
            BootMeta.LANG_HANS -> sc
            BootMeta.LANG_EN -> en
            else -> tc
        }
        val landmark = t("置地廣場", "置地广场", "The Landmark")
        val chater = t("遮打大廈, 遮打道", "遮打大厦, 遮打道", "Chater House, Chater Road")
        val pedder = t("畢打街環球大廈外", "毕打街环球大厦外", "Pedder Street outside World-Wide House")
        val alex = t("歷山大廈, 德輔道中", "历山大厦, 德辅道中", "Alexandra House, Des Voeux Rd C")
        val bus = listOf(
            HomeRow("KMB|N121|I|1||A5BF509DD18069D4", "N121", "KMB", t("中環(港澳碼頭)", "中环(港澳码头)", "Central (Macau Ferry)"), landmark, 34),
            HomeRow("KMB|101|O|1||3B487B85E3F07416", "101", "KMB", t("堅尼地城", "坚尼地城", "Kennedy Town"), landmark, 42),
            HomeRow("KMB|104|I|1||3B487B85E3F07416", "104", "KMB", t("堅尼地城", "坚尼地城", "Kennedy Town"), landmark, 42),
            HomeRow("KMB|SP10|O|1||18146B736D94B1EB", "SP10", "KMB", t("中環(港澳碼頭)", "中环(港澳码头)", "Central (Macau Ferry)"), t("中環(置地廣場)", "中环(置地广场)", "Central (Landmark)"), 42),
            HomeRow("CTB|12A|O|1||001024", "12A", "CTB", t("麥當勞道", "麦当劳道", "MacDonnell Road"), chater, 43),
            HomeRow("GMB|22|1|1|2000997|20000296", "22", "GMB", t("中環(交易廣場)", "中环(交易广场)", "Central (Exchange Square)"), pedder, 54),
            HomeRow("GMB|22S|1|1|2000999|20000296", "22S", "GMB", t("中環(中環碼頭)", "中环(中环码头)", "Central (Ferry Piers)"), pedder, 54),
            HomeRow("CTB|1|O|1||001050", "1", "CTB", t("跑馬地 (上)", "跑马地 (上)", "Happy Valley (Upper)"), alex, 58),
            HomeRow("CTB|10|O|1||001050", "10", "CTB", t("北角碼頭", "北角码头", "North Point Ferry Pier"), alex, 58),
        )
        val cen = t("中環", "中环", "Central")
        val hok = t("香港", "香港", "Hong Kong")
        val mtr = listOf(
            HomeRow("CEN-ISL", t("港島綫", "港岛线", "Island Line"), "MTR", "", cen, 87, "ISL"),
            HomeRow("CEN-TWL", t("荃灣綫", "荃湾线", "Tsuen Wan Line"), "MTR", "", cen, 87, "TWL"),
            HomeRow("HOK-AEL", t("機場快綫", "机场快线", "Airport Express"), "MTR", "", hok, 281, "AEL"),
            HomeRow("HOK-TCL", t("東涌綫", "东涌线", "Tung Chung Line"), "MTR", "", hok, 281, "TCL"),
        )
        return HomeFrame(
            langCode = langCode,
            tabOrd = tabOrd,
            totalBusRoutes = bus.size,
            nearestStop = landmark,
            busRows = bus,
            mtrRows = mtr,
            savedRows = emptyList(),
        )
    }

    private fun writeRows(out: DataOutputStream, rows: List<HomeRow>) {
        out.writeShort(rows.size)
        for (r in rows) {
            out.writeUTF(r.key)
            out.writeUTF(r.route)
            out.writeUTF(r.co)
            out.writeUTF(r.dest)
            out.writeUTF(r.stop)
            out.writeInt(r.meters)
            out.writeUTF(r.lineCode)
        }
    }

    private fun readRows(inp: DataInputStream, maxCount: Int): List<HomeRow> {
        val n = inp.readUnsignedShort().coerceAtMost(maxCount)
        if (n == 0) return emptyList()
        val list = ArrayList<HomeRow>(n)
        for (i in 0 until n) {
            list.add(
                HomeRow(
                    key = inp.readUTF(),
                    route = inp.readUTF(),
                    co = inp.readUTF(),
                    dest = inp.readUTF(),
                    stop = inp.readUTF(),
                    meters = inp.readInt(),
                    lineCode = inp.readUTF(),
                ),
            )
        }
        return list
    }
}
