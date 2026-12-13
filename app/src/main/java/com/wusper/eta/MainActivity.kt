package com.wusper.eta

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.SnapshotStore
import com.wusper.eta.data.Tab
import com.wusper.eta.data.UiPrefs
import com.wusper.eta.data.centralBoard
import com.wusper.eta.ui.Ink
import com.wusper.eta.ui.LiquidBgCache
import com.wusper.eta.ui.LiquidGlassPalettes
import com.wusper.eta.ui.Root
import com.wusper.eta.ui.resolveBuiltInBgRes

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(UiPrefs.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Theme.WusperEta handles zero-icon, 0ms splash natively without core-splashscreen theme-swap overhead.
        super.onCreate(savedInstanceState)

        val nightMode = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        Ink.night = nightMode
        UiPrefs.loadIntoInk(this)

        // Match first-frame window stage & system bar icons to active wallpaper polarity (zero flash).
        val cachedBg = if (Ink.isLiquidGlass) {
            val builtInRes = resolveBuiltInBgRes(Ink.liquidBgMode)
            LiquidBgCache.cacheKeyFor(this, Ink.liquidBgMode, builtInRes, Ink.liquidBgCustomVersion, isGlass = true)
                ?.let { LiquidBgCache.peekBg(it) }
        } else {
            null
        }
        val barDark = if (Ink.isLiquidGlass) {
            LiquidBgCache.predictDark(Ink.liquidBgMode, nightMode, cachedBg)
        } else {
            nightMode
        }
        if (Ink.isLiquidGlass) {
            Ink.liquidDark = barDark
        }
        val stageColor = when {
            Ink.isLiquidGlass -> LiquidGlassPalettes.forTheme(barDark).stage
            Ink.uiReorg && !Ink.isStandard -> if (barDark) Color(0xFF0A0C12) else Color(0xFFF2F4F8)
            else -> Ink.paper
        }
        window.decorView.setBackgroundColor(stageColor.toArgb())
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val lightBars = !barDark
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = lightBars
            isAppearanceLightNavigationBars = lightBars
        }

        val onboardingDone = UiPrefs.onboardingDone(this)
        // Zero-wait Frame 0: pure volatile read, zero latch blocking and zero main-thread disk I/O!
        val early = Boot.snapshotNow()
        val board = early ?: centralBoard()

        val existing = held
        val model = existing ?: AppModel(board, onboardingDone = onboardingDone).also {
            it.bootAt = android.os.Process.getStartElapsedRealtime()
            it.pendingBootSnapshot = early == null && (Boot.fromCache || !Boot.boardDone())
            if (forceHomeOnRecreate) {
                forceHomeOnRecreate = false
                pendingSettingsSection = null
                it.tab = Tab.Bus
                it.showSettings = false
                it.settingsSection = null
                it.showMap = false
                it.detail = null
                it.widgetPage = false
            } else {
                pendingSettingsSection?.let { section ->
                    it.showSettings = true
                    it.settingsSection = section
                    pendingSettingsSection = null
                }
            }
            held = it
        }
        model.boardWaitMs = 0L

        if (existing == null || !existing.started) {
            // Hydrate saved/recent routes on Frame 0 only when already in memory (zero main-thread I/O).
            if (Boot.localReady()) {
                model.applyLocalBoot(
                    null,
                    Boot.routeFav.orEmpty(),
                    Boot.savedRoutes.orEmpty(),
                    Boot.recentRoutes.orEmpty(),
                )
            }
        }

        model.openWidget(intent)
        model.splashReady = true
        // Paint Frame 0 FIRST so LocationManager IPC and network coroutine launches NEVER stall first draw!
        setContent { Root(model) }
        val appCtx = applicationContext
        window.decorView.post {
            model.start(appCtx)
        }

        val observer = window.decorView.viewTreeObserver
        observer.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (window.decorView.viewTreeObserver.isAlive) {
                    window.decorView.viewTreeObserver.removeOnPreDrawListener(this)
                }
                Log.i(
                    TAG,
                    "first frame ${SystemClock.elapsedRealtime() - model.bootAt}ms parse ${Boot.parseMs}ms wait ${model.boardWaitMs}ms cache ${Boot.fromCache}",
                )
                Boot.notifyFirstFrameDrawn()
                window.decorView.post {
                    try {
                        reportFullyDrawn()
                    } catch (_: Exception) {
                    }
                }
                return true
            }
        })
    }

    override fun onStart() {
        super.onStart()
        // Sets foreground=true even before start(); start() then runs the first surface refresh once.
        held?.onForeground()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        held?.openWidget(intent)
    }

    override fun onStop() {
        held?.onBackground()
        held?.flush()
        super.onStop()
    }

    override fun onDestroy() {
        if (isFinishing) {
            held?.onBackground()
            held?.flush()
            held?.close()
            held = null
        }
        super.onDestroy()
    }

    companion object {
        private const val TAG = "WusperETA"
        private var held: AppModel? = null
        private var pendingSettingsSection: String? = null
        private var forceHomeOnRecreate: Boolean = false

        /** Drops cached model & language-bound snapshots so recreate() rebuilds all transit names in the new language. */
        fun resetForLanguage(context: Context, reopenSettingsSection: String? = null, forceHome: Boolean = false) {
            pendingSettingsSection = if (forceHome) null else reopenSettingsSection
            forceHomeOnRecreate = forceHome
            held?.onBackground()
            held?.close()
            held = null
            Boot.clearForLanguage()
            SnapshotStore.clear(context.applicationContext)
        }
    }
}
