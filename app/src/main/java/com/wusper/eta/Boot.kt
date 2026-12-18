package com.wusper.eta

import android.content.Context
import android.os.SystemClock
import androidx.profileinstaller.ProfileInstaller
import com.onemorethink.liquidglass.engine.GlassEngineShader
import com.wusper.eta.boot.BootMeta
import com.wusper.eta.boot.FastBoot
import com.wusper.eta.data.BusLocale
import com.wusper.eta.data.FavRoute
import com.wusper.eta.data.MtrIndex
import com.wusper.eta.data.Snapshot
import com.wusper.eta.data.SnapshotStore
import com.wusper.eta.data.TransitApi
import com.wusper.eta.data.TransitLocale
import com.wusper.eta.data.UiPrefs
import com.wusper.eta.data.centralBoard
import com.wusper.eta.ui.Glyphs
import com.wusper.eta.ui.OperatorLogoCache
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Post-Frame-0 background hydration engine.
 * Never loaded before Frame 0 draws (not a ContentProvider!); kicked off immediately after
 * [com.wusper.eta.boot.InstantHomeView] commits Frame 0 to SurfaceFlinger.
 */
object Boot {
    @Volatile
    var snapshot: Snapshot? = null

    @Volatile
    var savedRoutes: List<FavRoute>? = null

    @Volatile
    var routeFav: Set<String>? = null

    @Volatile
    var recentRoutes: List<FavRoute>? = null

    var parseMs: Long = 0
    var startedAt: Long = 0
    var fromCache: Boolean = false

    private val started = AtomicBoolean(false)
    private val boardReady = CountDownLatch(1)
    private val ready = CountDownLatch(1)
    private val firstFrameDrawn = CountDownLatch(1)

    @Volatile
    private var index: MtrIndex? = null

    /**
     * Kicks off parallel post-Frame-0 hydration:
     * - Thread 1: `board.bin` + saved/recent routes -> OkHttp pool + BusLocale + Glyphs + deferred ART ProfileInstaller.
     * - Thread 2: LiquidGlass AGSL shaders (fast first, then full uber-shader) + operator logo cache.
     */
    fun startHydration(context: Context) {
        if (!started.compareAndSet(false, true)) return
        val ctx = context.applicationContext
        startedAt = SystemClock.elapsedRealtime()
        TransitLocale.currentLang = FastBoot.meta.langTag()

        Thread({
            val began = SystemClock.elapsedRealtime()
            try {
                fromCache = SnapshotStore.hasCache(ctx)
                snapshot = SnapshotStore.read(ctx)
            } catch (_: Exception) {
                snapshot = centralBoard()
            } finally {
                parseMs = SystemClock.elapsedRealtime() - began
                boardReady.countDown()
            }

            try {
                val saved = UiPrefs.savedRoutes(ctx)
                savedRoutes = saved
                routeFav = if (saved.isNotEmpty()) saved.map { it.id }.toSet() else UiPrefs.routeFavorites(ctx)
                recentRoutes = UiPrefs.recentRoutes(ctx)
            } catch (_: Exception) {
                savedRoutes = emptyList()
                routeFav = emptySet()
                recentRoutes = emptyList()
            } finally {
                ready.countDown()
            }

            Thread.currentThread().priority = Thread.MIN_PRIORITY + 1
            try {
                TransitApi.warmClient()
                OperatorLogoCache.prewarm(ctx)
                Glyphs.prewarm()
                BusLocale.ensureLoaded()
                val saved = savedRoutes.orEmpty()
                val recent = recentRoutes.orEmpty()
                BusLocale.warmFavorites(saved + recent)
                savedRoutes = savedRoutes?.let { BusLocale.localizeFavs(it) }
                recentRoutes = recentRoutes?.let { BusLocale.localizeFavs(it) }
            } catch (_: Throwable) {
            }

            // Trigger ART baseline profile installation well after startup settles (replaces synchronous InitializationProvider).
            try {
                Thread.sleep(4_000L)
                ProfileInstaller.writeProfile(ctx)
            } catch (_: Throwable) {
            }
        }, "wusper-hydrate-board").apply {
            priority = Thread.NORM_PRIORITY
            start()
        }

        if (FastBoot.meta.designStyleOrd == BootMeta.STYLE_LIQUID_GLASS) {
            Thread({
                try {
                    GlassEngineShader.precompileFastForMainThread()
                    GlassEngineShader.precompileForMainThread()
                } catch (_: Throwable) {
                }
            }, "wusper-hydrate-shader").apply {
                priority = Thread.NORM_PRIORITY
                start()
            }
        }
    }

    fun notifyFirstFrameDrawn() {
        FastBoot.notifyFirstFrameDrawn()
        firstFrameDrawn.countDown()
    }

    fun boardDone(): Boolean = boardReady.count == 0L

    fun clearForLanguage() {
        snapshot = null
        fromCache = false
        index = null
        savedRoutes = null
        routeFav = null
        recentRoutes = null
    }

    fun snapshotNow(): Snapshot? = snapshot

    fun awaitBoard(timeoutMs: Long): Snapshot? {
        snapshot?.let { return it }
        try {
            boardReady.await(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
        }
        return snapshot
    }

    fun localReady(): Boolean =
        snapshot != null && savedRoutes != null && routeFav != null && recentRoutes != null

    fun awaitLocal() {
        if (localReady()) return
        try {
            ready.await(2_000L, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
        }
    }

    fun await(): Snapshot {
        val early = snapshot
        if (early != null) return early
        try {
            boardReady.await(2_000L, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
        }
        return snapshot ?: centralBoard()
    }

    fun getOrLoadIndex(context: Context): MtrIndex? {
        index?.let { return it }
        return try {
            MtrIndex.load(context).also { index = it }
        } catch (_: Exception) {
            null
        }
    }
}
