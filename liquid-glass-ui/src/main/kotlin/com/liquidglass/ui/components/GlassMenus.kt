package com.liquidglass.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.liquidglass.ui.engine.GlassOpticalSpec
import com.liquidglass.ui.engine.GlassSprings
import com.liquidglass.ui.engine.GlassSurface

/**
 * **Stretch — GlassSelect**
 *
 * Select whose list swells out of its trigger as one body of frosted glass
 * and folds back with spring physics.
 */
@Composable
fun <T> GlassSelect(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    optionLabel: (T) -> String = { it.toString() },
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = GlassSprings.slide(),
        label = "selectChevron",
    )

    Column(modifier = modifier.widthIn(min = 180.dp)) {
        GlassButton(
            onClick = { expanded = !expanded },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(optionLabel(selected))
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = chevronRot },
                )
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(animationSpec = GlassSprings.slide()),
            exit = fadeOut() + shrinkVertically(animationSpec = GlassSprings.dropletIn()),
        ) {
            GlassSurface(
                modifier = Modifier
                    .padding(top = 6.dp)
                    .fillMaxWidth(),
                spec = GlassOpticalSpec.frosted(tintAlpha = 0.56f),
                cornerRadius = 20.dp,
                elevation = 10.dp,
            ) {
                Column(modifier = Modifier.padding(6.dp)) {
                    options.forEach { item ->
                        val isSelected = item == selected
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelect(item)
                                    expanded = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = optionLabel(item),
                                color = Color(0xFF0F172A),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                ),
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color(0xFF0EA5E9),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

data class GlassMenuItem(
    val label: String,
    val icon: ImageVector? = null,
    val shortcut: String? = null,
    val destructive: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * **Open — GlassDropdownMenu**
 *
 * Menu of actions that swells out of its trigger button as a single frosted glass surface.
 */
@Composable
fun GlassDropdownMenu(
    triggerLabel: String,
    items: List<GlassMenuItem>,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = modifier) {
        GlassButton(onClick = { expanded = !expanded }) {
            Text(triggerLabel)
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(animationSpec = GlassSprings.slide()),
            exit = fadeOut() + shrinkVertically(animationSpec = GlassSprings.dropletIn()),
        ) {
            GlassSurface(
                modifier = Modifier
                    .padding(top = 6.dp)
                    .widthIn(min = 210.dp),
                spec = GlassOpticalSpec.frosted(tintAlpha = 0.62f),
                cornerRadius = 20.dp,
                elevation = 10.dp,
            ) {
                Column(modifier = Modifier.padding(6.dp)) {
                    items.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    expanded = false
                                    item.onClick()
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val color = if (item.destructive) Color(0xFFDC2626) else Color(0xFF0F172A)
                                if (item.icon != null) {
                                    Icon(item.icon, null, tint = color, modifier = Modifier.size(17.dp))
                                }
                                Text(item.label, color = color, style = MaterialTheme.typography.bodyMedium)
                            }
                            if (item.shortcut != null) {
                                Text(
                                    text = item.shortcut,
                                    color = Color(0xFF64748B),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * **Unfold — GlassPopover**
 *
 * A compact frosted surface that unfolds directly from its trigger button.
 */
@Composable
fun GlassPopover(
    triggerLabel: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }

    Column(modifier = modifier) {
        GlassButton(onClick = { open = !open }) {
            Text(triggerLabel)
        }
        AnimatedVisibility(
            visible = open,
            enter = fadeIn() + expandVertically(animationSpec = GlassSprings.hoverX()),
            exit = fadeOut() + shrinkVertically(animationSpec = GlassSprings.dropletIn()),
        ) {
            Box(Modifier.padding(top = 8.dp)) {
                GlassCard(
                    cornerRadius = 20.dp,
                    tintAlpha = 0.62f,
                ) {
                    content { open = false }
                }
            }
        }
    }
}
