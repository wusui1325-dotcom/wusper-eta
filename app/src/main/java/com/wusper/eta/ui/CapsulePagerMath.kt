package com.wusper.eta.ui

import kotlin.math.floor

/**
 * Maps a continuous capsule position (0..lastIndex) to PagerState.scrollToPage args.
 * [PagerState.scrollToPage] only accepts pageOffsetFraction in -0.5..0.5; past halfway
 * folds into the next page with a negative offset.
 */
fun capsuleDragPageOffset(position: Float, lastIndex: Int): Pair<Int, Float> {
    val last = lastIndex.coerceAtLeast(0)
    val clamped = position.coerceIn(0f, last.toFloat())
    var page = floor(clamped.toDouble()).toInt()
    var offset = clamped - page
    if (offset > 0.5f) {
        if (page < last) {
            page += 1
            offset -= 1f
        } else {
            offset = 0.5f
        }
    } else if (offset < -0.5f) {
        if (page > 0) {
            page -= 1
            offset += 1f
        } else {
            offset = -0.5f
        }
    }
    page = page.coerceIn(0, last)
    return page to offset.coerceIn(-0.5f, 0.5f)
}
