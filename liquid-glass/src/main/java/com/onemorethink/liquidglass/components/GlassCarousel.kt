package com.onemorethink.liquidglass.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.onemorethink.liquidglass.engine.GlassLayerBox
import com.onemorethink.liquidglass.engine.GlassMaterial
import com.onemorethink.liquidglass.engine.LocalGlassReducedMotion
import com.onemorethink.liquidglass.engine.LocalGlassSurfaceColor
import com.onemorethink.liquidglass.engine.clamp
import com.onemorethink.liquidglass.engine.lerp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class GlassCarouselOrientation {
    Horizontal,
    Vertical,
}

/** Exact constants from `CAROUSEL` in `glass-carousel.tsx`. */
object GlassCarouselConstants {
    const val SCALE = 0.9f
    const val DIM = 0.5f
    const val DOT_DP = 8f
    const val BAR_DP = 24f
    const val BEND_PUSH = 2f
    const val BEND_REACH = 2f
    const val BEND_SWELL = 0.095f
    const val BEND_SWELL_REACH = 0.89f
    const val BEND_BOW = 0.31f
    const val BEND_DEPTH = 3.15f
    const val BEND_SPLIT = 1.255f
}

/**
 * Exact 1:1 AGSL port of `BEND_FRAGMENT` in `glass-carousel.tsx` (HorizonX Glass Edge Slider law
 * + chromatic color split along the outer edges of the carousel window).
 */
object GlassCarouselBendShader {
    const val AGSL: String = """
uniform shader uContent;

uniform float2 uSize;
uniform float uTurn;      // 0 = horizontal, 1 = vertical
uniform float uDepth;     // edge band width (px)
uniform float uPush;
uniform float uReach;
uniform float uSwell;
uniform float uSwellReach;
uniform float uBow;
uniform float uSplit;

float2 turn(float2 a) { return uTurn > 0.5 ? a.yx : a; }

float fall(float d, float l) {
    float e = exp(-uDepth / max(l, 1.0));
    return max(0.0, (exp(-d / max(l, 1.0)) - e) / max(1.0 - e, 1e-4));
}

half4 main(float2 fragCoord) {
    float2 win = turn(uSize);
    float2 at = turn(fragCoord);
    float left = at.x;
    float right = win.x - at.x;
    float mid = win.y * 0.5;
    float yn = clamp((at.y - mid) / max(mid * 1.3, 1.0), -1.0, 1.0);
    float push = uPush * (1.0 + uBow * (1.0 - yn * yn)) * (fall(left, uReach) - fall(right, uReach));
    float swell = 1.0 + uSwell * (fall(left, uSwellReach) + fall(right, uSwellReach));
    float2 s = turn(float2(at.x + push, mid + (at.y - mid) / swell));
    float2 sc = clamp(s, float2(0.5), uSize - 0.5);
    half4 c = uContent.eval(sc);

    if (uSplit > 0.0 && abs(push) > 0.25) {
        float2 far = turn(float2(push * uSplit, 0.0));
        half4 r = uContent.eval(clamp(s + far, float2(0.5), uSize - 0.5));
        half4 b = uContent.eval(clamp(s - far, float2(0.5), uSize - 0.5));
        c = half4(r.r, c.g, b.b, c.a);
    }
    return c;
}
"""

    private val pooledShader = ThreadLocal<RuntimeShader>()

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun create(): RuntimeShader = RuntimeShader(AGSL)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun acquire(): RuntimeShader {
        var s = pooledShader.get()
        if (s == null) {
            s = RuntimeShader(AGSL)
            pooledShader.set(s)
        }
        return s
    }
}

/**
 * Verb: **Browse** — 1:1 port of `glass-carousel.tsx`.
 * Horizontal or vertical slide showcase with:
 * - Current slide full-scale & bright; neighbors scaled to `0.9` and dimmed to `0.5`
 * - AGSL thick-glass edge bend + chromatic RGB split (`bend = true`) + edge fade vignette
 * - Frosted glass pill of dot indicators (`8dp` -> `24dp` filling bar with `400ms` cubic-bezier morph)
 * - Floating `48dp` `GlassButton` discs for Play/Pause, Previous, and Next!
 */
