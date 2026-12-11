package com.onemorethink.liquidglass.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.engine.GlassLayerBox
import com.onemorethink.liquidglass.engine.GlassMaterial
import com.onemorethink.liquidglass.engine.GlassOptics
import com.onemorethink.liquidglass.engine.GlassReveal
import com.onemorethink.liquidglass.engine.GlassSwapText
import com.onemorethink.liquidglass.engine.GlassTempo
import com.onemorethink.liquidglass.engine.LocalGlassTempo

enum class GlassButtonGroupSize(
    val bodyPad: Dp,
    val verticalCorner: Dp,
    val itemHeight: Dp,
    val itemPadH: Dp,
    val gap: Dp,
    val fontSize: TextUnit,
    val iconSize: Dp,
    val sepLength: Dp,
) {
    Sm(2.dp, 16.dp, 28.dp, 12.dp, 6.dp, 13.sp, 14.dp, 14.dp),
    Md(4.dp, 20.dp, 32.dp, 14.dp, 8.dp, 14.sp, 16.dp, 16.dp),
    Lg(4.dp, 24.dp, 40.dp, 18.dp, 8.dp, 15.sp, 18.dp, 20.dp),
}

enum class GlassButtonGroupOrientation {
    Horizontal,
    Vertical,
}

private data class ButtonGroupContext(
    val size: GlassButtonGroupSize,
    val orientation: GlassButtonGroupOrientation,
    val tempo: GlassTempo,
)

private val LocalButtonGroupContext = compositionLocalOf {
    ButtonGroupContext(GlassButtonGroupSize.Md, GlassButtonGroupOrientation.Horizontal, GlassTempo.Default)
}

/**
 * Verb: **Share** — 1:1 port of `glass-button-group.tsx`.
 * Groups related actions inside one shared body of liquid glass (`tinted` white by default or
 * `clear`) that swells and pulls as one unit.
 */
@Composable
fun GlassButtonGroup(
    modifier: Modifier = Modifier,
    orientation: GlassButtonGroupOrientation = GlassButtonGroupOrientation.Horizontal,
    size: GlassButtonGroupSize = GlassButtonGroupSize.Md,
    material: GlassMaterial = GlassMaterial.Tinted,
    tintedColor: Color = Color.White,
    contentColor: Color? = null,
    tint: Float = 0.6f,
    blur: Float = 0f,
    optics: GlassOptics? = null,
    disabled: Boolean = false,
    tempo: GlassTempo = LocalGlassTempo.current,
    content: @Composable () -> Unit,
) {
    val vertical = orientation == GlassButtonGroupOrientation.Vertical
    val resolvedOptics = optics ?: if (vertical) {
        GlassOptics.Default.copy(shadowOffset = 0.35f, shadowSoftness = 0.35f)
    } else {
        GlassOptics.Default
    }
    val fg = contentColor ?: when {
        material == GlassMaterial.Tinted && tintedColor == Color.White -> Color(0xFF171717)
        material == GlassMaterial.Tinted -> Color.White
        else -> LocalContentColor.current
    }

    GlassLayerBox(
        modifier = modifier.alpha(if (disabled) 0.4f else 1f),
        material = material,
        tintedColor = tintedColor,
        tint = tint,
        blur = blur,
        cornerRadius = if (vertical) size.verticalCorner else null,
        optics = resolvedOptics,
        enabled = !disabled,
    ) {
        val resolvedFg = if (material == GlassMaterial.Clear && contentColor == null) LocalContentColor.current else fg
        CompositionLocalProvider(
            LocalContentColor provides resolvedFg,
            LocalButtonGroupContext provides ButtonGroupContext(size, orientation, tempo),
        ) {
            if (vertical) {
                Column(
                    modifier = Modifier.padding(size.bodyPad),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) { content() }
            } else {
                Row(
                    modifier = Modifier.padding(size.bodyPad),
                    verticalAlignment = Alignment.CenterVertically,
                ) { content() }
            }
        }
    }
}

@Composable
fun GlassButtonGroupItem(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    text: String? = null,
    reveal: String? = null,
    revealShown: Boolean = false,
    icon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
    val ctx = LocalButtonGroupContext.current
    val size = ctx.size
    var toggledReveal by remember { mutableStateOf(false) }
    val showWord = revealShown || toggledReveal

    Box(
        modifier = modifier
            .height(size.itemHeight)
            .defaultMinSize(minWidth = size.itemHeight)
            .clip(RoundedCornerShape(999.dp))
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                if (reveal != null) toggledReveal = !toggledReveal
                onClick()
            }
            .padding(horizontal = if (text != null || (reveal != null && showWord)) size.itemPadH else 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (reveal != null && icon != null) {
            GlassReveal(
                word = reveal,
                shown = showWord,
                keepIcon = true,
                wordWidthDp = (reveal.length * 8).coerceIn(36, 96).dp,
                gapDp = size.gap,
                textStyle = TextStyle(fontSize = size.fontSize, fontWeight = FontWeight.Medium, color = LocalContentColor.current),
            ) {
                Box(modifier = Modifier.size(size.iconSize), contentAlignment = Alignment.Center) {
                    icon()
                }
            }
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(size.gap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) {
                    Box(modifier = Modifier.size(size.iconSize), contentAlignment = Alignment.Center) {
                        icon()
                    }
                }
                if (text != null) {
                    GlassSwapText(
                        text = text,
                        tempo = ctx.tempo,
                        style = TextStyle(fontSize = size.fontSize, fontWeight = FontWeight.Medium),
                    )
                }
            }
        }
    }
}

@Composable
fun GlassButtonGroupSeparator(modifier: Modifier = Modifier) {
    val ctx = LocalButtonGroupContext.current
    if (ctx.orientation == GlassButtonGroupOrientation.Horizontal) {
        Box(
            modifier = modifier
                .padding(horizontal = 2.dp)
                .width(1.dp)
                .height(ctx.size.sepLength)
                .background(LocalContentColor.current.copy(alpha = 0.2f)),
        )
    } else {
        Box(
            modifier = modifier
                .padding(horizontal = 10.dp, vertical = 2.dp)
                .height(1.dp)
                .width(ctx.size.sepLength)
                .background(LocalContentColor.current.copy(alpha = 0.2f)),
        )
    }
}

@Composable
fun GlassButtonGroupText(text: String, modifier: Modifier = Modifier) {
    val ctx = LocalButtonGroupContext.current
    Box(
        modifier = modifier
            .height(ctx.size.itemHeight)
            .padding(horizontal = ctx.size.itemPadH),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = ctx.size.fontSize,
            fontWeight = FontWeight.Medium,
            color = LocalContentColor.current.copy(alpha = 0.7f),
            maxLines = 1,
        )
    }
}
