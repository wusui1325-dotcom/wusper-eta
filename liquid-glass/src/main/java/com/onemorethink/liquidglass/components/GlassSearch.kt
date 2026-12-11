package com.onemorethink.liquidglass.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.engine.GlassBudTarget
import com.onemorethink.liquidglass.engine.GlassDroplet
import com.onemorethink.liquidglass.engine.GlassLayerBox
import com.onemorethink.liquidglass.engine.GlassMaterial
import com.onemorethink.liquidglass.engine.GlassOptics
import com.onemorethink.liquidglass.engine.GlassTempo
import com.onemorethink.liquidglass.engine.LocalGlassTempo
import com.onemorethink.liquidglass.engine.rememberGlassLayerState

data class GlassSearchLayer(
    val id: String,
    val label: String,
    val icon: @Composable () -> Unit,
)

data class GlassSearchItem(
    val id: String,
    val layerId: String,
    val label: String,
    val description: String? = null,
    val icon: (@Composable () -> Unit)? = null,
)

/**
 * Verb: **Find** — 1:1 port of `glass-search.tsx`.
 * `48dp` frosted search field (`tint = 0.74, blur = 3.5dp, GlassOptics.Field`):
 * - Left empty: layer buttons bud off its right end as a gooey droplet chain (`BUD`, up to 4 droplets)
 * - Typed in or layer selected: droplets melt back into the body as the field smoothly grows down
 *   into its filtered results list!
 */
@Composable
fun GlassSearch(
    layers: List<GlassSearchLayer>,
    items: List<GlassSearchItem>,
    onSelect: (GlassSearchItem) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Search",
    tempo: GlassTempo = LocalGlassTempo.current,
) {
    val density = LocalDensity.current.density
    val layerState = rememberGlassLayerState()
    var query by remember { mutableStateOf("") }
    var activeLayerId by remember { mutableStateOf<String?>(null) }
    var hostWidthDp by remember { mutableStateOf(320f) }

    val visibleLayers = layers.take(4)
    val dropletsApart = query.isEmpty() && activeLayerId == null && visibleLayers.isNotEmpty()
    val showResults = query.isNotBlank() || activeLayerId != null

    val filtered = remember(query, activeLayerId, items) {
        val q = query.trim().lowercase()
        items.filter { item ->
            val layerOk = activeLayerId == null || item.layerId == activeLayerId
            val queryOk = q.isEmpty() ||
                item.label.lowercase().contains(q) ||
                (item.description?.lowercase()?.contains(q) == true)
            layerOk && queryOk
        }.take(20)
    }

    // Budding droplet targets laid out along the right end (`48dp` diameter + `8dp` gap = `56dp` stride)
    val budTargets = remember(visibleLayers.size, hostWidthDp) {
        val n = visibleLayers.size
        List(n) { i ->
            val fromRight = (n - 1 - i) * 56f + 24f
            GlassBudTarget(
                xDp = hostWidthDp / 2f - fromRight,
                yDp = 0f,
                radiusDp = 24f,
            )
        }
    }
    val budPullDp = if (visibleLayers.isNotEmpty()) visibleLayers.size * 56f else 0f

    val rowMs = if (tempo == GlassTempo.Quick) {
        if (dropletsApart) 250 else 200
    } else {
        if (dropletsApart) 500 else 248
    }
    val ease = remember { CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f) }
    val endPad by animateDpAsState(
        targetValue = if (dropletsApart) (visibleLayers.size * 56 + 8).dp else 14.dp,
        animationSpec = tween(rowMs, easing = ease),
        label = "searchEndPad",
    )

    GlassLayerBox(
        modifier = modifier
            .widthIn(max = 340.dp)
            .fillMaxWidth()
            .onSizeChanged { hostWidthDp = (it.width / density).coerceAtLeast(180f) },
        material = GlassMaterial.Clear,
        tint = 0.74f,
        blur = 3.5f,
        droplet = if (dropletsApart) GlassDroplet.Apart else GlassDroplet.Merged,
        budTargets = budTargets,
        budPullDp = budPullDp,
        cornerRadius = 24.dp,
        swell = false,
        pull = false,
        isButton = false,
        restHeightDp = 48f,
        optics = GlassOptics.Field,
        state = layerState,
        contentAlignment = Alignment.TopStart,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Top 48dp search input row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(start = 16.dp, end = endPad),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        modifier = Modifier
                            .size(18.dp)
                            .alpha(0.6f),
                    )

                    val activeLayer = visibleLayers.firstOrNull { it.id == activeLayerId }
                    if (activeLayer != null) {
                        Row(
                            modifier = Modifier
                                .height(28.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(LocalContentColor.current.copy(alpha = 0.1f))
                                .clickable { activeLayerId = null }
                                .padding(start = 8.dp, end = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(modifier = Modifier.size(14.dp), contentAlignment = Alignment.Center) {
                                activeLayer.icon()
                            }
                            Text(text = activeLayer.label, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }

                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = placeholder,
                                fontSize = 16.sp,
                                color = LocalContentColor.current.copy(alpha = 0.45f),
                                maxLines = 1,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontSize = 16.sp,
                                color = LocalContentColor.current,
                            ),
                            cursorBrush = SolidColor(LocalContentColor.current),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (query.isNotEmpty() || activeLayerId != null) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .clickable {
                                    query = ""
                                    activeLayerId = null
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear",
                                modifier = Modifier
                                    .size(16.dp)
                                    .alpha(0.65f),
                            )
                        }
                    }
                }

                // Expanding results panel
                AnimatedVisibility(
                    visible = showResults,
                    enter = expandVertically(tween(if (tempo == GlassTempo.Quick) 250 else 360, easing = ease)) + fadeIn(tween(200)),
                    exit = shrinkVertically(tween(if (tempo == GlassTempo.Quick) 200 else 280, easing = ease)) + fadeOut(tween(140)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (filtered.isEmpty()) {
                            Text(
                                text = "No results found",
                                fontSize = 14.sp,
                                color = LocalContentColor.current.copy(alpha = 0.55f),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                            )
                        } else {
                            filtered.forEach { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            onSelect(item)
                                            query = ""
                                            activeLayerId = null
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    if (item.icon != null) {
                                        Box(modifier = Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                                            Box(modifier = Modifier.size(20.dp)) { item.icon.invoke() }
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(text = item.label, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                        if (item.description != null) {
                                            Text(
                                                text = item.description,
                                                fontSize = 12.sp,
                                                color = LocalContentColor.current.copy(alpha = 0.6f),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Budding layer droplet icons riding on the engine's BUD physics
            visibleLayers.forEachIndexed { idx, layer ->
                val frame = layerState.budFrames.getOrNull(idx)
                val out = frame?.outProgress ?: if (dropletsApart) 1f else 0f
                val iconAlpha = ((out - 0.7f) / 0.29f).coerceIn(0f, 1f)
                if (iconAlpha > 0.01f) {
                    val rightOffsetDp = (visibleLayers.size - 1 - idx) * 56
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = rightOffsetDp.dp)
                            .size(48.dp)
                            .graphicsLayer {
                                translationX = (frame?.offsetXDp ?: 0f) * density
                                val sc = 0.4f + 0.6f * iconAlpha
                                scaleX = sc
                                scaleY = sc
                                alpha = iconAlpha
                            }
                            .clip(CircleShape)
                            .clickable(enabled = dropletsApart) {
                                activeLayerId = layer.id
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(modifier = Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                            layer.icon()
                        }
                    }
                }
            }
        }
    }
}
