package com.wusper.eta.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wusper.eta.R
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Off-main-thread cached operator logo decoder (eliminates main-thread PNG decode jank on Compose Frame 0). */
object OperatorLogoCache {
    private val mem = ConcurrentHashMap<Int, ImageBitmap>()

    fun peek(resId: Int): ImageBitmap? = mem[resId]

    fun decodeSync(context: Context, resId: Int): ImageBitmap? {
        mem[resId]?.let { return it }
        return try {
            val opts = BitmapFactory.Options().apply {
                inSampleSize = 2
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeResource(context.resources, resId, opts)?.asImageBitmap()?.also {
                mem[resId] = it
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun prewarm(context: Context) {
        val common = intArrayOf(
            R.drawable.ic_op_kmb,
            R.drawable.ic_op_ctb,
            R.drawable.ic_op_lwb,
            R.drawable.ic_op_nlb,
            R.drawable.ic_op_mtrb,
        )
        for (res in common) {
            decodeSync(context, res)
        }
    }
}

/** Real operator logos for bus route rows (not the navigation bar). */
fun operatorLogoRes(co: String): Int? = when (co.uppercase()) {
    "KMB" -> R.drawable.ic_op_kmb
    "CTB", "CITYBUS", "NWFB" -> R.drawable.ic_op_ctb // NWFB merged into Citybus (2023)
    "LWB" -> R.drawable.ic_op_lwb
    "NLB" -> R.drawable.ic_op_nlb
    "MTRB", "MTRBUS" -> R.drawable.ic_op_mtrb
    "DB" -> R.drawable.ic_op_db
    "PI" -> R.drawable.ic_op_pi
    "XB", "KCB" -> R.drawable.ic_op_xb
    "SZBUS" -> R.drawable.ic_op_szbus
    "GZBUS" -> R.drawable.ic_op_gzbus
    "SZM" -> R.drawable.ic_op_szm
    "GZM" -> R.drawable.ic_op_gzm
    else -> null // GMB: no verified universal mark; keep glyph
}

fun operatorFallbackGlyph(co: String): ImageVector = when (co.uppercase()) {
    "KMB" -> Glyphs.kmb
    "GMB" -> Glyphs.gmb
    "LRT" -> Glyphs.lightRail
    "MTR", "MTRB", "MTRBUS", "SZM", "GZM" -> Glyphs.mtr
    "CTB", "NWFB", "LWB", "NLB", "SZBUS", "GZBUS" -> Glyphs.ctb
    else -> Glyphs.bus
}

@Composable
fun OperatorMark(
    co: String,
    tint: androidx.compose.ui.graphics.Color,
    size: Dp = 16.dp,
) {
    val res = operatorLogoRes(co)
    if (res != null) {
        val context = LocalContext.current
        var bmp by remember(res) { mutableStateOf(OperatorLogoCache.peek(res)) }
        if (bmp == null) {
            LaunchedEffect(res) {
                bmp = withContext(Dispatchers.IO) { OperatorLogoCache.decodeSync(context, res) }
            }
        }
        val ready = bmp
        if (ready != null) {
            Image(
                bitmap = ready,
                contentDescription = null,
                modifier = Modifier
                    .height(size)
                    .wrapContentWidth(),
                contentScale = ContentScale.FillHeight,
            )
        } else {
            Glyph(operatorFallbackGlyph(co), null, tint, size)
        }
    } else {
        Glyph(operatorFallbackGlyph(co), null, tint, size)
    }
}
