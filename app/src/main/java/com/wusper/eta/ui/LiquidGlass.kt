package com.wusper.eta.ui

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidglass.ui.components.GlassBadge
import com.liquidglass.ui.components.GlassButton
import com.liquidglass.ui.components.GlassCard
import com.liquidglass.ui.components.GlassTabs
import com.liquidglass.ui.engine.GlassMaterial
import com.liquidglass.ui.engine.GlassOpticalSpec
import com.liquidglass.ui.engine.GlassSprings
import com.liquidglass.ui.engine.GlassSurface
import com.liquidglass.ui.engine.LiquidGlassBackdropLayer
import com.liquidglass.ui.engine.LiquidGlassShaders
import com.wusper.eta.R
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.Help
import com.wusper.eta.data.Tab
import kotlin.math.cos
import kotlin.math.sin

/**
 * Exact unmodified colour tokens from LiquidGlassKotlin (`com.liquidglass.ui` + `ShowcaseScreen`).
 * ColorTheme is disabled when Liquid Glass is active so none of these colours are altered.
 */
object LiquidGlassTokens {
    val accent = Color(0xFF0EA5E9)
    val accentDeep = Color(0xFF0284C7)
    val textOnBackdrop = Color.White
    val textMutedOnBackdrop = Color.White.copy(alpha = 0.85f)

    fun paper(@Suppress("UNUSED_PARAMETER") dark: Boolean) = Color(0xFF0F172A)
    fun text(@Suppress("UNUSED_PARAMETER") dark: Boolean) = Color(0xFF0F172A)
    fun textMuted(@Suppress("UNUSED_PARAMETER") dark: Boolean) = Color(0xFF334155)
    fun frostCenter(@Suppress("UNUSED_PARAMETER") dark: Boolean) = Color(0xFFF8FAFC)
    fun surfacePressed(@Suppress("UNUSED_PARAMETER") dark: Boolean) = Color(0xFFF5F7FA)
    fun bar(@Suppress("UNUSED_PARAMETER") dark: Boolean) = Color(0xFFF8FAFC)
    fun barInk(@Suppress("UNUSED_PARAMETER") dark: Boolean) = Color(0xFF0F172A)
    fun rimMid(@Suppress("UNUSED_PARAMETER") dark: Boolean) = Color.White.copy(alpha = 0.55f)
    fun well(@Suppress("UNUSED_PARAMETER") dark: Boolean) = Color.Black.copy(alpha = 0.14f)
}

/**
 * Verbatim animated mesh backdrop from LiquidGlassKotlin (`ShowcaseScreen.kt`),
 * wrapped in `LiquidGlassBackdropLayer`.
 */
@Composable
fun LiquidGlassBackdrop(modifier: Modifier = Modifier) {
    LiquidGlassBackdropLayer(modifier = modifier.fillMaxSize()) {
        val phase = if (Ink.reduceMotion) {
            0f
        } else {
            val transition = rememberInfiniteTransition(label = "meshBackdrop")
            val animated by transition.animateFloat(
                initialValue = 0f,
                targetValue = (2.0 * kotlin.math.PI).toFloat(),
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 16000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "meshPhase",
            )
            animated
        }

        val colors = listOf(Color(0xFF0F172A), Color(0xFF1D4ED8), Color(0xFF06B6D4), Color(0xFF8B5CF6))

        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(listOf(colors[0], colors[1].copy(alpha = 0.85f), colors[0])),
            )
            val cx1 = size.width * (0.28f + 0.18f * cos(phase))
            val cy1 = size.height * (0.22f + 0.12f * sin(phase))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors[2].copy(alpha = 0.85f), Color.Transparent),
                    center = Offset(cx1, cy1),
                    radius = size.width * 0.72f,
                ),
                radius = size.width * 0.72f,
                center = Offset(cx1, cy1),
            )
            val cx2 = size.width * (0.74f + 0.16f * sin(phase * 1.2f))
            val cy2 = size.height * (0.62f + 0.14f * cos(phase))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors[3].copy(alpha = 0.82f), Color.Transparent),
                    center = Offset(cx2, cy2),
                    radius = size.width * 0.78f,
                ),
                radius = size.width * 0.78f,
                center = Offset(cx2, cy2),
            )
        }
    }
}

/**
 * Optical press swell physics directly from `GlassButton` (`GlassSprings.hoverX`).
 */
@Composable
fun rememberLiquidPress(pressed: Boolean, @Suppress("UNUSED_PARAMETER") downScale: Float = 0.96f): Float {
    if (Ink.reduceMotion) return 1f
    val scale by animateFloatAsState(
        targetValue = if (pressed) 1.045f else 1f,
        animationSpec = GlassSprings.hoverX(),
        label = "liquidGlassPress",
    )
    return scale
}

/**
 * Modifier adapter backed directly by `com.liquidglass.ui.engine.GlassOpticalSpec` and
 * `LiquidGlassShaders.STANDALONE_GLASS_AGSL` (exact shader uniforms & API 26–32 fallback
 * from `GlassSurface.kt`, without changing any colour or optical parameters).
 */
