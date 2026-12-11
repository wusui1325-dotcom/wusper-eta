package com.liquidglass.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liquidglass.ui.engine.GlassMaterial
import com.liquidglass.ui.engine.GlassOpticalSpec
import com.liquidglass.ui.engine.GlassSprings
import com.liquidglass.ui.engine.GlassSurface
import kotlinx.coroutines.launch

/**
 * **Press — GlassButton**
 *
 * Clear or tinted glass button that swells under the pointer with spring physics
 * and follows a held finger through a rubber-band pull (`PULL` from `engine.ts`).
 */
@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    material: GlassMaterial = GlassMaterial.Clear,
    tintColor: Color = if (material == GlassMaterial.Tinted) Color(0xFF0EA5E9) else Color.White,
    contentColor: Color = if (material == GlassMaterial.Tinted) Color.White else Color(0xFF0F172A),
    cornerRadius: Dp = 24.dp,
    pullEnabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val pullX = remember { Animatable(0f) }
    val pullY = remember { Animatable(0f) }

    val scaleX by animateFloatAsState(
        targetValue = if (pressed) 1.06f else 1f,
        animationSpec = GlassSprings.hoverX(),
        label = "glassButtonScaleX",
    )
    val scaleY by animateFloatAsState(
        targetValue = if (pressed) 1.045f else 1f,
        animationSpec = GlassSprings.hoverY(),
        label = "glassButtonScaleY",
    )
    val pressGlow by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = GlassSprings.press(),
        label = "glassButtonGlow",
    )

    val spec = remember(material, tintColor) {
        when (material) {
            GlassMaterial.Clear -> GlassOpticalSpec.clear(tintColor = tintColor)
            GlassMaterial.Tinted -> GlassOpticalSpec.tinted(tintColor = tintColor)
            GlassMaterial.Frosted -> GlassOpticalSpec.frosted(tintColor = tintColor)
        }
    }

    val interactionModifier = if (enabled) {
        Modifier.pointerInput(pullEnabled, onClick) {
            awaitPointerEventScope {
                while (true) {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startPos = down.position
                    pressed = true
                    var cancelled = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            val inside = change.position.x in -24f..(size.width + 24f) &&
                                change.position.y in -24f..(size.height + 24f)
                            if (inside && !cancelled) onClick()
                            break
                        }
                        if (pullEnabled) {
                            val dx = GlassSprings.rubberBand(change.position.x - startPos.x, maxReachPx = 10f)
                            val dy = GlassSprings.rubberBand(change.position.y - startPos.y, maxReachPx = 8f)
                            scope.launch {
                                pullX.snapTo(dx)
                                pullY.snapTo(dy)
                            }
                        }
                    }

                    pressed = false
                    scope.launch { pullX.animateTo(0f, GlassSprings.release()) }
                    scope.launch { pullY.animateTo(0f, GlassSprings.release()) }
                }
            }
        }
    } else {
        Modifier
    }

    GlassSurface(
        modifier = modifier
            .semantics { role = Role.Button }
            .graphicsLayer {
                translationX = pullX.value
                translationY = pullY.value
                this.scaleX = scaleX
                this.scaleY = scaleY
                alpha = if (enabled) 1f else 0.5f
            }
            .then(interactionModifier),
        spec = spec,
        cornerRadius = cornerRadius,
        pressGlow = pressGlow,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            ProvideTextStyle(
                MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            ) {
                Row(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .padding(contentPadding),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                    content = content,
                )
            }
        }
    }
}
