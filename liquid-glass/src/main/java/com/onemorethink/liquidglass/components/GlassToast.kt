package com.onemorethink.liquidglass.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.onemorethink.liquidglass.effects.GlassSweepController
import com.onemorethink.liquidglass.effects.LocalGlassSweep
import com.onemorethink.liquidglass.engine.GlassLayerBox
import com.onemorethink.liquidglass.engine.GlassMaterial
import com.onemorethink.liquidglass.engine.GlassOptics
import com.onemorethink.liquidglass.engine.LocalGlassIsDark
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

enum class GlassToastType {
    Default,
    Success,
    Error,
    Warning,
    Info,
    Loading,
}

data class GlassToastItem(
    val id: Long,
    val title: String,
    val description: String? = null,
    val type: GlassToastType = GlassToastType.Default,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
    val durationMs: Long = 5000L,
)

@Stable
class GlassToastController {
    val items = mutableStateListOf<GlassToastItem>()
    var expanded by mutableStateOf(false)
    internal var anchorCenterPx: Offset? = null
    internal var sweepController: GlassSweepController? = null
    private var nextId = 1L

    fun show(
        title: String,
        description: String? = null,
        type: GlassToastType = GlassToastType.Default,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
        durationMs: Long = 5000L,
        gather: Boolean = true,
    ): Long {
        val id = nextId++
        items.add(
            0,
            GlassToastItem(
                id = id,
                title = title,
                description = description,
                type = type,
                actionLabel = actionLabel,
                onAction = onAction,
                durationMs = durationMs,
            ),
        )
        if (gather) {
            anchorCenterPx?.let { sweepController?.triggerGather(it) }
        }
        return id
    }

    fun update(id: Long, transform: (GlassToastItem) -> GlassToastItem) {
        val idx = items.indexOfFirst { it.id == id }
        if (idx >= 0) items[idx] = transform(items[idx])
    }

    fun dismiss(id: Long) {
        items.removeAll { it.id == id }
        if (items.size <= 1) expanded = false
    }

    fun clearAll() {
        items.clear()
        expanded = false
    }
}

val LocalGlassToast = compositionLocalOf<GlassToastController?> { null }

@Composable
fun rememberGlassToastController(): GlassToastController = remember { GlassToastController() }

/**
 * Verb: **Arrive** — 1:1 port of `glass-toast.tsx`.
 * Frosted glass toast region (`360dp` max width, `rounded-[22dp]`, `TINT = 0.6`, `BLUR = 10.25dp`):
 * - Triggers `glass-gather` inward page lean & shockwave ripple on arrival!
 * - Piles behind newest (`scale = 1 - index * 0.05`, `10dp` peek).
 * - Tap pile to expand into full list under a frosted header with `Show less` + `Clear` GlassButtons.
 * - Swipe horizontally to dismiss any toast.
 */
