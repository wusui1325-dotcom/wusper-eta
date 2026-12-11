package com.liquidglass.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.liquidglass.ui.engine.GlassOpticalSpec
import com.liquidglass.ui.engine.GlassSprings
import com.liquidglass.ui.engine.GlassSurface
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class SlideConfirmState { Idle, Confirming, Confirmed }

/**
 * **Drag — GlassSlideToConfirm**
 *
 * Slide-to-confirm track: drag the glass thumb to the end to trigger one deliberate
 * action; releasing early springs the thumb smoothly back to the start.
 */
@Composable
fun GlassSlideToConfirm(
    state: SlideConfirmState,
    onConfirmed: () -> Unit,
    modifier: Modifier = Modifier,
    idleLabel: String = "Slide to send",
    confirmingLabel: String = "Sending…",
    confirmedLabel: String = "Sent",
    accentColor: Color = Color(0xFF0EA5E9),
) {
    val thumbSize = 48.dp
    val trackPadding = 4.dp
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(
                if (state == SlideConfirmState.Confirmed) Color(0xFF10B981).copy(alpha = 0.28f)
                else Color.Black.copy(alpha = 0.22f),
            )
            .padding(trackPadding),
    ) {
        val maxDragPx = with(density) { (maxWidth - thumbSize).toPx().coerceAtLeast(1f) }
        val progress = (offsetX.value / maxDragPx).coerceIn(0f, 1f)

        LaunchedEffect(state, maxDragPx) {
            when (state) {
                SlideConfirmState.Idle -> offsetX.animateTo(0f, GlassSprings.slide())
                SlideConfirmState.Confirming, SlideConfirmState.Confirmed ->
                    offsetX.animateTo(maxDragPx, GlassSprings.slide())
            }
        }

        // Progress fill behind the glass thumb
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    (if (state == SlideConfirmState.Confirmed) Color(0xFF10B981) else accentColor)
                        .copy(alpha = 0.22f * progress),
                ),
        )

        // Label fades as thumb sweeps across
        Text(
            text = when (state) {
                SlideConfirmState.Idle -> idleLabel
                SlideConfirmState.Confirming -> confirmingLabel
                SlideConfirmState.Confirmed -> confirmedLabel
            },
            color = Color.White.copy(alpha = if (state == SlideConfirmState.Idle) 1f - progress * 0.7f else 0.95f),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.align(Alignment.Center),
        )

        // Draggable glass thumb
        GlassSurface(
            modifier = Modifier
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .size(thumbSize)
                .graphicsLayer {
                    val swell = 1f + 0.08f * progress
                    scaleX = swell
                    scaleY = swell
                }
                .draggable(
                    enabled = state == SlideConfirmState.Idle,
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        scope.launch {
                            offsetX.snapTo((offsetX.value + delta).coerceIn(0f, maxDragPx))
                        }
                    },
                    onDragStopped = {
                        if (offsetX.value >= maxDragPx * 0.82f) {
                            scope.launch { offsetX.animateTo(maxDragPx, GlassSprings.slide()) }
                            onConfirmed()
                        } else {
                            scope.launch { offsetX.animateTo(0f, GlassSprings.release()) }
                        }
                    },
                ),
            spec = GlassOpticalSpec.clear(tintColor = Color.White, tintAlpha = 0.36f),
            cornerRadius = 24.dp,
            pressGlow = progress * 0.6f,
        ) {
            Box(Modifier.align(Alignment.Center)) {
                when (state) {
                    SlideConfirmState.Idle -> Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = idleLabel,
                        tint = Color(0xFF0F172A),
                        modifier = Modifier.size(20.dp),
                    )
                    SlideConfirmState.Confirming -> CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFF0F172A),
                    )
                    SlideConfirmState.Confirmed -> Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = confirmedLabel,
                        tint = Color(0xFF059669),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
