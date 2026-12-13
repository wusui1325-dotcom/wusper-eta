package com.onemorethink.liquidglass.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.onemorethink.liquidglass.engine.GlassLayerBox
import com.onemorethink.liquidglass.engine.GlassLayerState
import com.onemorethink.liquidglass.engine.GlassMaterial
import com.onemorethink.liquidglass.engine.GlassOptics
import com.onemorethink.liquidglass.engine.GlassStylePreset
import com.onemorethink.liquidglass.engine.rememberGlassLayerState

/**
 * Verb: **Hold** — 1:1 port of `glass-card.tsx`.
 * Frosted glass card (`rounded-[28dp]`, radial rim bend, `blur = 3dp`, `saturation = 1.5`,
 * light `tint = 0.85` / dark `tint = 0.62` of `#282828` with crisp `0.95dp` white inner rim)
 * that holds content while its rim bends moving backdrops (`live = true`).
 * Pass any curated [preset] from [com.onemorethink.liquidglass.engine.GlassStyles] for 1-line styling.
 *
 * Set [swell]/[pull] true for the same q彈 + drag-follow Press physics as [GlassButton].
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    preset: GlassStylePreset? = null,
    material: GlassMaterial = preset?.material ?: GlassMaterial.Clear,
    tintedColor: Color = preset?.tintedColor ?: Color(0xFF282828),
    tint: Float? = preset?.tint,
    blur: Float = preset?.blur ?: 3f,
    cornerRadius: Dp = 28.dp,
    cornersDp: FloatArray? = null,
    live: Boolean = false,
    mirrorEnabled: Boolean = true,
    elevation: Dp = 24.dp,
    swell: Boolean = false,
    pull: Boolean = false,
    optics: GlassOptics = preset?.optics ?: GlassOptics.Card,
    state: GlassLayerState = rememberGlassLayerState(),
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    val resolvedTint = tint ?: 0.85f
    val mergedOptics = if (tint != null) {
        optics.copy(dark = optics.dark?.copy(tint = tint))
    } else {
        optics
    }

    GlassLayerBox(
        modifier = modifier.then(
            if (elevation > 0.dp) {
                Modifier.shadow(
                    elevation = elevation,
                    shape = if (cornersDp != null && cornersDp.size == 4) {
                        RoundedCornerShape(
                            topStart = cornersDp[0].dp,
                            topEnd = cornersDp[1].dp,
                            bottomEnd = cornersDp[2].dp,
                            bottomStart = cornersDp[3].dp,
                        )
                    } else {
                        RoundedCornerShape(cornerRadius)
                    },
                    ambientColor = Color.Black.copy(alpha = 0.08f),
                    spotColor = Color.Black.copy(alpha = 0.12f),
                    clip = false,
                )
            } else {
                Modifier
            },
        ),
        material = material,
        tintedColor = tintedColor,
        tint = resolvedTint,
        blur = blur,
        cornerRadius = cornerRadius,
        cornersDp = cornersDp,
        swell = swell,
        pull = pull,
        isButton = false,
        cohesionEnabled = false,
        live = live,
        mirrorEnabled = mirrorEnabled,
        optics = mergedOptics,
        state = state,
        contentAlignment = contentAlignment,
        content = content,
    )
}
