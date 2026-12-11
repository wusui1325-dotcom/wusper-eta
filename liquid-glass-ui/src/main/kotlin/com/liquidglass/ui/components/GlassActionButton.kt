package com.liquidglass.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.liquidglass.ui.engine.GlassDroplet
import com.liquidglass.ui.engine.GlassOpticalSpec
import com.liquidglass.ui.engine.GlassSprings
import com.liquidglass.ui.engine.GlassSurface

enum class ActionButtonState { Idle, Loading, Done }

/**
 * **Merge — GlassActionButton**
 *
 * Async action button: its arrow floats apart as a separate glass droplet when idle
 * and melts smoothly into the pill body (`SPRINGS.dropletIn` + AGSL `melt` SDF)
 * through `Loading` -> `Done`.
 */
@Composable
fun GlassActionButton(
    state: ActionButtonState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    idleLabel: String = "Deploy",
    loadingLabel: String = "Deploying…",
    doneLabel: String = "Deployed",
    tintColor: Color = Color(0xFF0EA5E9),
) {
    val isMerged = state != ActionButtonState.Idle
    val separation by animateFloatAsState(
        targetValue = if (isMerged) 0f else 1f,
        animationSpec = if (isMerged) GlassSprings.dropletIn() else GlassSprings.dropletOut(),
        label = "dropletSeparation",
    )
    val scale by animateFloatAsState(
        targetValue = if (state == ActionButtonState.Loading) 0.98f else 1f,
        animationSpec = GlassSprings.press(),
        label = "actionScale",
    )

    var widthPx by remember { mutableFloatStateOf(300f) }
    var heightPx by remember { mutableFloatStateOf(120f) }

    val dropletRadius = (heightPx * 0.44f).coerceAtLeast(18f)
    val dropletOffset = separation * (dropletRadius * 1.45f)
    val droplet = remember(widthPx, heightPx, dropletOffset, dropletRadius) {
        GlassDroplet(
            centerX = widthPx - dropletRadius - 6f + dropletOffset * 0.35f,
            centerY = heightPx * 0.5f,
            radius = dropletRadius * (0.75f + 0.25f * separation),
            smoothnessK = 22f * (1.15f - 0.55f * separation),
        )
    }

    val activeTint = when (state) {
        ActionButtonState.Done -> Color(0xFF10B981)
        else -> tintColor
    }

    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                enabled = state == ActionButtonState.Idle,
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onClick,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassSurface(
            modifier = Modifier
                .height(48.dp)
                .onSizeChanged {
                    widthPx = it.width.toFloat()
                    heightPx = it.height.toFloat()
                },
            spec = GlassOpticalSpec.tinted(tintColor = activeTint, tintAlpha = 0.78f),
            cornerRadius = 24.dp,
            droplet = droplet,
            pressGlow = if (state == ActionButtonState.Loading) 0.5f else 0f,
        ) {
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AnimatedContent(targetState = state, label = "actionLabel") { s ->
                    Text(
                        text = when (s) {
                            ActionButtonState.Idle -> idleLabel
                            ActionButtonState.Loading -> loadingLabel
                            ActionButtonState.Done -> doneLabel
                        },
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
                if (state == ActionButtonState.Loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                } else if (state == ActionButtonState.Done) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // Detached arrow droplet that glides into the body when pressed
        if (separation > 0.04f) {
            Spacer(Modifier.width((8f * separation).dp))
            GlassSurface(
                modifier = Modifier
                    .size(44.dp)
                    .graphicsLayer {
                        translationX = -16f * (1f - separation)
                        scaleX = 0.7f + 0.3f * separation
                        scaleY = 0.7f + 0.3f * separation
                        alpha = separation.coerceIn(0f, 1f)
                    },
                spec = GlassOpticalSpec.tinted(tintColor = activeTint, tintAlpha = 0.78f),
                cornerRadius = 22.dp,
            ) {
                Box(Modifier.align(Alignment.Center)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = idleLabel,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
