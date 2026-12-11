package com.wusper.eta.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wusper.eta.R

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
    else -> null // GMB: no verified universal mark; keep glyph
}

fun operatorFallbackGlyph(co: String): ImageVector = when (co.uppercase()) {
    "KMB" -> Glyphs.kmb
    "GMB" -> Glyphs.gmb
    "LRT" -> Glyphs.lightRail
    "MTR", "MTRB", "MTRBUS" -> Glyphs.mtr
    "CTB", "NWFB", "LWB", "NLB" -> Glyphs.ctb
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
        Image(
            painter = painterResource(res),
            contentDescription = null,
            modifier = Modifier
                .height(size)
                .wrapContentWidth(),
            contentScale = ContentScale.FillHeight,
        )
    } else {
        Glyph(operatorFallbackGlyph(co), null, tint, size)
    }
}
