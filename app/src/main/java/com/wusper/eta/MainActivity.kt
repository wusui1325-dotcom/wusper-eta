package com.wusper.eta

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.toArgb
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.UiPrefs
import com.wusper.eta.data.centralBoard
import com.wusper.eta.ui.Ink
import com.wusper.eta.ui.LiquidBgCache
import com.wusper.eta.ui.Root

class MainActivity : ComponentActivity() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var contentAttached = false

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(UiPrefs.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        val nightMode = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        Ink.night = nightMode
        UiPrefs.loadIntoInk(this)
        window.decorView.setBackgroundColor(Ink.paper.toArgb())
        val onboardingDone = UiPrefs.onboardingDone(this)
        val early = Boot.snapshotNow()
        val board = early ?: centralBoard()
        val existing = held
        val model = existing ?: AppModel(board, onboardingDone = onboardingDone).also {
            it.bootAt = android.os.Process.getStartElapsedRealtime()
            it.pendingBootSnapshot = (early == null)
            held = it
        }
        model.boardWaitMs = 0L
        // Keep the blank system splash only until the real content frame is ready to draw.
        // Do not wait for network ETAs — first content frame shows Loading for arrivals.
        splash.setKeepOnScreenCondition { !model.splashReady }
        // Content is already drawn behind the splash: remove immediately, no fade that keeps covering it.
        splash.setOnExitAnimationListener { splashView -> splashView.remove() }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // Match first-frame status/nav icons to liquid-glass wallpaper polarity when that style is active.
        val barDark = if (Ink.isLiquidGlass) {
            LiquidBgCache.predictDark(Ink.liquidBgMode, nightMode, null)
        } else {
            nightMode
        }
        val lightBars = !barDark
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = lightBars
            isAppearanceLightNavigationBars = lightBars
        }

        if (existing != null && existing.started) {
            attachContent(model, applyLocal = false)
        } else if (Boot.localReady()) {
            // Boot already read board + saved routes: first composition is the real layout
            // (with Loading ETAs), drawn behind the launch animation.
            attachContent(model, applyLocal = true)
        } else {
            // Avoid flashing the Central placeholder as if it were the user's board.
            Thread({
                Boot.awaitLocal()
                mainHandler.post {
                    if (!isDestroyed) attachContent(model, applyLocal = Boot.localReady())
                }
            }, "wusper-boot-ui").start()
            mainHandler.postDelayed({
                if (!contentAttached && !isDestroyed) {
                    Log.i(TAG, "boot wait timeout ${SystemClock.elapsedRealtime() - model.bootAt}ms")
                    attachContent(model, applyLocal = Boot.localReady())
                }
            }, SPLASH_WAIT_MS)
        }
    }

    private fun attachContent(model: AppModel, applyLocal: Boolean) {
        if (contentAttached) return
        contentAttached = true
        mainHandler.removeCallbacksAndMessages(null)
        // Prefer whatever local board/routes Boot has; ETAs are cleared inside applyLocalBoot.
        val snap = Boot.snapshotNow()
        if (applyLocal || snap != null) {
            model.applyLocalBoot(
                snap,
                Boot.routeFav.orEmpty(),
                Boot.savedRoutes.orEmpty(),
                Boot.recentRoutes.orEmpty(),
            )
        }
        model.openWidget(intent)
        // Allow the blank splash to leave on the next draw of this real content frame.
        model.splashReady = true
        setContent { Root(model) }
        // Kick network ETA refresh as early as practical — does not block first content frame.
        model.start(applicationContext)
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
        mainHandler.removeCallbacksAndMessages(null)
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
        /** Upper bound while waiting for the local board structure — not for network ETAs. */
        private const val SPLASH_WAIT_MS = 800L
        private var held: AppModel? = null
    }
}
