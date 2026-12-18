package com.wusper.eta.boot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import com.wusper.eta.R
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure Android Bitmap wallpaper cache shared by Frame-0 [InstantHomeView] and Compose [com.wusper.eta.ui.LiquidBgCache].
 * Zero Compose imports!
 *
 * Disk acceleration:
 * - Pre-blurred frosted backdrop stored as raw ARGB_8888 pixels (`wusper_frost_<tag>.bin`, ~55 KB) ->
 *   restores via `Bitmap.copyPixelsFromBuffer` in ~0.25ms (zero codec, zero CPU blur loop!).
 * - Pre-scaled screen-exact sharp copy stored as fast JPEG/WebP (`wusper_sharp_<tag>.jpg`, ~70 KB) ->
 *   decodes in ~4–6ms instead of decoding the 1.3 MB original drawable on every cold start!
 */
data class RawWall(
    val key: String,
    val sharp: Bitmap?,
    val frosted: Bitmap?,
    val isDark: Boolean,
)

object FastWallCache {
    private const val FROST_MAGIC = 0x57465231 // "WFR1"
    private const val FROST_HEADER = 13
    private const val CUSTOM_BG_FILE = "liquid_glass_bg.img"

    private val mem = ConcurrentHashMap<String, RawWall>()
    private val listeners = CopyOnWriteArrayList<(RawWall) -> Unit>()

    @Volatile
    var latestWall: RawWall? = null
        private set

    fun addListener(listener: (RawWall) -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: (RawWall) -> Unit) {
        listeners.remove(listener)
    }

    fun peek(key: String): RawWall? = mem[key]

    fun clearCustom(context: Context) {
        mem.keys.filter { it.startsWith("custom:") }.forEach { mem.remove(it) }
        try {
            context.cacheDir.listFiles()?.forEach { f ->
                if (f.name.startsWith("wusper_frost_custom_") || f.name.startsWith("wusper_sharp_custom_")) {
                    f.delete()
                }
            }
        } catch (_: Throwable) {
        }
    }

    fun resolveMaxDim(context: Context): Int {
        val m = context.resources.displayMetrics
        val screenMax = maxOf(m.widthPixels, m.heightPixels).coerceAtLeast(1080)
        return minOf(1080, screenMax)
    }

    fun resolveBuiltInRes(bgModeOrd: Int, randomIdx: Int): Int? = when (bgModeOrd) {
        BootMeta.BG_RANDOM -> if (randomIdx == 0) R.drawable.bg_liquid_glass_crystal else R.drawable.bg_liquid_glass_obsidian
        BootMeta.BG_CRYSTAL -> R.drawable.bg_liquid_glass_crystal
        BootMeta.BG_OBSIDIAN -> R.drawable.bg_liquid_glass_obsidian
        else -> null
    }

    fun cacheKey(context: Context, bgModeOrd: Int, randomIdx: Int, customVer: Long, needFrosted: Boolean): String? {
        val maxDim = resolveMaxDim(context)
        return when (bgModeOrd) {
            BootMeta.BG_NONE -> null
            BootMeta.BG_CUSTOM -> "custom:$customVer:$maxDim:$needFrosted"
            else -> resolveBuiltInRes(bgModeOrd, randomIdx)?.let { "res:$it:$maxDim:$needFrosted" }
        }
    }

    /**
     * Progressive two-stage load:
     * 1) Restores pre-blurred `frosted` raw bitmap in ~0.25ms and immediately notifies Frame-0 listeners.
     * 2) Loads screen-exact `sharp` bitmap from fast disk cache (~4ms) or decodes original & writes disk cache.
     */
    fun preload(context: Context, meta: BootMeta, randomIdx: Int): RawWall? {
        if (!meta.wantsWallpaper) return null
        val needFrosted = meta.isLiquidGlass
        val maxDim = resolveMaxDim(context)
        val bgMode = meta.liquidBgModeOrd
        if (bgMode == BootMeta.BG_CUSTOM) {
            val key = "custom:${meta.customBgVersion}:$maxDim:$needFrosted"
            val loaded = loadOrBuildCustom(context, key, meta.customBgVersion, maxDim, needFrosted)
            if (loaded != null) return loaded
            // Fallback to built-in if custom file missing
            val fallbackRes = if (randomIdx == 0) R.drawable.bg_liquid_glass_crystal else R.drawable.bg_liquid_glass_obsidian
            val fbKey = "res:$fallbackRes:$maxDim:$needFrosted"
            return loadOrBuildResource(context, fbKey, fallbackRes, maxDim, needFrosted)
        }
        val resId = resolveBuiltInRes(bgMode, randomIdx) ?: return null
        val key = "res:$resId:$maxDim:$needFrosted"
        return loadOrBuildResource(context, key, resId, maxDim, needFrosted)
    }

