package com.onemorethink.liquidglass.popup

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.onemorethink.liquidglass.engine.GlassBlobMaterial
import com.onemorethink.liquidglass.engine.GlassBlobSpec
import com.onemorethink.liquidglass.engine.GlassConstants
import com.onemorethink.liquidglass.engine.GlassEngineShader
import com.onemorethink.liquidglass.engine.GlassGlow
import com.onemorethink.liquidglass.engine.GlassGlowSpec
import com.onemorethink.liquidglass.engine.GlassGooey
import com.onemorethink.liquidglass.engine.GlassLayerBox
import com.onemorethink.liquidglass.engine.GlassLayerState
import com.onemorethink.liquidglass.engine.GlassLensSpec
import com.onemorethink.liquidglass.engine.GlassMaterial
import com.onemorethink.liquidglass.engine.GlassMenuMotion
import com.onemorethink.liquidglass.engine.GlassMorph
import com.onemorethink.liquidglass.engine.GlassOptics
import com.onemorethink.liquidglass.engine.GlassQuick
import com.onemorethink.liquidglass.engine.GlassTempo
import com.onemorethink.liquidglass.engine.LocalGlassBackdrop
import com.onemorethink.liquidglass.engine.LocalGlassIsDark
import com.onemorethink.liquidglass.engine.LocalGlassSurfaceColor
import com.onemorethink.liquidglass.engine.LocalGlassTempo
import com.onemorethink.liquidglass.engine.Rgb
import com.onemorethink.liquidglass.engine.Spring
import com.onemorethink.liquidglass.engine.SpringSpec
import com.onemorethink.liquidglass.engine.clamp
import com.onemorethink.liquidglass.engine.drawGlassLens
import com.onemorethink.liquidglass.engine.lerp
import com.onemorethink.liquidglass.engine.rememberGlassLayerState
import com.onemorethink.liquidglass.engine.smooth
import com.onemorethink.liquidglass.engine.stepSpring
import com.onemorethink.liquidglass.engine.toRgb
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

enum class GlassPopupOpening {
    /** Swells out of anchor on a gooey metaball neck that stretches, snaps, and recoils (`GOOEY`). */
    Stretch,
    /** Control morphs into its frosted surface directly over itself (`MORPH`). */
    Morph,
    /** Control's outline pours smoothly into the menu box on one spring (`MENU`). */
    Grow,
}

enum class GlassPopupFrom {
    Top,
    Bottom,
}

enum class GlassPopupSide {
    Bottom,
    Top,
    Start,
    End,
}

/**
 * Shared physics controller for `GlassSelect`, `GlassDropdownMenu`, `GlassPopover`, and `GlassMenu`
 * (`createMorph` in `glass-popup.tsx`).
 */
