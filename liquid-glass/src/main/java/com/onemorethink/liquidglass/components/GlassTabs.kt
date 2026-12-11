package com.onemorethink.liquidglass.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.engine.GlassLensContainer
import com.onemorethink.liquidglass.engine.GlassLensSlot
import com.onemorethink.liquidglass.engine.LocalGlassIsDark
import com.onemorethink.liquidglass.engine.rememberGlassLensState
import kotlin.math.abs

data class GlassTabOption<T>(
    val value: T,
    val label: String,
    val icon: (@Composable () -> Unit)? = null,
)

enum class GlassTabsSize(
    val itemHeight: Dp,
    val itemPadH: Dp,
    val gap: Dp,
    val fontSize: TextUnit,
    val iconSize: Dp,
    val verticalRadius: Dp,
) {
    Sm(28.dp, 12.dp, 6.dp, 12.sp, 14.dp, 18.dp),
    Md(32.dp, 14.dp, 6.dp, 13.sp, 16.dp, 20.dp),
    Lg(40.dp, 16.dp, 8.dp, 14.sp, 16.dp, 24.dp),
}

enum class GlassTabsOrientation {
    Horizontal,
    Vertical,
}

/**
 * Verb: **Travel** — 1:1 port of `glass-tabs.tsx`.
 * Segmented control whose selection travels as a magnifying, refracting `GlassLens` (`+12% W`,
 * `+35% H` swell, drag-to-scrub, hold-to-bud, brief arrival glow) unclipped over the rounded track pill.
 */
@Composable
fun <T : Any> GlassTabs(
    options: List<GlassTabOption<T>>,
    value: T?,
    onValueChange: (T) -> Unit,
    modifier: Modifier = Modifier,
    orientation: GlassTabsOrientation = GlassTabsOrientation.Horizontal,
    size: GlassTabsSize = GlassTabsSize.Md,
    highlightColor: Color? = null,
) {
    val isDark = LocalGlassIsDark.current
    val density = LocalDensity.current.density
    val lensState = rememberGlassLensState()
    val slotMap = remember { mutableStateMapOf<Any, GlassLensSlot>() }

    val trackBg = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)
    val pillBg = highlightColor ?: if (isDark) Color(0xFF404040) else Color.White
    val selectedText = if (isDark) Color.White else Color(0xFF171717)
    val unselectedText = if (isDark) Color(0xFFA3A3A3) else Color(0xFF737373)
    val vertical = orientation == GlassTabsOrientation.Vertical
    val containerRadius = if (vertical) size.verticalRadius else 999.dp
    val padDp = 4f

    fun recordSlot(key: Any, cx: Float, cy: Float, w: Float, h: Float) {
        val prev = slotMap[key]
        val nextCx = cx + padDp
        val nextCy = cy + padDp
        if (prev == null ||
            abs(prev.cxDp - nextCx) > 0.5f ||
            abs(prev.cyDp - nextCy) > 0.5f ||
            abs(prev.wDp - w) > 0.5f ||
            abs(prev.hDp - h) > 0.5f
        ) {
            slotMap[key] = GlassLensSlot(key, nextCx, nextCy, w, h, radiusDp = null)
        }
    }

    val slots = options.mapNotNull { slotMap[it.value] }

    GlassLensContainer(
        slots = slots,
        selectedKey = value,
        onSelect = { key ->
            options.firstOrNull { it.value == key }?.let { onValueChange(it.value) }
        },
        vertical = vertical,
        highlightColor = pillBg,
        state = lensState,
        // Keep outer GlassLensContainer UNCLIPPED so the swollen +35% lens & shadow protrude freely!
        modifier = modifier,
        trackContent = {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(containerRadius))
                    .background(trackBg)
                    .padding(padDp.dp),
            ) {
                if (vertical) {
                    Column(
                        modifier = Modifier.width(IntrinsicSize.Max),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        options.forEach { opt ->
                            TabItemRow(
                                option = opt,
                                selected = opt.value == value,
                                lensActive = lensState.active,
                                size = size,
                                pillBg = pillBg,
                                selectedText = selectedText,
                                unselectedText = unselectedText,
                                fillWidth = true,
                                onMeasured = { cx, cy, w, h -> recordSlot(opt.value, cx, cy, w, h) },
                                density = density,
                            )
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        options.forEach { opt ->
                            TabItemRow(
                                option = opt,
                                selected = opt.value == value,
                                lensActive = lensState.active,
                                size = size,
                                pillBg = pillBg,
                                selectedText = selectedText,
                                unselectedText = unselectedText,
                                fillWidth = false,
                                onMeasured = { cx, cy, w, h -> recordSlot(opt.value, cx, cy, w, h) },
                                density = density,
                            )
                        }
                    }
                }
            }
        },
        selectedOverlayContent = {
            Box(modifier = Modifier.padding(padDp.dp)) {
                if (vertical) {
                    Column(
                        modifier = Modifier.width(IntrinsicSize.Max),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        options.forEach { opt ->
                            TabLabelContent(opt, size, selectedText, fillWidth = true)
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        options.forEach { opt ->
                            TabLabelContent(opt, size, selectedText, fillWidth = false)
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun <T : Any> TabItemRow(
    option: GlassTabOption<T>,
    selected: Boolean,
    lensActive: Boolean,
    size: GlassTabsSize,
    pillBg: Color,
    selectedText: Color,
    unselectedText: Color,
    fillWidth: Boolean,
    onMeasured: (Float, Float, Float, Float) -> Unit,
    density: Float,
) {
    // When lens is active, track shows clean unselected ink so magnified refraction stays sharp;
    // at rest, selected tab displays the resting pill & selected ink.
    // Gesture handling is owned cleanly by GlassLensContainer (no duplicate clickable double-fire).
    val fg = if (selected && !lensActive) selectedText else unselectedText
    Box(
        modifier = Modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .onGloballyPositioned { coords ->
                if (!coords.isAttached) return@onGloballyPositioned
                val p = coords.positionInParent()
                val w = coords.size.width / density
                val h = coords.size.height / density
                onMeasured(p.x / density + w / 2f, p.y / density + h / 2f, w, h)
            }
            .height(size.itemHeight)
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected && !lensActive) pillBg else Color.Transparent)
            .padding(horizontal = size.itemPadH),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides fg) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(size.gap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (option.icon != null) {
                    Box(modifier = Modifier.size(size.iconSize), contentAlignment = Alignment.Center) {
                        option.icon.invoke()
                    }
                }
                Text(
                    text = option.label,
                    fontSize = size.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    color = fg,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun <T : Any> TabLabelContent(
    option: GlassTabOption<T>,
    size: GlassTabsSize,
    color: Color,
    fillWidth: Boolean,
) {
    Box(
        modifier = Modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .height(size.itemHeight)
            .padding(horizontal = size.itemPadH),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides color) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(size.gap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (option.icon != null) {
                    Box(modifier = Modifier.size(size.iconSize), contentAlignment = Alignment.Center) {
                        option.icon.invoke()
                    }
                }
                Text(
                    text = option.label,
                    fontSize = size.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    color = color,
                    maxLines = 1,
                )
            }
        }
    }
}