    fun loadDrawableSync(context: Context, resId: Int, maxDim: Int, needFrosted: Boolean): RawWall? {
        val key = "res:$resId:$maxDim:$needFrosted"
        return loadOrBuildResource(context, key, resId, maxDim, needFrosted)
    }

    fun loadCustomSync(context: Context, customVer: Long, maxDim: Int, needFrosted: Boolean): RawWall? {
        val key = "custom:$customVer:$maxDim:$needFrosted"
        return loadOrBuildCustom(context, key, customVer, maxDim, needFrosted)
    }

    private fun loadOrBuildResource(
        context: Context,
        key: String,
        resId: Int,
        maxDim: Int,
        needFrosted: Boolean,
    ): RawWall? {
        mem[key]?.takeIf { it.sharp != null && (!needFrosted || it.frosted != null) }?.let {
            latestWall = it
            return it
        }
        val tag = "res_${resId}_$maxDim"
        val frostPair = readFrostDiskCache(context, tag)
        if (frostPair != null) {
            val early = RawWall(key = key, sharp = null, frosted = frostPair.first, isDark = frostPair.second)
            mem.putIfAbsent(key, early)
            publish(early)
        }

        val sharpDisk = readSharpDiskCache(context, tag)
        if (sharpDisk != null) {
            val frosted = if (needFrosted) {
                frostPair?.first ?: createFrostedBitmap(sharpDisk, maxSide = 180, blurRadius = 4).also {
                    val dark = frostPair?.second ?: (computeAverageLuminance(sharpDisk) < 0.48f)
                    writeFrostDiskCache(context, tag, it, dark)
                }
            } else {
                frostPair?.first
            }
            val dark = frostPair?.second ?: (computeAverageLuminance(sharpDisk) < 0.48f)
            val full = RawWall(key = key, sharp = sharpDisk, frosted = frosted, isDark = dark)
            mem[key] = full
            publish(full)
            return full
        }

        // First-ever decode from APK drawable-nodpi -> build & persist fast disk caches
        val decoded = decodeResourceBitmap(context, resId, maxDim) ?: return mem[key]
        val dark = computeAverageLuminance(decoded) < 0.48f
        val frosted = if (needFrosted) createFrostedBitmap(decoded, maxSide = 180, blurRadius = 4) else null
        val full = RawWall(key = key, sharp = decoded, frosted = frosted, isDark = dark)
        mem[key] = full
        publish(full)
        // Persist fast disk caches (still on background thread, never blocks UI!)
        if (frosted != null) writeFrostDiskCache(context, tag, frosted, dark)
        writeSharpDiskCache(context, tag, decoded)
        return full
    }

    private fun loadOrBuildCustom(
        context: Context,
        key: String,
        version: Long,
        maxDim: Int,
        needFrosted: Boolean,
    ): RawWall? {
        mem[key]?.takeIf { it.sharp != null && (!needFrosted || it.frosted != null) }?.let {
            latestWall = it
            return it
        }
        val srcFile = File(context.filesDir, CUSTOM_BG_FILE)
        if (!srcFile.isFile || srcFile.length() <= 0L) return null
        val stamp = "${srcFile.length()}_${srcFile.lastModified()}"
        val tag = "custom_${version}_${maxDim}_$stamp"

        val frostPair = readFrostDiskCache(context, tag)
        if (frostPair != null) {
            val early = RawWall(key = key, sharp = null, frosted = frostPair.first, isDark = frostPair.second)
            mem.putIfAbsent(key, early)
            publish(early)
        }

        val sharpDisk = readSharpDiskCache(context, tag)
        if (sharpDisk != null) {
            val frosted = if (needFrosted) {
                frostPair?.first ?: createFrostedBitmap(sharpDisk, maxSide = 180, blurRadius = 4).also {
                    val dark = frostPair?.second ?: (computeAverageLuminance(sharpDisk) < 0.48f)
                    writeFrostDiskCache(context, tag, it, dark)
                }
            } else {
                frostPair?.first
            }
            val dark = frostPair?.second ?: (computeAverageLuminance(sharpDisk) < 0.48f)
            val full = RawWall(key = key, sharp = sharpDisk, frosted = frosted, isDark = dark)
            mem[key] = full
            publish(full)
            return full
        }

        val decoded = decodeCustomBitmap(srcFile, maxDim) ?: return null
        val dark = computeAverageLuminance(decoded) < 0.48f
        val frosted = if (needFrosted) createFrostedBitmap(decoded, maxSide = 180, blurRadius = 4) else null
        val full = RawWall(key = key, sharp = decoded, frosted = frosted, isDark = dark)
        mem[key] = full
        publish(full)
        if (frosted != null) writeFrostDiskCache(context, tag, frosted, dark)
        writeSharpDiskCache(context, tag, decoded)
        return full
    }

