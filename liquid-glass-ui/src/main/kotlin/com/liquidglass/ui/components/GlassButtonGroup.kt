package com.liquidglass.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.liquidglass.ui.engine.GlassOpticalSpec
import com.liquidglass.ui.engine.GlassSprings
import com.liquidglass.ui.engine.GlassSurface

data class GlassGroupAction(
    val label: String,
    val icon: ImageVector? = null,
    val onClick: () -> Unit,
)

/**
 * **Share — GlassButtonGroup**
 *
 * Related actions in one unified body of glass with crisp separators; pressing any item
 * swells the shared lens smoothly.
 */
@Composable
fun GlassButtonGroup(
    actions: List<GlassGroupAction>,
    modifier: Modifier = Modifier,
    contentColor: Color = Color(0xFF0F172A),
) {
    val sources = remember(actions.size) { List(actions.size) { MutableInteractionSource() } }
    val pressedStates = sources.map { it.collectIsPressedAsState().value }
    val anyPressed = pressedStates.any { it }

    val scale by animateFloatAsState(
        targetValue = if (anyPressed) 1.035f else 1f,
        animationSpec = GlassSprings.hoverX(),
        label = "buttonGroupScale",
    )

    GlassSurface(
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        spec = GlassOpticalSpec.clear(tintColor = Color.White, tintAlpha = 0.24f),
        cornerRadius = 22.dp,
        pressGlow = if (anyPressed) 0.5f else 0f,
    ) {
        Row(
            modifier = Modifier.height(44.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            actions.forEachIndexed { index, action ->
                if (index > 0) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(22.dp)
                            .background(Color.White.copy(alpha = 0.4f)),
                    )
                }
                Row(
                    modifier = Modifier
                        .clickable(
                            interactionSource = sources[index],
                            indication = null,
                            onClick = action.onClick,
                        )
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (action.icon != null) {
                        Icon(
                            imageVector = action.icon,
                            contentDescription = action.label,
                            tint = contentColor,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = action.label,
                        color = contentColor,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    )
                }
            }
        }
    }
}
