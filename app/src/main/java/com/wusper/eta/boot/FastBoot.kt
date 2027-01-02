package com.wusper.eta.boot

import android.content.Context
import android.content.res.Configuration
import android.os.Process
import android.os.SystemClock
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Ultra-lean zero-Compose cold-start coordinator invoked directly from [com.wusper.eta.WusperApp.attachBaseContext]
 * — the very first app instruction executed after Zygote fork (eliminating all ContentProviders!).
 *
 * Strictly forbids importing Compose, Coroutines, OkHttp, LiquidGlass, JSON, or java.time so ART
 * executes Frame 0 from a tiny primary-DEX footprint in < 50ms.
 */
object FastBoot {
    @Volatile
    var bootStartMs: Long = 0L
        private set

    @Volatile
    var sessionRandomBgIndex: Int = 0
        private set

    @Volatile
    var meta: BootMeta = BootMeta()

    @Volatile
    var homeFrame: HomeFrame? = null

    @Volatile
    var metaMs: Long = 0L
        private set

    @Volatile
    var homeMs: Long = 0L
        private set

    @Volatile
    var wallMs: Long = 0L
        private set

    @Volatile
    var postFrame0Hook: ((Context) -> Unit)? = null

    private val kicked = AtomicBoolean(false)
    private val homeReady = CountDownLatch(1)
    private val firstFrameDrawn = CountDownLatch(1)

