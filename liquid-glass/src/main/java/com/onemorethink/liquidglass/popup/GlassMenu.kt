package com.onemorethink.liquidglass.popup

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.onemorethink.liquidglass.engine.GlassOptics
import com.onemorethink.liquidglass.engine.GlassTempo
import com.onemorethink.liquidglass.engine.LocalGlassIsDark
import com.onemorethink.liquidglass.engine.LocalGlassTempo

sealed class GlassMenuEntry {
    data class Label(val text: String) : GlassMenuEntry()
    data object Separator : GlassMenuEntry()
    data class Item(
        val label: String,
        val shortcut: String? = null,
        val icon: (@Composable () -> Unit)? = null,
        val destructive: Boolean = false,
        val disabled: Boolean = false,
        val onClick: () -> Unit,
    ) : GlassMenuEntry()

    data class CheckboxItem(
        val label: String,
        val checked: Boolean,
        val shortcut: String? = null,
        val onCheckedChange: (Boolean) -> Unit,
    ) : GlassMenuEntry()

    data class RadioItem(
        val label: String,
        val selected: Boolean,
        val onSelect: () -> Unit,
    ) : GlassMenuEntry()

    data class SubMenu(
        val label: String,
        val icon: (@Composable () -> Unit)? = null,
        val items: List<GlassMenuEntry>,
    ) : GlassMenuEntry()
}

/**
 * Verb: **Grow** — 1:1 port of `glass-menu.tsx`.
 * Menu whose trigger button (`48dp`) grows smoothly into its menu surface on any side (`MENU`
 * directional pour spring), supporting labels, shortcuts, checkbox/radio items, destructive items,
 * and nested submenus using `SURFACE_CARD` glass.
 */
@Composable
fun GlassMenu(
    triggerLabel: String,
    items: List<GlassMenuEntry>,
    modifier: Modifier = Modifier,
    triggerIcon: (@Composable () -> Unit)? = null,
    side: GlassPopupSide = GlassPopupSide.Bottom,
    tempo: GlassTempo = LocalGlassTempo.current,
) {
    val popupState = rememberGlassPopupState(opening = GlassPopupOpening.Grow)

    GlassPopupHost(
        state = popupState,
        modifier = modifier,
        side = side,
        sideOffset = 8.dp,
        surfaceCornerRadius = 24.dp,
        surfaceMinWidth = 200.dp,
        surfacePadding = 6.dp,
        tempo = tempo,
        anchor = { layerState ->
            GlassLayerBox(
                material = GlassMaterial.Clear,
                tint = 0.6f,
                state = layerState,
                modifier = Modifier
                    .height(48.dp)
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
                    Text(text = triggerLabel, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            }
        },
        surface = {
            GlassMenuEntries(items = items, closeAll = { popupState.close() })
        },
    )
}

@Composable
private fun GlassMenuEntries(
    items: List<GlassMenuEntry>,
    closeAll: () -> Unit,
) {
    val isDark = LocalGlassIsDark.current
    var activeSub by remember { mutableStateOf<GlassMenuEntry.SubMenu?>(null) }

    if (activeSub != null) {
        val sub = activeSub!!
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { activeSub = null }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "‹ ${sub.label}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = LocalContentColor.current.copy(alpha = 0.7f),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .height(1.dp)
                    .background(LocalContentColor.current.copy(alpha = 0.15f)),
            )
            GlassMenuEntries(items = sub.items, closeAll = closeAll)
        }
        return
    }

    items.forEach { entry ->
        when (entry) {
            is GlassMenuEntry.Label -> {
                Text(
                    text = entry.text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = LocalContentColor.current.copy(alpha = 0.55f),
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 4.dp),
                )
            }
            GlassMenuEntry.Separator -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .height(1.dp)
                        .background(LocalContentColor.current.copy(alpha = 0.15f)),
                )
            }
            is GlassMenuEntry.Item -> {
                val fg = if (entry.destructive) {
                    if (isDark) Color(0xFFF87171) else Color(0xFFDC2626)
                } else {
                    LocalContentColor.current
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .alpha(if (entry.disabled) 0.4f else 1f)
                        .clickable(enabled = !entry.disabled) {
                            entry.onClick()
                            closeAll()
                        }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CompositionLocalProvider(LocalContentColor provides fg) {
                        if (entry.icon != null) {
                            Box(modifier = Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                                entry.icon.invoke()
                            }
                        }
                        Text(text = entry.label, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = fg)
                        if (entry.shortcut != null) {
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = entry.shortcut,
                                fontSize = 13.sp,
                                color = fg.copy(alpha = 0.5f),
                            )
                        }
                    }
                }
            }
            is GlassMenuEntry.CheckboxItem -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { entry.onCheckedChange(!entry.checked) }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = entry.label, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.weight(1f))
                    if (entry.shortcut != null) {
                        Text(
                            text = entry.shortcut,
                            fontSize = 13.sp,
                            color = LocalContentColor.current.copy(alpha = 0.5f),
                            modifier = Modifier.padding(end = 10.dp),
                        )
                    }
                    if (entry.checked) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            is GlassMenuEntry.RadioItem -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { entry.onSelect() }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = entry.label, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.weight(1f))
                    if (entry.selected) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(LocalContentColor.current),
                        )
                    }
                }
            }
            is GlassMenuEntry.SubMenu -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { activeSub = entry }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (entry.icon != null) {
                        Box(modifier = Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                            entry.icon.invoke()
                        }
                    }
                    Text(text = entry.label, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.weight(1f))
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier
                            .size(16.dp)
                            .alpha(0.5f),
                    )
                }
            }
        }
    }
}