@Stable
class GlassPopupState(
    val opening: GlassPopupOpening = GlassPopupOpening.Stretch,
    val from: GlassPopupFrom = GlassPopupFrom.Top,
    val matchWidth: Boolean = false,
) {
    var expanded by mutableStateOf(false)
        internal set
    var mounted by mutableStateOf(false)
        internal set

    internal val openSpring = Spring(0f, 0f)
    internal val crossSpring = Spring(0f, 0f)
    internal val calmSpring = Spring(0f, 0f)
    internal val bridgeSpring = Spring(0f, 0f)
    internal val recoilSpring = Spring(0f, 0f)
    internal val dropSpring = Spring(0f, 0f)
    internal val glowSpring = Spring(0f, 0f)

    internal var anchorOriginPx by mutableStateOf(Offset.Zero)
    internal var anchorSizePx by mutableStateOf(IntSize.Zero)
    internal var surfaceSizePx by mutableStateOf(IntSize.Zero)

    var openProgress by mutableFloatStateOf(0f)
        internal set
    var crossProgress by mutableFloatStateOf(0f)
        internal set
    var calmProgress by mutableFloatStateOf(0f)
        internal set
    var neckProgress by mutableFloatStateOf(0f)
        internal set
    var contentAlpha by mutableFloatStateOf(0f)
        internal set
    var contentBlurDp by mutableFloatStateOf(0f)
        internal set
    var labelAlpha by mutableFloatStateOf(1f)
        internal set
    var labelBlurDp by mutableFloatStateOf(0f)
        internal set
    var itemsTime by mutableFloatStateOf(0f)
        internal set
    var frameTick by mutableLongStateOf(0L)
        internal set

    private var snapped = false

    fun open() {
        if (expanded) return
        expanded = true
        mounted = true
        snapped = false
        itemsTime = 0f
        glowSpring.snap(1f)
        if (opening == GlassPopupOpening.Stretch) {
            bridgeSpring.snap(1f)
            recoilSpring.snap(0f)
        } else if (opening == GlassPopupOpening.Morph) {
            dropSpring.snap(1f)
        }
        frameTick++
    }

    fun close() {
        if (!expanded) return
        expanded = false
        frameTick++
    }

    fun toggle() {
        if (expanded) close() else open()
    }

    internal fun step(dt: Float, tempo: GlassTempo): Boolean {
        val quick = tempo == GlassTempo.Quick
        val target = if (expanded) 1f else 0f
        var moving = false

        when (opening) {
            GlassPopupOpening.Stretch -> {
                val pace = if (expanded) {
                    if (quick) GlassQuick.STRETCH_OPEN else 1f
                } else {
                    (GlassGooey.CLOSE_SPEED / GlassGooey.OPEN_SPEED) * if (quick) GlassQuick.STRETCH_CLOSE else 1f
                }
                val speed = GlassGooey.OPEN_SPEED * pace
                if (stepSpring(openSpring, target, speed, GlassGooey.OPEN_DAMPING, dt)) moving = true
                if (expanded && !snapped && openSpring.x >= GlassGooey.DETACH_AT) {
                    snapped = true
                    recoilSpring.v += GlassGooey.KICK / GlassGooey.WEIGHT * 12f
                }
                val bridgeTarget = if (expanded && !snapped) 1f else if (!expanded && openSpring.x > 0.05f && openSpring.x < 0.45f) 0.7f else 0f
                val bridgeSpeed = if (bridgeTarget > 0f) 28f else GlassGooey.SNAP_SPEED * pace
                if (stepSpring(bridgeSpring, bridgeTarget, bridgeSpeed, 1f, dt)) moving = true
                if (stepSpring(recoilSpring, 0f, GlassGooey.RECOIL_SPEED, GlassGooey.RECOIL_DAMPING, dt)) moving = true

                openProgress = clamp(openSpring.x, 0f, 1.15f)
                crossProgress = openProgress
                calmProgress = openProgress
                neckProgress = clamp(bridgeSpring.x)
                labelAlpha = 1f
                labelBlurDp = 0f

                if (expanded) {
                    if (openSpring.x >= GlassGooey.ITEMS_AT) {
                        itemsTime += dt * (if (quick) 1.5f else 1f)
                        if (itemsTime < 1.2f) moving = true
                    }
                    contentAlpha = smooth(0.25f, 0.75f, openSpring.x)
                    contentBlurDp = (1f - contentAlpha) * 4f
                } else {
                    itemsTime = 0f
                    contentAlpha = max(0f, contentAlpha - dt / 0.07f)
                    if (contentAlpha > 0f) moving = true
                    contentBlurDp = (1f - contentAlpha) * 4f
                }
            }

            GlassPopupOpening.Morph -> {
                val pace = if (expanded) {
                    if (quick) GlassQuick.MORPH_OPEN else 1f
                } else {
                    if (quick) GlassQuick.MORPH_CLOSE else 1f
                }
                if (expanded) {
                    if (stepSpring(openSpring, 1f, GlassMorph.OPEN_SPEED * pace, GlassMorph.OPEN_DAMPING, dt)) moving = true
                    if (stepSpring(crossSpring, 1f, GlassMorph.CROSS_SPEED * pace, GlassMorph.CROSS_DAMPING, dt)) moving = true
                    if (stepSpring(calmSpring, 1f, GlassMorph.CALM_SPEED * pace, 1f, dt)) moving = true
                    if (stepSpring(dropSpring, 0f, GlassMorph.DROP_SPEED * pace, GlassMorph.DROP_DAMPING, dt)) moving = true
                } else {
                    val closeSpd = GlassMorph.CLOSE_SPEED * pace
                    if (stepSpring(openSpring, 0f, closeSpd, 1f, dt)) moving = true
                    if (stepSpring(crossSpring, 0f, closeSpd, 1f, dt)) moving = true
                    if (stepSpring(calmSpring, 0f, closeSpd, 1f, dt)) moving = true
                    if (stepSpring(dropSpring, 0f, closeSpd, 1f, dt)) moving = true
                }

                openProgress = clamp(openSpring.x, 0f, 1.15f)
                crossProgress = clamp(crossSpring.x, 0f, 1.15f)
                calmProgress = clamp(calmSpring.x, 0f, 1f)
                neckProgress = 0f

                labelAlpha = 1f - smooth(0f, GlassMorph.LABEL_OUT + 0.12f, calmProgress)
                labelBlurDp = smooth(0f, 0.2f, calmProgress) * 3f
                if (expanded) {
                    contentAlpha = smooth(0.08f, GlassMorph.CONTENT_FADE, calmProgress)
                    contentBlurDp = (1f - contentAlpha) * GlassMorph.CONTENT_BLUR
                } else {
                    contentAlpha = max(0f, contentAlpha - dt / GlassMorph.CLOSE_FADE)
                    if (contentAlpha > 0f) moving = true
                    contentBlurDp = (1f - contentAlpha) * GlassMorph.CONTENT_BLUR
                }
            }

            GlassPopupOpening.Grow -> {
                val period = if (expanded) {
                    if (quick) GlassQuick.MENU_OPEN else GlassMenuMotion.OPEN
                } else {
                    if (quick) GlassQuick.MENU_CLOSE else GlassMenuMotion.CLOSE
                }
                val bounce = if (expanded) GlassMenuMotion.OPEN_BOUNCE else GlassMenuMotion.CLOSE_BOUNCE
                val spec = SpringSpec(omega = (2f * PI.toFloat()) / max(period, 0.05f), zeta = clamp(1f - bounce, 0.1f, 1f))
                if (stepSpring(openSpring, target, spec, dt)) moving = true

                val p = clamp(openSpring.x, 0f, 1.15f)
                val pc = clamp(p)
                openProgress = 1f - (1f - pc).pow(GlassMenuMotion.LEAD)
                crossProgress = pc.pow(GlassMenuMotion.FOLLOW)
                calmProgress = pc
                neckProgress = 0f

                labelAlpha = 1f - smooth(GlassMenuMotion.LABEL_FROM, GlassMenuMotion.LABEL_TO, pc)
                labelBlurDp = smooth(GlassMenuMotion.LABEL_FROM, GlassMenuMotion.LABEL_TO, pc) * GlassMenuMotion.LABEL_BLUR
                if (expanded) {
                    contentAlpha = smooth(GlassMenuMotion.CONTENT_FROM, GlassMenuMotion.CONTENT_TO, pc)
                    contentBlurDp = (1f - contentAlpha) * GlassMenuMotion.CONTENT_BLUR
                } else {
                    contentAlpha = max(0f, contentAlpha - dt / GlassMenuMotion.CLOSE_FADE)
                    if (contentAlpha > 0f) moving = true
                    contentBlurDp = (1f - contentAlpha) * GlassMenuMotion.CONTENT_BLUR
                }
            }
        }

        if (stepSpring(glowSpring, 0f, GlassGlow.Default.coverFadeSpeed, 1f, dt)) moving = true
        frameTick++

        if (!expanded && !moving && openSpring.x <= 0.01f && calmSpring.x <= 0.01f) {
            mounted = false
            openSpring.snap(0f)
            crossSpring.snap(0f)
            calmSpring.snap(0f)
            bridgeSpring.snap(0f)
            contentAlpha = 0f
            labelAlpha = 1f
            labelBlurDp = 0f
            return false
        }
        return moving
    }
}

