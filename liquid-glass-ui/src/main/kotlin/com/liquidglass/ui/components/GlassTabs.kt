package com.liquidglass.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.liquidglass.ui.engine.GlassOpticalSpec
import com.liquidglass.ui.engine.GlassSprings
import com.liquidglass.ui.engine.GlassSurface

/**
 * **Travel — GlassTabs**
 *
 * Segmented control whose selection travels as a refracting glass lens (`SPRINGS.slide`).
 */
@Composable
fun GlassTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    trackColor: Color = Color.Black.copy(alpha = 0.14f),
    selectedTextColor: Color = Color(0xFF0F172A),
    unselectedTextColor: Color = Color.White.copy(alpha = 0.85f),
) {
    if (tabs.isEmpty()) return
    val clampedIndex = selectedIndex.coerceIn(0, tabs.lastIndex)

    BoxWithConstraints(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(23.dp))
            .background(trackColor)
            .padding(3.dp),
    ) {
        val tabWidth = maxWidth / tabs.size
        val lensOffset by animateDpAsState(
            targetValue = tabWidth * clampedIndex,
            animationSpec = GlassSprings.slide(),
            label = "glassTabLensOffset",
        )

        // Travelling glass lens
        GlassSurface(
            modifier = Modifier
                .offset(x = lensOffset)
                .width(tabWidth)
                .fillMaxHeight(),
            spec = GlassOpticalSpec.clear(tintColor = Color.White, tintAlpha = 0.34f),
            cornerRadius = 20.dp,
            elevation = 4.dp,
        ) {}

        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            tabs.forEachIndexed { index, title ->
                val isSelected = index == clampedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = { onSelect(index) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = title,
                        color = if (isSelected) selectedTextColor else unselectedTextColor,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
