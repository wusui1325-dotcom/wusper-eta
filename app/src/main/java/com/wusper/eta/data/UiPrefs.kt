package com.wusper.eta.data

import android.content.Context
import android.net.Uri
import java.io.File
import android.content.res.Configuration
import com.wusper.eta.boot.BootMeta
import com.wusper.eta.boot.FastBoot
import com.wusper.eta.boot.FastWallCache
import com.wusper.eta.ui.Ink
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

object UiPrefs {
    private const val RECENT_ROWS = "recent_route_rows"
    private const val FILE = "wusper_ui"
    private const val LANG = "lang"
    private const val LARGE = "large_text"
    private const val CONTRAST = "high_contrast"
    private const val MOTION = "reduce_motion"
    private const val BOLD_TEXT = "bold_text"
    private const val LARGE_TOUCH = "large_touch"
    private const val VOICE_ANNOUNCE = "voice_announce"
    private const val HAPTIC_FEEDBACK = "haptic_feedback"
    private const val COLOR_VISION = "color_vision_mode"
    private const val ROUTES = "route_fav"
    private const val ROUTE_ROWS = "route_fav_rows"
    private const val COLOR_THEME = "color_theme"
    private const val DESIGN_STYLE = "design_style"
    private const val ONBOARDING_DONE = "onboarding_done"
    private const val LIQUID_BG_MODE = "liquid_bg_mode"
    private const val UI_REORG = "ui_reorg"
    private const val SNAPSHOT_LANG = "snapshot_lang"
    private const val CUSTOM_BG_FILE = "liquid_glass_bg.img"
    const val HANT = "zh-TW"
    const val HANS = "zh-CN"
    const val EN = "en"

    /** Warms up SharedPreferences on a background thread during process boot. */
    fun preload(context: Context) {
        val lang = if (FastBoot.meta.validFromDisk) {
            FastBoot.meta.langTag()
        } else {
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(LANG, HANT) ?: HANT
        }
        TransitLocale.currentLang = lang
    }

    fun wrap(base: Context): Context {
        if (FastBoot.meta.validFromDisk) {
            TransitLocale.currentLang = FastBoot.meta.langTag()
            return FastBoot.wrapContext(base)
        }
        val lang = base.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(LANG, HANT) ?: HANT
        TransitLocale.currentLang = lang
        val locale = Locale.forLanguageTag(lang)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }

    fun language(context: Context): String =
        if (FastBoot.meta.validFromDisk) FastBoot.meta.langTag()
        else context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(LANG, HANT) ?: HANT

    fun snapshotLang(context: Context): String? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(SNAPSHOT_LANG, null)

    fun setSnapshotLang(context: Context, lang: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(SNAPSHOT_LANG, lang).apply()
    }

    fun loadIntoInk(context: Context) {
        val m = FastBoot.meta
        if (m.validFromDisk) {
            val lang = m.langTag()
            TransitLocale.currentLang = lang
            Ink.lang = lang
            Ink.textScale = if (m.largeText) 1.28f else 1f
            Ink.highContrast = m.highContrast
            Ink.reduceMotion = m.reduceMotion
            Ink.boldText = m.boldText
            Ink.largeTouch = m.largeTouch
            Ink.voiceAnnounce = m.voiceAnnounce
            Ink.hapticFeedback = m.hapticFeedback
            Ink.colorVisionMode = ColorVisionMode.entries.getOrElse(m.colorVisionOrd) { ColorVisionMode.Standard }
            Ink.colorTheme = ColorTheme.entries.getOrElse(m.colorThemeOrd) { ColorTheme.Mono }
            Ink.designStyle = DesignStyle.entries.getOrElse(m.designStyleOrd) { DesignStyle.Standard }
            Ink.liquidBgMode = LiquidBgMode.entries.getOrElse(m.liquidBgModeOrd) { LiquidBgMode.Random }
            Ink.liquidBgCustomVersion = m.customBgVersion
            Ink.uiReorg = m.uiReorg
            return
        }
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val lang = prefs.getString(LANG, HANT) ?: HANT
        TransitLocale.currentLang = lang
        Ink.lang = lang
        Ink.textScale = if (prefs.getBoolean(LARGE, false)) 1.28f else 1f
        Ink.highContrast = prefs.getBoolean(CONTRAST, false)
        Ink.reduceMotion = prefs.getBoolean(MOTION, false)
        Ink.boldText = prefs.getBoolean(BOLD_TEXT, false)
        Ink.largeTouch = prefs.getBoolean(LARGE_TOUCH, false)
        Ink.voiceAnnounce = prefs.getBoolean(VOICE_ANNOUNCE, false)
        Ink.hapticFeedback = prefs.getBoolean(HAPTIC_FEEDBACK, true)
        Ink.colorVisionMode = ColorVisionMode.fromKey(prefs.getString(COLOR_VISION, null))
        Ink.colorTheme = ColorTheme.fromKey(prefs.getString(COLOR_THEME, null))
        Ink.designStyle = DesignStyle.fromKey(prefs.getString(DESIGN_STYLE, null))
        Ink.liquidBgMode = LiquidBgMode.fromKey(prefs.getString(LIQUID_BG_MODE, null))
        Ink.uiReorg = prefs.getBoolean(UI_REORG, false)
    }

