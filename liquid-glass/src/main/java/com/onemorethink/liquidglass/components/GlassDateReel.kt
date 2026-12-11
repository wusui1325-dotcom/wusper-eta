package com.onemorethink.liquidglass.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.engine.GlassHapticKind
import com.onemorethink.liquidglass.engine.LocalGlassIsDark
import com.onemorethink.liquidglass.engine.Spring
import com.onemorethink.liquidglass.engine.SpringSpec
import com.onemorethink.liquidglass.engine.rememberGlassHaptics
import com.onemorethink.liquidglass.engine.rubberBand
import com.onemorethink.liquidglass.engine.stepSpring
import kotlinx.coroutines.channels.Channel
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Exact constants from `DATE_REEL` in `glass-date-reel.tsx`. */
object GlassDateReelConstants {
    const val ROW_DP = 36f
    const val ANGLE_RAD = (20.0 * PI / 180.0).toFloat()
    const val RADIUS_ROWS = 3.36f
    const val DEPTH = 4f
    const val FADE_EXP = 1.5f
    const val DRAG_PX = 42f
    const val FRICTION = 3f
    val SPRING = SpringSpec(omega = 17.5f, zeta = 1.04f)
    val SET_SPRING = SpringSpec(omega = 12.75f, zeta = 1.04f)
    const val STRETCH_LIMIT = 3f
    const val STRETCH_RESIST = 0.5f
    const val SIDE_SLOTS = 5
}

enum class GlassDateReelMode {
    Date,
    Time,
}

/**
 * Verb: **Spin** — 1:1 port of `glass-date-reel.tsx`.
 * Cylindrical 3D drum picker (`height = 2 * 3.36 * 36 = 241.92dp`) with exact perspective
 * projection `p = D / (D + R * (1 - cos θ))`, `scale(p, p * cos θ)`, `opacity = cos(θ)^1.5`,
 * rubber-band stretch past ends, flick inertia glide, tap-to-row, and sharp clipped center band!
 */
@Composable
fun GlassDateReel(
    modifier: Modifier = Modifier,
    mode: GlassDateReelMode = GlassDateReelMode.Date,
    month: Int = 11, // 0..11
    day: Int = 11,   // 1..31
    year: Int = 2026,
    hour: Int = 9,
    minute: Int = 41,
    onDateChange: ((month: Int, day: Int, year: Int) -> Unit)? = null,
    onTimeChange: ((hour: Int, minute: Int) -> Unit)? = null,
) {
    val isDark = LocalGlassIsDark.current
    val totalHeightDp = (2f * GlassDateReelConstants.RADIUS_ROWS * GlassDateReelConstants.ROW_DP).dp
    val bandColor = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.05f)
    val months = remember {
        listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    }
    val days = remember { (1..31).map { it.toString().padStart(2, '0') } }
    val years = remember { (2020..2035).map { it.toString() } }
    val hours = remember { (0..23).map { it.toString().padStart(2, '0') } }
    val minutes = remember { (0..59).map { it.toString().padStart(2, '0') } }

    Box(
        modifier = modifier
            .height(totalHeightDp)
            .clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        // Flat translucent selection band across all wheels
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(GlassDateReelConstants.ROW_DP.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(bandColor),
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (mode == GlassDateReelMode.Date) {
                ReelDrumWheel(
                    entries = months,
                    selectedIndex = month.coerceIn(0, 11),
                    onSelect = { onDateChange?.invoke(it, day, year) },
                    width = 118.dp,
                    isDark = isDark,
                )
                ReelDrumWheel(
                    entries = days,
                    selectedIndex = (day - 1).coerceIn(0, 30),
                    onSelect = { onDateChange?.invoke(month, it + 1, year) },
                    width = 56.dp,
                    isDark = isDark,
                )
                ReelDrumWheel(
                    entries = years,
                    selectedIndex = (year - 2020).coerceIn(0, years.lastIndex),
                    onSelect = { onDateChange?.invoke(month, day, 2020 + it) },
                    width = 76.dp,
                    isDark = isDark,
                )
            } else {
                ReelDrumWheel(
                    entries = hours,
                    selectedIndex = hour.coerceIn(0, 23),
                    onSelect = { onTimeChange?.invoke(it, minute) },
                    width = 68.dp,
                    isDark = isDark,
                )
                Text(
                    text = ":",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isDark) Color.White else Color(0xFF171717),
                )
                ReelDrumWheel(
                    entries = minutes,
                    selectedIndex = minute.coerceIn(0, 59),
                    onSelect = { onTimeChange?.invoke(hour, it) },
                    width = 68.dp,
                    isDark = isDark,
                )
            }
        }
    }
}

