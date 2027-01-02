package com.wusper.eta

import com.wusper.eta.boot.BootMeta
import com.wusper.eta.boot.HomeFrame
import com.wusper.eta.boot.HomeFrameCache
import com.wusper.eta.boot.HomeRow
import com.wusper.eta.boot.InstantHomeView
import com.wusper.eta.data.EtaState
import com.wusper.eta.data.FavRoute
import com.wusper.eta.data.HomeFrameBuilder
import com.wusper.eta.data.MtrLine
import com.wusper.eta.data.MtrStop
import com.wusper.eta.data.MtrTrain
import com.wusper.eta.data.Route
import com.wusper.eta.data.Snapshot
import com.wusper.eta.data.Stop
import com.wusper.eta.data.Tab
import com.wusper.eta.data.TransitLocale
import com.wusper.eta.data.UiPrefs
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FastBootTest {

    @Test
    fun bootMetaBinaryRoundtripAndChecksum() {
        val original = BootMeta(
            langCode = BootMeta.LANG_EN,
            designStyleOrd = BootMeta.STYLE_LIQUID_GLASS,
            colorThemeOrd = BootMeta.THEME_DREAMY_VIOLET,
            liquidBgModeOrd = BootMeta.BG_CUSTOM,
            uiReorg = true,
            onboardingDone = true,
            largeText = true,
            highContrast = false,
            reduceMotion = true,
            lastTabOrd = BootMeta.TAB_MTR,
            customBgVersion = 42L,
            hasCustomBg = true,
            lastCustomBgDark = true,
            validFromDisk = true,
        )
        val bytes = original.encode()
        assertEquals(24, bytes.size)

        val decoded = BootMeta.decode(bytes)
        assertNotNull(decoded)
        assertEquals(original, decoded)

        // Corrupt a single bit -> checksum must reject it cleanly
        val corrupted = bytes.copyOf()
        corrupted[7] = (corrupted[7].toInt() xor 0x01).toByte()
        assertNull(BootMeta.decode(corrupted))
    }

    @Test
    fun bootMetaEditorialAndAccessibilityFlagsRoundtrip() {
        val original = BootMeta(
            langCode = BootMeta.LANG_HANT,
            designStyleOrd = BootMeta.STYLE_EDITORIAL_PAPER,
            colorThemeOrd = BootMeta.THEME_MONO,
            liquidBgModeOrd = BootMeta.BG_NONE,
            uiReorg = true,
            onboardingDone = true,
            largeText = true,
            highContrast = true,
            reduceMotion = false,
            lastTabOrd = BootMeta.TAB_BUS,
            customBgVersion = 0L,
            hasCustomBg = false,
            lastCustomBgDark = false,
            validFromDisk = true,
            boldText = true,
            largeTouch = true,
            voiceAnnounce = true,
            hapticFeedback = false,
            colorVisionOrd = BootMeta.COLOR_VISION_RED_GREEN,
        )
        val bytes = original.encode()
        assertEquals(24, bytes.size)

        val decoded = BootMeta.decode(bytes)
        assertNotNull(decoded)
        assertEquals(original, decoded)
        assertTrue(decoded!!.isEditorialPaper)
        assertTrue(decoded.boldText)
        assertTrue(decoded.largeTouch)
        assertTrue(decoded.voiceAnnounce)
        assertFalse(decoded.hapticFeedback)
        assertEquals(BootMeta.COLOR_VISION_RED_GREEN, decoded.colorVisionOrd)
    }

    @Test
    fun homeFrameBinaryRoundtripAndLocalizedFallback() {
        val frame = HomeFrame(
            langCode = BootMeta.LANG_HANT,
            tabOrd = BootMeta.TAB_BUS,
            totalBusRoutes = 14,
            nearestStop = "置地廣場",
            busRows = listOf(
                HomeRow("KMB|101|O|1||S1", "101", "KMB", "堅尼地城", "置地廣場", 42),
                HomeRow("CTB|12A|O|1||S2", "12A", "CTB", "麥當勞道", "遮打大廈", 58),
            ),
            mtrRows = listOf(
                HomeRow("CEN-ISL", "港島綫", "MTR", "柴灣", "中環", 87, "ISL"),
            ),
            savedRows = listOf(
                HomeRow("stop|bus|KMB|101|O|1||S1", "101", "KMB", "堅尼地城", "置地廣場", 0),
            ),
        )
        val encoded = HomeFrameCache.encode(frame)
        assertTrue(encoded.size < 2048)
        val decoded = HomeFrameCache.decode(encoded)
        assertEquals(frame, decoded)

        val enDefault = HomeFrameCache.defaultCentral(BootMeta.LANG_EN)
        assertEquals("The Landmark", enDefault.nearestStop)
        assertTrue(enDefault.busRows.isNotEmpty())
        assertTrue(enDefault.mtrRows.isNotEmpty())
    }

    @Test
    fun homeFrameBuilderFiltersTerminusAndSortsByDistance() {
        val prev = TransitLocale.currentLang
        try {
            TransitLocale.currentLang = UiPrefs.HANT
            val boarding = Route("KMB", "101", "O", "1", "堅尼地城", "STOP_A", "", "", EtaState.Ready, emptyList())
            val alighting = Route("KMB", "101", "I", "1", "觀塘(裕民坊)", "STOP_A", "", "", EtaState.Ready, emptyList())
            val snap = Snapshot(
                at = 0L,
                tab = Tab.Bus,
                lat = 0.0,
                lng = 0.0,
                radius = 400,
                openKey = "KMB|STOP_A",
                stops = listOf(
                    Stop("KMB|STOP_A", "KMB", "STOP_A", "觀塘(裕民坊)總站", 25, 0.0, 0.0, listOf(boarding, alighting)),
                ),
                mtr = listOf(
                    MtrStop("KWT", "觀塘", 120, 0.0, 0.0, listOf(MtrLine("KTL", "觀塘綫", listOf(MtrTrain(2, "調景嶺", false, "1")), emptyList()))),
                ),
                fav = emptyList(),
                recent = emptyList(),
                origin = null,
                dest = null,
                planMode = "transit",
                plan = null,
            )
            val saved = listOf(FavRoute("f1", "101", "堅尼地城", "觀塘", co = "KMB", route = "101"))
            val built = HomeFrameBuilder.build(snap, saved)
            assertEquals(1, built.busRows.size)
            assertEquals("堅尼地城", built.busRows[0].dest)
            assertEquals(1, built.mtrRows.size)
            assertEquals("KTL", built.mtrRows[0].lineCode)
            assertEquals(1, built.savedRows.size)
        } finally {
            TransitLocale.currentLang = prev
        }
    }

    @Test
    fun hkClockFormatterUsesExactUtcPlus8WithoutTzdb() {
        // 2026-01-01T00:00:00Z = 08:00 HKT
        assertEquals("08:00", InstantHomeView.formatHkClock(1_767_225_600_000L))
        // 2026-01-01T16:05:00Z = 00:05 HKT next day
        assertEquals("00:05", InstantHomeView.formatHkClock(1_767_283_500_000L))
        // 2026-01-01T15:59:00Z = 23:59 HKT
        assertEquals("23:59", InstantHomeView.formatHkClock(1_767_283_140_000L))
    }

    @Test
    fun frame0StartupFilesHaveZeroHeavyFrameworkImports() {
        val forbidden = listOf(
            "androidx.compose.",
            "androidx.activity.compose.",
            "kotlinx.coroutines.",
            "com.onemorethink.liquidglass.",
            "okhttp3.",
            "org.json.",
            "java.time.",
        )
        val roots = listOf(
            File("src/main/java/com/wusper/eta/WusperApp.kt"),
            File("src/main/java/com/wusper/eta/MainActivity.kt"),
            File("src/main/java/com/wusper/eta/boot/BootMeta.kt"),
            File("src/main/java/com/wusper/eta/boot/HomeFrameCache.kt"),
            File("src/main/java/com/wusper/eta/boot/FastWallCache.kt"),
            File("src/main/java/com/wusper/eta/boot/FastBoot.kt"),
            File("src/main/java/com/wusper/eta/boot/InstantPalette.kt"),
            File("src/main/java/com/wusper/eta/boot/InstantHomeView.kt"),
        )
        for (file in roots) {
            if (!file.exists()) continue
            val lines = file.readLines()
            for (line in lines) {
                val trimmed = line.trim()
                if (!trimmed.startsWith("import ")) continue
                for (bad in forbidden) {
                    assertFalse(
                        "Frame-0 cold-start file ${file.name} must not import $bad (found: $trimmed)",
                        trimmed.contains(bad),
                    )
                }
            }
        }
    }
}
