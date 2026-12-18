package com.wusper.eta

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.wusper.eta.boot.FastBoot
import com.wusper.eta.boot.FastWallCache
import com.wusper.eta.boot.InstantHomeView
import com.wusper.eta.boot.PendingBootAction
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.SnapshotStore
import com.wusper.eta.data.Tab
import com.wusper.eta.data.UiPrefs
import com.wusper.eta.data.centralBoard
import com.wusper.eta.ui.Ink
import com.wusper.eta.ui.Root
import com.wusper.eta.ui.busArrivals
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Isolated Jetpack Compose & [AppModel] host bridge.
 *
 * Intentionally separated from [MainActivity] so ART loads ZERO Compose / Coroutines / LiquidGlass
 * classes before Frame 0 commits to SurfaceFlinger via [InstantHomeView].
 *
 * Handoff protocol:
 * 1. [ComposeView] mounts at index 0 (VISIBLE, directly underneath opaque [InstantHomeView] at index 1)
 *    so Compose runs full measure/layout/draw + LiquidGlass backdrop recording off-screen with zero flicker.
 * 2. Live GPS + official ETA network fetches start immediately without waiting for first composition.
 * 3. Any pending taps captured on [InstantHomeView] are applied before/at reveal so zero user input is lost.
 * 4. Once Compose + LiquidGlass frosted backdrop complete their first real frame, [InstantHomeView] is
 *    removed atomically in one VSync (zero flash, zero double-vision, zero visual obstruction).
 */
object ComposeHostBridge {
    private const val TAG = "WusperETA"

    @Volatile
    private var held: AppModel? = null
    private var pendingSettingsSection: String? = null
    private var forceHomeOnRecreate: Boolean = false

    fun hasHeldModel(): Boolean = held != null

    fun mount(
        activity: ComponentActivity,
        rootFrame: FrameLayout,
        instantOverlay: InstantHomeView?,
        intent: Intent?,
        nightMode: Boolean,
        barDark: Boolean,
    ) {
        val hydrateStart = SystemClock.elapsedRealtime()
        val appCtx = activity.applicationContext
        val meta = FastBoot.meta

        // Start parallel post-Frame-0 background warmup (board.bin, saved routes, shaders, logos, OkHttp, ProfileInstaller).
        Boot.startHydration(appCtx)

        Ink.night = nightMode
        UiPrefs.loadIntoInk(activity)
        if (Ink.isLiquidGlass) {
            val resolvedDark = FastWallCache.latestWall?.isDark ?: barDark
            Ink.liquidDark = resolvedDark
        }

        val existing = held
        val board = if (existing != null) {
            null
        } else {
            // Wait up to 25ms (typically <1ms via latch) so Compose shows the exact same real board as Frame 0.
            Boot.awaitBoard(25L) ?: centralBoard()
        }

        val model = existing ?: AppModel(board!!, onboardingDone = meta.onboardingDone).also { m ->
            m.bootAt = FastBoot.bootStartMs.takeIf { it > 0L } ?: android.os.Process.getStartElapsedRealtime()
            m.pendingBootSnapshot = Boot.snapshotNow() == null && (Boot.fromCache || !Boot.boardDone())
            if (forceHomeOnRecreate) {
                forceHomeOnRecreate = false
                pendingSettingsSection = null
                m.tab = Tab.Bus
                m.showSettings = false
                m.settingsSection = null
                m.showMap = false
                m.detail = null
                m.widgetPage = false
            } else {
                pendingSettingsSection?.let { section ->
                    m.showSettings = true
                    m.settingsSection = section
                    pendingSettingsSection = null
                }
            }
            held = m
        }
        model.boardWaitMs = SystemClock.elapsedRealtime() - hydrateStart

        if (existing == null || !existing.started) {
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
        instantOverlay?.consumePendingAction()?.let { applyPendingAction(model, it) }
        model.splashReady = true

        // Start foreground state + live location/network ETA wave immediately (in parallel with Compose init!).
        model.onForeground()
        model.start(appCtx)

        // Forward any late tap arriving on InstantHomeView while Compose is finishing its first frame.
        instantOverlay?.setPendingActionListener { action ->
            applyPendingAction(model, action)
        }

        val revealed = AtomicBoolean(instantOverlay == null)
        val mainHandler = Handler(Looper.getMainLooper())
        val reveal: () -> Unit = {
            if (revealed.compareAndSet(false, true)) {
                instantOverlay?.consumePendingAction()?.let { applyPendingAction(model, it) }
                if (instantOverlay != null && instantOverlay.parent === rootFrame) {
                    rootFrame.removeView(instantOverlay)
                }
                val totalMs = SystemClock.elapsedRealtime() - model.bootAt
                Log.i(TAG, "compose handoff complete at ${totalMs}ms (hydrate ${SystemClock.elapsedRealtime() - hydrateStart}ms)")
            }
        }

        val composeView = ComposeView(activity).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                Root(
                    model = model,
                    onFirstFrameReady = {
                        mainHandler.post(reveal)
                    },
                )
            }
        }

        // Insert ComposeView at index 0 (VISIBLE behind opaque InstantHomeView) so full layout/draw &
        // LiquidGlass GraphicsLayer backdrop recording complete invisibly before the atomic swap.
        rootFrame.addView(
            composeView,
            0,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )

        // Watchdog guarantees InstantHomeView can never remain stuck even on unusual OEM frames.
        if (instantOverlay != null) {
            mainHandler.postDelayed(reveal, 500L)
        }
    }

    private fun applyPendingAction(model: AppModel, action: PendingBootAction) {
        when (action) {
            is PendingBootAction.SelectTab -> {
                val target = Tab.entries.getOrElse(action.tabOrd) { Tab.Bus }
                if (model.tab != target) model.select(target)
            }
            PendingBootAction.OpenSettings -> model.openSettings()
            PendingBootAction.ToggleWidgets -> model.widgetSizes = !model.widgetSizes
            PendingBootAction.Refresh -> model.refresh()
            is PendingBootAction.OpenRoute -> {
                val busMatch = busArrivals(
                    model.stops,
                    model.lat,
                    model.lng,
                    model.shownBound,
                    model.boundState,
                    model.boundEta,
                    model.statePlain,
                    model.etaPlain,
                ).firstOrNull { it.key == action.key }
                busMatch?.focus?.let { model.openDetail(it) }
            }
        }
    }

    fun onForeground() {
        held?.onForeground()
    }

    fun onNewIntent(intent: Intent) {
        held?.openWidget(intent)
    }

    fun onBackgroundAndFlush() {
        held?.onBackground()
        held?.flush()
    }

    fun onFinishingDestroy() {
        held?.onBackground()
        held?.flush()
        held?.close()
        held = null
    }

    fun resetForLanguage(context: Context, reopenSettingsSection: String? = null, forceHome: Boolean = false) {
        pendingSettingsSection = if (forceHome) null else reopenSettingsSection
        forceHomeOnRecreate = forceHome
        if (forceHome) {
            FastBoot.updateMeta(context) { it.copy(lastTabOrd = com.wusper.eta.boot.BootMeta.TAB_BUS) }
        }
        held?.onBackground()
        held?.close()
        held = null
        Boot.clearForLanguage()
        SnapshotStore.clear(context.applicationContext)
    }
}