@Composable
private fun ReelDrumWheel(
    entries: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    width: Dp,
    isDark: Boolean,
) {
    val density = LocalDensity.current.density
    val rowDp = GlassDateReelConstants.ROW_DP
    val rDp = GlassDateReelConstants.RADIUS_ROWS * rowDp // 120.96dp
    val dDp = GlassDateReelConstants.DEPTH * rDp         // 483.84dp
    val angle = GlassDateReelConstants.ANGLE_RAD

    val sim = remember {
        object {
            val spring = Spring(selectedIndex.toFloat(), 0f)
            var dragging = false
            var glideVel = 0f
            var targetIdx = selectedIndex
        }
    }
    val haptics = rememberGlassHaptics()
    val currentHaptics by rememberUpdatedState(haptics)
    var pos by remember { mutableFloatStateOf(selectedIndex.toFloat()) }
    val wakeChannel = remember { Channel<Unit>(Channel.CONFLATED) }
    val currentEntries by rememberUpdatedState(entries)
    val currentSelectedIndex by rememberUpdatedState(selectedIndex)
    val currentOnSelect by rememberUpdatedState(onSelect)

    LaunchedEffect(selectedIndex) {
        if (!sim.dragging && sim.targetIdx != selectedIndex) {
            sim.targetIdx = selectedIndex
            wakeChannel.trySend(Unit)
        }
    }

    LaunchedEffect(Unit) {
        var lastTickIdx = selectedIndex
        while (true) {
            wakeChannel.receive()
            if (sim.dragging) continue
            var lastNanos = 0L
            while (!sim.dragging) {
                var moving = false
                withFrameNanos { now ->
                    val dt = if (lastNanos == 0L) 1f / 60f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    lastNanos = now
                    val maxIdx = (currentEntries.lastIndex).coerceAtLeast(0)
                    if (abs(sim.glideVel) > 0.35f) {
                        sim.spring.x += sim.glideVel * dt
                        sim.glideVel *= exp(-GlassDateReelConstants.FRICTION * dt)
                        val clamped = sim.spring.x.coerceIn(-GlassDateReelConstants.STRETCH_LIMIT, maxIdx + GlassDateReelConstants.STRETCH_LIMIT)
                        sim.spring.x = clamped
                        if (sim.spring.x < 0f || sim.spring.x > maxIdx) {
                            sim.glideVel = 0f
                        }
                        sim.targetIdx = sim.spring.x.roundToInt().coerceIn(0, maxIdx)
                        if (sim.targetIdx != lastTickIdx) {
                            lastTickIdx = sim.targetIdx
                            currentHaptics.fire(GlassHapticKind.Tick)
                        }
                        pos = sim.spring.x
                        moving = true
                    } else {
                        sim.glideVel = 0f
                        val clampedTarget = sim.targetIdx.coerceIn(0, maxIdx)
                        moving = stepSpring(sim.spring, clampedTarget.toFloat(), GlassDateReelConstants.SPRING, dt)
                        val curIdx = sim.spring.x.roundToInt().coerceIn(0, maxIdx)
                        if (curIdx != lastTickIdx) {
                            lastTickIdx = curIdx
                            currentHaptics.fire(GlassHapticKind.Tick)
                        }
                        pos = sim.spring.x
                    }
                }
                if (!moving) {
                    val finalIdx = sim.targetIdx.coerceIn(0, currentEntries.lastIndex.coerceAtLeast(0))
                    if (finalIdx != currentSelectedIndex) currentOnSelect(finalIdx)
                    break
                }
            }
        }
    }

    val drumTextColor = if (isDark) Color(0xFFA3A3A3) else Color(0xFF737373)
    val lensTextColor = if (isDark) Color.White else Color(0xFF0B0B0C)

    Box(
        modifier = Modifier
            .width(width)
            .height((2f * rDp).dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    sim.dragging = true
                    sim.glideVel = 0f
                    val startY = down.position.y / density
                    val startPos = sim.spring.x
                    var movedPx = 0f
                    val samples = ArrayDeque<Pair<Long, Float>>()
                    samples.addLast(System.currentTimeMillis() to startY)

                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id }
                        if (ch == null || !ch.pressed) {
                            val nowMs = System.currentTimeMillis()
                            val maxIdx = currentEntries.lastIndex.coerceAtLeast(0)
                            sim.dragging = false
                            if (movedPx < 4f) {
                                // Tap maps y on cylinder via asin(y / R) / angle
                                val relY = ((down.position.y / density) - rDp) / rDp
                                val deltaRows = (asin(relY.coerceIn(-0.98f, 0.98f)) / angle).roundToInt()
                                sim.targetIdx = (sim.spring.x.roundToInt() + deltaRows).coerceIn(0, maxIdx)
                                currentOnSelect(sim.targetIdx)
                            } else {
                                val old = samples.firstOrNull { nowMs - it.first <= 60L } ?: samples.firstOrNull()
                                val newest = samples.lastOrNull()
                                val dtSec = if (old != null && newest != null) (newest.first - old.first) / 1000f else 0f
                                val rowsPerSec = if (dtSec > 0.005f && old != null && newest != null) {
                                    -((newest.second - old.second) / GlassDateReelConstants.DRAG_PX) / dtSec
                                } else {
                                    0f
                                }
                                if (abs(rowsPerSec) > 0.5f) {
                                    sim.glideVel = rowsPerSec.coerceIn(-22f, 22f)
                                } else {
                                    sim.targetIdx = sim.spring.x.roundToInt().coerceIn(0, maxIdx)
                                    currentOnSelect(sim.targetIdx)
                                }
                            }
                            wakeChannel.trySend(Unit)
                            break
                        }
                        ch.consume()
                        val curY = ch.position.y / density
                        val maxIdx = currentEntries.lastIndex.coerceAtLeast(0)
                        movedPx = maxOf(movedPx, abs(curY - startY))
                        val raw = startPos - (curY - startY) / GlassDateReelConstants.DRAG_PX
                        val bounded = when {
                            raw < 0f -> rubberBand(raw, GlassDateReelConstants.STRETCH_LIMIT, GlassDateReelConstants.STRETCH_RESIST)
                            raw > maxIdx -> maxIdx + rubberBand(raw - maxIdx, GlassDateReelConstants.STRETCH_LIMIT, GlassDateReelConstants.STRETCH_RESIST)
                            else -> raw
                        }
                        sim.spring.snap(bounded)
                        pos = bounded
                        val nowMs = System.currentTimeMillis()
                        samples.addLast(nowMs to curY)
                        while (samples.size > 6 && nowMs - samples.first().first > 80L) samples.removeFirst()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val centerIdx = pos.roundToInt()
        for (slot in -GlassDateReelConstants.SIDE_SLOTS..GlassDateReelConstants.SIDE_SLOTS) {
            val idx = centerIdx + slot
            if (idx !in entries.indices) continue
            val theta = (idx - pos) * angle
            if (abs(theta) >= (PI / 2.0).toFloat() - 1e-3f) continue
            val cosT = cos(theta)
            val sinT = sin(theta)
            val p = dDp / (dDp + rDp * (1f - cosT))
            val tyPx = rDp * sinT * density
            val isCenterBand = abs(idx - pos) < 0.48f
            val alpha = if (isCenterBand) 1f else cosT.coerceAtLeast(0f).pow(GlassDateReelConstants.FADE_EXP)

            Text(
                text = entries[idx],
                fontSize = 18.sp,
                fontWeight = if (isCenterBand) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isCenterBand) lensTextColor else drumTextColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationY = tyPx
                        scaleX = p
                        scaleY = p * cosT
                        this.alpha = alpha
                    },
            )
        }
    }
}