@Composable
fun GlassCarousel(
    slideCount: Int,
    modifier: Modifier = Modifier,
    orientation: GlassCarouselOrientation = GlassCarouselOrientation.Horizontal,
    autoPlayMs: Long = 3500L,
    fade: Boolean = true,
    bend: Boolean = true,
    viewportHeight: Dp = 260.dp,
    slideContent: @Composable BoxScope.(index: Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val surfaceColor = LocalGlassSurfaceColor.current
    val reducedMotion = LocalGlassReducedMotion.current
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { slideCount })
    var playing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }

    val bendShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) runCatching { GlassCarouselBendShader.acquire() }.getOrNull() else null
    }

    // Auto-play timer + filling indicator bar (paused automatically under Reduced Motion)
    LaunchedEffect(playing, pagerState.currentPage, slideCount, reducedMotion) {
        if (!playing || slideCount <= 1 || reducedMotion) {
            progress = 0f
            return@LaunchedEffect
        }
        val stepMs = 32L
        var elapsed = 0L
        while (playing) {
            delay(stepMs)
            elapsed += stepMs
            progress = clamp(elapsed.toFloat() / autoPlayMs.toFloat())
            if (elapsed >= autoPlayMs) {
                elapsed = 0L
                progress = 0f
                val next = (pagerState.currentPage + 1) % slideCount
                pagerState.animateScrollToPage(next)
            }
        }
    }

    val bendModifier = Modifier.graphicsLayer {
        if (bend && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && bendShader != null && size.width >= 4f && size.height >= 4f) {
            val vertical = orientation == GlassCarouselOrientation.Vertical
            val axisPx = if (vertical) size.height else size.width
            val depthPx = (axisPx * 0.22f).coerceIn(36f, 220f)
            val k = depthPx / (GlassCarouselConstants.BEND_DEPTH * 30f)
            bendShader.setFloatUniform("uSize", size.width.coerceAtLeast(2f), size.height.coerceAtLeast(2f))
            bendShader.setFloatUniform("uTurn", if (vertical) 1f else 0f)
            bendShader.setFloatUniform("uDepth", depthPx)
            bendShader.setFloatUniform("uPush", GlassCarouselConstants.BEND_PUSH * 18f * k)
            bendShader.setFloatUniform("uReach", GlassCarouselConstants.BEND_REACH * 26f * k)
            bendShader.setFloatUniform("uSwell", GlassCarouselConstants.BEND_SWELL)
            bendShader.setFloatUniform("uSwellReach", GlassCarouselConstants.BEND_SWELL_REACH * 48f * k)
            bendShader.setFloatUniform("uBow", GlassCarouselConstants.BEND_BOW)
            bendShader.setFloatUniform("uSplit", GlassCarouselConstants.BEND_SPLIT * 0.45f)
            renderEffect = RenderEffect
                .createRuntimeShaderEffect(bendShader, "uContent")
                .asComposeRenderEffect()
        } else {
            renderEffect = null
        }
    }

    val morphEase = remember { CubicBezierEasing(0.645f, 0.045f, 0.355f, 1f) }

    if (orientation == GlassCarouselOrientation.Horizontal) {
        Column(
            modifier = modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(viewportHeight)
                    .then(bendModifier),
            ) {
                HorizontalPager(
                    state = pagerState,
                    contentPadding = PaddingValues(horizontal = 44.dp),
                    pageSpacing = 16.dp,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val offset = abs((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).coerceIn(0f, 1f)
                    val s = lerp(1f, GlassCarouselConstants.SCALE, offset)
                    val a = lerp(1f, GlassCarouselConstants.DIM, offset)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = s
                                scaleY = s
                                alpha = a
                            }
                            .clip(RoundedCornerShape(20.dp)),
                    ) {
                        slideContent(page)
                    }
                }

                if (fade) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .fillMaxHeight()
                            .width(40.dp)
                            .background(Brush.horizontalGradient(listOf(surfaceColor, Color.Transparent))),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .width(40.dp)
                            .background(Brush.horizontalGradient(listOf(Color.Transparent, surfaceColor))),
                    )
                }
            }

            // Bottom controls row: Play disc + Indicators pill + Prev / Next discs
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassButton(
                    onClick = { playing = !playing },
                    size = GlassButtonSize.Lg,
                    icon = {
                        Icon(
                            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playing) "Pause" else "Play",
                            modifier = Modifier.size(18.dp),
                        )
                    },
                )

                GlassLayerBox(
                    material = GlassMaterial.Clear,
                    tint = 0.6f,
                    swell = false,
                    pull = false,
                    isButton = false,
                    modifier = Modifier.height(48.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (i in 0 until slideCount) {
                            val selected = i == pagerState.currentPage
                            val w by animateDpAsState(
                                targetValue = if (selected) GlassCarouselConstants.BAR_DP.dp else GlassCarouselConstants.DOT_DP.dp,
                                animationSpec = tween(400, easing = morphEase),
                                label = "carouselDotW",
                            )
                            Box(
                                modifier = Modifier
                                    .width(w)
                                    .height(GlassCarouselConstants.DOT_DP.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(LocalContentColor.current.copy(alpha = if (selected) 0.25f else 0.28f))
                                    .clickable {
                                        scope.launch { pagerState.animateScrollToPage(i) }
                                    },
                            ) {
                                if (selected) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(if (playing) progress.coerceAtLeast(0.15f) else 1f)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(LocalContentColor.current),
                                    )
                                }
                            }
                        }
                    }
                }

                GlassButton(
                    onClick = {
                        scope.launch {
                            pagerState.animateScrollToPage((pagerState.currentPage - 1 + slideCount) % slideCount)
                        }
                    },
                    size = GlassButtonSize.Lg,
                    icon = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous", modifier = Modifier.size(20.dp)) },
                )

                GlassButton(
                    onClick = {
                        scope.launch {
                            pagerState.animateScrollToPage((pagerState.currentPage + 1) % slideCount)
                        }
                    },
                    size = GlassButtonSize.Lg,
                    icon = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next", modifier = Modifier.size(20.dp)) },
                )
            }
        }
    } else {
        // Vertical carousel with flanking Play/Dots on left & Up/Down on right
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(viewportHeight),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassButton(
                    onClick = { playing = !playing },
                    size = GlassButtonSize.Sm,
                    modifier = Modifier.size(36.dp),
                    icon = {
                        Icon(
                            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
                GlassLayerBox(
                    material = GlassMaterial.Clear,
                    tint = 0.6f,
                    swell = false,
                    pull = false,
                    isButton = false,
                    modifier = Modifier.width(36.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        for (i in 0 until slideCount) {
                            val selected = i == pagerState.currentPage
                            val h by animateDpAsState(
                                targetValue = if (selected) 20.dp else 6.dp,
                                animationSpec = tween(400, easing = morphEase),
                                label = "vCarouselDotH",
                            )
                            Box(
                                modifier = Modifier
                                    .width(6.dp)
                                    .height(h)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(LocalContentColor.current.copy(alpha = if (selected) 1f else 0.28f))
                                    .clickable { scope.launch { pagerState.animateScrollToPage(i) } },
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(bendModifier),
            ) {
                VerticalPager(
                    state = pagerState,
                    contentPadding = PaddingValues(vertical = 36.dp),
                    pageSpacing = 12.dp,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val offset = abs((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).coerceIn(0f, 1f)
                    val s = lerp(1f, GlassCarouselConstants.SCALE, offset)
                    val a = lerp(1f, GlassCarouselConstants.DIM, offset)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = s
                                scaleY = s
                                alpha = a
                            }
                            .clip(RoundedCornerShape(20.dp)),
                    ) {
                        slideContent(page)
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassButton(
                    onClick = {
                        scope.launch { pagerState.animateScrollToPage((pagerState.currentPage - 1 + slideCount) % slideCount) }
                    },
                    size = GlassButtonSize.Sm,
                    modifier = Modifier.size(36.dp),
                    icon = { Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Previous", modifier = Modifier.size(18.dp)) },
                )
                GlassButton(
                    onClick = {
                        scope.launch { pagerState.animateScrollToPage((pagerState.currentPage + 1) % slideCount) }
                    },
                    size = GlassButtonSize.Sm,
                    modifier = Modifier.size(36.dp),
                    icon = { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Next", modifier = Modifier.size(18.dp)) },
                )
            }
        }
    }
}
