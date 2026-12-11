package com.liquidglass.ui.components

import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.liquidglass.ui.engine.GlassOpticalSpec
import com.liquidglass.ui.engine.GlassSurface
import kotlin.math.abs

/**
 * **Wheel — GlassDateReel**
 *
 * Drum-style inertial wheel picker framed by a central refracting glass lens band.
 */
@Composable
fun GlassDateReel(
    selectedMonth: Int,
    selectedDay: Int,
    selectedYear: Int,
    onDateChange: (month: Int, day: Int, year: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val months = remember { listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec") }
    val days = remember { (1..31).map { it.toString().padStart(2, '0') } }
    val years = remember { (2024..2030).map { it.toString() } }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(156.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Central glass selection lens
        GlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            spec = GlassOpticalSpec.clear(tintColor = Color.White, tintAlpha = 0.28f),
            cornerRadius = 16.dp,
            elevation = 4.dp,
        ) {}

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            WheelColumn(
                items = months,
                initialIndex = (selectedMonth - 1).coerceIn(0, 11),
                onIndexChanged = { idx -> onDateChange(idx + 1, selectedDay, selectedYear) },
                modifier = Modifier.weight(1f),
            )
            WheelColumn(
                items = days,
                initialIndex = (selectedDay - 1).coerceIn(0, 30),
                onIndexChanged = { idx -> onDateChange(selectedMonth, idx + 1, selectedYear) },
                modifier = Modifier.weight(1f),
            )
            WheelColumn(
                items = years,
                initialIndex = (selectedYear - 2024).coerceIn(0, years.lastIndex),
                onIndexChanged = { idx -> onDateChange(selectedMonth, selectedDay, 2024 + idx) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun WheelColumn(
    items: List<String>,
    initialIndex: Int,
    onIndexChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val centerIndex by remember { derivedStateOf { listState.firstVisibleItemIndex } }

    LaunchedEffect(centerIndex) {
        onIndexChanged(centerIndex.coerceIn(0, items.lastIndex))
    }

    LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(vertical = 56.dp),
        modifier = modifier.height(156.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(items.size) { index ->
            val distance = abs(index - centerIndex).coerceAtMost(2)
            Box(
                modifier = Modifier
                    .height(44.dp)
                    .graphicsLayer {
                        val s = 1f - distance * 0.12f
                        scaleX = s
                        scaleY = s
                        alpha = 1f - distance * 0.35f
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = items[index],
                    color = if (distance == 0) Color(0xFF0F172A) else Color(0xFF334155),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = if (distance == 0) FontWeight.Bold else FontWeight.Medium,
                    ),
                )
            }
        }
    }
}