    fun uiReorg(context: Context): Boolean =
        if (FastBoot.meta.validFromDisk) FastBoot.meta.uiReorg
        else context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(UI_REORG, false)

    fun largeText(context: Context): Boolean =
        if (FastBoot.meta.validFromDisk) FastBoot.meta.largeText
        else context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(LARGE, false)

    fun highContrast(context: Context): Boolean =
        if (FastBoot.meta.validFromDisk) FastBoot.meta.highContrast
        else context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(CONTRAST, false)

    fun setUiReorg(context: Context, on: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(UI_REORG, on).apply()
        Ink.uiReorg = on
        FastBoot.updateMeta(context) { it.copy(uiReorg = on) }
        com.wusper.eta.widget.EtaWidgets.applyStyleToAll(context)
    }

    fun setLanguage(context: Context, tag: String) {
        TransitLocale.currentLang = tag
        Ink.lang = tag
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(LANG, tag).commit()
        FastBoot.updateMeta(context) { it.copy(langCode = BootMeta.langCodeOf(tag)) }
        com.wusper.eta.widget.EtaWidgets.applyStyleToAll(context)
    }

    fun colorTheme(context: Context): ColorTheme =
        if (FastBoot.meta.validFromDisk) ColorTheme.entries.getOrElse(FastBoot.meta.colorThemeOrd) { ColorTheme.Mono }
        else ColorTheme.fromKey(context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(COLOR_THEME, null))

