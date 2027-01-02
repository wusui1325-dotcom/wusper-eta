package com.wusper.eta.data

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Lightweight accessibility voice announcer (Text-to-Speech) & tactile haptic feedback controller.
 * Matches the app's active language (Cantonese HK / Mandarin CN / English) and speaks clean,
 * concise arrival readouts without any external dependencies.
 */
object TransitSpeech {
    @Volatile
    private var tts: TextToSpeech? = null
    @Volatile
    private var ready: Boolean = false
    @Volatile
    private var pendingText: String? = null
    @Volatile
    private var pendingLang: String = UiPrefs.HANT

    fun speak(context: Context, text: String, langTag: String = TransitLocale.currentLang) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val appCtx = context.applicationContext
        synchronized(this) {
            val existing = tts
            if (existing != null && ready) {
                applyLocale(existing, langTag)
                existing.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "eta_${System.currentTimeMillis()}")
                return
            }
            pendingText = clean
            pendingLang = langTag
            if (existing == null) {
                tts = TextToSpeech(appCtx) { status ->
                    synchronized(this) {
                        ready = (status == TextToSpeech.SUCCESS)
                        val engine = tts
                        val queued = pendingText
                        val queuedLang = pendingLang
                        pendingText = null
                        if (ready && engine != null && !queued.isNullOrBlank()) {
                            applyLocale(engine, queuedLang)
                            engine.speak(queued, TextToSpeech.QUEUE_FLUSH, null, "eta_${System.currentTimeMillis()}")
                        }
                    }
                }
            }
        }
    }

    fun stop() {
        synchronized(this) {
            pendingText = null
            try {
                tts?.stop()
            } catch (_: Throwable) {
            }
        }
    }

    private fun applyLocale(engine: TextToSpeech, langTag: String) {
        val candidates = when (langTag) {
            UiPrefs.HANS -> listOf(Locale.SIMPLIFIED_CHINESE, Locale.CHINESE)
            UiPrefs.EN -> listOf(Locale.US, Locale.UK, Locale.ENGLISH)
            else -> listOf(Locale.forLanguageTag("zh-HK"), Locale.TRADITIONAL_CHINESE, Locale.CHINESE)
        }
        for (loc in candidates) {
            val res = try {
                engine.isLanguageAvailable(loc)
            } catch (_: Throwable) {
                TextToSpeech.LANG_NOT_SUPPORTED
            }
            if (res >= TextToSpeech.LANG_AVAILABLE) {
                try {
                    engine.language = loc
                } catch (_: Throwable) {
                }
                return
            }
        }
    }

    /** Formats a spoken arrival summary suitable for TTS / TalkBack across zh-TW, zh-CN, and en. */
    fun formatEtaAnnouncement(
        routeLabel: String,
        stopName: String,
        dest: String,
        minutes: List<Int>,
        scheduled: Boolean,
        langTag: String = TransitLocale.currentLang,
    ): String {
        val cleanRoute = routeLabel.trim()
        val cleanStop = stopName.trim()
        val cleanDest = dest.trim()
        return when (langTag) {
            UiPrefs.EN -> {
                val head = buildString {
                    if (cleanRoute.isNotEmpty()) append("Route $cleanRoute")
                    if (cleanDest.isNotEmpty()) append(" towards $cleanDest")
                    if (cleanStop.isNotEmpty()) append(" at $cleanStop")
                }
                if (minutes.isEmpty()) {
                    "$head. No upcoming departures."
                } else {
                    val mins = minutes.take(3).joinToString(", ") { m ->
                        if (m <= 0) "arriving now" else "$m minutes"
                    }
                    val tag = if (scheduled) "scheduled " else ""
                    "$head, next ${tag}arrival in $mins."
                }
            }
            UiPrefs.HANS -> {
                val head = buildString {
                    if (cleanRoute.isNotEmpty()) append("${cleanRoute}路")
                    if (cleanDest.isNotEmpty()) append("，往$cleanDest")
                    if (cleanStop.isNotEmpty()) append("，$cleanStop")
                }
                if (minutes.isEmpty()) {
                    "$head，暂无班次预报。"
                } else {
                    val mins = minutes.take(3).joinToString("、") { m ->
                        if (m <= 0) "即将进站" else "${m}分钟"
                    }
                    val tag = if (scheduled) "预定班次" else "预计"
                    "$head，${tag}${mins}后到站。"
                }
            }
            else -> {
                val head = buildString {
                    if (cleanRoute.isNotEmpty()) append("${cleanRoute}號線")
                    if (cleanDest.isNotEmpty()) append("，往$cleanDest")
                    if (cleanStop.isNotEmpty()) append("，$cleanStop")
                }
                if (minutes.isEmpty()) {
                    "$head，暫無班次資料。"
                } else {
                    val mins = minutes.take(3).joinToString("、") { m ->
                        if (m <= 0) "即將到站" else "${m}分鐘"
                    }
                    val tag = if (scheduled) "預定班次" else "預計"
                    "$head，${tag}${mins}後到站。"
                }
            }
        }
    }
}

/** Tactile confirmation & imminent-arrival haptic feedback respecting user accessibility preference. */
object TransitHaptics {
    fun confirm(context: Context, enabled: Boolean) {
        if (!enabled) return
        vibrate(context, effectId = VibrationEffect.EFFECT_CLICK, fallbackMs = 14L)
    }

    fun strong(context: Context, enabled: Boolean) {
        if (!enabled) return
        vibrate(context, effectId = VibrationEffect.EFFECT_DOUBLE_CLICK, fallbackMs = 28L)
    }

    private fun vibrate(context: Context, effectId: Int, fallbackMs: Long) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(VibrationEffect.createPredefined(effectId))
            } else {
                vibrator.vibrate(VibrationEffect.createOneShot(fallbackMs, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        } catch (_: Throwable) {
        }
    }
}
