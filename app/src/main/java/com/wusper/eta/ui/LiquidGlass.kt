package com.wusper.eta.ui

import android.graphics.BlurMaskFilter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wusper.eta.R
import com.wusper.eta.data.AppModel
import com.wusper.eta.data.Help
import com.wusper.eta.data.Tab
import kotlin.math.abs

/**
 * Optical tokens faithfully aligned with https://liquidglass.onemorethink.dev
 * (glass/tokens.ts: light & dark frost, #3291FF accent, #02458F deep accent, specular rims).
 */
internal object LiquidGlassTokens {
    val accent = Color(0xFF3291FF)
    val accentDeep = Color(0xFF02458F)

    fun paper(night: Boolean): Color = if (night) Color(0xFF0D1017) else Color(0xFFE6EBF3)
    fun text(night: Boolean): Color = if (night) Color(0xFFF5F5F7) else Color(0xFF1D1D1F)
    fun textMuted(night: Boolean): Color = if (night) Color(0xFF9A9DA8) else Color(0xFF5C5F6B)
    fun frostCenter(night: Boolean): Color = if (night) Color(0x9E262A34) else Color(0xC4F9FAFC)
    fun frostEdge(night: Boolean): Color = if (night) Color(0x8A1A1D24) else Color(0xA8E2E6EE)
    fun surfacePressed(night: Boolean): Color = if (night) Color(0xC2323745) else Color(0xE0EDF1F7)
    fun well(night: Boolean): Color = if (night) Color(0x5212151C) else Color(0x66D6DCE8)
    fun bar(night: Boolean): Color = if (night) Color(0xBA1A1D26) else Color(0xCCF7FAFF)
    fun barInk(night: Boolean): Color = if (night) Color(0xFFA0A4B0) else Color(0xFF525663)
    fun rimBright(night: Boolean): Color = if (night) Color(0x5CE0ECFF) else Color(0xF2FFFFFF)
    fun rimMid(night: Boolean): Color = if (night) Color(0x1FFFFFFF) else Color(0x78FFFFFF)
    fun rimChromatic(night: Boolean): Color = if (night) Color(0x475AB0FF) else Color(0x6689C4FF)
    fun shadow(night: Boolean): Color = if (night) Color(0x88000000) else Color(0x220D1B36)
}

/**
 * Tactile spring press curve inspired by Liquid Glass UI's lens swell physics.
 */
@Composable
internal fun rememberLiquidPress(pressed: Boolean, downScale: Float = 0.968f): Float {
    if (Ink.reduceMotion) return 1f
    val scale by animateFloatAsState(
        targetValue = if (pressed) downScale else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 460f),
        label = "liquidPress",
    )
    return scale
}

/**
 * Ambient luminous optical canvas ("Give clear glass something to bend").
 * Soft drifting cool-sky, pearl-ice, and periwinkle light pools give translucent glass
 * surfaces rich depth and refraction cues in both light and dark modes.
 */
@Composable
fun LiquidGlassBackdrop(modifier: Modifier = Modifier) {
    if (!Ink.isLiquidGlass) return
    val dark = Ink.night
    val reduce = Ink.reduceMotion
    val driftA: Float
    val driftB: Float
    val driftC: Float
    if (reduce) {
        driftA = 0.35f
        driftB = 0.5f
        driftC = 0.4f
    } else {
        val t = rememberInfiniteTransition(label = "lg_backdrop")
        driftA = t.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(14000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "lg_a",
        ).value
        driftB = t.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(17000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "lg_b",
        ).value
        driftC = t.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(20000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "lg_c",
        ).value
    }

    val topBg = if (dark) Color(0xFF0A0D14) else Color(0xFFEAF0FA)
    val midBg = if (dark) Color(0xFF101521) else Color(0xFFE2E8F2)
    val botBg = if (dark) Color(0xFF0B0E15) else Color(0xFFDCE4F0)

    val skyCore = if (dark) Color(0x473291FF) else Color(0x523291FF)
    val skyEdge = if (dark) Color(0x1A1864C8) else Color(0x246BB8FF)
    val cyanCore = if (dark) Color(0x3652D6FF) else Color(0x457BE0FF)
    val indigoCore = if (dark) Color(0x386E7BFF) else Color(0x368C9BFF)
    val pearlCore = if (dark) Color(0x22FFFFFF) else Color(0x88FFFFFF)

    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRect(
            brush = Brush.verticalGradient(listOf(topBg, midBg, botBg)),
            size = size,
        )

        // Upper-right sky refractive orb
        val c1 = Offset(w * (0.84f - 0.14f * driftA), h * (0.14f + 0.08f * driftA))
        val r1 = w * 0.78f
        drawCircle(
            brush = Brush.radialGradient(
                0f to skyCore,
                0.5f to skyEdge,
                1f to Color.Transparent,
                center = c1,
                radius = r1,
            ),
            radius = r1,
            center = c1,
        )

        // Mid-left cool ice/cyan refraction orb
        val c2 = Offset(w * (0.14f + 0.15f * driftB), h * (0.48f - 0.07f * driftB))
        val r2 = w * 0.72f
        drawCircle(
            brush = Brush.radialGradient(
                0f to cyanCore,
                0.55f to Color.Transparent,
                center = c2,
                radius = r2,
            ),
            radius = r2,
            center = c2,
        )

        // Lower-center periwinkle depth orb (shines through the floating glass dock!)
        val c3 = Offset(w * (0.56f - 0.12f * driftC), h * (0.90f - 0.05f * driftC))
        val r3 = w * 0.82f
        drawCircle(
            brush = Brush.radialGradient(
                0f to indigoCore,
                0.45f to skyEdge,
                1f to Color.Transparent,
                center = c3,
                radius = r3,
            ),
            radius = r3,
            center = c3,
        )

        // Top-left pearl specular sheen
        val c4 = Offset(w * 0.22f, h * 0.08f)
        val r4 = w * 0.55f
        drawCircle(
            brush = Brush.radialGradient(
                0f to pearlCore,
                0.6f to Color.Transparent,
                center = c4,
                radius = r4,
            ),
            radius = r4,
            center = c4,
        )
    }
}

