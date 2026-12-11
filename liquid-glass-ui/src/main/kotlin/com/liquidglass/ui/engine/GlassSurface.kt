package com.liquidglass.ui.engine

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Optional gooey droplet attached to a glass lens (used by `GlassActionButton`, `GlassInput`, `GlassSearch`).
 */
@Immutable
data class GlassDroplet(
    val centerX: Float,
    val centerY: Float,
    val radius: Float,
    val smoothnessK: Float = 18f,
)

/**
 * Tracks the active focal glass lens inside a [LiquidGlassHost] so the backdrop
 * can apply live AGSL refraction on Android 13+ (API 33+).
 */
@Stable
class LiquidGlassBackdropState {
    internal val lenses = mutableStateMapOf<String, RegisteredLens>()

    @Immutable
    data class RegisteredLens(
        val boundsInHost: Rect,
        val cornerRadiusPx: Float,
        val spec: GlassOpticalSpec,
        val droplet: GlassDroplet? = null,
        val pressGlow: Float = 0f,
    )

    fun register(id: String, lens: RegisteredLens) {
        lenses[id] = lens
    }

    fun unregister(id: String) {
        lenses.remove(id)
    }
}

val LocalLiquidGlassBackdrop = compositionLocalOf<LiquidGlassBackdropState?> { null }

/**
 * Wraps a rich backdrop (images, gradients, scrolling lists) so an active focal lens
 * or card can apply true AGSL `RenderEffect` optical refraction on Android 13+.
 */
@Composable
fun LiquidGlassBackdropLayer(
    modifier: Modifier = Modifier,
    activeLens: LiquidGlassBackdropState.RegisteredLens? = null,
    lightDirection: Offset = Offset(0.55f, -0.83f),
    content: @Composable BoxScope.() -> Unit,
) {
    val shaderModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && activeLens != null) {
        val shader = remember { RuntimeShader(LiquidGlassShaders.BACKDROP_REFRACT_AGSL) }
        Modifier.graphicsLayer {
            val r = activeLens.boundsInHost
            val spec = activeLens.spec
            val minHalf = minOf(r.width, r.height) * 0.5f
            shader.setFloatUniform("uRect", r.left, r.top, r.right, r.bottom)
            shader.setFloatUniform("uRadius", activeLens.cornerRadiusPx.coerceAtMost(minHalf))
            shader.setFloatUniform("uBevel", (minHalf * spec.bevelRatio).coerceAtLeast(6f))
            shader.setFloatUniform("uRefract", spec.refractStrength)
            shader.setFloatUniform("uMag", spec.magnify)
            shader.setFloatUniform("uDisp", spec.dispersion)
            shader.setFloatUniform("uBendCurve", spec.bendCurve)
            shader.setFloatUniform("uFrostBlur", spec.frostBlurRadius)
            shader.setFloatUniform("uFrostMix", spec.frostMix)
            shader.setFloatUniform("uSaturation", spec.saturation)
            shader.setFloatUniform(
                "uTint",
                spec.tintColor.red,
                spec.tintColor.green,
                spec.tintColor.blue,
                spec.tintAlpha,
            )
            shader.setFloatUniform("uRim", spec.rimStrength)
            shader.setFloatUniform("uFresnel", spec.fresnelStrength)
            shader.setFloatUniform("uInner", spec.innerShade)
            shader.setFloatUniform("uTopRefl", spec.topReflection)
            shader.setFloatUniform("uEdgeClear", spec.edgeClear)
            shader.setFloatUniform("uIsTinted", if (spec.material == GlassMaterial.Tinted) 1f else 0f)
            shader.setFloatUniform(
                "uBorder",
                spec.borderColor.red,
                spec.borderColor.green,
                spec.borderColor.blue,
                spec.borderAlpha,
            )
            shader.setFloatUniform("uBorderWidth", spec.borderWidthPx)
            shader.setFloatUniform("uLightDir", lightDirection.x, lightDirection.y)
            val drop = activeLens.droplet
            if (drop != null && drop.radius > 0.5f) {
                shader.setFloatUniform("uDrop", drop.centerX, drop.centerY, drop.radius, drop.smoothnessK)
            } else {
                shader.setFloatUniform("uDrop", 0f, 0f, 0f, 1f)
            }
            shader.setFloatUniform("uPressGlow", activeLens.pressGlow)
            renderEffect = RenderEffect
                .createRuntimeShaderEffect(shader, "content")
                .asComposeRenderEffect()
        }
    } else {
        Modifier
    }

    Box(modifier = modifier.then(shaderModifier), content = content)
}

