package com.onemorethink.liquidglass.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.engine.GlassLayerBox
import com.onemorethink.liquidglass.engine.GlassLayerState
import com.onemorethink.liquidglass.engine.GlassMaterial
import com.onemorethink.liquidglass.engine.GlassOptics
import com.onemorethink.liquidglass.engine.GlassStylePreset
import com.onemorethink.liquidglass.engine.GlassSwapText
import com.onemorethink.liquidglass.engine.GlassTempo
import com.onemorethink.liquidglass.engine.LocalGlassTempo
import com.onemorethink.liquidglass.engine.rememberGlassLayerState

enum class GlassButtonSize(
    val heightDp: Dp,
    val horizontalPadding: Dp,
    val gap: Dp,
    val fontSize: TextUnit,
    val iconSize: Dp,
) {
    Sm(32.dp, 16.dp, 6.dp, 13.sp, 14.dp),
    Md(40.dp, 20.dp, 8.dp, 14.sp, 16.dp),
    Lg(48.dp, 24.dp, 8.dp, 15.sp, 18.dp),
    Xl(64.dp, 32.dp, 10.dp, 18.sp, 20.dp),
}

enum class GlassIconPosition {
    Start,
    End,
}

/**
 * Verb: **Press** — 1:1 port of `glass-button.tsx`.
 * Clear or tinted liquid glass button that swells under touch (`PRESS_SCALE = 1.08`), pulls with
 * rubber-band stretch (`PULL`), melts into nearby buttons (`COHESION`), and swaps labels letter-by-letter.
 * Pass any curated [preset] from [com.onemorethink.liquidglass.engine.GlassStyles] for 1-line styling.
 */
@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    text: String? = null,
    preset: GlassStylePreset? = null,
    material: GlassMaterial = preset?.material ?: GlassMaterial.Clear,
    tintedColor: Color = preset?.tintedColor ?: Color(0xFF0EA5E9),
    contentColor: Color? = preset?.contentColor,
    size: GlassButtonSize = GlassButtonSize.Md,
    icon: (@Composable () -> Unit)? = null,
    iconPosition: GlassIconPosition = GlassIconPosition.End,
    tint: Float = preset?.tint ?: 0.6f,
    blur: Float = preset?.blur ?: 0f,
    cornerRadius: Dp? = null,
    pull: Boolean = true,
    swell: Boolean = true,
    cohesionEnabled: Boolean = swell,
    live: Boolean = false,
    enabled: Boolean = true,
    optics: GlassOptics = preset?.optics ?: GlassOptics.Default,
    tempo: GlassTempo = LocalGlassTempo.current,
    state: GlassLayerState = rememberGlassLayerState(),
    content: (@Composable () -> Unit)? = null,
) {
    val isIconOnly = text == null && content == null && icon != null
    val sizeMod = if (isIconOnly) {
        Modifier.size(size.heightDp)
    } else {
        Modifier
            .height(size.heightDp)
            .defaultMinSize(minWidth = size.heightDp)
    }

    GlassLayerBox(
        modifier = modifier
            .then(sizeMod)
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        material = material,
        tintedColor = tintedColor,
        tint = tint,
        blur = blur,
        cornerRadius = cornerRadius,
        swell = swell,
        pull = pull,
        isButton = swell,
        cohesionEnabled = cohesionEnabled,
        live = live,
        enabled = enabled,
        optics = optics,
        state = state,
    ) {
        val resolvedContentColor = contentColor ?: when (material) {
            GlassMaterial.Tinted -> Color.White
            GlassMaterial.Clear -> LocalContentColor.current
        }
        CompositionLocalProvider(LocalContentColor provides resolvedContentColor) {
            if (content != null) {
                Box(modifier = Modifier.padding(horizontal = if (isIconOnly) 0.dp else size.horizontalPadding)) {
                    content()
                }
            } else {
                Row(
                    modifier = Modifier.padding(horizontal = if (isIconOnly) 0.dp else size.horizontalPadding),
                    horizontalArrangement = Arrangement.spacedBy(size.gap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (icon != null && iconPosition == GlassIconPosition.Start) {
                        Box(modifier = Modifier.size(size.iconSize), contentAlignment = Alignment.Center) {
                            icon()
                        }
                    }
                    if (text != null) {
                        GlassSwapText(
                            text = text,
                            tempo = tempo,
                            color = resolvedContentColor,
                            style = TextStyle(
                                fontSize = size.fontSize,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                    }
                    if (icon != null && iconPosition == GlassIconPosition.End) {
                        Box(modifier = Modifier.size(size.iconSize), contentAlignment = Alignment.Center) {
                            icon()
                        }
                    }
                }
            }
        }
    }
}