/**
 * Multi-layer optical Liquid Glass surface:
 * - Soft ambient drop shadow (native BlurMaskFilter)
 * - Translucent frosted or sky-tinted glass fill gradient
 * - Top inner caustic sheen arc
 * - Diagonal Fresnel specular rim + subtle chromatic bottom-right refraction edge
 */
fun Modifier.liquidGlassSurface(
    cornerRadius: Dp = 22.dp,
    tinted: Boolean = false,
    pressed: Boolean = false,
    elevated: Boolean = false,
    well: Boolean = false,
    disabled: Boolean = false,
): Modifier {
    val dark = Ink.night
    val shape = RoundedCornerShape(cornerRadius)
    val shadowAlpha = when {
        disabled -> 0f
        well -> 0f
        elevated -> if (dark) 0.55f else 0.18f
        tinted -> if (dark) 0.45f else 0.24f
        else -> if (dark) 0.36f else 0.11f
    }
    val shadowColor = if (tinted && !dark) {
        LiquidGlassTokens.accent.copy(alpha = 0.26f)
    } else {
        LiquidGlassTokens.shadow(dark)
    }

    val fillBrush = when {
        tinted -> Brush.verticalGradient(
            colors = if (pressed) {
                listOf(Color(0xFF4CA3FF), Color(0xFF1A78EC))
            } else {
                listOf(Color(0xE8449CFF), Color(0xE61F7CF2))
            },
        )
        well -> Brush.verticalGradient(
            colors = if (dark) {
                listOf(Color(0x6612151E), Color(0x521B1F2B))
            } else {
                listOf(Color(0x66CED6E4), Color(0x59E6ECF6))
            },
        )
        elevated -> Brush.verticalGradient(
            colors = if (dark) {
                listOf(Color(0xD42A2F3D), Color(0xBD1B1E28))
            } else {
                listOf(Color(0xE6FFFFFF), Color(0xC9E9EEF7))
            },
        )
        pressed -> Brush.verticalGradient(
            colors = if (dark) {
                listOf(Color(0xCC353B4C), Color(0xBA252A36))
            } else {
                listOf(Color(0xEBFFFFFF), Color(0xD6E4EAF4))
            },
        )
        else -> Brush.verticalGradient(
            colors = listOf(
                LiquidGlassTokens.frostCenter(dark),
                LiquidGlassTokens.frostEdge(dark),
            ),
        )
    }

    val rimBrush = when {
        tinted -> Brush.linearGradient(
            colors = listOf(
                Color(0xCCFFFFFF),
                Color(0x4D9BD0FF),
                Color(0x6680C4FF),
            ),
        )
        well -> Brush.linearGradient(
            colors = if (dark) {
                listOf(Color(0x24000000), Color(0x28FFFFFF))
            } else {
                listOf(Color(0x2464748B), Color(0xCCFFFFFF))
            },
        )
        else -> Brush.linearGradient(
            colors = listOf(
                LiquidGlassTokens.rimBright(dark),
                LiquidGlassTokens.rimMid(dark),
                LiquidGlassTokens.rimChromatic(dark),
            ),
        )
    }

    val sheenTop = when {
        well -> Color.Transparent
        tinted -> Color(0x55FFFFFF)
        dark -> Color(0x2EFFFFFF)
        else -> Color(0xADFFFFFF)
    }

    return this
        .drawBehind {
            if (shadowAlpha <= 0f) return@drawBehind
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@drawBehind
            val r = minOf(cornerRadius.toPx(), minOf(w, h) / 2f)
            val blurPx = (if (elevated) 20.dp else 12.dp).toPx()
            val offsetY = (if (elevated) 7.dp else 4.dp).toPx()
            drawIntoCanvas { canvas ->
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.argb(
                        (shadowAlpha * 255).toInt().coerceIn(0, 255),
                        (shadowColor.red * 255).toInt(),
                        (shadowColor.green * 255).toInt(),
                        (shadowColor.blue * 255).toInt(),
                    )
                    maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                }
                canvas.nativeCanvas.drawRoundRect(
                    1.dp.toPx(),
                    offsetY,
                    w - 1.dp.toPx(),
                    h + offsetY,
                    r,
                    r,
                    paint,
                )
            }
        }
        .clip(shape)
        .background(fillBrush)
        .drawWithContent {
            drawContent()
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@drawWithContent
            val r = minOf(cornerRadius.toPx(), minOf(w, h) / 2f)
            // Subtle upper caustic highlight
            if (sheenTop.alpha > 0f && !disabled) {
                val sheenH = (h * 0.42f).coerceAtMost(28.dp.toPx())
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(sheenTop, Color.Transparent),
                        startY = 0f,
                        endY = sheenH,
                    ),
                    topLeft = Offset(1f, 1f),
                    size = Size(w - 2f, sheenH),
                    cornerRadius = CornerRadius(r, r),
                )
            }
            // Specular Fresnel rim
            val strokePx = (if (elevated || tinted) 1.25.dp else 1.dp).toPx()
            drawRoundRect(
                brush = rimBrush,
                topLeft = Offset(strokePx / 2f, strokePx / 2f),
                size = Size(w - strokePx, h - strokePx),
                cornerRadius = CornerRadius(r, r),
                style = Stroke(width = strokePx),
            )
        }
}

