package com.onemorethink.liquidglass.popup

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.engine.GlassLayerBox
import com.onemorethink.liquidglass.engine.GlassMaterial
import com.onemorethink.liquidglass.engine.GlassTempo
import com.onemorethink.liquidglass.engine.LocalGlassIsDark
import com.onemorethink.liquidglass.engine.LocalGlassTempo

sealed class GlassDropdownEntry {
    data class Action(
        val label: String,
        val icon: (@Composable () -> Unit)? = null,
        val destructive: Boolean = false,
        val disabled: Boolean = false,
        val onClick: () -> Unit,
    ) : GlassDropdownEntry()

    data object Separator : GlassDropdownEntry()
}

/**
 * Verb: **Open** — 1:1 port of `glass-dropdown-menu.tsx`.
 * Menu of actions that either morphs directly over its button (`over = true`) or swells out on a
 * gooey neck (`over = false`, Stretch).
 */
@Composable
fun GlassDropdownMenu(
    triggerLabel: String,
    items: List<GlassDropdownEntry>,
    modifier: Modifier = Modifier,
    triggerIcon: (@Composable () -> Unit)? = null,
    over: Boolean = true,
    from: GlassPopupFrom = GlassPopupFrom.Top,
    tempo: GlassTempo = LocalGlassTempo.current,
    customAnchor: (@Composable (GlassPopupState) -> Unit)? = null,
) {
    val isDark = LocalGlassIsDark.current
    val popupState = rememberGlassPopupState(
        opening = if (over) GlassPopupOpening.Morph else GlassPopupOpening.Stretch,
        from = from,
    )

    GlassPopupHost(
        state = popupState,
        modifier = modifier,
        sideOffset = if (over) 0.dp else 12.dp,
        surfaceCornerRadius = 24.dp,
        surfaceMinWidth = 176.dp,
        surfacePadding = 6.dp,
        tempo = tempo,
        anchor = { layerState ->
            if (customAnchor != null) {
                customAnchor(popupState)
            } else {
                GlassLayerBox(
                    material = GlassMaterial.Clear,
                    tint = 0.6f,
                    state = layerState,
                    modifier = Modifier
                        .height(40.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { popupState.toggle() },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (triggerIcon != null) {
                            Box(modifier = Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                                triggerIcon()
                            }
                        }
                        Text(
                            text = triggerLabel,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        },
        surface = {
            var itemIdx = 0
            items.forEach { entry ->
                when (entry) {
                    GlassDropdownEntry.Separator -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp)
                                .height(1.dp)
                                .background(LocalContentColor.current.copy(alpha = 0.15f)),
                        )
                    }
                    is GlassDropdownEntry.Action -> {
                        val idx = itemIdx++
                        val fgColor = if (entry.destructive) {
                            if (isDark) Color(0xFFF87171) else Color(0xFFDC2626)
                        } else {
                            LocalContentColor.current
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .glassPopupItemReveal(popupState, idx)
                                .height(40.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .alpha(if (entry.disabled) 0.4f else 1f)
                                .clickable(enabled = !entry.disabled) {
                                    entry.onClick()
                                    popupState.close()
                                }
                                .padding(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CompositionLocalProvider(LocalContentColor provides fgColor) {
                                if (entry.icon != null) {
                                    Box(modifier = Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                                        entry.icon.invoke()
                                    }
                                }
                                Text(
                                    text = entry.label,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = fgColor,
                                )
                            }
                        }
                    }
                }
            }
        },
    )
}