    fun kickoff(base: Context) {
        if (!kicked.compareAndSet(false, true)) return
        bootStartMs = Process.getStartElapsedRealtime()
        sessionRandomBgIndex = ((SystemClock.elapsedRealtimeNanos() ushr 4).toInt() and 1)

        val t0 = SystemClock.elapsedRealtime()
        val diskMeta = BootMeta.readSync(base)
        val resolvedMeta = if (diskMeta != null) {
            diskMeta
        } else {
            val legacyXml = File(base.dataDir, "shared_prefs/wusper_ui.xml")
            if (legacyXml.isFile && legacyXml.length() > 0L) {
                migrateFromLegacyPrefs(base)
            } else {
                BootMeta()
            }
        }
        meta = resolvedMeta
        metaMs = SystemClock.elapsedRealtime() - t0

        // Single lean background thread: reads ~1.5 KB home_frame.bin (~0.2ms) + fast wallpaper cache (~0.3–5ms),
        // then waits for Frame 0 commit before running heavier board/shader/network warmups.
        Thread({
            val h0 = SystemClock.elapsedRealtime()
            try {
                homeFrame = HomeFrameCache.readSync(base, resolvedMeta.langCode)
            } catch (_: Throwable) {
            } finally {
                homeMs = SystemClock.elapsedRealtime() - h0
                homeReady.countDown()
            }

            if (resolvedMeta.wantsWallpaper) {
                val w0 = SystemClock.elapsedRealtime()
                try {
                    FastWallCache.preload(base, resolvedMeta, sessionRandomBgIndex)
                } catch (_: Throwable) {
                } finally {
                    wallMs = SystemClock.elapsedRealtime() - w0
                }
            }

            // Never contend with Main UI Thread during Frame 0 measure/layout/draw.
            try {
                firstFrameDrawn.await(250L, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
            }

            try {
                postFrame0Hook?.invoke(base)
            } catch (_: Throwable) {
            }
        }, "wusper-fast-boot").apply {
            priority = Thread.NORM_PRIORITY
            start()
        }
    }

    /** Zero-SharedPreferences locale wrapper using already-loaded 1-byte [meta.langCode]. */
    fun wrapContext(base: Context): Context {
        val tag = meta.langTag()
        val target = Locale.forLanguageTag(tag)
        Locale.setDefault(target)
        val current = base.resources.configuration.locales[0]
        if (current != null &&
            current.language == target.language &&
            current.country == target.country &&
            current.script == target.script
        ) {
            return base
        }
        val config = Configuration(base.resources.configuration)
        config.setLocale(target)
        return base.createConfigurationContext(config)
    }

    /**
     * Returns pre-loaded [HomeFrame] immediately if ready; waits up to [maxWaitMs] (typically <0.5ms)
     * so returning users NEVER see a Central-to-real-location flash on Frame 0.
     */
    fun awaitHomeFrameQuick(maxWaitMs: Long = 3L): HomeFrame {
        homeFrame?.let { return it }
        try {
            homeReady.await(maxWaitMs, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
        }
        return homeFrame ?: HomeFrameCache.defaultCentral(meta.langCode, meta.lastTabOrd)
    }

    fun notifyFirstFrameDrawn() {
        firstFrameDrawn.countDown()
    }

    fun updateMeta(context: Context, transform: (BootMeta) -> BootMeta) {
        val next = transform(meta).copy(validFromDisk = true)
        meta = next
        BootMeta.writeAtomic(context, next)
    }

    fun clearForLanguage(context: Context) {
        homeFrame = null
        HomeFrameCache.clear(context)
    }

    /** One-time migration for users upgrading from v1.0.26 (which only had SharedPreferences XML). */
    private fun migrateFromLegacyPrefs(context: Context): BootMeta {
        return try {
            val prefs = context.getSharedPreferences("wusper_ui", Context.MODE_PRIVATE)
            val lang = BootMeta.langCodeOf(prefs.getString("lang", "zh-TW"))
            val style = when (prefs.getString("design_style", null)) {
                "frameless" -> BootMeta.STYLE_FRAMELESS
                "simple_elder" -> BootMeta.STYLE_ELDER
                "material" -> BootMeta.STYLE_MATERIAL
                "liquid_glass" -> BootMeta.STYLE_LIQUID_GLASS
                "editorial_paper" -> BootMeta.STYLE_EDITORIAL_PAPER
                else -> BootMeta.STYLE_STANDARD
            }
            val theme = when (prefs.getString("color_theme", null)) {
                "yellow_purple" -> BootMeta.THEME_YELLOW_PURPLE
                "google_ai_era" -> BootMeta.THEME_GOOGLE_AI
                "dreamy_violet_blue" -> BootMeta.THEME_DREAMY_VIOLET
                else -> BootMeta.THEME_MONO
            }
            val bg = when (prefs.getString("liquid_bg_mode", null)) {
                "crystal" -> BootMeta.BG_CRYSTAL
                "obsidian" -> BootMeta.BG_OBSIDIAN
                "custom" -> BootMeta.BG_CUSTOM
                "none" -> BootMeta.BG_NONE
                else -> BootMeta.BG_RANDOM
            }
            val colorVision = when (prefs.getString("color_vision_mode", null)) {
                "red_green" -> BootMeta.COLOR_VISION_RED_GREEN
                "blue_yellow" -> BootMeta.COLOR_VISION_BLUE_YELLOW
                else -> BootMeta.COLOR_VISION_STANDARD
            }
            val customFile = File(context.filesDir, "liquid_glass_bg.img")
            val migrated = BootMeta(
                langCode = lang,
                designStyleOrd = style,
                colorThemeOrd = theme,
                liquidBgModeOrd = bg,
                uiReorg = prefs.getBoolean("ui_reorg", false),
                onboardingDone = prefs.getBoolean("onboarding_done", false),
                largeText = prefs.getBoolean("large_text", false),
                highContrast = prefs.getBoolean("high_contrast", false),
                reduceMotion = prefs.getBoolean("reduce_motion", false),
                lastTabOrd = BootMeta.TAB_BUS,
                customBgVersion = 0L,
                hasCustomBg = customFile.isFile && customFile.length() > 0L,
                lastCustomBgDark = false,
                validFromDisk = true,
                boldText = prefs.getBoolean("bold_text", false),
                largeTouch = prefs.getBoolean("large_touch", false),
                voiceAnnounce = prefs.getBoolean("voice_announce", false),
                hapticFeedback = prefs.getBoolean("haptic_feedback", true),
                colorVisionOrd = colorVision,
            )
            BootMeta.writeAtomic(context, migrated)
            migrated
        } catch (_: Throwable) {
            BootMeta()
        }
    }
}
