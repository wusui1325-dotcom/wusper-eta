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
import androidx.compose.ui.graphics.toArgb
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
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
        val splash = installSplashScreen()
        // Zero-frame splash: never stall on a pre-draw hold or fade animation.
        splash.setKeepOnScreenCondition { false }
        splash.setOnExitAnimationListener { splashView -> splashView.remove() }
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
        val stageColor = if (Ink.isLiquidGlass) LiquidGlassPalettes.forTheme(barDark).stage else Ink.paper
        window.decorView.setBackgroundColor(stageColor.toArgb())
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val lightBars = !barDark
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = lightBars
            isAppearanceLightNavigationBars = lightBars
        }

        val onboardingDone = UiPrefs.onboardingDone(this)
        val waitStart = SystemClock.elapsedRealtime()
        val early = Boot.snapshotNow()
            ?: if (SnapshotStore.hasCache(this)) (Boot.awaitBoard(12L) ?: SnapshotStore.read(this)) else null
        val waitMs = SystemClock.elapsedRealtime() - waitStart
        val board = early ?: centralBoard()

        val existing = held
        val model = existing ?: AppModel(board, onboardingDone = onboardingDone).also {
            it.bootAt = android.os.Process.getStartElapsedRealtime()
            it.pendingBootSnapshot = false
            held = it
        }
        model.boardWaitMs = waitMs

        if (existing == null || !existing.started) {
            // Hydrate saved/recent routes on Frame 0 if Boot already read them or if the Saved/Search tab is active.
            if (Boot.localReady()) {
                model.applyLocalBoot(
                    null,
                    Boot.routeFav.orEmpty(),
                    Boot.savedRoutes.orEmpty(),
                    Boot.recentRoutes.orEmpty(),
                )
            } else if (board.tab == Tab.Saved || board.tab == Tab.Search) {
                val saved = UiPrefs.savedRoutes(this)
                val favIds = if (saved.isNotEmpty()) saved.map { it.id }.toSet() else UiPrefs.routeFavorites(this)
                model.applyLocalBoot(null, favIds, saved, UiPrefs.recentRoutes(this))
            }
        }

        model.openWidget(intent)
        model.splashReady = true
        // Kick GPS + live ETA network wave BEFORE setContent so requests fly in parallel with Frame-0 layout.
        model.start(applicationContext)
        setContent { Root(model) }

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
    }
}