@Composable
fun rememberGlassPopupState(
    opening: GlassPopupOpening = GlassPopupOpening.Stretch,
    from: GlassPopupFrom = GlassPopupFrom.Top,
    matchWidth: Boolean = false,
): GlassPopupState = remember(opening, from, matchWidth) {
    GlassPopupState(opening = opening, from = from, matchWidth = matchWidth)
}

/**
 * Unified Popup host pairing the trigger [anchor] with the frosted/metaball [surface].
 * Supports all 3 modes (`Stretch`, `Morph`, `Grow`) with exact `SURFACE_CARD` optics and AGSL refraction!
 */
@Composable
fun GlassPopupHost(
    state: GlassPopupState,
    modifier: Modifier = Modifier,
    side: GlassPopupSide = GlassPopupSide.Bottom,
    sideOffset: Dp = if (state.opening == GlassPopupOpening.Morph) 0.dp else 12.dp,
    surfaceCornerRadius: Dp = 24.dp,
    surfaceMinWidth: Dp = 176.dp,
    surfacePadding: Dp = 6.dp,
    tempo: GlassTempo = LocalGlassTempo.current,
    anchor: @Composable (GlassLayerState) -> Unit,
    surface: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current.density
    val config = LocalConfiguration.current
    val backdrop = LocalGlassBackdrop.current
    val isDark = LocalGlassIsDark.current
    val surfaceBg = LocalGlassSurfaceColor.current
    val anchorLayerState = rememberGlassLayerState()
    val lensLayer = rememberGraphicsLayer()
    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) GlassEngineShader.create() else null
    }

    // Drive popup physics loop whenever mounted — stops automatically once springs settle (0% idle CPU!)
    LaunchedEffect(state.mounted, state.expanded, tempo) {
        if (!state.mounted) return@LaunchedEffect
        var lastNanos = 0L
        while (state.mounted) {
            var cont = false
            withFrameNanos { now ->
                val dt = if (lastNanos == 0L) 1f / 60f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = now
                cont = state.step(dt, tempo)
            }
            if (!cont) break
        }
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                state.anchorOriginPx = coords.positionInRoot()
                state.anchorSizePx = coords.size
            },
    ) {
        // Trigger anchor
        Box(
            modifier = Modifier
                .graphicsLayer {
                    alpha = state.labelAlpha
                    if (state.opening == GlassPopupOpening.Stretch) {
                        translationY = state.neckProgress * GlassGooey.TRIGGER_SAG * density
                    }
                }
                .then(if (state.labelBlurDp > 0.3f) Modifier.blur(state.labelBlurDp.dp) else Modifier),
        ) {
            anchor(anchorLayerState)
        }

        // Popup overlay
        if (state.mounted) {
            val anchorW = max(state.anchorSizePx.width / density, 40f)
            val anchorH = max(state.anchorSizePx.height / density, 40f)
            val gapPx = (sideOffset.value * density).roundToInt()

            val popupOffset = when (state.opening) {
                GlassPopupOpening.Morph -> IntOffset(0, 0)
                else -> when (side) {
                    GlassPopupSide.Bottom -> IntOffset(0, state.anchorSizePx.height + gapPx)
                    GlassPopupSide.Top -> IntOffset(0, -(state.surfaceSizePx.height + gapPx))
                    GlassPopupSide.Start -> IntOffset(-(state.surfaceSizePx.width + gapPx), 0)
                    GlassPopupSide.End -> IntOffset(state.anchorSizePx.width + gapPx, 0)
                }
            }

            Popup(
                alignment = Alignment.TopStart,
                offset = popupOffset,
                onDismissRequest = { state.close() },
                properties = PopupProperties(focusable = true, clippingEnabled = false),
            ) {
                // Exact Activity-root origin of the popup surface so backdrop refraction aligns pixel-for-pixel!
                val popupOriginInActivity = Offset(
                    state.anchorOriginPx.x + popupOffset.x.toFloat(),
                    state.anchorOriginPx.y + popupOffset.y.toFloat(),
                )
                val pOpen = state.openProgress
                val pCross = state.crossProgress
                val pCalm = state.calmProgress
                val dropDir = if (state.from == GlassPopupFrom.Bottom) 1f else -1f
                val dropOffY = if (state.opening == GlassPopupOpening.Morph) {
                    state.dropSpring.x * GlassMorph.DROP * 0.35f * dropDir * density
                } else {
                    0f
                }

                val scaleXAnim = when (state.opening) {
                    GlassPopupOpening.Stretch -> lerp(0.86f, 1f, clamp(pOpen))
                    GlassPopupOpening.Morph -> lerp(clamp(anchorW / max(state.surfaceSizePx.width / density, anchorW), 0.35f, 1f), 1f, pCross)
                    GlassPopupOpening.Grow -> lerp(clamp(anchorW / max(state.surfaceSizePx.width / density, anchorW), 0.4f, 1f), 1f, pCross)
                }
                val scaleYAnim = when (state.opening) {
                    GlassPopupOpening.Stretch -> lerp(0.32f, 1f, clamp(pOpen))
                    GlassPopupOpening.Morph -> lerp(clamp(anchorH / max(state.surfaceSizePx.height / density, anchorH), 0.25f, 1f), 1f, pOpen)
                    GlassPopupOpening.Grow -> lerp(clamp(anchorH / max(state.surfaceSizePx.height / density, anchorH), 0.25f, 1f), 1f, pOpen)
                }

                val radiusNow = when (state.opening) {
                    GlassPopupOpening.Morph -> lerp(anchorH / 2f, surfaceCornerRadius.value, smooth(GlassMorph.CORNERS_FROM, 1f, pCalm))
                    GlassPopupOpening.Grow -> lerp(anchorH * GlassMenuMotion.ROUND, surfaceCornerRadius.value, smooth(GlassMenuMotion.ROUND_FROM, GlassMenuMotion.ROUND_UNTIL, pCalm))
                    GlassPopupOpening.Stretch -> surfaceCornerRadius.value
                }

                val shadowAlpha = clamp(pCalm) * (if (isDark) 0.34f else 0.14f)
                val toneText = if (isDark) Color.White else Color(0xFF171717)

                Box(
                    modifier = Modifier
                        .then(if (state.matchWidth) Modifier.width(anchorW.dp) else Modifier.widthIn(min = surfaceMinWidth, max = 320.dp))
                        .onSizeChanged { state.surfaceSizePx = it }
                        .graphicsLayer {
                            translationY = dropOffY + if (state.opening == GlassPopupOpening.Stretch) {
                                (1f - clamp(pOpen)) * -18f * density + state.recoilSpring.x * density
                            } else {
                                0f
                            }
                            scaleX = max(scaleXAnim, 0.05f)
                            scaleY = max(scaleYAnim, 0.05f)
                            transformOrigin = when (side) {
                                GlassPopupSide.Top -> androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                                GlassPopupSide.Start -> androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f)
                                GlassPopupSide.End -> androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                                GlassPopupSide.Bottom -> androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                            }
                        }
                        .shadow(
                            elevation = (20f * clamp(pCalm)).dp,
                            shape = RoundedCornerShape(radiusNow.dp),
                            ambientColor = Color.Black.copy(alpha = shadowAlpha),
                            spotColor = Color.Black.copy(alpha = shadowAlpha),
                            clip = false,
                        )
                        .drawBehind {
                            @Suppress("UNUSED_VARIABLE")
                            val tick = state.frameTick
                            val w = size.width / density
                            val h = size.height / density
                            if (w < 4f || h < 4f) return@drawBehind

                            val padX = 28f
                            val padTop = if (state.opening == GlassPopupOpening.Stretch) anchorH + sideOffset.value + 24f else 28f
                            val padBottom = 36f
                            val unit = max(h, 48f) / GlassConstants.DESIGN_HEIGHT
                            val tintRgb = if (isDark) Rgb.Black else Rgb.White

                            // Unified metaball neck to anchor during Stretch opening (`GOOEY`)
                            val blobSpec = if (state.opening == GlassPopupOpening.Stretch && state.neckProgress > 0.02f) {
                                val smallRatio = 1f - smooth(2f, 2.4f, anchorW / max(anchorH, 1f))
                                val softPx = lerp(GlassGooey.NECK_SOFTNESS, GlassGooey.SMALL_NECK_SOFTNESS, smallRatio) * state.neckProgress
                                GlassBlobSpec(
                                    x = 0f,
                                    y = -(h / 2f + sideOffset.value + anchorH / 2f) * (1f - state.neckProgress * 0.25f),
                                    hx = anchorW / 2f,
                                    hy = anchorH / 2f,
                                    r = anchorH / 2f,
                                    k = softPx,
                                    neckX = 0f,
                                    neckW = anchorW * 0.45f,
                                    fadeAmount = smallRatio * GlassGooey.SMALL_EDGE_FADE,
                                    fadeReach = GlassGooey.SMALL_EDGE_REACH,
                                )
                            } else {
                                null
                            }

                            val glowAmt = state.glowSpring.x * 1.4f
                            val glowSpec = if (glowAmt > 0.01f) {
                                GlassGlowSpec(
                                    x = 0f,
                                    y = -h * 0.35f,
                                    r = max(w, h) * GlassGlow.Default.cover,
                                    amount = glowAmt,
                                    haloAmount = if (state.opening != GlassPopupOpening.Grow) GlassGlow.Default.halo else 0f,
                                )
                            } else {
                                null
                            }

                            val spec = GlassLensSpec(
                                canvasWidthDp = w + 2f * padX,
                                canvasHeightDp = h + padTop + padBottom,
                                unitDp = unit,
                                cxDp = padX + w / 2f,
                                cyDp = padTop + h / 2f,
                                hxDp = w / 2f,
                                hyDp = h / 2f,
                                radiusDp = radiusNow,
                                blob = blobSpec,
                                bevel = 50.4f,
                                shadow = 0f,
                                shadowSoftness = 34f,
                                shadowOffset = 22f,
                                strength = 1e-4f,
                                color = tintRgb,
                                surface = surfaceBg.toRgb(),
                                edgeClear = 0f,
                                border = if (isDark) Rgb.White else Rgb.Black,
                                borderAlpha = if (isDark) 0.79f else 0.08f,
                                borderWidthDp = 0.3f,
                                textured = true,
                                refract = 44f,
                                dispersion = 0f,
                                frost = 0.6f,
                                blurDp = 10.25f,
                                blurMix = 0.89f,
                                radialFraction = 0.065f,
                                viewportWidthDp = config.screenWidthDp.toFloat().coerceAtLeast(320f),
                                viewportHeightDp = config.screenHeightDp.toFloat().coerceAtLeast(560f),
                                optics = GlassOptics.Surface,
                                glow = glowSpec,
                            )

                            drawGlassLens(
                                spec = spec,
                                padLeftPx = padX * density,
                                padTopPx = padTop * density,
                                lensLayer = lensLayer,
                                shader = shader,
                                backdrop = backdrop,
                                hostOriginInRoot = popupOriginInActivity,
                            )
                        }
                        .clip(RoundedCornerShape(radiusNow.dp))
                        .padding(surfacePadding),
                ) {
                    CompositionLocalProvider(LocalContentColor provides toneText) {
                        Column(
                            modifier = Modifier
                                .alpha(clamp(state.contentAlpha))
                                .then(if (state.contentBlurDp > 0.3f) Modifier.blur(state.contentBlurDp.dp) else Modifier),
                            content = surface,
                        )
                    }
                }
            }
        }
    }
}

/** Staggered arrival modifier for items inside Stretch popups (`--glass-i` in `glass-popup.tsx`). */
@Composable
fun Modifier.glassPopupItemReveal(state: GlassPopupState, index: Int): Modifier {
    if (state.opening != GlassPopupOpening.Stretch) return this
    val p = clamp((state.itemsTime - index * GlassGooey.ITEMS_GAP) / GlassGooey.ITEMS_FADE)
    val a = if (state.expanded) max(p, state.contentAlpha * 0.4f) else state.contentAlpha
    return this.graphicsLayer {
        alpha = clamp(a)
        translationY = (1f - clamp(p)) * 6.dp.toPx()
    }
}