@Composable
fun GlassToaster(
    controller: GlassToastController,
    modifier: Modifier = Modifier,
    top: Boolean = false,
) {
    val sweep = LocalGlassSweep.current
    val isDark = LocalGlassIsDark.current
    controller.sweepController = sweep

    // Auto-dismiss timers for non-loading toasts while collapsed
    controller.items.forEach { item ->
        if (item.type != GlassToastType.Loading && item.durationMs > 0L && !controller.expanded) {
            LaunchedEffect(item.id, item.type, controller.expanded) {
                delay(item.durationMs)
                if (!controller.expanded) controller.dismiss(item.id)
            }
        }
    }

    val easeDrawer = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val showHeader = controller.expanded && controller.items.size > 1

    Column(
        modifier = modifier
            .widthIn(max = 360.dp)
            .fillMaxWidth()
            .padding(16.dp)
            .onGloballyPositioned { coords ->
                if (!coords.isAttached) return@onGloballyPositioned
                val p = coords.positionInRoot()
                controller.anchorCenterPx = Offset(p.x + coords.size.width / 2f, p.y + coords.size.height / 2f)
            },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Expanded pile header (`ROW = 44dp` with progressive blur haze + Show less & Clear GlassButtons)
        AnimatedVisibility(
            visible = showHeader,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(150)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                if (isDark) Color(0xCC08090A) else Color(0xCCFBFBFC),
                                Color.Transparent,
                            ),
                        ),
                    )
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Notifications",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isDark) Color.White else Color(0xFF0B0B0C),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton(
                        onClick = { controller.expanded = false },
                        text = "Show less",
                        size = GlassButtonSize.Sm,
                        tint = 0.85f,
                        pull = false,
                        icon = { Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = null, modifier = Modifier.size(14.dp)) },
                    )
                    GlassButton(
                        onClick = { controller.clearAll() },
                        text = "Clear",
                        size = GlassButtonSize.Sm,
                        tint = 0.85f,
                        pull = false,
                        icon = { Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(12.dp)) },
                    )
                }
            }
        }

        if (controller.expanded) {
            // Expanded list (`GAP = 10dp`)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                controller.items.forEach { item ->
                    GlassToastCard(
                        item = item,
                        onDismiss = { controller.dismiss(item.id) },
                        onTap = null,
                    )
                }
            }
        } else if (controller.items.isNotEmpty()) {
            // Collapsed stack pile (newest on top, up to 3 visible peeking 10dp behind at 0.95 / 0.90 scale)
            val visible = controller.items.take(3)
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = if (top) Alignment.TopCenter else Alignment.BottomCenter,
            ) {
                visible.asReversed().forEachIndexed { revIdx, item ->
                    val depthIdx = visible.lastIndex - revIdx
                    val targetScale = 1f - depthIdx * 0.05f
                    val targetShift = (depthIdx * 10 * if (top) 1 else -1).dp
                    val scaleAnim by animateFloatAsState(targetScale, tween(450, easing = easeDrawer), label = "toastScale")
                    val shiftAnim by animateDpAsState(targetShift, tween(450, easing = easeDrawer), label = "toastShift")

                    Box(
                        modifier = Modifier
                            .zIndex((10 - depthIdx).toFloat())
                            .offset(y = shiftAnim)
                            .graphicsLayer {
                                scaleX = scaleAnim
                                scaleY = scaleAnim
                                alpha = 1f - depthIdx * 0.14f
                            },
                    ) {
                        GlassToastCard(
                            item = item,
                            onDismiss = { controller.dismiss(item.id) },
                            onTap = if (controller.items.size > 1) {
                                { controller.expanded = true }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassToastCard(
    item: GlassToastItem,
    onDismiss: () -> Unit,
    onTap: (() -> Unit)?,
) {
    var swipeX by remember(item.id) { mutableFloatStateOf(0f) }
    val swipeAlpha = (1f - abs(swipeX) / 280f).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .offset { IntOffset(swipeX.roundToInt(), 0) }
            .alpha(swipeAlpha)
            .pointerInput(item.id) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (abs(swipeX) > 110f) onDismiss() else swipeX = 0f
                    },
                    onDragCancel = { swipeX = 0f },
                ) { change, dragAmount ->
                    change.consume()
                    swipeX += dragAmount
                }
            },
    ) {
        GlassLayerBox(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 14.dp,
                    shape = RoundedCornerShape(22.dp),
                    ambientColor = Color.Black.copy(alpha = 0.10f),
                    spotColor = Color.Black.copy(alpha = 0.10f),
                    clip = false,
                )
                .then(
                    if (onTap != null) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onTap,
                        )
                    } else {
                        Modifier
                    },
                ),
            material = GlassMaterial.Clear,
            tint = 0.6f,
            blur = 10.25f,
            cornerRadius = 22.dp,
            swell = false,
            pull = false,
            isButton = false,
            optics = GlassOptics.Surface,
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (item.type) {
                    GlassToastType.Success -> Icon(Icons.Rounded.CheckCircle, null, tint = Color(0xFF16A34A), modifier = Modifier.size(20.dp))
                    GlassToastType.Error -> Icon(Icons.Rounded.Error, null, tint = Color(0xFFEF4444), modifier = Modifier.size(20.dp))
                    GlassToastType.Warning -> Icon(Icons.Rounded.Warning, null, tint = Color(0xFFF59E0B), modifier = Modifier.size(20.dp))
                    GlassToastType.Info -> Icon(Icons.Rounded.Info, null, tint = Color(0xFF3291FF), modifier = Modifier.size(20.dp))
                    GlassToastType.Loading -> GlassSpinner(color = LocalContentColor.current, size = 18.dp)
                    GlassToastType.Default -> Unit
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(text = item.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    if (item.description != null) {
                        Text(
                            text = item.description,
                            fontSize = 13.sp,
                            color = LocalContentColor.current.copy(alpha = 0.7f),
                        )
                    }
                }

                if (item.actionLabel != null && item.onAction != null) {
                    Box(
                        modifier = Modifier
                            .height(32.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(LocalContentColor.current.copy(alpha = 0.1f))
                            .clickable {
                                item.onAction.invoke()
                                onDismiss()
                            }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = item.actionLabel, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
