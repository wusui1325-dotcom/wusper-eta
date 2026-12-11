package com.onemorethink.liquidglass.popup

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.engine.GlassLayerBox
import com.onemorethink.liquidglass.engine.GlassMaterial
import com.onemorethink.liquidglass.engine.GlassSwapText
import com.onemorethink.liquidglass.engine.GlassTempo
import com.onemorethink.liquidglass.engine.LocalGlassIsDark
import com.onemorethink.liquidglass.engine.LocalGlassTempo

data class GlassSelectOption<T>(
    val value: T,
    val label: String,
    val disabled: Boolean = false,
)

/**
 * Verb: **Stretch** — 1:1 port of `glass-select.tsx`.
 * Select whose list swells out of its 48dp trigger button on a gooey metaball neck (`GOOEY`)
 * that stretches and snaps, with width matched to the control (`256dp` default).
 */
@Composable
fun <T> GlassSelect(
    label: String,
    options: List<GlassSelectOption<T>>,
    value: T?,
    onValueChange: (T) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Select an option",
    disabled: Boolean = false,
    tempo: GlassTempo = LocalGlassTempo.current,
) {
    val isDark = LocalGlassIsDark.current
    val popupState = rememberGlassPopupState(
        opening = GlassPopupOpening.Stretch,
        matchWidth = true,
    )
    val selectedOption = options.firstOrNull { it.value == value }

    Column(
        modifier = modifier
            .width(256.dp)
            .alpha(if (disabled) 0.4f else 1f),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = if (isDark) Color.White else Color(0xFF171717),
        )

        GlassPopupHost(
            state = popupState,
            modifier = Modifier.fillMaxWidth(),
            sideOffset = 12.dp,
            surfaceCornerRadius = 24.dp,
            surfacePadding = 6.dp,
            tempo = tempo,
            anchor = { layerState ->
                GlassLayerBox(
                    material = GlassMaterial.Clear,
                    tint = 0.6f,
                    state = layerState,
                    enabled = !disabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable(
                            enabled = !disabled,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { popupState.toggle() },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassSwapText(
                            text = selectedOption?.label ?: placeholder,
                            tempo = tempo,
                            color = if (selectedOption != null) LocalContentColor.current else LocalContentColor.current.copy(alpha = 0.55f),
                            style = androidx.compose.ui.text.TextStyle(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier
                                .size(18.dp)
                                .alpha(0.6f)
                                .graphicsLayer {
                                    rotationZ = if (popupState.expanded) 180f else 0f
                                },
                        )
                    }
                }
            },
            surface = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 288.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .verticalScroll(rememberScrollState()),
                ) {
                    options.forEachIndexed { idx, opt ->
                        val isSelected = opt.value == value
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .glassPopupItemReveal(popupState, idx)
                                .height(40.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (isSelected) {
                                        if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
                                    } else {
                                        Color.Transparent
                                    },
                                )
                                .alpha(if (opt.disabled) 0.4f else 1f)
                                .clickable(enabled = !opt.disabled) {
                                    onValueChange(opt.value)
                                    popupState.close()
                                }
                                .padding(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = opt.label,
                                fontSize = 15.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            },
        )
    }
}
