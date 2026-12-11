package com.liquidglass.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.liquidglass.ui.engine.GlassOpticalSpec
import com.liquidglass.ui.engine.GlassSprings
import com.liquidglass.ui.engine.GlassSurface

/**
 * **Type — GlassInput**
 *
 * Frosted glass text field. Typing pinches a clear-button droplet off its end;
 * clearing melts it back in. Validation errors shake the field horizontally.
 */
@Composable
fun GlassInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Type something…",
    errorMessage: String? = null,
) {
    val hasText = value.isNotEmpty()
    val dropletProgress by animateFloatAsState(
        targetValue = if (hasText) 1f else 0f,
        animationSpec = if (hasText) GlassSprings.budOut() else GlassSprings.budIn(),
        label = "inputClearDroplet",
    )
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            for (target in listOf(-12f, 12f, -8f, 8f, -4f, 0f)) {
                shakeOffset.animateTo(target, GlassSprings.drag())
            }
        }
    }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = shakeOffset.value },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassSurface(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                spec = GlassOpticalSpec.frosted(
                    tintColor = if (errorMessage != null) Color(0xFFFEE2E2) else Color(0xFFF8FAFC),
                    tintAlpha = 0.54f,
                ),
                cornerRadius = 24.dp,
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            color = Color(0xFF64748B),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFF0F172A)),
                        cursorBrush = SolidColor(Color(0xFF0EA5E9)),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (dropletProgress > 0.05f) {
                Spacer(Modifier.width((8f * dropletProgress).dp))
                GlassSurface(
                    modifier = Modifier
                        .size(40.dp)
                        .graphicsLayer {
                            scaleX = dropletProgress
                            scaleY = dropletProgress
                            alpha = dropletProgress.coerceIn(0f, 1f)
                        }
                        .clickable { onValueChange("") },
                    spec = GlassOpticalSpec.clear(tintColor = Color.White, tintAlpha = 0.36f),
                    cornerRadius = 20.dp,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear",
                        tint = Color(0xFF0F172A),
                        modifier = Modifier.size(18.dp).align(Alignment.Center),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = errorMessage != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Text(
                text = errorMessage.orEmpty(),
                color = Color(0xFFEF4444),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                modifier = Modifier.padding(start = 16.dp, top = 6.dp),
            )
        }
    }
}

data class GlassSearchLayer(
    val name: String,
    val items: List<String>,
)

/**
 * **Find — GlassSearch**
 *
 * Multi-layer search field: when empty, its search layers bud off the end as droplets;
 * when typed in, they melt back and the field grows down into matching results.
 */
@Composable
fun GlassSearch(
    query: String,
    onQueryChange: (String) -> Unit,
    layers: List<GlassSearchLayer>,
    onSelectResult: (layer: String, item: String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Search components…",
) {
    val budsVisible = query.isBlank()
    val budProgress by animateFloatAsState(
        targetValue = if (budsVisible) 1f else 0f,
        animationSpec = if (budsVisible) GlassSprings.budOut() else GlassSprings.budIn(),
        label = "searchLayerBuds",
    )

    val matches = remember(query, layers) {
        if (query.isBlank()) emptyList()
        else layers.flatMap { layer ->
            layer.items
                .filter { it.contains(query, ignoreCase = true) }
                .map { layer.name to it }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassSurface(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                spec = GlassOpticalSpec.frosted(tintAlpha = 0.52f),
                cornerRadius = 24.dp,
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = Color(0xFF475569),
                        modifier = Modifier.size(18.dp),
                    )
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(placeholder, color = Color(0xFF64748B), style = MaterialTheme.typography.bodyMedium)
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFF0F172A)),
                            cursorBrush = SolidColor(Color(0xFF0EA5E9)),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            if (budProgress > 0.05f) {
                layers.take(2).forEach { layer ->
                    GlassBadge(
                        text = layer.name,
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = budProgress
                                scaleY = budProgress
                                alpha = budProgress.coerceIn(0f, 1f)
                            }
                            .clickable { onQueryChange(layer.items.firstOrNull().orEmpty()) },
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = matches.isNotEmpty(),
            enter = fadeIn() + expandVertically(animationSpec = GlassSprings.slide()),
            exit = fadeOut() + shrinkVertically(animationSpec = GlassSprings.budIn()),
        ) {
            GlassSurface(
                modifier = Modifier
                    .padding(top = 6.dp)
                    .fillMaxWidth(),
                spec = GlassOpticalSpec.frosted(tintAlpha = 0.64f),
                cornerRadius = 20.dp,
            ) {
                Column(Modifier.padding(8.dp)) {
                    matches.take(6).forEach { (layerName, item) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectResult(layerName, item) }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(item, color = Color(0xFF0F172A), style = MaterialTheme.typography.bodyMedium)
                            Text(layerName, color = Color(0xFF64748B), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}