/**
 * Floating translucent Liquid Glass Top Bar (GlassToolbar style).
 */
@Composable
fun LiquidGlassTopBar(model: AppModel, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .liquidGlassSurface(cornerRadius = 999.dp, elevated = true)
            .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_logo_mark),
            contentDescription = "Wusper ETA",
            contentScale = ContentScale.Fit,
            colorFilter = ColorFilter.tint(Ink.black),
            modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.width(8.dp))
        BasicText(
            "Wusper ETA",
            style = Ink.title.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.weight(1f))
        InkButton(
            Glyphs.widget,
            stringResource(R.string.widget_add),
            selected = model.widgetSizes,
            label = stringResource(R.string.widget_add),
        ) { model.widgetSizes = !model.widgetSizes }
        if (model.started && !model.pinSupported) {
            Spacer(Modifier.width(4.dp))
            HelpMark { model.help = Help.WidgetPin }
        }
        Spacer(Modifier.width(8.dp))
        if (model.showSettings) {
            InkButton(
                Glyphs.close,
                stringResource(R.string.cd_close),
                selected = true,
                label = stringResource(R.string.cd_close),
            ) { model.closeSettings() }
        } else {
            InkButton(
                Glyphs.settings,
                stringResource(R.string.settings),
                label = stringResource(R.string.settings),
            ) { model.openSettings() }
        }
    }
}

private val liquidDockSpring = spring<Float>(
    dampingRatio = 0.72f,
    stiffness = 380f,
    visibilityThreshold = 0.001f,
)

private data class DockTabSpec(val tab: Tab, val icon: ImageVector, val label: Int)

private val liquidDockItems = listOf(
    DockTabSpec(Tab.Saved, Glyphs.saved, R.string.tab_saved),
    DockTabSpec(Tab.Bus, Glyphs.bus, R.string.tab_bus),
    DockTabSpec(Tab.Mtr, Glyphs.mtr, R.string.tab_mtr),
    DockTabSpec(Tab.Search, Glyphs.search, R.string.tab_search),
    DockTabSpec(Tab.Nav, Glyphs.nav, R.string.tab_nav),
)

/**
 * Floating Liquid Glass Bottom Dock (GlassTabs + sliding refractive GlassLens).
 * The lens glides with spring physics and stretches subtly while traveling between tabs.
 */
