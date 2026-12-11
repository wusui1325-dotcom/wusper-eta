package com.liquidglass.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.liquidglass.ui.engine.GlassOpticalSpec
import com.liquidglass.ui.engine.GlassSprings
import com.liquidglass.ui.engine.GlassSurface
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * **Rise — GlassDialog**
 *
 * A pane of frosted glass that rises over the dimmed screen with an overshoot spring.
 */
@Composable
fun GlassDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!visible) return

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val scale by animateFloatAsState(
            targetValue = 1f,
            animationSpec = GlassSprings.press(),
            label = "dialogScale",
        )
        Box(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
        ) {
            GlassCard(
                modifier = modifier.fillMaxWidth(),
                cornerRadius = 28.dp,
                tintAlpha = 0.72f,
            ) {
                Text(
                    text = title,
                    color = Color(0xFF0F172A),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
                Spacer(Modifier.height(10.dp))
                content()
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                ) {
                    actions()
                }
            }
        }
    }
}

data class GlassAccordionItem(
    val title: String,
    val body: String,
)

/**
 * **Part — GlassAccordion**
 *
 * A list of glass pills that each open into a frosted card while siblings make room.
 */
@Composable
fun GlassAccordion(
    items: List<GlassAccordionItem>,
    modifier: Modifier = Modifier,
) {
    var expandedIndex by remember { mutableStateOf<Int?>(0) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items.forEachIndexed { index, item ->
            val isOpen = expandedIndex == index
            val chevron by animateFloatAsState(
                targetValue = if (isOpen) 180f else 0f,
                animationSpec = GlassSprings.slide(),
                label = "accordionChevron",
            )

            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expandedIndex = if (isOpen) null else index },
                spec = GlassOpticalSpec.frosted(tintAlpha = if (isOpen) 0.56f else 0.36f),
                cornerRadius = if (isOpen) 22.dp else 26.dp,
            ) {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = item.title,
                            color = Color(0xFF0F172A),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = Color(0xFF334155),
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer { rotationZ = chevron },
                        )
                    }
                    AnimatedVisibility(
                        visible = isOpen,
                        enter = fadeIn() + expandVertically(animationSpec = GlassSprings.slide()),
                        exit = fadeOut() + shrinkVertically(animationSpec = GlassSprings.dropletIn()),
                    ) {
                        Text(
                            text = item.body,
                            color = Color(0xFF334155),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
            }
        }
    }
}

data class GlassToastMessage(
    val id: Long,
    val title: String,
    val subtitle: String? = null,
)

@Stable
class GlassToastHostState {
    internal val messages = mutableStateListOf<GlassToastMessage>()
    private var nextId = 1L

    fun show(title: String, subtitle: String? = null) {
        messages.add(0, GlassToastMessage(nextId++, title, subtitle))
        if (messages.size > 5) messages.removeAt(messages.lastIndex)
    }

    fun dismiss(id: Long) {
        messages.removeAll { it.id == id }
    }

    fun clearAll() {
        messages.clear()
    }
}

@Composable
fun rememberGlassToastHostState(): GlassToastHostState = remember { GlassToastHostState() }

/**
 * **Arrive — GlassToaster**
 *
 * Stacked glass toasts that arrive from the edge; tap the pile to expand or swipe each away.
 */
@Composable
fun GlassToaster(
    state: GlassToastHostState,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    if (state.messages.isEmpty()) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (expanded && state.messages.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                GlassButton(onClick = { expanded = false }) { Text("Show less") }
                GlassButton(onClick = {
                    expanded = false
                    state.clearAll()
                }) { Text("Clear all") }
            }
        }

        val visible = if (expanded) state.messages else state.messages.take(1)
        visible.forEach { toast ->
            var dragX by remember(toast.id) { mutableFloatStateOf(0f) }
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(dragX.roundToInt(), 0) }
                    .graphicsLayer { alpha = (1f - abs(dragX) / 360f).coerceIn(0.15f, 1f) }
                    .clickable {
                        if (!expanded && state.messages.size > 1) expanded = true
                    }
                    .draggable(
                        orientation = Orientation.Horizontal,
                        state = rememberDraggableState { delta -> dragX += delta },
                        onDragStopped = {
                            if (abs(dragX) > 140f) state.dismiss(toast.id) else dragX = 0f
                        },
                    ),
                spec = GlassOpticalSpec.frosted(tintAlpha = 0.72f),
                cornerRadius = 22.dp,
                elevation = 10.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = toast.title,
                            color = Color(0xFF0F172A),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        )
                        if (toast.subtitle != null) {
                            Text(
                                text = toast.subtitle,
                                color = Color(0xFF475569),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    if (!expanded && state.messages.size > 1) {
                        GlassBadge(text = "+${state.messages.size - 1}")
                    }
                }
            }
        }
    }
}
