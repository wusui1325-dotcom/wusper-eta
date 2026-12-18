package com.wusper.eta

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowInsetsController
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import com.wusper.eta.boot.FastBoot
import com.wusper.eta.boot.FastWallCache
import com.wusper.eta.boot.InstantHomeView
import com.wusper.eta.boot.InstantPalette

/**
 * Ultra-fast (< 50ms cold start) launcher Activity.
 *
 * ZERO Jetpack Compose, Coroutines, LiquidGlass, OkHttp, or JSON imports on Frame 0!
 * Cold start renders the pixel-accurate homepage directly via [InstantHomeView] in ~20–45ms,
 * commits Frame 0 to SurfaceFlinger + calls [reportFullyDrawn], and then invisibly hydrates
 * [ComposeHostBridge] underneath for a zero-flash atomic swap.
 */
class MainActivity : ComponentActivity() {

    private var composeMounted = false
    private var rootFrame: FrameLayout? = null
    private var instantView: InstantHomeView? = null
    private var initialNightMode = false
    private var initialBarDark = false

    override fun attachBaseContext(newBase: Context) {
        FastBoot.kickoff(newBase)
        super.attachBaseContext(FastBoot.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val meta = FastBoot.meta
        val nightMode = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val wall = FastWallCache.latestWall
        val barDark = if (meta.isLiquidGlass) {
            wall?.isDark ?: meta.predictBgDark(nightMode, FastBoot.sessionRandomBgIndex)
        } else {
            nightMode
        }
        initialNightMode = nightMode
        initialBarDark = barDark

        val stageColor = InstantPalette.stageColor(this, meta, nightMode, barDark)
        window.decorView.setBackgroundColor(stageColor)
        applyEdgeToEdge(barDark)

        val container = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            setBackgroundColor(stageColor)
        }
        rootFrame = container

        // Warm start (process & Compose already initialized): mount live Compose directly (~12-20ms).
        if (warmProcessReady) {
            setContentView(container)
            mountComposeNow(container, overlay = null)
            return
        }

        // Cold start: Frame 0 is 100% pure native Canvas (ZERO Compose classes loaded!).
        val homeFrame = FastBoot.awaitHomeFrameQuick(maxWaitMs = 3L)
        val overlay = InstantHomeView(this, meta, homeFrame, nightMode, barDark)
        instantView = overlay
        container.addView(
            overlay,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        setContentView(container)

        val observer = overlay.viewTreeObserver
        observer.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (overlay.viewTreeObserver.isAlive) {
                    overlay.viewTreeObserver.removeOnPreDrawListener(this)
                }
                val bootAt = FastBoot.bootStartMs.takeIf { it > 0L } ?: android.os.Process.getStartElapsedRealtime()
                val elapsed = SystemClock.elapsedRealtime() - bootAt
                Log.i(
                    TAG,
                    "first frame ${elapsed}ms (native Frame 0) meta=${FastBoot.metaMs}ms home=${FastBoot.homeMs}ms wall=${FastBoot.wallMs}ms",
                )
                FastBoot.notifyFirstFrameDrawn()

                // Report fully drawn & begin invisible Compose hydration right after Frame 0 hands off to RenderThread.
                container.post {
                    try {
                        reportFullyDrawn()
                    } catch (_: Throwable) {
                    }
                    if (!isFinishing && !isDestroyed && !composeMounted) {
                        mountComposeNow(container, overlay)
                    }
                }
                return true
            }
        })
    }

    private fun mountComposeNow(container: FrameLayout, overlay: InstantHomeView?) {
        if (composeMounted) return
        composeMounted = true
        warmProcessReady = true
        ComposeHostBridge.mount(
            activity = this,
            rootFrame = container,
            instantOverlay = overlay,
            intent = intent,
            nightMode = initialNightMode,
            barDark = initialBarDark,
        )
    }

    private fun applyEdgeToEdge(barDark: Boolean) {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            val value = if (barDark) 0 else mask
            window.insetsController?.setSystemBarsAppearance(value, mask)
        } else {
            val lightBars = !barDark
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = lightBars
                isAppearanceLightNavigationBars = lightBars
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (composeMounted) {
            ComposeHostBridge.onForeground()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (composeMounted) {
            ComposeHostBridge.onNewIntent(intent)
        }
    }

    override fun onStop() {
        if (composeMounted) {
            ComposeHostBridge.onBackgroundAndFlush()
        }
        super.onStop()
    }

    override fun onDestroy() {
        instantView = null
        rootFrame = null
        if (isFinishing && composeMounted) {
            ComposeHostBridge.onFinishingDestroy()
            warmProcessReady = false
        }
        super.onDestroy()
    }

    companion object {
        private const val TAG = "WusperETA"

        @Volatile
        private var warmProcessReady: Boolean = false

        /** Drops cached model & language-bound snapshots so recreate() rebuilds all transit names in the new language. */
        fun resetForLanguage(context: Context, reopenSettingsSection: String? = null, forceHome: Boolean = false) {
            warmProcessReady = false
            ComposeHostBridge.resetForLanguage(context, reopenSettingsSection, forceHome)
        }
    }
}
