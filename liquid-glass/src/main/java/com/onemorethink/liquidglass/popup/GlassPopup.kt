package com.onemorethink.liquidglass.popup

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.onemorethink.liquidglass.engine.GlassBackdropState
import com.onemorethink.liquidglass.engine.GlassConstants
import com.onemorethink.liquidglass.engine.GlassEngineShader
import com.onemorethink.liquidglass.engine.GlassGlow
import com.onemorethink.liquidglass.engine.GlassGlowSpec
import com.onemorethink.liquidglass.engine.GlassGooey
import com.onemorethink.liquidglass.engine.GlassLayerState
import com.onemorethink.liquidglass.engine.GlassLensCache
import com.onemorethink.liquidglass.engine.GlassLensSpec
import com.onemorethink.liquidglass.engine.GlassMenuMotion
import com.onemorethink.liquidglass.engine.GlassMorph
import com.onemorethink.liquidglass.engine.GlassOptics
import com.onemorethink.liquidglass.engine.GlassQuick
import com.onemorethink.liquidglass.engine.GlassTempo
import com.onemorethink.liquidglass.engine.LocalGlassBackdrop
import com.onemorethink.liquidglass.engine.LocalGlassCohesion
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
import kotlinx.coroutines.channels.Channel
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

enum class GlassPopupOpening {
    /** Swells out of anchor on a gooey spring with recoil and staggered item reveal (`GOOEY`). */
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
 * Same-window popup overlay slot rendered inside [GlassPopupOverlayHost].
 * Rendering popups in the host Activity's own `Window` allows pixel-accurate live
 * `backdrop.layer` refraction without ever replaying a `GraphicsLayer` across windows.
 */
@Stable
internal class GlassPopupOverlaySlot(
    val id: Long,
    val state: GlassPopupState,
    val render: @Composable (overlayOriginInRoot: Offset, overlaySizePx: IntSize) -> Unit,
)

/**
 * Controller managing mounted Liquid Glass popups inside [GlassPopupOverlayHost].
 * Exposes [hasOpenPopups], [dismissTop], and [dismissAll] so host activities can bind
 * `BackHandler` or programmatic dismissal cleanly.
 */
@Stable
class GlassPopupOverlayController {
    internal val entries = mutableStateListOf<GlassPopupOverlaySlot>()
    private var nextId = 1L

    /** `true` while at least one popup is currently expanded. */
    val hasOpenPopups: Boolean
        get() = entries.any { it.state.expanded }

    internal fun allocateId(): Long = nextId++

    internal fun add(slot: GlassPopupOverlaySlot) {
        if (entries.none { it.id == slot.id }) {
            entries.add(slot)
        }
    }

    internal fun remove(id: Long) {
        entries.removeAll { it.id == id }
    }

    /** Closes the topmost expanded popup. Returns `true` if a popup was closed. */
    fun dismissTop(): Boolean {
        val top = entries.lastOrNull { it.state.expanded } ?: return false
        top.state.close()
        return true
    }

