package com.liquidglass.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liquidglass.ui.engine.GlassOpticalSpec
import com.liquidglass.ui.engine.GlassSurface

/**
 * **Hold — GlassCard**
 *
 * Frosted glass card that holds your content while its rim bends what slides behind.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    tintColor: Color = Color(0xFFF8FAFC),
    tintAlpha: Float = 0.42f,
    blurRadius: Dp = 18.dp,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    onBoundsChanged: ((Rect) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spec = remember(tintColor, tintAlpha, blurRadius) {
        GlassOpticalSpec.frosted(
            tintColor = tintColor,
            tintAlpha = tintAlpha,
            blurRadius = blurRadius.value,
        )
    }

    GlassSurface(
        modifier = modifier,
        spec = spec,
        cornerRadius = cornerRadius,
        elevation = 8.dp,
        onBoundsChanged = onBoundsChanged,
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content,
        )
    }
}