/**
 * Core Liquid Glass visual surface used by all 20 components.
 *
 * - On Android 13+ (API 33+): renders the optical SDF, bevel dome, prismatic rim, Fresnel glow,
 *   and optional gooey droplet via AGSL `RuntimeShader`.
 * - On Android 8–12 (API 26–32): automatically falls back to a smooth layered specular gradient
 *   and crisp 1px rim border so every control remains legible and responsive.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    spec: GlassOpticalSpec = GlassOpticalSpec.clear(),
    cornerRadius: Dp = 24.dp,
    elevation: Dp = 6.dp,
    lightDirection: Offset = Offset(0.55f, -0.83f),
    droplet: GlassDroplet? = null,
    pressGlow: Float = 0f,
    onBoundsChanged: ((Rect) -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val cornerRadiusPx = with(density) { cornerRadius.toPx() }
    val shape = RoundedCornerShape(cornerRadius)

    val positioningModifier = if (onBoundsChanged != null) {
        Modifier.onGloballyPositioned { coords -> onBoundsChanged(coords.boundsInRoot()) }
    } else {
        Modifier
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = remember { RuntimeShader(LiquidGlassShaders.STANDALONE_GLASS_AGSL) }
        Box(
            modifier = modifier
                .then(positioningModifier)
                .shadow(
                    elevation = elevation,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = 0.22f),
                    spotColor = Color.Black.copy(alpha = 0.28f),
                )
                .drawBehind {
                    val minHalf = minOf(size.width, size.height) * 0.5f
                    shader.setFloatUniform("uSize", size.width, size.height)
                    shader.setFloatUniform("uRadius", cornerRadiusPx.coerceAtMost(minHalf))
                    shader.setFloatUniform("uBevel", (minHalf * spec.bevelRatio).coerceAtLeast(6f))
                    shader.setFloatUniform(
                        "uTint",
                        spec.tintColor.red,
                        spec.tintColor.green,
                        spec.tintColor.blue,
                        spec.tintAlpha,
                    )
                    shader.setFloatUniform(
                        "uBorder",
                        spec.borderColor.red,
                        spec.borderColor.green,
                        spec.borderColor.blue,
                        spec.borderAlpha,
                    )
                    shader.setFloatUniform("uBorderWidth", spec.borderWidthPx)
                    shader.setFloatUniform("uRim", spec.rimStrength)
                    shader.setFloatUniform("uFresnel", spec.fresnelStrength)
                    shader.setFloatUniform("uLightDir", lightDirection.x, lightDirection.y)
                    if (droplet != null && droplet.radius > 0.5f) {
                        shader.setFloatUniform(
                            "uDrop",
                            droplet.centerX,
                            droplet.centerY,
                            droplet.radius,
                            droplet.smoothnessK,
                        )
                    } else {
                        shader.setFloatUniform("uDrop", 0f, 0f, 0f, 1f)
                    }
                    shader.setFloatUniform("uPressGlow", pressGlow)
                    drawRect(brush = ShaderBrush(shader))
                },
            content = content,
        )
    } else {
        // Graceful fallback for API 26-32 (no RuntimeShader)
        val topHighlight = Color.White.copy(alpha = (spec.topReflection + pressGlow * 0.15f).coerceIn(0f, 0.7f))
        val bodyFill = spec.tintColor.copy(alpha = (spec.tintAlpha + 0.14f).coerceIn(0.18f, 0.90f))
        Box(
            modifier = modifier
                .then(positioningModifier)
                .shadow(
                    elevation = elevation,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = 0.2f),
                    spotColor = Color.Black.copy(alpha = 0.25f),
                )
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        0f to topHighlight,
                        0.38f to bodyFill,
                        1f to bodyFill.copy(alpha = (bodyFill.alpha + 0.08f).coerceAtMost(0.95f)),
                    ),
                )
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            spec.borderColor.copy(alpha = spec.borderAlpha),
                            spec.borderColor.copy(alpha = spec.borderAlpha * 0.25f),
                            spec.borderColor.copy(alpha = spec.borderAlpha * 0.75f),
                        ),
                    ),
                    shape = shape,
                ),
            content = content,
        )
    }
}