@Composable
fun LiquidGlassDock(tab: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val index = liquidDockItems.indexOfFirst { it.tab == tab }.coerceAtLeast(0)
    val shift = remember { Animatable(index.toFloat()) }
    LaunchedEffect(index, Ink.reduceMotion) {
        if (Ink.reduceMotion) shift.snapTo(index.toFloat())
        else shift.animateTo(index.toFloat(), liquidDockSpring)
    }
    val dark = Ink.night
    val barHeight = 66.dp
    val lensHeight = 54.dp
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp),
    ) {
        val barWidth = if (maxWidth > 680.dp) 600.dp else maxWidth
        val itemWidth = barWidth / liquidDockItems.size
        Box(
            Modifier
                .width(barWidth)
                .height(barHeight)
                .align(Alignment.Center)
                .liquidGlassSurface(cornerRadius = 999.dp, elevated = true),
        ) {
            val density = LocalDensity.current
            val inset = 6.dp
            val lensWidth = itemWidth - inset * 2
            val step = with(density) { itemWidth.toPx() }
            val insetPx = with(density) { inset.toPx() }
            val topPx = with(density) { ((barHeight - lensHeight) / 2).toPx() }
            val liftPx = with(density) { 1.8.dp.toPx() }
            val travelDelta = abs(shift.value - index.toFloat()).coerceIn(0f, 1.5f)
            val stretchX = if (Ink.reduceMotion) 1f else 1f + (travelDelta * 0.14f).coerceAtMost(0.18f)
            val squashY = if (Ink.reduceMotion) 1f else 1f - (travelDelta * 0.05f).coerceAtMost(0.06f)

            // Sliding refractive GlassLens
            Box(
                Modifier
                    .graphicsLayer {
                        translationX = shift.value * step + insetPx
                        translationY = topPx
                        scaleX = stretchX
                        scaleY = squashY
                    }
                    .width(lensWidth)
                    .height(lensHeight)
                    .clip(PillShape)
                    .background(
                        Brush.verticalGradient(
                            if (dark) {
                                listOf(Color(0x524DA3FF), Color(0x363291FF))
                            } else {
                                listOf(Color(0xE8FFFFFF), Color(0xB8E6F2FF))
                            },
                        ),
                    )
                    .drawWithContent {
                        drawContent()
                        val w = size.width
                        val h = size.height
                        val r = h / 2f
                        drawRoundRect(
                            brush = Brush.linearGradient(
                                colors = if (dark) {
                                    listOf(Color(0x99A6D4FF), Color(0x333291FF), Color(0x6680C4FF))
                                } else {
                                    listOf(Color(0xFFFFFFFF), Color(0x553291FF), Color(0x993291FF))
                                },
                            ),
                            topLeft = Offset(1f, 1f),
                            size = Size(w - 2f, h - 2f),
                            cornerRadius = CornerRadius(r, r),
                            style = Stroke(width = 1.25.dp.toPx()),
                        )
                    },
            )

            Row(Modifier.fillMaxSize()) {
                liquidDockItems.forEachIndexed { i, item ->
                    val span = (1f - abs(shift.value - i)).coerceIn(0f, 1f)
                    val cover = span * span * (3f - 2f * span)
                    val source = remember(item.tab) { MutableInteractionSource() }
                    val pressed by source.collectIsPressedAsState()
                    val pressScale = rememberLiquidPress(pressed, 0.91f)
                    val activeInk = LiquidGlassTokens.accent
                    val idleInk = LiquidGlassTokens.barInk(dark)
                    val color = lerp(idleInk, activeInk, cover)
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .graphicsLayer {
                                scaleX = pressScale
                                scaleY = pressScale
                                translationY = if (Ink.reduceMotion) 0f else -liftPx * cover
                            }
                            .clickable(source, indication = null) { onSelect(item.tab) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Glyph(item.icon, stringResource(item.label), color, 19.dp)
                        Spacer(Modifier.height(2.dp))
                        BasicText(
                            stringResource(item.label),
                            style = Ink.small.copy(
                                color = color,
                                fontWeight = if (cover > 0.5f) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Frosted glass notice pill used when Color Theme is disabled under Liquid Glass.
 */
@Composable
fun LiquidGlassNotice(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .liquidGlassSurface(cornerRadius = 16.dp, well = true)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(LiquidGlassTokens.accent.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Glyph(Glyphs.liquidGlass, null, LiquidGlassTokens.accent, 14.dp)
        }
        Spacer(Modifier.width(10.dp))
        BasicText(
            text = text,
            style = Ink.meta.copy(color = Ink.black.copy(alpha = 0.78f), fontSize = 13.sp),
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * Tactile glass cap indicator (Switch/Checkbox inspired) for selected rows in Liquid Glass.
 */
@Composable
internal fun LiquidGlassCapBadge(selected: Boolean, enabled: Boolean = true) {
    val dark = Ink.night
    Box(
        Modifier
            .size(24.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .liquidGlassSurface(
                cornerRadius = 999.dp,
                tinted = selected && enabled,
                well = !selected,
                disabled = !enabled,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected && enabled) {
            Glyph(Glyphs.check, null, Color.White, 13.dp)
        } else {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (dark) Color(0x38FFFFFF) else Color(0x301D1D1F)),
            )
        }
    }
}
