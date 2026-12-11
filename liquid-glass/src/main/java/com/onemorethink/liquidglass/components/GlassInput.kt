package com.onemorethink.liquidglass.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring as ComposeSpring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.engine.GlassDroplet
import com.onemorethink.liquidglass.engine.GlassLayerBox
import com.onemorethink.liquidglass.engine.GlassMaterial
import com.onemorethink.liquidglass.engine.GlassOptics
import com.onemorethink.liquidglass.engine.LocalGlassIsDark
import com.onemorethink.liquidglass.engine.rememberGlassLayerState

enum class GlassInputSize(
    val heightDp: Dp,
    val padDp: Dp,
    val fontSize: TextUnit,
    val iconSize: Dp,
) {
    Sm(32.dp, 12.dp, 13.sp, 14.dp),
    Md(40.dp, 16.dp, 14.sp, 16.dp),
    Lg(48.dp, 18.dp, 16.sp, 18.dp),
}

/**
 * Verb: **Type** — 1:1 port of `glass-input.tsx`.
 * Frosted text field (`tint = 0.74, blur = 3.5dp, GlassOptics.Field`):
 * - Clear button pinches off its right end as a gooey glass droplet (`Apart`) whenever text is present,
 *   and melts back into the body (`Merged`) when cleared!
 * - Validation failure shakes the field horizontally (`INPUT_SHAKE`: `[0, -2, 2, -2, 2, 0]` in `200ms`)
 *   and rises a frosted crimson error pill (`GlassInputError`) beneath it (`INPUT_ERROR`).
 */
@Composable
fun GlassInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Type something…",
    error: String? = null,
    shakeTrigger: Int = 0,
    size: GlassInputSize = GlassInputSize.Md,
    leadingIcon: (@Composable () -> Unit)? = null,
    clearable: Boolean = true,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    maxWidth: Dp = 288.dp,
    tint: Float = 0.74f,
    blur: Float = 3.5f,
    optics: GlassOptics = GlassOptics.Field,
) {
    val isDark = LocalGlassIsDark.current
    val layerState = rememberGlassLayerState()
    val hasText = value.isNotEmpty() && clearable
    val shakeX = remember { Animatable(0f) }

    // Exact `INPUT_SHAKE = { x: [0, -2, 2, -2, 2, 0], ms: 200 }`
    LaunchedEffect(shakeTrigger, error) {
        if (shakeTrigger > 0 || !error.isNullOrEmpty()) {
            shakeX.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 200
                    0f at 0
                    -4f at 40
                    4f at 80
                    -4f at 120
                    4f at 160
                    0f at 200
                },
            )
        }
    }

    val ease = remember { CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f) }
    val spacerW by animateDpAsState(
        targetValue = if (hasText) (size.heightDp * 1.25f - size.padDp / 2f) else 0.dp,
        animationSpec = tween(300, easing = ease),
        label = "inputClearSpacer",
    )
    val crossAlpha by animateFloatAsState(
        targetValue = if (hasText) 0.7f else 0f,
        animationSpec = tween(durationMillis = if (hasText) 300 else 150, delayMillis = if (hasText) 150 else 0, easing = ease),
        label = "inputCrossAlpha",
    )
    val crossScale by animateFloatAsState(
        targetValue = if (hasText) 1f else 0.4f,
        animationSpec = tween(durationMillis = if (hasText) 300 else 150, delayMillis = if (hasText) 150 else 0, easing = ease),
        label = "inputCrossScale",
    )
    val crossBlur by animateDpAsState(
        targetValue = if (hasText) 0.dp else 6.dp,
        animationSpec = tween(durationMillis = if (hasText) 300 else 150, delayMillis = if (hasText) 150 else 0, easing = ease),
        label = "inputCrossBlur",
    )

    Column(
        modifier = modifier
            .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier)
            .fillMaxWidth()
            .graphicsLayer { translationX = shakeX.value.dp.toPx() },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        GlassLayerBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(size.heightDp)
                .alpha(if (enabled) 1f else 0.4f),
            material = GlassMaterial.Clear,
            tint = tint,
            blur = blur,
            droplet = if (hasText) GlassDroplet.Apart else GlassDroplet.Merged,
            swell = false,
            pull = false,
            isButton = false,
            optics = optics,
            enabled = enabled,
            state = layerState,
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = size.padDp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (leadingIcon != null) {
                    Box(modifier = Modifier.size(size.iconSize).alpha(0.6f), contentAlignment = Alignment.Center) {
                        leadingIcon()
                    }
                }
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            fontSize = size.fontSize,
                            color = LocalContentColor.current.copy(alpha = 0.45f),
                            maxLines = 1,
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        enabled = enabled,
                        singleLine = true,
                        textStyle = TextStyle(
                            fontSize = size.fontSize,
                            color = LocalContentColor.current,
                        ),
                        cursorBrush = SolidColor(LocalContentColor.current),
                        keyboardOptions = keyboardOptions,
                        keyboardActions = keyboardActions,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.width(spacerW))
            }

            // Clear button sitting inside the pinched-off droplet (`data-glass-drop`)
            if (crossAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(size.heightDp)
                        .graphicsLayer {
                            alpha = crossAlpha
                            scaleX = crossScale
                            scaleY = crossScale
                        }
                        .then(if (crossBlur > 0.2.dp) Modifier.blur(crossBlur) else Modifier)
                        .clip(CircleShape)
                        .clickable(
                            enabled = hasText && enabled,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onValueChange("") },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear",
                        modifier = Modifier.size(size.iconSize),
                    )
                }
            }
        }

        // `GlassInputError` pill (`#CE2C3C1F` / `#A12D39` light, `#FF5C6C29` / `#FFA3AC` dark)
        AnimatedVisibility(
            visible = !error.isNullOrEmpty(),
            enter = fadeIn(tween(180)) +
                slideInVertically(spring(dampingRatio = 0.8f, stiffness = ComposeSpring.StiffnessMedium)) { 20 } +
                scaleIn(spring(dampingRatio = 0.8f, stiffness = ComposeSpring.StiffnessMedium), initialScale = 0.9f),
            exit = fadeOut(tween(240)) +
                slideOutVertically(tween(240)) { -20 } +
                scaleOut(tween(240), targetScale = 1.15f),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (isDark) Color(0x29FF5C6C) else Color(0x1FCE2C3C))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(
                    text = error.orEmpty(),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.25.sp,
                    color = if (isDark) Color(0xFFFFA3AC) else Color(0xFFA12D39),
                )
            }
        }
    }
}
