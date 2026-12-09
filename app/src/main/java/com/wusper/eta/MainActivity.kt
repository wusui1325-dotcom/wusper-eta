package com.wusper.eta

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.UiPrefs
import com.wusper.eta.data.centralBoard
import com.wusper.eta.ui.Ink
import com.wusper.eta.ui.Root

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(UiPrefs.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        UiPrefs.loadIntoInk(this)
        val onboardingDone = UiPrefs.onboardingDone(this)
        // Zero main-thread blocking: use preloaded snapshot if ready, otherwise start immediately
        // with centralBoard and swap in cached snapshot asynchronously after Frame 1.
        val early = Boot.snapshotNow()
        val board = early ?: centralBoard()
        val model = held ?: AppModel(board, onboardingDone = onboardingDone).also {
            it.bootAt = android.os.Process.getStartElapsedRealtime()
            it.pendingBootSnapshot = (early == null)
            held = it
        }
        model.boardWaitMs = 0L
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val lightBars = !Ink.night
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = lightBars
            isAppearanceLightNavigationBars = lightBars
        }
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
                    model.start(applicationContext)
                    model.onForeground()
                    model.openWidget(intent)
                }
                return true
            }
        })
    }

    override fun onStart() {
        super.onStart()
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
