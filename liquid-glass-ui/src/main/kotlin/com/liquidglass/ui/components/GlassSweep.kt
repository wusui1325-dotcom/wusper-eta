package com.liquidglass.ui.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import com.liquidglass.ui.engine.LiquidGlassShaders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

enum class SweepDirection { Horizontal, Vertical }

@Stable
class GlassSweepController(private val scope: CoroutineScope) {
    internal val progress = Animatable(0f)
    internal var active by mutableStateOf(false)
    internal var bandColor by mutableStateOf(Color(0xFF38BDF8))
    internal var direction by mutableStateOf(SweepDirection.Horizontal)

    /**
     * Triggers the Liquid Glass 3.0 `sweepPage` wave transition across the screen.
     * [onMidpoint] runs right as the wave crest crosses the centre so you can swap page state.
     */
    fun sweep(
        color: Color = Color(0xFF38BDF8),
        direction: SweepDirection = SweepDirection.Horizontal,
        durationMillis: Int = 780,
        onMidpoint: () -> Unit = {},
    ) {
        scope.launch {
            bandColor = color
            this@GlassSweepController.direction = direction
            active = true
            progress.snapTo(0f)
            progress.animateTo(0.5f, tween(durationMillis / 2, easing = FastOutSlowInEasing))
            onMidpoint()
            progress.animateTo(1f, tween(durationMillis / 2, easing = FastOutSlowInEasing))
            active = false
            progress.snapTo(0f)
        }
    }
}

@Composable
fun rememberGlassSweepController(): GlassSweepController {
    val scope = rememberCoroutineScope()
    return remember(scope) { GlassSweepController(scope) }
}

/**
 * **Turn — GlassSweepOverlay**
 *
 * Wraps your page content so calling [GlassSweepController.sweep] bends and blurs the screen
 * behind a travelling chromatic glass wave on Android 13+ (with a clean scale-tilt fallback on API <33).
 */
@Composable
fun GlassSweepOverlay(
    controller: GlassSweepController,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val p = controller.progress.value
    val isSweeping = controller.active

    val effectModifier = if (isSweeping && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = remember { RuntimeShader(LiquidGlassShaders.SWEEP_WAVE_AGSL) }
        Modifier.graphicsLayer {
            shader.setFloatUniform("uSize", size.width, size.height)
            shader.setFloatUniform("uProgress", p)
            shader.setFloatUniform(
                "uBandColor",
                controller.bandColor.red,
                controller.bandColor.green,
                controller.bandColor.blue,
                0.85f,
            )
            shader.setFloatUniform(
                "uDirection",
                if (controller.direction == SweepDirection.Vertical) 1f else 0f,
            )
            renderEffect = RenderEffect
                .createRuntimeShaderEffect(shader, "content")
                .asComposeRenderEffect()
        }
    } else if (isSweeping) {
        Modifier.graphicsLayer {
            val dip = 1f - 0.04f * kotlin.math.sin(p * kotlin.math.PI).toFloat()
            scaleX = dip
            scaleY = dip
        }
    } else {
        Modifier
    }

    Box(modifier = modifier.then(effectModifier), content = content)
}