    /** Closes all currently expanded popups. */
    fun dismissAll() {
        entries.forEach { if (it.state.expanded) it.state.close() }
    }
}

val LocalGlassPopupOverlay = staticCompositionLocalOf<GlassPopupOverlayController?> { null }

@Composable
fun rememberGlassPopupOverlayController(): GlassPopupOverlayController =
    remember { GlassPopupOverlayController() }

/**
 * Root same-window overlay container for all Liquid Glass popups (`GlassSelect`,
 * `GlassDropdownMenu`, `GlassPopover`, `GlassMenu`).
 *
 * Wrap your root screen inside `GlassPopupOverlayHost` (inside `GlassSweepHost`) so popups
 * render in the same Activity `Window` as `GlassBackdropHost` — enabling full real-time AGSL
 * backdrop refraction, accurate centering/edge-clamping, and zero cross-window `GraphicsLayer`
 * hazards.
 */
@Composable
fun GlassPopupOverlayHost(
    modifier: Modifier = Modifier,
    controller: GlassPopupOverlayController = rememberGlassPopupOverlayController(),
    content: @Composable () -> Unit,
) {
    var overlayOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var overlaySizePx by remember { mutableStateOf(IntSize.Zero) }

    CompositionLocalProvider(LocalGlassPopupOverlay provides controller) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    if (!coords.isAttached) return@onGloballyPositioned
                    val pos = coords.positionInRoot()
                    if (pos != overlayOriginInRoot) overlayOriginInRoot = pos
                    if (coords.size != overlaySizePx) overlaySizePx = coords.size
                },
        ) {
            content()

            if (controller.entries.isNotEmpty()) {
                val hasExpanded = controller.entries.any { it.state.expanded }
                if (hasExpanded) {
                    // Transparent outside-tap scrim: disappears immediately on close so user can interact right away.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(controller) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    down.consume()
                                    controller.dismissTop()
                                }
                            },
                    )
                }
                controller.entries.forEach { slot ->
                    key(slot.id) {
                        slot.render(overlayOriginInRoot, overlaySizePx)
                    }
                }
            }
        }
    }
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

    internal val wakeChannel = Channel<Unit>(Channel.CONFLATED)

    internal val openSpring = Spring(0f, 0f)
    internal val crossSpring = Spring(0f, 0f)
    internal val calmSpring = Spring(0f, 0f)
    internal val bridgeSpring = Spring(0f, 0f)
    internal val recoilSpring = Spring(0f, 0f)
    internal val dropSpring = Spring(0f, 0f)
    internal val glowSpring = Spring(0f, 0f)

    internal var anchorOriginPx by mutableStateOf(Offset.Zero)
    internal var anchorSizePx by mutableStateOf(IntSize.Zero)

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
    private var closeElapsed = 0f

    fun open() {
        if (expanded) return
        expanded = true
        mounted = true
        snapped = false
        closeElapsed = 0f
        itemsTime = 0f
        glowSpring.snap(1f)
        if (opening == GlassPopupOpening.Stretch) {
            bridgeSpring.snap(1f)
            recoilSpring.snap(0f)
        } else if (opening == GlassPopupOpening.Morph) {
            dropSpring.snap(1f)
        }
        frameTick++
        wakeChannel.trySend(Unit)
    }

    fun close() {
        if (!expanded) return
        expanded = false
        closeElapsed = 0f
        frameTick++
        wakeChannel.trySend(Unit)
    }

    fun toggle() {
        if (expanded) close() else open()
    }

    internal fun finishClose() {
        expanded = false
        mounted = false
        snapped = false
        closeElapsed = 0f
        openSpring.snap(0f)
        crossSpring.snap(0f)
        calmSpring.snap(0f)
        bridgeSpring.snap(0f)
        recoilSpring.snap(0f)
        dropSpring.snap(0f)
        glowSpring.snap(0f)
        openProgress = 0f
        crossProgress = 0f
        calmProgress = 0f
        neckProgress = 0f
        contentAlpha = 0f
        contentBlurDp = 0f
        labelAlpha = 1f
        labelBlurDp = 0f
        itemsTime = 0f
        frameTick++
    }

    internal fun step(dt: Float, tempo: GlassTempo): Boolean {
        val quick = tempo == GlassTempo.Quick
        val target = if (expanded) 1f else 0f
        if (!expanded) {
            closeElapsed += dt
        }
        var moving = false

        when (opening) {
            GlassPopupOpening.Stretch -> {
                val pace = if (expanded) {
                    if (quick) GlassQuick.STRETCH_OPEN else 1f
                } else {
                    (GlassGooey.CLOSE_SPEED / GlassGooey.OPEN_SPEED) * if (quick) GlassQuick.STRETCH_CLOSE else 1f
                }
                val speed = GlassGooey.OPEN_SPEED * pace
                val damping = if (expanded) GlassGooey.OPEN_DAMPING else 1f
                if (stepSpring(openSpring, target, speed, damping, dt)) moving = true
                if (expanded && !snapped && openSpring.x >= GlassGooey.DETACH_AT) {
                    snapped = true
                    recoilSpring.v += GlassGooey.KICK / GlassGooey.WEIGHT * 12f
                }
                val bridgeTarget = if (expanded && !snapped) 1f else 0f
                val bridgeSpeed = if (bridgeTarget > 0f) 28f else GlassGooey.SNAP_SPEED * pace
                if (stepSpring(bridgeSpring, bridgeTarget, bridgeSpeed, 1f, dt)) moving = true
                if (stepSpring(recoilSpring, 0f, GlassGooey.RECOIL_SPEED, GlassGooey.RECOIL_DAMPING, dt)) moving = true

                openProgress = clamp(openSpring.x, 0f, 1.15f)
                crossProgress = openProgress
                calmProgress = clamp(openSpring.x, 0f, 1f)
                neckProgress = clamp(bridgeSpring.x)
                labelAlpha = 1f
                labelBlurDp = 0f

                if (expanded) {
                    if (openSpring.x >= GlassGooey.ITEMS_AT) {
                        itemsTime += dt * (if (quick) 1.5f else 1f)
                        if (itemsTime < 1.2f) moving = true
                    }
                    contentAlpha = smooth(0.22f, 0.72f, openSpring.x)
                    contentBlurDp = (1f - contentAlpha) * 3.5f
                } else {
                    itemsTime = 0f
                    contentAlpha = max(0f, contentAlpha - dt / 0.08f)
                    if (contentAlpha > 0f) moving = true
                    contentBlurDp = (1f - contentAlpha) * 3.5f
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

                labelAlpha = if (expanded) {
                    1f - smooth(0f, GlassMorph.LABEL_OUT + 0.12f, calmProgress)
                } else {
                    1f - smooth(0.05f, 0.35f, calmProgress)
                }
                labelBlurDp = (1f - labelAlpha) * 2.5f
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
                val spec = SpringSpec(
                    omega = (2f * PI.toFloat()) / max(period, 0.05f),
                    zeta = clamp(1f - bounce, 0.1f, 1f),
                )
                if (stepSpring(openSpring, target, spec, dt)) moving = true

                val p = clamp(openSpring.x, 0f, 1.15f)
                val pc = clamp(p)
                openProgress = if (expanded) 1f - (1f - pc).pow(GlassMenuMotion.LEAD) else pc
                crossProgress = if (expanded) pc.pow(GlassMenuMotion.FOLLOW) else pc
                calmProgress = pc
                neckProgress = 0f

                labelAlpha = if (expanded) {
                    1f - smooth(GlassMenuMotion.LABEL_FROM, GlassMenuMotion.LABEL_TO, pc)
                } else {
                    1f - smooth(0.05f, 0.35f, pc)
                }
                labelBlurDp = (1f - labelAlpha) * GlassMenuMotion.LABEL_BLUR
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

        // Never let long-tail recoil/glow springs keep an already-closed empty glass box mounted!
        if (!expanded) {
            val visuallyClosed = openSpring.x <= 0.025f &&
                calmSpring.x <= 0.025f &&
                contentAlpha <= 0.02f
            if (visuallyClosed || closeElapsed >= 0.42f) {
                finishClose()
                return false
            }
            return true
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

private class PopupPlacementHolder {
    var placeX: Float = 0f
    var placeY: Float = 0f
    var surfaceW: Float = 0f
    var surfaceH: Float = 0f
    var placedAbove: Boolean = false
}

/**
 * Unified Popup host pairing the trigger [anchor] with the frosted glass [surface].
 * Supports all 3 modes (`Stretch`, `Morph`, `Grow`) with exact `SURFACE_CARD` optics and AGSL
 * refraction when hosted inside [GlassPopupOverlayHost] (plus a safe cross-window fallback if
 * used standalone).
 */
@Composable
fun GlassPopupHost(
    state: GlassPopupState,
    modifier: Modifier = Modifier,
    side: GlassPopupSide = GlassPopupSide.Bottom,
    sideOffset: Dp = if (state.opening == GlassPopupOpening.Morph) 0.dp else 12.dp,
    surfaceCornerRadius: Dp = 24.dp,
    surfaceMinWidth: Dp = 176.dp,
    surfaceMaxWidth: Dp = maxOf(surfaceMinWidth, 228.dp),
    surfacePadding: Dp = 6.dp,
    tempo: GlassTempo = LocalGlassTempo.current,
    anchor: @Composable (GlassLayerState) -> Unit,
    surface: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current.density
    val backdrop = LocalGlassBackdrop.current
    val isDark = LocalGlassIsDark.current
    val surfaceBg = LocalGlassSurfaceColor.current
    val overlay = LocalGlassPopupOverlay.current
    val anchorLayerState = rememberGlassLayerState()

    val latestTempo by rememberUpdatedState(tempo)
    val latestSide = rememberUpdatedState(side)
    val latestSideOffset = rememberUpdatedState(sideOffset)
    val latestCornerRadius = rememberUpdatedState(surfaceCornerRadius)
    val latestMinWidth = rememberUpdatedState(surfaceMinWidth)
    val latestMaxWidth = rememberUpdatedState(surfaceMaxWidth)
    val latestPadding = rememberUpdatedState(surfacePadding)
    val latestBackdrop = rememberUpdatedState(backdrop)
    val latestIsDark = rememberUpdatedState(isDark)
    val latestSurfaceBg = rememberUpdatedState(surfaceBg)
    val latestSurface = rememberUpdatedState(surface)

    // Single never-restarting animation loop woken via conflated channel (0% idle CPU).
    LaunchedEffect(state) {
        while (true) {
            if (!state.mounted) {
                state.wakeChannel.receive()
            }
            var lastNanos = 0L
            while (state.mounted) {
                var cont = false
                withFrameNanos { now ->
                    val dt = if (lastNanos == 0L) 1f / 60f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    lastNanos = now
                    cont = state.step(dt, latestTempo)
                }
                if (!cont) break
            }
            if (state.mounted) {
                state.wakeChannel.receive()
            }
        }
    }

    // Same-window overlay registration (preferred path: live backdrop refraction, zero cross-window layers!)
    val overlaySlot = remember(overlay, state) {
        if (overlay != null) {
            GlassPopupOverlaySlot(
                id = overlay.allocateId(),
                state = state,
                render = { overlayOriginInRoot, overlaySizePx ->
                    GlassPopupOverlaySurface(
                        state = state,
                        overlayOriginInRoot = overlayOriginInRoot,
                        overlaySizePx = overlaySizePx,
                        side = latestSide.value,
                        sideOffset = latestSideOffset.value,
                        surfaceCornerRadius = latestCornerRadius.value,
                        surfaceMinWidth = latestMinWidth.value,
                        surfaceMaxWidth = latestMaxWidth.value,
                        surfacePadding = latestPadding.value,
                        backdrop = latestBackdrop.value,
                        isDark = latestIsDark.value,
                        surfaceBg = latestSurfaceBg.value,
                        surface = latestSurface.value,
                    )
                },
            )
        } else {
            null
        }
    }

    if (overlay != null && overlaySlot != null) {
        DisposableEffect(overlay, overlaySlot, state.mounted) {
            if (state.mounted) {
                overlay.add(overlaySlot)
            }
            onDispose {
                overlay.remove(overlaySlot.id)
            }
        }
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                if (!coords.isAttached) return@onGloballyPositioned
                val pos = coords.positionInRoot()
                if (pos != state.anchorOriginPx) state.anchorOriginPx = pos
                if (coords.size != state.anchorSizePx) state.anchorSizePx = coords.size
            },
    ) {
        // Trigger anchor — draw-phase alpha, blur, and stretch sag (zero recomposition churn!)
        Box(
            modifier = Modifier.graphicsLayer {
                alpha = clamp(state.labelAlpha)
                if (state.opening == GlassPopupOpening.Stretch) {
                    translationY = state.neckProgress * GlassGooey.TRIGGER_SAG * density
                }
                val b = state.labelBlurDp
                renderEffect = if (b > 0.35f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val px = b * density
                    RenderEffect.createBlurEffect(px, px, Shader.TileMode.CLAMP).asComposeRenderEffect()
                } else {
                    null
                }
            },
        ) {
            anchor(anchorLayerState)
        }

        // Safe standalone fallback when caller hasn't wrapped root in GlassPopupOverlayHost:
        // Isolates the separate Popup window (no cross-window backdrop.layer replay!).
        if (overlay == null && state.mounted) {
            val gapPx = (sideOffset.value * density).roundToInt()
            val fallbackOffset = when (state.opening) {
                GlassPopupOpening.Morph -> IntOffset(0, 0)
                else -> when (side) {
                    GlassPopupSide.Bottom -> IntOffset(0, state.anchorSizePx.height + gapPx)
                    GlassPopupSide.Top -> IntOffset(0, -gapPx)
                    GlassPopupSide.Start -> IntOffset(-gapPx, 0)
                    GlassPopupSide.End -> IntOffset(state.anchorSizePx.width + gapPx, 0)
                }
            }
            Popup(
                alignment = Alignment.TopCenter,
                offset = fallbackOffset,
                onDismissRequest = { state.close() },
                properties = PopupProperties(focusable = true, clippingEnabled = false),
            ) {
                CompositionLocalProvider(
                    LocalGlassBackdrop provides null,
                    LocalGlassCohesion provides null,
                ) {
                    val placement = remember { PopupPlacementHolder() }
                    GlassPopupSurfaceBox(
                        state = state,
                        placement = placement,
                        side = side,
                        surfaceCornerRadius = surfaceCornerRadius,
                        surfaceMinWidth = surfaceMinWidth,
                        surfaceMaxWidth = surfaceMaxWidth,
                        surfacePadding = surfacePadding,
                        backdrop = null,
                        isDark = isDark,
                        surfaceBg = surfaceBg,
                        popupOriginInRootProvider = { Offset.Zero },
                        anchorCenterInOverlayX = 0f,
                        anchorCenterInOverlayY = 0f,
                        useExactPlacementPivot = false,
                        surface = surface,
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassPopupOverlaySurface(
    state: GlassPopupState,
    overlayOriginInRoot: Offset,
    overlaySizePx: IntSize,
    side: GlassPopupSide,
    sideOffset: Dp,
    surfaceCornerRadius: Dp,
    surfaceMinWidth: Dp,
    surfaceMaxWidth: Dp,
    surfacePadding: Dp,
    backdrop: GlassBackdropState?,
    isDark: Boolean,
    surfaceBg: Color,
    surface: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current.density
    val placement = remember(state) { PopupPlacementHolder() }

    val anchorLeft = state.anchorOriginPx.x - overlayOriginInRoot.x
    val anchorTop = state.anchorOriginPx.y - overlayOriginInRoot.y
    val anchorW = state.anchorSizePx.width.toFloat()
    val anchorH = state.anchorSizePx.height.toFloat()
    val anchorRight = anchorLeft + anchorW
    val anchorBottom = anchorTop + anchorH
    val anchorCenterX = anchorLeft + anchorW / 2f
    val anchorCenterY = anchorTop + anchorH / 2f

    Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            GlassPopupSurfaceBox(
                state = state,
                placement = placement,
                side = side,
                surfaceCornerRadius = surfaceCornerRadius,
                surfaceMinWidth = surfaceMinWidth,
                surfaceMaxWidth = surfaceMaxWidth,
                surfacePadding = surfacePadding,
                backdrop = backdrop,
                isDark = isDark,
                surfaceBg = surfaceBg,
                popupOriginInRootProvider = {
                    Offset(overlayOriginInRoot.x + placement.placeX, overlayOriginInRoot.y + placement.placeY)
                },
                anchorCenterInOverlayX = anchorCenterX,
                anchorCenterInOverlayY = anchorCenterY,
                useExactPlacementPivot = true,
                surface = surface,
            )
        },
    ) { measurables, constraints ->
        val measurable = measurables.first()
        val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
        val sw = placeable.width.toFloat()
        val sh = placeable.height.toFloat()
        val ow = if (overlaySizePx.width > 0) overlaySizePx.width.toFloat() else constraints.maxWidth.toFloat()
        val oh = if (overlaySizePx.height > 0) overlaySizePx.height.toFloat() else constraints.maxHeight.toFloat()

        val marginX = 12f * density
        val marginTop = 16f * density
        val marginBottom = 20f * density
        val gapPx = sideOffset.value * density

        val rawX = when {
            state.matchWidth -> anchorLeft
            state.opening != GlassPopupOpening.Morph && side == GlassPopupSide.Start -> anchorLeft - gapPx - sw
            state.opening != GlassPopupOpening.Morph && side == GlassPopupSide.End -> anchorRight + gapPx
            else -> anchorCenterX - sw / 2f
        }
        val maxX = max(marginX, ow - sw - marginX)
        val placeX = rawX.coerceIn(marginX, maxX)

        val maxY = max(marginTop, oh - sh - marginBottom)
        var placedAbove = false
        val rawY = if (state.opening == GlassPopupOpening.Morph) {
            if (state.from == GlassPopupFrom.Bottom) {
                val upY = anchorBottom - sh
                if (upY < marginTop) anchorCenterY - sh / 2f else upY
            } else {
                anchorTop
            }
        } else {
            when (side) {
                GlassPopupSide.Bottom -> {
                    val belowY = anchorBottom + gapPx
                    val aboveY = anchorTop - gapPx - sh
                    if (belowY + sh > oh - marginBottom && aboveY >= marginTop) {
                        placedAbove = true
                        aboveY
                    } else {
                        belowY
                    }
                }
                GlassPopupSide.Top -> {
                    val aboveY = anchorTop - gapPx - sh
                    val belowY = anchorBottom + gapPx
                    if (aboveY < marginTop && belowY + sh <= oh - marginBottom) {
                        placedAbove = false
                        belowY
                    } else {
                        placedAbove = true
                        aboveY
                    }
                }
                GlassPopupSide.Start, GlassPopupSide.End -> anchorCenterY - sh / 2f
            }
        }
        val placeY = rawY.coerceIn(marginTop, maxY)

        placement.placeX = placeX
        placement.placeY = placeY
        placement.surfaceW = sw
        placement.surfaceH = sh
        placement.placedAbove = placedAbove

        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.placeRelative(placeX.roundToInt(), placeY.roundToInt())
        }
    }
}

@Composable
private fun GlassPopupSurfaceBox(
    state: GlassPopupState,
    placement: PopupPlacementHolder,
    side: GlassPopupSide,
    surfaceCornerRadius: Dp,
    surfaceMinWidth: Dp,
    surfaceMaxWidth: Dp,
    surfacePadding: Dp,
    backdrop: GlassBackdropState?,
    isDark: Boolean,
    surfaceBg: Color,
    popupOriginInRootProvider: () -> Offset,
    anchorCenterInOverlayX: Float,
    anchorCenterInOverlayY: Float,
    useExactPlacementPivot: Boolean,
    surface: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current.density
    val config = LocalConfiguration.current
    // Allocated in the same GraphicsContext/Window as this popup surface (safe for both overlay and fallback Popup!)
    val lensLayer = rememberGraphicsLayer()
    val lensCache = remember(lensLayer) { GlassLensCache() }
    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) runCatching { GlassEngineShader.acquire() }.getOrNull() else null
    }
    val anchorWDp = max(state.anchorSizePx.width / density, 40f)
    val anchorHDp = max(state.anchorSizePx.height / density, 40f)
    val surfaceShape = remember(surfaceCornerRadius) { RoundedCornerShape(surfaceCornerRadius) }
    val toneText = if (isDark) Color.White else Color(0xFF171717)

    Box(
        modifier = Modifier
            .then(
                if (state.matchWidth) {
                    Modifier.width(anchorWDp.dp)
                } else {
                    Modifier.widthIn(min = surfaceMinWidth, max = surfaceMaxWidth)
                },
            )
            // Catch taps on popup background padding so they don't fall through to the dismiss scrim.
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {}
            .graphicsLayer {
                val pOpen = state.openProgress
                val pCross = state.crossProgress
                val pCalm = state.calmProgress
                val swPx = if (placement.surfaceW > 1f) placement.surfaceW else size.width
                val shPx = if (placement.surfaceH > 1f) placement.surfaceH else size.height
                val swDp = max(swPx / density, anchorWDp)
                val shDp = max(shPx / density, anchorHDp)

                val sX = when (state.opening) {
                    GlassPopupOpening.Stretch -> lerp(0.88f, 1f, clamp(pOpen))
                    GlassPopupOpening.Morph -> lerp(clamp(anchorWDp / swDp, 0.35f, 1f), 1f, clamp(pCross, 0f, 1.08f))
                    GlassPopupOpening.Grow -> lerp(clamp(anchorWDp / swDp, 0.40f, 1f), 1f, clamp(pCross, 0f, 1.08f))
                }
                val sY = when (state.opening) {
                    GlassPopupOpening.Stretch -> lerp(0.32f, 1f, clamp(pOpen))
                    GlassPopupOpening.Morph -> lerp(clamp(anchorHDp / shDp, 0.25f, 1f), 1f, clamp(pOpen, 0f, 1.08f))
                    GlassPopupOpening.Grow -> lerp(clamp(anchorHDp / shDp, 0.25f, 1f), 1f, clamp(pOpen, 0f, 1.08f))
                }

                // Fade surface smoothly to zero on close — eliminates any blank squashed white box!
                val surfaceAlpha = smooth(0f, 0.16f, clamp(pOpen))
                val dropDir = if (state.from == GlassPopupFrom.Bottom) 1f else -1f
                val dropOffY = if (state.opening == GlassPopupOpening.Morph) {
                    state.dropSpring.x * GlassMorph.DROP * 0.35f * dropDir * density
                } else {
                    0f
                }
                val stretchDir = if (placement.placedAbove) 1f else -1f
                val stretchOffY = if (state.opening == GlassPopupOpening.Stretch) {
                    (1f - clamp(pOpen)) * 16f * stretchDir * density + state.recoilSpring.x * density
                } else {
                    0f
                }

                val pivotX = if (useExactPlacementPivot && swPx > 1f) {
                    clamp((anchorCenterInOverlayX - placement.placeX) / swPx, 0.1f, 0.9f)
                } else {
                    0.5f
                }
                val pivotY = when {
                    useExactPlacementPivot && state.opening == GlassPopupOpening.Morph && shPx > 1f ->
                        clamp((anchorCenterInOverlayY - placement.placeY) / shPx, 0.1f, 0.9f)
                    useExactPlacementPivot && (side == GlassPopupSide.Start || side == GlassPopupSide.End) && shPx > 1f ->
                        clamp((anchorCenterInOverlayY - placement.placeY) / shPx, 0.15f, 0.85f)
                    placement.placedAbove || side == GlassPopupSide.Top -> 1f
                    else -> 0f
                }

                val shadowAlpha = clamp(pCalm) * (if (isDark) 0.34f else 0.14f)
                alpha = surfaceAlpha
                translationY = dropOffY + stretchOffY
                scaleX = max(sX, 0.05f)
                scaleY = max(sY, 0.05f)
                transformOrigin = TransformOrigin(pivotX, pivotY)
                shadowElevation = (18f * clamp(pCalm) * surfaceAlpha) * density
                shape = surfaceShape
                ambientShadowColor = Color.Black.copy(alpha = shadowAlpha)
                spotShadowColor = Color.Black.copy(alpha = shadowAlpha)
                clip = false
            }
            .drawBehind {
                @Suppress("UNUSED_VARIABLE")
                val tick = state.frameTick
                val surfaceAlpha = smooth(0f, 0.16f, clamp(state.openProgress))
                if (surfaceAlpha <= 0.01f) return@drawBehind

                val w = size.width / density
                val h = size.height / density
                if (w < 4f || h < 4f) return@drawBehind

                val pCalm = state.calmProgress
                val radiusNow = when (state.opening) {
                    GlassPopupOpening.Morph -> lerp(anchorHDp / 2f, surfaceCornerRadius.value, smooth(GlassMorph.CORNERS_FROM, 1f, pCalm))
                    GlassPopupOpening.Grow -> lerp(anchorHDp * GlassMenuMotion.ROUND, surfaceCornerRadius.value, smooth(GlassMenuMotion.ROUND_FROM, GlassMenuMotion.ROUND_UNTIL, pCalm))
                    GlassPopupOpening.Stretch -> surfaceCornerRadius.value
                }

                val padX = 24f
                val padTop = 24f
                val padBottom = 28f
                val unit = max(h, 48f) / GlassConstants.DESIGN_HEIGHT
                val tintRgb = if (isDark) Rgb.Black else Rgb.White

                val glowAmt = state.glowSpring.x * 1.4f
                val glowSpec = if (glowAmt > 0.01f) {
                    GlassGlowSpec(
                        x = 0f,
                        y = if (placement.placedAbove) h * 0.35f else -h * 0.35f,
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
                    blob = null,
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

                val isPopupAnimating = !state.expanded ||
                    state.openProgress < 0.995f ||
                    state.calmProgress < 0.995f ||
                    glowSpec != null

                drawGlassLens(
                    spec = spec,
                    padLeftPx = padX * density,
                    padTopPx = padTop * density,
                    lensLayer = lensLayer,
                    shader = shader,
                    backdrop = backdrop,
                    hostOriginInRoot = popupOriginInRootProvider(),
                    cache = lensCache,
                    forceRedraw = isPopupAnimating,
                )
            }
            .clip(surfaceShape)
            .padding(surfacePadding),
    ) {
        CompositionLocalProvider(LocalContentColor provides toneText) {
            Column(
                modifier = Modifier.graphicsLayer {
                    alpha = clamp(state.contentAlpha)
                    val b = state.contentBlurDp
                    renderEffect = if (b > 0.35f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val px = b * density
                        RenderEffect.createBlurEffect(px, px, Shader.TileMode.CLAMP).asComposeRenderEffect()
                    } else {
                        null
                    }
                },
                content = surface,
            )
        }
    }
}

/** Staggered arrival modifier for items inside Stretch popups (`--glass-i` in `glass-popup.tsx`). */
@Composable
fun Modifier.glassPopupItemReveal(state: GlassPopupState, index: Int): Modifier {
    if (state.opening != GlassPopupOpening.Stretch) return this
    return this.graphicsLayer {
        val p = clamp((state.itemsTime - index * GlassGooey.ITEMS_GAP) / GlassGooey.ITEMS_FADE)
        val a = if (state.expanded) max(p, state.contentAlpha * 0.4f) else state.contentAlpha
        alpha = clamp(a)
        translationY = (1f - clamp(p)) * 6.dp.toPx()
    }
}
