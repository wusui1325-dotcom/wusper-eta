package com.wusper.eta

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.SystemClock
import com.wusper.eta.data.MtrIndex
import com.wusper.eta.data.Snapshot
import com.wusper.eta.data.SnapshotStore
import com.wusper.eta.data.UiPrefs
import com.wusper.eta.data.centralBoard
import com.wusper.eta.ui.Glyphs
import java.util.concurrent.CountDownLatch

class Boot : ContentProvider() {
    override fun onCreate(): Boolean {
        val ctx = context?.applicationContext ?: return true
        startedAt = SystemClock.elapsedRealtime()
        worker = Thread({
            val began = SystemClock.elapsedRealtime()
            try {
                UiPrefs.preload(ctx)
                fromCache = SnapshotStore.hasCache(ctx)
                snapshot = SnapshotStore.read(ctx)
            } catch (_: Exception) {
                snapshot = centralBoard()
            } finally {
                parseMs = SystemClock.elapsedRealtime() - began
                ready.countDown()
            }
            try {
                Glyphs.prewarm()
            } catch (_: Exception) {
            }
        }, "wusper-boot").apply {
            // Normal priority avoids lock contention with MainActivity reading the same prefs on the main thread.
            priority = Thread.NORM_PRIORITY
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
        var parseMs: Long = 0
        var startedAt: Long = 0
        var fromCache: Boolean = false
        private val ready = CountDownLatch(1)
        private var worker: Thread? = null

        @Volatile
        private var index: MtrIndex? = null

        /** Returns immediately without blocking the main thread if still loading. */
        fun snapshotNow(): Snapshot? = snapshot

        fun await(): Snapshot {
            val early = snapshot
            if (early != null) return early
            try {
                ready.await()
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