    private fun publish(wall: RawWall) {
        latestWall = wall
        for (l in listeners) {
            try {
                l(wall)
            } catch (_: Throwable) {
            }
        }
    }

    private fun readFrostDiskCache(context: Context, tag: String): Pair<Bitmap, Boolean>? {
        val file = File(context.cacheDir, "wusper_frost_$tag.bin")
        if (!file.isFile) return null
        return try {
            val bytes = file.readBytes()
            if (bytes.size <= FROST_HEADER) return null
            val magic = ((bytes[0].toInt() and 0xFF) shl 24) or
                ((bytes[1].toInt() and 0xFF) shl 16) or
                ((bytes[2].toInt() and 0xFF) shl 8) or
                (bytes[3].toInt() and 0xFF)
            if (magic != FROST_MAGIC) return null
            val w = ((bytes[4].toInt() and 0xFF) shl 24) or
                ((bytes[5].toInt() and 0xFF) shl 16) or
                ((bytes[6].toInt() and 0xFF) shl 8) or
                (bytes[7].toInt() and 0xFF)
            val h = ((bytes[8].toInt() and 0xFF) shl 24) or
                ((bytes[9].toInt() and 0xFF) shl 16) or
                ((bytes[10].toInt() and 0xFF) shl 8) or
                (bytes[11].toInt() and 0xFF)
            val isDark = bytes[12].toInt() != 0
            val expected = w * h * 4
            if (w !in 16..512 || h !in 16..512 || bytes.size != FROST_HEADER + expected) return null
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.copyPixelsFromBuffer(ByteBuffer.wrap(bytes, FROST_HEADER, expected))
            bmp to isDark
        } catch (_: Throwable) {
            null
        }
    }

    private fun writeFrostDiskCache(context: Context, tag: String, bmp: Bitmap, isDark: Boolean) {
        try {
            val w = bmp.width
            val h = bmp.height
            val pixelBytes = w * h * 4
            val out = ByteArray(FROST_HEADER + pixelBytes)
            out[0] = (FROST_MAGIC ushr 24).toByte()
            out[1] = (FROST_MAGIC ushr 16).toByte()
            out[2] = (FROST_MAGIC ushr 8).toByte()
            out[3] = FROST_MAGIC.toByte()
            out[4] = (w ushr 24).toByte()
            out[5] = (w ushr 16).toByte()
            out[6] = (w ushr 8).toByte()
            out[7] = w.toByte()
            out[8] = (h ushr 24).toByte()
            out[9] = (h ushr 16).toByte()
            out[10] = (h ushr 8).toByte()
            out[11] = h.toByte()
            out[12] = if (isDark) 1 else 0
            bmp.copyPixelsToBuffer(ByteBuffer.wrap(out, FROST_HEADER, pixelBytes))
            val tmp = File(context.cacheDir, "wusper_frost_$tag.tmp")
            val dst = File(context.cacheDir, "wusper_frost_$tag.bin")
            FileOutputStream(tmp).use { it.write(out) }
            if (!tmp.renameTo(dst)) {
                FileOutputStream(dst).use { it.write(out) }
                tmp.delete()
            }
        } catch (_: Throwable) {
        }
    }

    private fun readSharpDiskCache(context: Context, tag: String): Bitmap? {
        val file = File(context.cacheDir, "wusper_sharp_$tag.jpg")
        if (!file.isFile || file.length() <= 128L) return null
        return try {
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        } catch (_: Throwable) {
            null
        }
    }

