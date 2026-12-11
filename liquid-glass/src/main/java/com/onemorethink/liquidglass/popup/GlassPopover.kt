package com.onemorethink.liquidglass.popup

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

enum class GlassPopoverCloseVariant {
    Quiet,
    Solid,
}

/**
 * Verb: **Unfold** — 1:1 port of `glass-popover.tsx`.
 * Trigger button (`48dp` tall) morphs directly into a `288dp`-wide (`26dp` corner radius,
 * `16dp` padding) frosted glass popover card right where the button sits (`MORPH`).
 */
@Composable
fun GlassPopover(
    triggerLabel: String,
    modifier: Modifier = Modifier,
    triggerIcon: (@Composable () -> Unit)? = null,
    from: GlassPopupFrom = GlassPopupFrom.Bottom,
    tempo: GlassTempo = LocalGlassTempo.current,
    state: GlassPopupState = rememberGlassPopupState(opening = GlassPopupOpening.Morph, from = from),
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    GlassPopupHost(
        state = state,
        modifier = modifier,
        sideOffset = 0.dp,
        surfaceCornerRadius = 26.dp,
        surfaceMinWidth = 288.dp,
        surfacePadding = 16.dp,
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
                    ) { state.toggle() },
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
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        },
        surface = {
            Column(
                modifier = Modifier.width(256.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                content { state.close() }
            }
        },
    )
}

@Composable
fun GlassPopoverTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
        modifier = modifier.padding(horizontal = 4.dp),
    )
}

@Composable
fun GlassPopoverDescription(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = LocalContentColor.current.copy(alpha = 0.7f),
        modifier = modifier.padding(horizontal = 4.dp),
    )
}

@Composable
fun GlassPopoverCloseButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: GlassPopoverCloseVariant = GlassPopoverCloseVariant.Quiet,
) {
    val isDark = LocalGlassIsDark.current
    val bg = when (variant) {
        GlassPopoverCloseVariant.Quiet -> LocalContentColor.current.copy(alpha = 0.1f)
        GlassPopoverCloseVariant.Solid -> if (isDark) Color.White else Color(0xFF171717)
    }
    val fg = when (variant) {
        GlassPopoverCloseVariant.Quiet -> LocalContentColor.current
        GlassPopoverCloseVariant.Solid -> if (isDark) Color(0xFF171717) else Color.White
    }
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = fg)
    }
}