    fun setColorTheme(context: Context, theme: ColorTheme) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(COLOR_THEME, theme.key).apply()
        Ink.colorTheme = theme
        FastBoot.updateMeta(context) { it.copy(colorThemeOrd = theme.ordinal) }
        com.wusper.eta.widget.EtaWidgets.applyStyleToAll(context)
    }

    fun designStyle(context: Context): DesignStyle =
        if (FastBoot.meta.validFromDisk) DesignStyle.entries.getOrElse(FastBoot.meta.designStyleOrd) { DesignStyle.Standard }
        else DesignStyle.fromKey(context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(DESIGN_STYLE, null))

    fun setDesignStyle(context: Context, style: DesignStyle) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(DESIGN_STYLE, style.key).apply()
        Ink.designStyle = style
        FastBoot.updateMeta(context) { it.copy(designStyleOrd = style.ordinal) }
        com.wusper.eta.widget.EtaWidgets.applyStyleToAll(context)
    }

    fun liquidBgMode(context: Context): LiquidBgMode =
        if (FastBoot.meta.validFromDisk) LiquidBgMode.entries.getOrElse(FastBoot.meta.liquidBgModeOrd) { LiquidBgMode.Random }
        else LiquidBgMode.fromKey(context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(LIQUID_BG_MODE, null))

    fun setLiquidBgMode(context: Context, mode: LiquidBgMode) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(LIQUID_BG_MODE, mode.key).apply()
        Ink.liquidBgMode = mode
        FastBoot.updateMeta(context) { it.copy(liquidBgModeOrd = mode.ordinal) }
        com.wusper.eta.widget.EtaWidgets.applyStyleToAll(context)
    }

    fun customBgFile(context: Context): File = File(context.filesDir, CUSTOM_BG_FILE)

    fun hasCustomBg(context: Context): Boolean {
        val f = customBgFile(context)
        return f.isFile && f.length() > 0L
    }

    /** Copies user-picked media into app-private storage so URI permissions never expire after reboot. */
    fun saveCustomBgFromUri(context: Context, uri: Uri): Boolean {
        return try {
            val tmp = File(context.filesDir, "$CUSTOM_BG_FILE.tmp")
            val dst = customBgFile(context)
            context.contentResolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().use { output -> input.copyTo(output, bufferSize = 32 * 1024) }
            } ?: return false
            if (tmp.length() <= 0L) {
                tmp.delete()
                return false
            }
            if (dst.exists()) dst.delete()
            if (!tmp.renameTo(dst)) {
                tmp.copyTo(dst, overwrite = true)
                tmp.delete()
            }
            FastWallCache.clearCustom(context)
            val nextVer = FastBoot.meta.customBgVersion + 1L
            FastBoot.updateMeta(context) { it.copy(hasCustomBg = true, customBgVersion = nextVer) }
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun onboardingDone(context: Context): Boolean =
        if (FastBoot.meta.validFromDisk) FastBoot.meta.onboardingDone
        else context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(ONBOARDING_DONE, false)

    fun setOnboardingDone(context: Context, done: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(ONBOARDING_DONE, done).apply()
        FastBoot.updateMeta(context) { it.copy(onboardingDone = done) }
    }

    fun setLargeText(context: Context, on: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(LARGE, on).apply()
        Ink.textScale = if (on) 1.28f else 1f
        FastBoot.updateMeta(context) { it.copy(largeText = on) }
        com.wusper.eta.widget.EtaWidgets.applyStyleToAll(context)
    }

    fun setHighContrast(context: Context, on: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(CONTRAST, on).apply()
        Ink.highContrast = on
        FastBoot.updateMeta(context) { it.copy(highContrast = on) }
        com.wusper.eta.widget.EtaWidgets.applyStyleToAll(context)
    }

    fun routeFavorites(context: Context): Set<String> {
        val rows = savedRoutes(context)
        if (rows.isNotEmpty()) return rows.map { it.id }.toSet()
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getStringSet(ROUTES, emptySet())?.toSet().orEmpty()
    }

    fun setRouteFavorites(context: Context, ids: Set<String>) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putStringSet(ROUTES, HashSet(ids)).apply()
    }

    fun savedRoutes(context: Context): List<FavRoute> {
        val raw = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(ROUTE_ROWS, null) ?: return emptyList()
        val arr = try {
            JSONArray(raw)
        } catch (_: Exception) {
            return emptyList()
        }
        val seen = LinkedHashSet<String>()
        return BusLocale.localizeFavs(buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val rawId = o.optString("id")
                if (rawId.isBlank()) continue
                val co = o.optString("co")
                val route = o.optString("route")
                val dir = o.optString("dir")
                val st = o.optString("st").ifBlank { "1" }
                val rid = o.optString("rid")
                val sid = o.optString("sid")
                val line = o.optString("line")
                val side = o.optString("side")
                val normalizedId = when {
                    rawId.startsWith("stop|") -> rawId
                    line.isNotBlank() && sid.isNotBlank() -> mtrStopFavId(line, side.ifBlank { "up" }, sid)
                    route.isNotBlank() && sid.isNotBlank() -> busStopFavId(co, route, dir, st, rid, sid)
                    else -> rawId
                }
                if (!seen.add(normalizedId)) continue
                add(
                    FavRoute(
                        id = normalizedId,
                        title = o.optString("title"),
                        dest = o.optString("dest"),
                        stopName = o.optString("stop"),
                        co = co,
                        route = route,
                        dir = dir,
                        serviceType = st,
                        routeId = rid,
                        region = o.optString("region"),
                        stopId = sid,
                        line = line,
                        side = side,
                    ),
                )
            }
        })
    }

    fun setSavedRoutes(context: Context, routes: List<FavRoute>) {
        val arr = JSONArray()
        routes.forEach { route ->
            arr.put(
                JSONObject()
                    .put("id", route.id)
                    .put("title", route.title)
                    .put("dest", route.dest)
                    .put("stop", route.stopName)
                    .put("co", route.co)
                    .put("route", route.route)
                    .put("dir", route.dir)
                    .put("st", route.serviceType)
                    .put("rid", route.routeId)
                    .put("region", route.region)
                    .put("sid", route.stopId)
                    .put("line", route.line)
                    .put("side", route.side),
            )
        }
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(ROUTE_ROWS, arr.toString()).apply()
    }

    fun recentRoutes(context: Context): List<FavRoute> {
        val raw = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(RECENT_ROWS, null) ?: return emptyList()
        val arr = try {
            JSONArray(raw)
        } catch (_: Exception) {
            return emptyList()
        }
        val seen = LinkedHashSet<String>()
        return BusLocale.localizeFavs(buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isBlank() || !seen.add(id)) continue
                add(
                    FavRoute(
                        id = id,
                        title = o.optString("title"),
                        dest = o.optString("dest"),
                        stopName = o.optString("stop"),
                        co = o.optString("co"),
                        route = o.optString("route"),
                        dir = o.optString("dir"),
                        serviceType = o.optString("st").ifBlank { "1" },
                        routeId = o.optString("rid"),
                        region = o.optString("region"),
                        stopId = o.optString("sid"),
                        line = o.optString("line"),
                        side = o.optString("side"),
                    ),
                )
            }
        })
    }

    fun setRecentRoutes(context: Context, routes: List<FavRoute>) {
        val arr = JSONArray()
        routes.take(10).forEach { route ->
            arr.put(
                JSONObject()
                    .put("id", route.id)
                    .put("title", route.title)
                    .put("dest", route.dest)
                    .put("stop", route.stopName)
                    .put("co", route.co)
                    .put("route", route.route)
                    .put("dir", route.dir)
                    .put("st", route.serviceType)
                    .put("rid", route.routeId)
                    .put("region", route.region)
                    .put("sid", route.stopId)
                    .put("line", route.line)
                    .put("side", route.side),
            )
        }
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(RECENT_ROWS, arr.toString()).apply()
    }

    fun setReduceMotion(context: Context, on: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(MOTION, on).apply()
        Ink.reduceMotion = on
        FastBoot.updateMeta(context) { it.copy(reduceMotion = on) }
    }

    fun setBoldText(context: Context, on: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(BOLD_TEXT, on).apply()
        Ink.boldText = on
        FastBoot.updateMeta(context) { it.copy(boldText = on) }
    }

    fun setLargeTouch(context: Context, on: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(LARGE_TOUCH, on).apply()
        Ink.largeTouch = on
        FastBoot.updateMeta(context) { it.copy(largeTouch = on) }
    }

    fun setVoiceAnnounce(context: Context, on: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(VOICE_ANNOUNCE, on).apply()
        Ink.voiceAnnounce = on
        FastBoot.updateMeta(context) { it.copy(voiceAnnounce = on) }
    }

    fun setHapticFeedback(context: Context, on: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(HAPTIC_FEEDBACK, on).apply()
        Ink.hapticFeedback = on
        FastBoot.updateMeta(context) { it.copy(hapticFeedback = on) }
    }

    fun setColorVisionMode(context: Context, mode: ColorVisionMode) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(COLOR_VISION, mode.key).apply()
        Ink.colorVisionMode = mode
        FastBoot.updateMeta(context) { it.copy(colorVisionOrd = mode.ordinal) }
    }
}