fun Modifier.liquidGlassSurface(
    cornerRadius: Dp = 24.dp,
    tinted: Boolean = false,
    well: Boolean = false,
    pressed: Boolean = false,
    elevated: Boolean = false,
    disabled: Boolean = false,
): Modifier = composed {
    val spec = remember(tinted, well, elevated) {
        when {
            tinted -> GlassOpticalSpec.tinted()
            well -> GlassOpticalSpec.frosted(tintAlpha = 0.54f)
            elevated -> GlassOpticalSpec.frosted(tintAlpha = 0.46f)
            else -> GlassOpticalSpec.frosted(tintAlpha = 0.42f)
        }
    }
    val pressGlow by animateFloatAsState(
        targetValue = if (pressed && !disabled) 1f else 0f,
        animationSpec = GlassSprings.press(),
        label = "liquidSurfacePressGlow",
    )
    val density = LocalDensity.current
    val cornerRadiusPx = with(density) { cornerRadius.toPx() }
    val shape = RoundedCornerShape(cornerRadius)
    val elevation = if (elevated) 8.dp else 6.dp
    val lightDirection = Offset(0.55f, -0.83f)
    val alphaMod = if (disabled) Modifier.graphicsLayer { alpha = 0.5f } else Modifier

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = remember { RuntimeShader(LiquidGlassShaders.STANDALONE_GLASS_AGSL) }
        this
            .then(alphaMod)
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
                shader.setFloatUniform("uDrop", 0f, 0f, 0f, 1f)
                shader.setFloatUniform("uPressGlow", pressGlow)
                drawRect(brush = ShaderBrush(shader))
            }
    } else {
        val topHighlight = Color.White.copy(alpha = (spec.topReflection + pressGlow * 0.15f).coerceIn(0f, 0.7f))
        val bodyFill = spec.tintColor.copy(alpha = (spec.tintAlpha + 0.14f).coerceIn(0.18f, 0.90f))
        this
            .then(alphaMod)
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
            )
    }
}

/**
 * Floating Liquid Glass Top Bar built directly with `GlassSurface` and `GlassButton`.
 */
@Composable
fun LiquidGlassTopBar(model: AppModel, modifier: Modifier = Modifier) {
    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        spec = GlassOpticalSpec.frosted(tintAlpha = 0.42f),
        cornerRadius = 999.dp,
        elevation = 8.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_logo_mark),
                contentDescription = "Wusper ETA",
                contentScale = ContentScale.Fit,
                colorFilter = ColorFilter.tint(Color(0xFF0F172A)),
                modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.width(8.dp))
            BasicText(
                "Wusper ETA",
                style = Ink.title.copy(
                    color = Color(0xFF0F172A),
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.weight(1f))
            GlassButton(
                onClick = { model.widgetSizes = !model.widgetSizes },
                material = if (model.widgetSizes) GlassMaterial.Tinted else GlassMaterial.Clear,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Glyph(
                    Glyphs.widget,
                    stringResource(R.string.widget_add),
                    if (model.widgetSizes) Color.White else Color(0xFF0F172A),
                    18.dp,
                )
            }
            if (model.started && !model.pinSupported) {
                Spacer(Modifier.width(4.dp))
                HelpMark { model.help = Help.WidgetPin }
            }
            Spacer(Modifier.width(6.dp))
            if (model.showSettings) {
                GlassButton(
                    onClick = { model.closeSettings() },
                    material = GlassMaterial.Tinted,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Glyph(Glyphs.close, stringResource(R.string.cd_close), Color.White, 18.dp)
                }
            } else {
                GlassButton(
                    onClick = { model.openSettings() },
                    material = GlassMaterial.Clear,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Glyph(Glyphs.settings, stringResource(R.string.settings), Color(0xFF0F172A), 18.dp)
                }
            }
        }
    }
}

private val liquidDockTabs = listOf(
    Tab.Saved to R.string.tab_saved,
    Tab.Bus to R.string.tab_bus,
    Tab.Mtr to R.string.tab_mtr,
    Tab.Search to R.string.tab_search,
    Tab.Nav to R.string.tab_nav,
)

/**
 * Floating Liquid Glass Bottom Dock powered directly by `com.liquidglass.ui.components.GlassTabs`.
 */
@Composable
fun LiquidGlassDock(tab: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val selectedIndex = liquidDockTabs.indexOfFirst { it.first == tab }.coerceAtLeast(0)
    val labels = liquidDockTabs.map { stringResource(it.second) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        GlassTabs(
            tabs = labels,
            selectedIndex = selectedIndex,
            onSelect = { idx -> onSelect(liquidDockTabs[idx].first) },
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth(),
        )
    }
}

/**
 * Notice banner rendered directly with `com.liquidglass.ui.components.GlassCard`.
 */
@Composable
fun LiquidGlassNotice(text: String, modifier: Modifier = Modifier) {
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Glyph(Glyphs.liquidGlass, null, Color(0xFF0EA5E9), 18.dp)
            Text(
                text = text,
                color = Color(0xFF334155),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * Checkbox/selection glass cap matching `GlassCheckbox` from `com.liquidglass.ui.components`.
 */
@Composable
fun LiquidGlassCapBadge(selected: Boolean, enabled: Boolean = true, modifier: Modifier = Modifier) {
    val active = selected && enabled
    val scale by animateFloatAsState(
        targetValue = if (active) 1.06f else 1f,
        animationSpec = GlassSprings.press(),
        label = "liquidCapScale",
    )
    GlassSurface(
        modifier = modifier
            .size(28.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.5f
            },
        spec = if (active) {
            GlassOpticalSpec.tinted(tintColor = Color(0xFF0EA5E9), tintAlpha = 0.80f)
        } else {
            GlassOpticalSpec.clear(tintColor = Color.White, tintAlpha = 0.25f)
        },
        cornerRadius = 9.dp,
        elevation = 3.dp,
    ) {
        if (active) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Glyph(Glyphs.check, null, Color.White, 16.dp)
            }
        }
    }
}