    private fun writeSharpDiskCache(context: Context, tag: String, bmp: Bitmap) {
        try {
            val tmp = File(context.cacheDir, "wusper_sharp_$tag.tmp")
            val dst = File(context.cacheDir, "wusper_sharp_$tag.jpg")
            FileOutputStream(tmp).use { fos ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos)
            }
            if (!tmp.renameTo(dst)) {
                tmp.copyTo(dst, overwrite = true)
                tmp.delete()
            }
        } catch (_: Throwable) {
        }
    }

    private fun decodeResourceBitmap(context: Context, resId: Int, maxDim: Int): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            inScaled = false
        }
        BitmapFactory.decodeResource(context.resources, resId, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        var sample = 1
        if (rawW > 0 && rawH > 0) {
            while (rawW / sample > maxDim || rawH / sample > maxDim) {
                sample *= 2
            }
        }
        val opts = BitmapFactory.Options().apply {
            inScaled = false
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeResource(context.resources, resId, opts)
    } catch (_: Throwable) {
        null
    }

    private fun decodeCustomBitmap(file: File, maxDim: Int): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) null
        else {
            var sample = 1
            while (rawW / sample > maxDim || rawH / sample > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bmp = BitmapFactory.decodeFile(file.absolutePath, opts)
            if (bmp != null) applyExifOrientation(file.absolutePath, bmp) else null
        }
    } catch (_: Throwable) {
        null
    }

    private fun applyExifOrientation(path: String, src: Bitmap): Bitmap {
        val deg = try {
            when (ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } catch (_: Throwable) {
            0f
        }
        if (deg == 0f) return src
        return try {
            val m = Matrix().apply { postRotate(deg) }
            val rotated = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
            if (rotated !== src) src.recycle()
            rotated
        } catch (_: Throwable) {
            src
        }
    }

    fun computeAverageLuminance(bmp: Bitmap): Float {
        val w = bmp.width
        val h = bmp.height
        if (w <= 0 || h <= 0) return 0.5f
        val cols = 16
        val rows = 16
        var sum = 0.0
        var count = 0
        for (ry in 0 until rows) {
            val y = ((ry + 0.5f) * h / rows).toInt().coerceIn(0, h - 1)
            for (rx in 0 until cols) {
                val x = ((rx + 0.5f) * w / cols).toInt().coerceIn(0, w - 1)
                val px = bmp.getPixel(x, y)
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                sum += (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0
                count++
            }
        }
        return if (count > 0) (sum / count).toFloat() else 0.5f
    }

    fun createFrostedBitmap(src: Bitmap, maxSide: Int, blurRadius: Int): Bitmap {
        val sw = src.width.coerceAtLeast(1)
        val sh = src.height.coerceAtLeast(1)
        val scale = min(1f, maxSide.toFloat() / max(sw, sh).toFloat())
        val dw = (sw * scale).roundToInt().coerceAtLeast(16)
        val dh = (sh * scale).roundToInt().coerceAtLeast(16)
        val scaled = Bitmap.createScaledBitmap(src, dw, dh, true)
        val pixels = IntArray(dw * dh)
        val tmp = IntArray(dw * dh)
        scaled.getPixels(pixels, 0, dw, 0, 0, dw, dh)
        if (scaled !== src) scaled.recycle()

        val r = blurRadius.coerceIn(1, 8)
        repeat(2) {
            boxBlurH(pixels, tmp, dw, dh, r)
            boxBlurV(tmp, pixels, dw, dh, r)
        }
        val out = Bitmap.createBitmap(dw, dh, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, dw, 0, 0, dw, dh)
        return out
    }

    private fun boxBlurH(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = 2 * r + 1
        for (y in 0 until h) {
            val row = y * w
            var sr = 0
            var sg = 0
            var sb = 0
            for (i in -r..r) {
                val p = src[row + i.coerceIn(0, w - 1)]
                sr += (p shr 16) and 0xFF
                sg += (p shr 8) and 0xFF
                sb += p and 0xFF
            }
            for (x in 0 until w) {
                dst[row + x] = (0xFF shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
                val addP = src[row + (x + r + 1).coerceAtMost(w - 1)]
                val remP = src[row + (x - r).coerceAtLeast(0)]
                sr += ((addP shr 16) and 0xFF) - ((remP shr 16) and 0xFF)
                sg += ((addP shr 8) and 0xFF) - ((remP shr 8) and 0xFF)
                sb += (addP and 0xFF) - (remP and 0xFF)
            }
        }
    }

    private fun boxBlurV(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = 2 * r + 1
        for (x in 0 until w) {
            var sr = 0
            var sg = 0
            var sb = 0
            for (i in -r..r) {
                val p = src[i.coerceIn(0, h - 1) * w + x]
                sr += (p shr 16) and 0xFF
                sg += (p shr 8) and 0xFF
                sb += p and 0xFF
            }
            for (y in 0 until h) {
                dst[y * w + x] = (0xFF shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
                val addP = src[(y + r + 1).coerceAtMost(h - 1) * w + x]
                val remP = src[(y - r).coerceAtLeast(0) * w + x]
                sr += ((addP shr 16) and 0xFF) - ((remP shr 16) and 0xFF)
                sg += ((addP shr 8) and 0xFF) - ((remP shr 8) and 0xFF)
                sb += (addP and 0xFF) - (remP and 0xFF)
            }
        }
    }
}
