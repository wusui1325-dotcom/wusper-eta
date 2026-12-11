package com.liquidglass.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.liquidglass.ui.engine.GlassMaterial
import com.liquidglass.ui.engine.GlassOpticalSpec
import com.liquidglass.ui.engine.GlassSurface

/**
 * **Flow — GlassBadge**
 *
 * Compact one-word glass badge with crisp specular rim.
 */
@Composable
fun GlassBadge(
    text: String,
    modifier: Modifier = Modifier,
    material: GlassMaterial = GlassMaterial.Clear,
    tintColor: Color = if (material == GlassMaterial.Tinted) Color(0xFF6366F1) else Color.White,
    textColor: Color = if (material == GlassMaterial.Tinted) Color.White else Color(0xFF0F172A),
) {
    val spec = when (material) {
        GlassMaterial.Clear -> GlassOpticalSpec.clear(tintColor = tintColor, tintAlpha = 0.20f)
        GlassMaterial.Tinted -> GlassOpticalSpec.tinted(tintColor = tintColor, tintAlpha = 0.72f)
        GlassMaterial.Frosted -> GlassOpticalSpec.frosted(tintColor = tintColor, tintAlpha = 0.45f)
    }

    GlassSurface(
        modifier = modifier,
        spec = spec,
        cornerRadius = 999.dp,
        elevation = 3.dp,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                color = textColor,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
            )
        }
    }
}
