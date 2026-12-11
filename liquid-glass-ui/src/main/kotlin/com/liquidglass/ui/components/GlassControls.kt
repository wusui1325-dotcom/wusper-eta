package com.liquidglass.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.liquidglass.ui.engine.GlassOpticalSpec
import com.liquidglass.ui.engine.GlassSprings
import com.liquidglass.ui.engine.GlassSurface

/**
 * **Slide — GlassRangeSlider**
 *
 * Range slider whose thumb is a compact pill at rest and opens into a wide
 * refracting glass lens while held or dragged.
 */
@Composable
fun GlassRangeSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    activeColor: Color = Color(0xFF0EA5E9),
) {
    var dragging by remember { mutableStateOf(false) }
    val normalized = ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
    val thumbWidth by animateDpAsState(
        targetValue = if (dragging) 46.dp else 28.dp,
        animationSpec = GlassSprings.hoverX(),
        label = "sliderThumbWidth",
    )
    val thumbHeight by animateDpAsState(
        targetValue = if (dragging) 30.dp else 22.dp,
        animationSpec = GlassSprings.hoverY(),
        label = "sliderThumbHeight",
    )
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .pointerInput(valueRange) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onValueChange(valueRange.start + frac * (valueRange.endInclusive - valueRange.start))
                }
            }
            .pointerInput(valueRange) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onValueChange(valueRange.start + frac * (valueRange.endInclusive - valueRange.start))
                    },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val trackWidthPx = with(density) { maxWidth.toPx() }
        val thumbW = with(density) { thumbWidth.toPx() }
        val thumbX = with(density) { ((trackWidthPx - thumbW) * normalized).toDp() }

        // Background track
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color.White.copy(alpha = 0.25f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(normalized)
                    .height(8.dp)
                    .background(activeColor),
            )
        }

        // Expanding glass thumb
        GlassSurface(
            modifier = Modifier
                .offset(x = thumbX)
                .width(thumbWidth)
                .height(thumbHeight),
            spec = GlassOpticalSpec.clear(tintColor = Color.White, tintAlpha = if (dragging) 0.22f else 0.48f),
            cornerRadius = 15.dp,
            pressGlow = if (dragging) 0.7f else 0f,
        ) {}
    }
}

/**
 * **Flip — GlassSwitch**
 *
 * On/off toggle whose knob swells into a clear glass lens while crossing the track.
 */
@Composable
fun GlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    checkedTrackColor: Color = Color(0xFF10B981),
    uncheckedTrackColor: Color = Color.Black.copy(alpha = 0.22f),
) {
    val trackColor by animateColorAsState(
        targetValue = if (checked) checkedTrackColor else uncheckedTrackColor,
        label = "switchTrackColor",
    )
    val knobOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 2.dp,
        animationSpec = GlassSprings.slide(),
        label = "switchKnobOffset",
    )
    val knobScale by animateFloatAsState(
        targetValue = if (checked) 1.04f else 1f,
        animationSpec = GlassSprings.press(),
        label = "switchKnobScale",
    )

    Box(
        modifier = modifier
            .width(56.dp)
            .height(32.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(trackColor)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = { onCheckedChange(!checked) },
            )
            .padding(2.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        GlassSurface(
            modifier = Modifier
                .offset(x = knobOffset)
                .size(28.dp)
                .graphicsLayer {
                    scaleX = knobScale
                    scaleY = knobScale
                },
            spec = GlassOpticalSpec.clear(tintColor = Color.White, tintAlpha = 0.55f),
            cornerRadius = 14.dp,
            elevation = 4.dp,
        ) {}
    }
}

/**
 * **Tick — GlassCheckbox**
 *
 * Checkbox sealed under a clear glass cap: the box and its checkmark sit beneath the lens.
 */
@Composable
fun GlassCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    checkedColor: Color = Color(0xFF0EA5E9),
    labelColor: Color = Color(0xFF0F172A),
) {
    val scale by animateFloatAsState(
        targetValue = if (checked) 1.06f else 1f,
        animationSpec = GlassSprings.press(),
        label = "checkboxScale",
    )

    Row(
        modifier = modifier.clickable(
            indication = null,
            interactionSource = remember { MutableInteractionSource() },
            onClick = { onCheckedChange(!checked) },
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassSurface(
            modifier = Modifier
                .size(28.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            spec = if (checked) {
                GlassOpticalSpec.tinted(tintColor = checkedColor, tintAlpha = 0.80f)
            } else {
                GlassOpticalSpec.clear(tintColor = Color.White, tintAlpha = 0.25f)
            },
            cornerRadius = 9.dp,
            elevation = 3.dp,
        ) {
            if (checked) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = label,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp).align(Alignment.Center),
                )
            }
        }
        if (label != null) {
            Spacer(Modifier.width(10.dp))
            Text(
                text = label,
                color = labelColor,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
