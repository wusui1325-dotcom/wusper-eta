package com.wusper.eta

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.SystemClock
import com.onemorethink.liquidglass.engine.GlassEngineShader
import com.wusper.eta.data.DesignStyle
import com.wusper.eta.data.FavRoute
import com.wusper.eta.data.LiquidBgMode
import com.wusper.eta.data.MtrIndex
import com.wusper.eta.data.Snapshot
import com.wusper.eta.data.SnapshotStore
import com.wusper.eta.data.TransitApi
import com.wusper.eta.data.UiPrefs
import com.wusper.eta.data.centralBoard
import com.wusper.eta.ui.Glyphs
import com.wusper.eta.ui.LiquidBgCache
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class Boot : ContentProvider() {
    override fun onCreate(): Boolean {
        val ctx = context?.applicationContext ?: return true
        startedAt = SystemClock.elapsedRealtime()
        worker = Thread({
            val began = SystemClock.elapsedRealtime()
            // 1. Read cached board.bin FIRST without touching SharedPreferences (zero lock contention
            //    with MainActivity.attachBaseContext reading locale prefs). Releases Frame-0 layout in <0.5ms.
            try {
                fromCache = SnapshotStore.hasCache(ctx)
                snapshot = SnapshotStore.read(ctx)
            } catch (_: Exception) {
                snapshot = centralBoard()
            } finally {
                parseMs = SystemClock.elapsedRealtime() - began
                boardReady.countDown()
            }

            // 2. Saved/recent routes + style/wallpaper prefs (while MainActivity inflates window).
            var style = DesignStyle.Standard
            var bgMode = LiquidBgMode.Random
            try {
                val saved = UiPrefs.savedRoutes(ctx)
                savedRoutes = saved
                routeFav = if (saved.isNotEmpty()) saved.map { it.id }.toSet() else UiPrefs.routeFavorites(ctx)
                recentRoutes = UiPrefs.recentRoutes(ctx)
                style = UiPrefs.designStyle(ctx)
                bgMode = UiPrefs.liquidBgMode(ctx)
            } catch (_: Exception) {
                savedRoutes = emptyList()
                routeFav = emptySet()
                recentRoutes = emptyList()
            } finally {
                ready.countDown()
            }

            // 3. Parallel off-main-thread warmups: AGSL shader compile + wallpaper decode + OkHttp pool.
            if (style == DesignStyle.LiquidGlass) {
                Thread({
                    try {
                        GlassEngineShader.precompileForMainThread()
                    } catch (_: Throwable) {
                    }
                }, "wusper-boot-shader").apply {
                    priority = Thread.MAX_PRIORITY - 1
                    start()
                }
            }
            if ((style == DesignStyle.LiquidGlass || style == DesignStyle.Standard) && bgMode != LiquidBgMode.None) {
                try {
                    LiquidBgCache.preloadSync(ctx, isGlass = style == DesignStyle.LiquidGlass, mode = bgMode)
                } catch (_: Throwable) {
                }
            }
            try {
                TransitApi.warmClient()
            } catch (_: Throwable) {
            }

            // 4. Low-priority vector icon prewarm after critical Frame-0 resources are hot.
            try {
                Thread.currentThread().priority = Thread.MIN_PRIORITY + 1
                Glyphs.prewarm()
            } catch (_: Exception) {
            }
        }, "wusper-boot").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
        return true
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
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
        private val boardReady = CountDownLatch(1)
        private val ready = CountDownLatch(1)
        private var worker: Thread? = null

        @Volatile
        private var index: MtrIndex? = null

        /** Returns immediately without blocking the main thread if still loading. */
        fun snapshotNow(): Snapshot? = snapshot

        /** Waits up to [timeoutMs] for board.bin to finish loading so Frame 0 gets the real user board. */
        fun awaitBoard(timeoutMs: Long): Snapshot? {
            snapshot?.let { return it }
            try {
                boardReady.await(timeoutMs, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
            }
            return snapshot
        }

        /** True once the cached board and saved/recent routes have been read (or failed). */
        fun localReady(): Boolean =
            snapshot != null && savedRoutes != null && routeFav != null && recentRoutes != null

        /** Blocks the calling (background) thread until [localReady]. */
        fun awaitLocal() {
            if (localReady()) return
            try {
                ready.await()
            } catch (_: InterruptedException) {
            }
        }

        fun await(): Snapshot {
            val early = snapshot
            if (early != null) return early
            try {
                boardReady.await()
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
}
