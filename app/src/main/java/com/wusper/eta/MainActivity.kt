package com.wusper.eta

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.ViewTreeObserver
import android.view.animation.DecelerateInterpolator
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
        val model = held ?: AppModel(board, onboardingDone = onboardingDone).also {
            it.bootAt = android.os.Process.getStartElapsedRealtime()
            it.pendingBootSnapshot = (early == null)
            held = it
        }
        model.boardWaitMs = 0L
        // Keep splash until cached board/prefs are applied so the first reveal already shows info.
        splash.setKeepOnScreenCondition { !model.splashReady }
        splash.setOnExitAnimationListener { splashView ->
            if (Ink.reduceMotion) {
                splashView.remove()
            } else {
                splashView.view.animate()
                    .alpha(0f)
                    .setDuration(150L)
                    .setInterpolator(DecelerateInterpolator())
                    .setListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            splashView.remove()
                        }
                        override fun onAnimationCancel(animation: Animator) {
                            splashView.remove()
                        }
                    })
                    .start()
            }
        }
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
        setContent { Root(model) }
        // Start loading under the splash so content is ready when it dismisses.
        model.start(applicationContext)
        model.openWidget(intent)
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
