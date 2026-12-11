package com.onemorethink.liquidglass.components

import androidx.compose.ui.unit.Density
import android.graphics.RenderEffect
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.engine.GlassEngineShader
import com.onemorethink.liquidglass.engine.GlassGlow
import com.onemorethink.liquidglass.engine.GlassGlowSpec
import com.onemorethink.liquidglass.engine.GlassHapticKind
import com.onemorethink.liquidglass.engine.GlassLensSpec
import com.onemorethink.liquidglass.engine.GlassSprings
import com.onemorethink.liquidglass.engine.LocalGlassBackdrop
import com.onemorethink.liquidglass.engine.LocalGlassIsDark
import com.onemorethink.liquidglass.engine.LocalGlassSurfaceColor
import com.onemorethink.liquidglass.engine.Rgb
import com.onemorethink.liquidglass.engine.Spring
import com.onemorethink.liquidglass.engine.SpringSpec
import com.onemorethink.liquidglass.engine.clamp
import com.onemorethink.liquidglass.engine.lerp
import com.onemorethink.liquidglass.engine.mixRgb
import com.onemorethink.liquidglass.engine.rememberGlassHaptics
import com.onemorethink.liquidglass.engine.smooth
import com.onemorethink.liquidglass.engine.stepSpring
import com.onemorethink.liquidglass.engine.toRgb
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import com.onemorethink.liquidglass.engine.recordLayerSafe

enum class GlassSlideState {
    Idle,
    Pending,
    Success,
}

enum class GlassSlideSize(
    val trackHeightDp: Dp,
    val thumbSizeDp: Dp,
    val fontSize: TextUnit,
    val iconSizeDp: Dp,
) {
    Sm(40.dp, 32.dp, 13.sp, 16.dp),
    Md(48.dp, 40.dp, 14.sp, 18.dp),
    Lg(56.dp, 48.dp, 15.sp, 20.dp),
    Xl(96.dp, 88.dp, 20.sp, 32.dp),
}

// Exact constants ported 1:1 from `glass-slide-to-confirm.tsx`
private object SlideSpec {
    const val OPTION_UNITS = 80f
    const val OPTICS = (OPTION_UNITS * 1.35f) / 120f // 0.9f
    const val SWELL = 0.12f
    const val STRETCH_W = 0.2f
    const val STRETCH_H = 0.12f
    const val NECK_SLOPE = 0.2f
    const val NECK_PINCH = 0.74f
    const val BULGE = 0.043f
    const val BULGE_REACH = 1.35f
    const val BULGE_SPEED = 0.8f
    const val FILL_BULGE = 0.8f
    const val FILL_SHOWN = 6f
    const val RUBBER_TRACK = 0.78f
    const val OVERFLOW = 16f
    const val WALL_GIVE = 0.75f
    const val SQUASH_RATE = 1.15f
    const val SQUASH = 0.2f
    const val SQUASH_TALL = 0.6f
    const val HINT_EVERY_MS = 4200L
    const val SPIN_AT = 0.6f
    const val REFORM = 0.75f
    const val REOPEN = 0.09f
    const val DRAWN = 0.99f
    const val POP = 0.12f
    const val POP_KICK_X = 29f
    const val POP_KICK_Y = 18.7f

    val TAIL = SpringSpec(17f, 0.8f)
    val MEMBRANE = SpringSpec(24f, 0.32f)
    val DRAW = SpringSpec(13.4f, 1f)
    val HOME = SpringSpec(22f, 0.75f)
    val SPIN = SpringSpec(18f, 1f)
    val DISSOLVE = SpringSpec(40f, 1f)
    val MORPH = SpringSpec(20f, 1f)
}

/**
 * Verb: **Drag** — Full 1:1 port of `glass-slide-to-confirm.tsx`:
 * - Gaussian elastic membrane track bulge (`BULGE = 0.043`, `MEMBRANE = {24, 0.32}`) hugging the held glass thumb
 * - Trailing gooey fill with pinching cubic-bezier neck (`TAIL`, `NECK_SLOPE`, `NECK_PINCH`)
 * - Crystal-clear magnifying/refracting AGSL thumb glass while held/moving (`SWELL = 0.12`, velocity drop stretch, shimmer band refracted through glass)
 * - Left start wall give (`WALL_GIVE = 0.75`), end rubber stretch (`RUBBER_TRACK = 0.78`), and return wall squash (`SQUASH = 0.2`)
 * - Complete confirm lifecycle: `commit → glide to travel → arrived → DRAW collapse → SPIN_AT(0.6) spinner → DRAWN(0.99) success popX/popY + halo + dissolve + chevron-to-check morph → optional REFORM/REOPEN/HOME auto-reset`
 * - Zero-overhead fast path at rest (skips 95-uniform AGSL re-record during idle shimmer frames!)
 */
@Composable
fun GlassSlideToConfirm(
    label: String,
    onConfirm: suspend () -> Unit,
    modifier: Modifier = Modifier,
    pendingLabel: String = "Sending",
    successLabel: String = "Sent",
    threshold: Float = 0.9f,
    resetAfterMs: Long = 0L,
    hint: Boolean = true,
    shimmer: Boolean = true,
    size: GlassSlideSize = GlassSlideSize.Md,
    fillColor: Color = Color(0xFF3291FF),
    fillInkColor: Color = Color.White,
    fill: Boolean = true,
    mirror: Boolean = false,
    disabled: Boolean = false,
    icon: (@Composable (Color) -> Unit)? = null,
    onProgress: ((progress: Float, originInRoot: Offset) -> Unit)? = null,
    onConfirmedVisual: ((originInRoot: Offset) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val isDark = LocalGlassIsDark.current
    val backdrop = LocalGlassBackdrop.current
    val surfaceColor = backdrop?.surfaceColor ?: LocalGlassSurfaceColor.current
    val textMeasurer = rememberTextMeasurer()

    val haptics = rememberGlassHaptics()
    val lensLayer = rememberGraphicsLayer()
    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) runCatching { GlassEngineShader.acquire() }.getOrNull() else null
    }

    val trackHDp = size.trackHeightDp.value
    val thumbDp = size.thumbSizeDp.value
    val padDp = (trackHDp - thumbDp) / 2f // 4dp

    var slideState by remember { mutableStateOf(GlassSlideState.Idle) }
    var lastStatusText by remember { mutableStateOf("") }
    val widthHolder = remember { object { var trackWDp = 300f } }
    val originHolder = remember { object { var offset = Offset.Zero } }
    val currentOnConfirm by rememberUpdatedState(onConfirm)
    val currentOnProgress by rememberUpdatedState(onProgress)
    val currentOnConfirmedVisual by rememberUpdatedState(onConfirmedVisual)
    val currentThreshold by rememberUpdatedState(threshold)
    val currentDisabled by rememberUpdatedState(disabled)

    // Full internal state machine matching `glass-slide-to-confirm.tsx`
    val sim = remember {
        object {
            var locked = false
            var arrived = false
            var reopening = false
            var homing = false
            var greeted = false
            var nudged = false
            var dragging = false
            var dragGoalDp = 0f

            val x = Spring(0f, 0f)
            val tail = Spring(0f, 0f)
            val swell = Spring(0f, 0f)
            val press = Spring(0f, 0f)
            val collapse = Spring(0f, 0f)
            val spin = Spring(0f, 0f)
            val dissolve = Spring(0f, 0f)
            val morph = Spring(0f, 0f)
            val popX = Spring(0f, 0f)
            val popY = Spring(0f, 0f)
            val glow = Spring(0f, 0f)
            val glowSpread = Spring(0f, 0f)
            var glowHold = 0f

            // Cached render outputs updated each tick
            var shown = 0f
            var stretchX = 1f
            var stretchY = 1f
            var squash = 0f
            var shimmerPhase = 0f
        }
    }

    val wakeChannel = remember { Channel<Unit>(Channel.CONFLATED) }
    var frameTick by remember { mutableLongStateOf(0L) }
    fun wake() {
        wakeChannel.trySend(Unit)
    }

    val currentShimmer by rememberUpdatedState(shimmer)
    val currentSlideState by rememberUpdatedState(slideState)

    val statusTextNow = when (slideState) {
        GlassSlideState.Pending -> pendingLabel
        GlassSlideState.Success -> successLabel
        GlassSlideState.Idle -> ""
    }
    if (statusTextNow.isNotEmpty()) lastStatusText = statusTextNow

    fun endCenterInRoot(): Offset {
        val wDp = widthHolder.trackWDp
        return Offset(
            originHolder.offset.x + (wDp - trackHDp / 2f) * density,
            originHolder.offset.y + (trackHDp / 2f) * density,
        )
    }

    fun startConfirmWork() {
        slideState = GlassSlideState.Pending
        wake()
        scope.launch {
            try {
                currentOnConfirm()
                slideState = GlassSlideState.Success
                wake()
            } catch (_: Throwable) {
                slideState = GlassSlideState.Idle
                sim.arrived = false
                sim.reopening = true
                sim.dragging = false
                wake()
            }
        }
    }

    fun commit() {
        sim.locked = true
        sim.dragging = false
        sim.nudged = true
        wake()
    }

    // Periodic idle nudge (`HINT_EVERY = 4200ms`, `x.v = 8 * d`)
    LaunchedEffect(hint, disabled, slideState) {
        if (!hint || disabled || slideState != GlassSlideState.Idle) return@LaunchedEffect
        while (!sim.nudged && slideState == GlassSlideState.Idle && !currentDisabled) {
            delay(SlideSpec.HINT_EVERY_MS)
            if (!sim.nudged && !sim.dragging && !sim.locked && slideState == GlassSlideState.Idle) {
                sim.x.v = 8f * thumbDp
                wake()
            }
        }
    }

    // Auto-reset reopen sequence (`REFORM = 0.75`, `REOPEN = 0.09`, `HOME`)
    LaunchedEffect(slideState, resetAfterMs) {
        if (slideState == GlassSlideState.Success && resetAfterMs > 0L) {
            delay(resetAfterMs)
            slideState = GlassSlideState.Idle
            sim.arrived = false
            sim.reopening = true
            sim.dragging = false
            wake()
        }
    }

    LaunchedEffect(shimmer, slideState, disabled) {
        wake()
    }

    // Single never-restarting physics & shimmer loop — silky dragging + 0% CPU when idle!
    LaunchedEffect(Unit) {
        while (true) {
            val needShimmerNow = currentShimmer && currentSlideState == GlassSlideState.Idle && !currentDisabled && sim.collapse.x < 0.35f
            if (!needShimmerNow && !sim.dragging && !sim.locked && !sim.reopening && !sim.homing) {
                wakeChannel.receive()
            }
            var lastNanos = 0L
            while (true) {
                var keepRunning = false
                withFrameNanos { now ->
                    val dt = if (lastNanos == 0L) 1f / 60f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    lastNanos = now

                    val sh = currentShimmer
                    val st = currentSlideState
                    val dis = currentDisabled
                    val travelDp = max(widthHolder.trackWDp - trackHDp, 1f)

                    if (sh && st == GlassSlideState.Idle && !dis) {
                        sim.shimmerPhase = (sim.shimmerPhase + dt / 2f) % 1f
                    }

                    val goal = when {
                        sim.dragging -> {
                            if (sim.dragGoalDp < 0f) {
                                (padDp * sim.dragGoalDp) / (thumbDp / 2f - sim.dragGoalDp)
                            } else {
                                min(sim.dragGoalDp, travelDp)
                            }
                        }
                        sim.locked -> travelDp
                        else -> 0f
                    }

                    if (sim.dragging) sim.homing = false
                    val xSpec = when {
                        sim.dragging -> GlassSprings.Drag
                        sim.homing -> SlideSpec.HOME
                        else -> GlassSprings.Slide
                    }
                    val mX = stepSpring(sim.x, goal, xSpec, dt)
                    if (!mX) sim.homing = false

                    // Lens stays crystal clear while held OR until within 6% of thumb width from goal
                    val openGlass = (sim.dragging || abs(sim.x.x - goal) > thumbDp * 0.06f) && !sim.reopening && !sim.homing
                    val mPress = stepSpring(sim.press, if (openGlass) 1f else 0f, GlassSprings.Press, dt)
                    val mTail = stepSpring(sim.tail, sim.x.x, SlideSpec.TAIL, dt)
                    val mSwell = stepSpring(sim.swell, if (sim.dragging) 1f else 0f, SlideSpec.MEMBRANE, dt)

                    // Arrival at end triggers `onConfirm` and track collapse!
                    if (sim.locked && !sim.arrived && !sim.reopening && abs(sim.x.x - travelDp) <= thumbDp * 0.06f) {
                        sim.arrived = true
                        sim.nudged = true
                        startConfirmWork()
                    }

                    val mCollapse = stepSpring(sim.collapse, if (sim.arrived) 1f else 0f, SlideSpec.DRAW, dt)

                    // Track finished reopening -> release thumb to fly home!
                    var freed = false
                    if (sim.reopening && sim.collapse.x <= SlideSpec.REOPEN) {
                        sim.reopening = false
                        sim.locked = false
                        sim.homing = true
                        freed = true
                    }

                    // Success shows ONLY once track has drawn in around thumb (`collapse.x > DRAWN`)
                    val confirmed = st == GlassSlideState.Success && !sim.dragging && sim.collapse.x > SlideSpec.DRAWN
                    if (confirmed && !sim.greeted) {
                        sim.popX.v += SlideSpec.POP_KICK_X
                        sim.popY.v += SlideSpec.POP_KICK_Y
                        sim.glowSpread.snap(0f)
                        sim.glowHold = GlassGlow.brief(GlassGlow.Default).hold
                        currentOnConfirmedVisual?.invoke(endCenterInRoot())
                    }
                    sim.greeted = confirmed

                    val spinGoal = if (st == GlassSlideState.Pending && sim.collapse.x > SlideSpec.SPIN_AT) 1f else 0f
                    val dissolveGoal = if (confirmed || (st != GlassSlideState.Success && sim.dissolve.x > 0.5f && sim.collapse.x > SlideSpec.REFORM)) 1f else 0f
                    val morphGoal = if (confirmed) 1f else 0f

                    val mSpin = stepSpring(sim.spin, spinGoal, if (spinGoal > 0.5f) SlideSpec.SPIN else SlideSpec.DISSOLVE, dt)
                    val mDissolve = stepSpring(sim.dissolve, dissolveGoal, SlideSpec.DISSOLVE, dt)
                    val mMorph = stepSpring(sim.morph, morphGoal, SlideSpec.MORPH, dt)
                    val mPopX = stepSpring(sim.popX, 0f, GlassSprings.HoverX, dt)
                    val mPopY = stepSpring(sim.popY, 0f, GlassSprings.HoverY, dt)

                    val brief = GlassGlow.brief(GlassGlow.Default)
                    val gHold = sim.glowHold > 0f
                    sim.glowHold = max(0f, sim.glowHold - dt)
                    val mGlow = stepSpring(
                        sim.glow,
                        if (gHold) 1f else 0f,
                        SpringSpec(if (gHold) brief.riseSpeed else brief.fadeSpeed, 1f),
                        dt,
                    )
                    val mSpread = stepSpring(
                        sim.glowSpread,
                        if (gHold || sim.glow.x > 0.004f) 1f else 0f,
                        SpringSpec(brief.spreadSpeed, 1f),
                        dt,
                    )

                    // Exact wall squash & speed drop-stretch calculations (`write()` in `glass-slide-to-confirm.tsx`)
                    val r = thumbDp / 2f
                    val push = if (sim.dragging) 0f else max(0f, -sim.x.x)
                    val squash = min(SlideSpec.SQUASH, (SlideSpec.SQUASH_RATE * push) / thumbDp)
                    val at = max(sim.x.x, -(padDp + r * squash))
                    val speed = clamp(abs(sim.x.v) / max(22f * thumbDp, 1f))
                    sim.squash = squash
                    sim.shown = at
                    sim.stretchX = (1f + SlideSpec.STRETCH_W * speed) * (1f - squash) * (1f + SlideSpec.POP * sim.popX.x)
                    sim.stretchY = (1f - SlideSpec.STRETCH_H * speed) * (1f + SlideSpec.SQUASH_TALL * squash) * (1f + SlideSpec.POP * sim.popY.x)

                    // Report pull progress for Landing page `pullPage` lean!
                    val progress = clamp(sim.x.x / travelDp)
                    if (currentOnProgress != null && !sim.arrived && (sim.dragging || mX)) {
                        currentOnProgress?.invoke(progress, endCenterInRoot())
                    }

                    frameTick++

                    val physicsActive = sim.dragging || mX || mPress || mTail || mSwell || mCollapse ||
                        mSpin || mDissolve || mMorph || mPopX || mPopY || mGlow || gHold ||
                        (mSpread && sim.glow.x > 0.004f) || freed || st == GlassSlideState.Pending ||
                        sim.reopening || sim.homing
                    val shimmerActive = sh && st == GlassSlideState.Idle && !dis && sim.collapse.x < 0.35f
                    keepRunning = physicsActive || shimmerActive
                }
                if (!keepRunning) break
            }
        }
    }

    val labelStyle = remember(size, isDark) {
        TextStyle(
            fontSize = size.fontSize,
            fontWeight = FontWeight.Medium,
            color = if (isDark) Color(0xFF737373) else Color(0xFFA3A3A3),
        )
    }
    val brightLabelStyle = remember(size, isDark) {
        labelStyle.copy(color = if (isDark) Color.White else Color(0xFF111111))
    }
    val fillLabelStyle = remember(size, fillInkColor) {
        labelStyle.copy(color = fillInkColor)
    }
    val labelLayout = remember(label, labelStyle) { textMeasurer.measure(label, labelStyle) }
    val brightLayout = remember(label, brightLabelStyle) { textMeasurer.measure(label, brightLabelStyle) }
    val fillLayout = remember(label, fillLabelStyle) { textMeasurer.measure(label, fillLabelStyle) }
    val statusLayout = remember(lastStatusText, brightLabelStyle) {
        if (lastStatusText.isEmpty()) null else textMeasurer.measure(lastStatusText, brightLabelStyle)
    }

    val trackBgColor = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)

    // Read tick so thumb overlay transform & icon color stay 100% frame-locked!
    @Suppress("UNUSED_VARIABLE")
    val uiTick = frameTick
    val travelForOverlay = max(widthHolder.trackWDp - trackHDp, 1f)
    val pcNow = clamp(sim.press.x)
    val travelingNow = (sim.dragging || pcNow > 0.35f) && sim.dissolve.x < 0.5f
    val iconColor = when {
        sim.dissolve.x > 0.5f -> fillInkColor
        travelingNow && fill -> fillInkColor
        travelingNow && isDark -> Color.White
        else -> Color(0xFF171717)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(size.trackHeightDp)
            .alpha(if (disabled) 0.4f else 1f)
            .onSizeChanged { widthHolder.trackWDp = max(it.width / density, thumbDp + 16f) }
            .onGloballyPositioned { if (it.isAttached) originHolder.offset = it.positionInRoot() }
            .pointerInput(disabled, haptics) {
                if (disabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (sim.locked || slideState != GlassSlideState.Idle || currentDisabled) return@awaitEachGesture

                    val downXDp = down.position.x / density
                    val thumbLeft = padDp + sim.x.x
                    // Only grab on or slightly around the thumb
                    if (downXDp < thumbLeft - 14f || downXDp > thumbLeft + thumbDp + 14f) return@awaitEachGesture

                    sim.nudged = true
                    sim.dragging = true
                    val startOffset = sim.x.x
                    sim.dragGoalDp = startOffset
                    var crossedThreshold = false
                    val samples = ArrayDeque<Pair<Long, Float>>()
                    samples.addLast(System.currentTimeMillis() to downXDp)
                    down.consume()
                    wake()

                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id }
                        val travelDp = max(widthHolder.trackWDp - trackHDp, 1f)
                        if (ch == null || !ch.pressed) {
                            val nowMs = System.currentTimeMillis()
                            val way = clamp(sim.dragGoalDp, 0f, travelDp) / travelDp
                            val oldest = samples.firstOrNull { nowMs - it.first <= 80L } ?: samples.firstOrNull()
                            val newest = samples.lastOrNull()
                            val dtMs = if (oldest != null && newest != null) newest.first - oldest.first else 0L
                            val vel = if (dtMs in 5L..160L && oldest != null && newest != null) {
                                (newest.second - oldest.second) / dtMs.toFloat()
                            } else {
                                0f
                            }
                            sim.dragging = false
                            if (way >= currentThreshold || (way >= 0.5f && vel >= 0.6f)) {
                                haptics.fire(GlassHapticKind.Confirm)
                                commit()
                            } else {
                                wake()
                            }
                            break
                        }
                        ch.consume()
                        val curXDp = ch.position.x / density
                        val nextGoal = startOffset + (curXDp - downXDp)
                        sim.dragGoalDp = nextGoal
                        val wayNow = clamp(nextGoal, 0f, travelDp) / travelDp
                        if (!crossedThreshold && wayNow >= currentThreshold) {
                            crossedThreshold = true
                            haptics.fire(GlassHapticKind.Threshold)
                        } else if (crossedThreshold && wayNow < currentThreshold - 0.08f) {
                            crossedThreshold = false
                        }
                        val nowMs = System.currentTimeMillis()
                        samples.addLast(nowMs to curXDp)
                        while (samples.size > 8 && nowMs - samples.first().first > 100L) samples.removeFirst()

                        if (nextGoal >= travelDp) {
                            haptics.fire(GlassHapticKind.Confirm)
                            commit()
                            break
                        }
                        wake()
                    }
                }
            }
            .drawBehind {
                @Suppress("UNUSED_VARIABLE")
                val tick = frameTick
                val wDp = this.size.width / density
                val hDp = this.size.height / density
                val travelDp = max(wDp - hDp, 1f)
                val pFrac = clamp(sim.x.x / travelDp)
                val c = clamp(sim.collapse.x)
                val off = c * travelDp
                val rDp = thumbDp / 2f
                val at = sim.shown
                val back = min(0f, at + rDp * sim.squash)
                val tailAt = max(0f, sim.tail.x - off - back)
                val headAt = max(0f, at - off - back)
                val gap = headAt - tailAt
                val speed = clamp(abs(sim.x.v) / max(22f * thumbDp, 1f))
                val lead = min(SlideSpec.OVERFLOW, SlideSpec.WALL_GIVE * min(padDp, max(0f, -at)))
                val stretch = min(SlideSpec.OVERFLOW, SlideSpec.RUBBER_TRACK * max(0f, at - travelDp))
                val amp = max(0f, sim.swell.x) * SlideSpec.BULGE * hDp * (1f + SlideSpec.BULGE_SPEED * speed)
                val reach = (SlideSpec.BULGE_REACH * thumbDp) / 2f
                val uDissolve = clamp(sim.dissolve.x)
                val pc = clamp(sim.press.x)
                val frost = 1f - pc

                val labelShiftDp = 12f * pFrac
                val labelAlpha = (1f - 0.7f * pFrac) * (1f - smooth(0f, 1f / 3f, c))

                // Reusable track + membrane + gooey fill + shimmering label painter!
                fun DrawScope.drawTrackScene(oxPx: Float, oyPx: Float) {
                    val bedLeftDp = off - lead
                    val bedWidthDp = max(hDp, wDp - off + lead + stretch)
                    val trackAlpha = 1f - uDissolve

                    // 1. Track bed with exact Gaussian elastic membrane bulge around the held thumb!
                    if (trackAlpha > 0.01f) {
                        val centreInTrack = padDp + at + rDp - off + lead
                        val bedPath = buildMembranePillPath(
                            leftPx = oxPx + bedLeftDp * density,
                            topPx = oyPx,
                            widthPx = bedWidthDp * density,
                            heightPx = hDp * density,
                            bulgeAmpPx = amp * density,
                            bulgeCenterPx = centreInTrack * density,
                            bulgeReachPx = max(reach * density, 1f),
                        )
                        drawPath(bedPath, color = trackBgColor.copy(alpha = trackBgColor.alpha * trackAlpha))
                    }

                    // 2. Dim label + 2-second sweeping light shimmer band
                    if (labelAlpha > 0.01f) {
                        val labelRegionLeft = oxPx + hDp * density
                        val labelRegionW = max(1f, (wDp - hDp) * density)
                        val lx = labelRegionLeft + (labelRegionW - labelLayout.size.width) / 2f + labelShiftDp * density
                        val ly = oyPx + (hDp * density - labelLayout.size.height) / 2f
                        drawText(labelLayout, topLeft = Offset(lx, ly), alpha = labelAlpha)

                        if (shimmer && slideState == GlassSlideState.Idle && !disabled) {
                            val halfBand = max(24f, 2f * label.length) * density
                            val sweepX = lerp(lx - halfBand, lx + labelLayout.size.width + halfBand, sim.shimmerPhase)
                            val bandBrush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    if (isDark) Color.White else Color(0xFF0B0B0C),
                                    Color.Transparent,
                                ),
                                startX = sweepX - halfBand,
                                endX = sweepX + halfBand,
                            )
                            drawText(
                                textLayoutResult = brightLayout,
                                brush = bandBrush,
                                topLeft = Offset(lx, ly),
                                alpha = labelAlpha,
                            )
                        }
                    }

                    // 3. Trailing gooey fill with pinching cubic-bezier neck (`NECK_SLOPE`, `NECK_PINCH`, `FILL_BULGE`)
                    if (fill) {
                        val outDist = max(tailAt, headAt) - 0.5f
                        val showFill = lerp(pc, 1f, clamp(outDist / SlideSpec.FILL_SHOWN)) * (1f - smooth(0.8f, 1f, c))
                        if (showFill > 0.01f) {
                            val fillStartX = oxPx + (padDp + off + back) * density
                            val fillTopY = oyPx + padDp * density
                            val fillPath = buildGooeyFillPath(
                                leftPx = fillStartX,
                                topPx = fillTopY,
                                thumbDiamPx = thumbDp * density,
                                tailAtPx = tailAt * density,
                                headAtPx = headAt * density,
                                gapPx = gap * density,
                                liftPx = amp * SlideSpec.FILL_BULGE * density,
                                reachPx = max(reach * density, 1f),
                            )
                            drawPath(fillPath, color = fillColor.copy(alpha = showFill))

                            if (labelAlpha > 0.01f) {
                                val lx = oxPx + hDp * density + ((wDp - hDp) * density - fillLayout.size.width) / 2f + labelShiftDp * density
                                val ly = oyPx + (hDp * density - fillLayout.size.height) / 2f
                                clipPath(fillPath) {
                                    drawText(fillLayout, topLeft = Offset(lx, ly), alpha = showFill * labelAlpha)
                                }
                            }
                        }
                    }
                }

                // Draw track scene onto screen
                drawTrackScene(0f, 0f)

                // Status text (`Opening` / `Sending` / `Sent`) traveling smoothly beside retreating track edge
                val stAlpha = smooth(0.5f, 1f, c)
                if (statusLayout != null && stAlpha > 0.01f) {
                    val bedLeftPx = (off - lead) * density
                    drawText(
                        textLayoutResult = statusLayout,
                        topLeft = Offset(
                            bedLeftPx - statusLayout.size.width - 12f * density,
                            (hDp * density - statusLayout.size.height) / 2f,
                        ),
                        alpha = stAlpha,
                    )
                }

                // Compute thumb geometry & decide fast-path vs full AGSL lens
                val pPress = clamp(sim.press.x, -0.12f, 1.15f)
                val hx = (thumbDp / 2f) * (1f + SlideSpec.SWELL * pPress) * sim.stretchX
                val hy = (thumbDp / 2f) * (1f + SlideSpec.SWELL * pPress) * sim.stretchY
                val thumbCxDp = padDp + at + thumbDp / 2f
                val thumbCyDp = hDp / 2f
                val discRgb = mixRgb(Rgb.White, fillColor.toRgb(), uDissolve)

                val needsAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    shader != null &&
                    !lensLayer.isReleased &&
                    (sim.dragging || pc > 0.015f || sim.glow.x > 0.004f || sim.popX.x > 0.005f || uDissolve > 0.005f || abs(sim.x.v) > 0.5f)

                if (needsAgsl && shader != null && !lensLayer.isReleased) {
                    val spill = if (slideState != GlassSlideState.Idle || sim.glow.x > 0.004f) 72f else 0f
                    val padX = (thumbDp * 0.75f + 12f).roundToInt() + SlideSpec.OVERFLOW + spill
                    val padTop = (thumbDp * 0.3f + 6f).roundToInt() + spill
                    val padBottom = (thumbDp * 1.1f + 8f).roundToInt() + spill
                    val unit = thumbDp / SlideSpec.OPTION_UNITS

                    val glowSpec = if (sim.glow.x > 0.004f) {
                        val b = GlassGlow.brief(GlassGlow.Default)
                        val far = clamp(sim.glowSpread.x)
                        GlassGlowSpec(
                            x = 0f,
                            y = 0f,
                            r = thumbDp * (b.reach + b.spread * far),
                            amount = max(0f, sim.glow.x) * b.amount,
                            haloAmount = b.halo,
                        )
                    } else {
                        null
                    }

                    val spec = GlassLensSpec(
                        canvasWidthDp = wDp + 2f * padX,
                        canvasHeightDp = hDp + padTop + padBottom,
                        unitDp = unit,
                        cxDp = padX + thumbCxDp,
                        cyDp = padTop + thumbCyDp,
                        hxDp = hx,
                        hyDp = hy,
                        radiusDp = 999f,
                        bevel = lerp(SlideSpec.OPTION_UNITS * 0.42f, 62f * SlideSpec.OPTICS, pc),
                        shadow = 0.12f * lerp(0.55f, 1f, pc),
                        shadowSoftness = 34f * SlideSpec.OPTICS * lerp(0.6f, 1f, pc),
                        shadowOffset = 22f * SlideSpec.OPTICS * lerp(0.5f, 1f, pc),
                        strength = 1f,
                        color = discRgb,
                        surface = surfaceColor.toRgb(),
                        edgeClear = 0f,
                        textured = true,
                        refract = lerp(6f, 37f, pc) * SlideSpec.OPTICS * lerp(0.06f, 1f, pc),
                        magnify = 0.12f * pc,
                        dispersion = 0.12f * pc,
                        blurCenter = lerp(0.35f, 4f, frost),
                        blurEdge = lerp(2.2f, 4f, frost),
                        frost = frost,
                        mirrorHeightDp = if (mirror) thumbDp else 0f,
                        glow = glowSpec,
                    )

                    val devW = max(2, (spec.canvasWidthDp * density).roundToInt())
                    val devH = max(2, (spec.canvasHeightDp * density).roundToInt())
                    val padXPx = padX * density
                    val padTopPx = padTop * density

                    GlassEngineShader.bindUniforms(shader, spec, density)
                    lensLayer.renderEffect = RenderEffect
                        .createRuntimeShaderEffect(shader, "uBack")
                        .asComposeRenderEffect()
                    val ok = recordLayerSafe(lensLayer, devW, devH) {
                        drawRect(color = surfaceColor)
                        if (mirror && backdrop != null && backdrop.hasContent && !backdrop.layer.isReleased && backdrop.layer !== lensLayer) {
                            val relX = originHolder.offset.x - backdrop.originInRoot.x - padXPx
                            val relY = originHolder.offset.y - backdrop.originInRoot.y - padTopPx
                            translate(left = -relX, top = -relY) {
                                drawLayer(backdrop.layer)
                            }
                        }
                        drawTrackScene(padXPx, padTopPx)
                    }
                    if (ok) {
                        translate(left = -padXPx, top = -padTopPx) {
                            drawLayer(lensLayer)
                        }
                    } else {
                        drawTrackScene(0f, 0f)
                    }
                } else {
                    // Ultra-fast idle resting frosted white glass disc (0 GPU shader cost during shimmer!)
                    val cxPx = thumbCxDp * density
                    val cyPx = thumbCyDp * density
                    val rxPx = hx * density
                    val ryPx = hy * density
                    // Soft ambient + tight contact shadows matching `shadow-[0_1px_2px_rgb(0_0_0/0.14),0_3px_8px_rgb(0_0_0/0.12)]`
                    drawOval(
                        color = Color.Black.copy(alpha = if (isDark) 0.24f else 0.08f),
                        topLeft = Offset(cxPx - rxPx * 1.03f, cyPx - ryPx * 0.94f + 4f * density),
                        size = androidx.compose.ui.geometry.Size(rxPx * 2.06f, ryPx * 2.04f),
                    )
                    drawOval(
                        color = Color.Black.copy(alpha = if (isDark) 0.22f else 0.10f),
                        topLeft = Offset(cxPx - rxPx, cyPx - ryPx + 1.5f * density),
                        size = androidx.compose.ui.geometry.Size(rxPx * 2f, ryPx * 2f),
                    )
                    drawOval(
                        color = discRgb.toColor(1f),
                        topLeft = Offset(cxPx - rxPx, cyPx - ryPx),
                        size = androidx.compose.ui.geometry.Size(rxPx * 2f, ryPx * 2f),
                    )
                    // Subtle bevel sheen
                    drawOval(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.65f), Color.Transparent, Color.Black.copy(alpha = 0.04f)),
                            startY = cyPx - ryPx,
                            endY = cyPx + ryPx,
                        ),
                        topLeft = Offset(cxPx - rxPx, cyPx - ryPx),
                        size = androidx.compose.ui.geometry.Size(rxPx * 2f, ryPx * 2f),
                    )
                }
            },
    ) {
        // Thumb glyph / spinner / chevron-to-check morph overlay
        val cxPx = (padDp + sim.shown) * density
        Box(
            modifier = Modifier
                .size(size.thumbSizeDp)
                .align(Alignment.CenterStart)
                .graphicsLayer {
                    translationX = cxPx
                    scaleX = sim.stretchX
                    scaleY = sim.stretchY
                },
            contentAlignment = Alignment.Center,
        ) {
            val spinA = clamp(sim.spin.x)
            if (spinA > 0.02f) {
                Box(modifier = Modifier.alpha(spinA)) {
                    GlassSpinner(color = iconColor, size = size.iconSizeDp)
                }
            }
            val markA = 1f - spinA
            if (markA > 0.02f) {
                val m = clamp(sim.morph.x)
                if (icon != null && m < 0.5f) {
                    Box(
                        modifier = Modifier
                            .size(size.iconSizeDp)
                            .alpha(markA * (1f - clamp(m * 2f))),
                        contentAlignment = Alignment.Center,
                    ) {
                        icon(iconColor)
                    }
                } else {
                    // Exact 3-point chevron [9.5,5.5 -> 16,12 -> 9.5,18.5] morphing into check [4.5,12.75 -> 10.5,18.75 -> 19.5,5.25]
                    Canvas(
                        modifier = Modifier
                            .size(size.iconSizeDp)
                            .alpha(markA),
                    ) {
                        val sx = this.size.width / 24f
                        val sy = this.size.height / 24f
                        val p0x = lerp(9.5f, 4.5f, m) * sx
                        val p0y = lerp(5.5f, 12.75f, m) * sy
                        val p1x = lerp(16f, 10.5f, m) * sx
                        val p1y = lerp(12f, 18.75f, m) * sy
                        val p2x = lerp(9.5f, 19.5f, m) * sx
                        val p2y = lerp(18.5f, 5.25f, m) * sy
                        val path = Path().apply {
                            moveTo(p0x, p0y)
                            lineTo(p1x, p1y)
                            lineTo(p2x, p2y)
                        }
                        drawPath(
                            path = path,
                            color = iconColor,
                            style = Stroke(width = 2.25.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Exact 1:1 pill outline whose top and bottom straight edges swell outward in a Gaussian bell
 * around the held glass thumb (`bed.style.clipPath` in `glass-slide-to-confirm.tsx` lines 537-555).
 */
private fun buildMembranePillPath(
    leftPx: Float,
    topPx: Float,
    widthPx: Float,
    heightPx: Float,
    bulgeAmpPx: Float,
    bulgeCenterPx: Float,
    bulgeReachPx: Float,
): Path {
    val r = heightPx / 2f
    val path = Path()
    if (bulgeAmpPx <= 0.1f || widthPx - heightPx <= 2f) {
        path.addRoundRect(
            androidx.compose.ui.geometry.RoundRect(
                left = leftPx,
                top = topPx,
                right = leftPx + widthPx,
                bottom = topPx + heightPx,
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
            ),
        )
        return path
    }
    fun rise(xLocal: Float): Float {
        val d = (xLocal - bulgeCenterPx) / bulgeReachPx
        return bulgeAmpPx * exp(-(d * d))
    }
    val span = widthPx - heightPx
    val steps = max(8, (span / 8f).roundToInt().coerceAtMost(40))
    val rStart = rise(r)
    val rEnd = rise(widthPx - r)

    path.moveTo(leftPx + r, topPx - rStart)
    for (i in 1..steps) {
        val xL = r + span * (i.toFloat() / steps)
        path.lineTo(leftPx + xL, topPx - rise(xL))
    }
    // Right semicircle cap stretched slightly by rEnd
    path.arcTo(
        rect = Rect(
            left = leftPx + widthPx - 2f * r,
            top = topPx - rEnd,
            right = leftPx + widthPx,
            bottom = topPx + heightPx + rEnd,
        ),
        startAngleDegrees = -90f,
        sweepAngleDegrees = 180f,
        forceMoveTo = false,
    )
    for (i in steps - 1 downTo 0) {
        val xL = r + span * (i.toFloat() / steps)
        path.lineTo(leftPx + xL, topPx + heightPx + rise(xL))
    }
    // Left semicircle cap
    path.arcTo(
        rect = Rect(
            left = leftPx,
            top = topPx - rStart,
            right = leftPx + 2f * r,
            bottom = topPx + heightPx + rStart,
        ),
        startAngleDegrees = 90f,
        sweepAngleDegrees = 180f,
        forceMoveTo = false,
    )
    path.close()
    return path
}

/**
 * Exact 1:1 trailing fill path with pinching cubic-bezier gooey bridge between tail pill and thumb
 * (`fill.style.clipPath` in `glass-slide-to-confirm.tsx` lines 489-519).
 */
private fun buildGooeyFillPath(
    leftPx: Float,
    topPx: Float,
    thumbDiamPx: Float,
    tailAtPx: Float,
    headAtPx: Float,
    gapPx: Float,
    liftPx: Float,
    reachPx: Float,
): Path {
    val r = thumbDiamPx / 2f
    val a = tailAtPx + r
    val b = headAtPx + r
    val path = Path()
    if (gapPx <= 0.5f && liftPx <= 0.1f) {
        val w = max(thumbDiamPx, max(tailAtPx, headAtPx) + thumbDiamPx)
        path.addRoundRect(
            androidx.compose.ui.geometry.RoundRect(
                left = leftPx,
                top = topPx,
                right = leftPx + w,
                bottom = topPx + thumbDiamPx,
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
            ),
        )
        return path
    }
    fun rise(xLocal: Float): Float {
        if (liftPx <= 0.05f) return 0f
        val d = (xLocal - b) / reachPx
        return liftPx * exp(-(d * d))
    }
    val steps = max(2, ((a - r) / 8f).roundToInt().coerceIn(2, 32))
    val first = rise(r)
    val endX = if (gapPx > 0.5f) b else a
    val last = rise(endX)

    path.moveTo(leftPx + r, topPx - first)
    if (a > r + 0.5f) {
        for (i in 1..steps) {
            val xL = r + (a - r) * (i.toFloat() / steps)
            path.lineTo(leftPx + xL, topPx - rise(xL))
        }
    }
    if (gapPx > 0.5f) {
        val waist = min(SlideSpec.NECK_SLOPE * gapPx, SlideSpec.NECK_PINCH * r)
        val mid = leftPx + a + gapPx / 2f
        val topNeck = topPx + waist
        path.cubicTo(mid, topNeck, mid, topNeck, leftPx + b, topPx - rise(b))
    }
    // Right semicircle around thumb head
    path.arcTo(
        rect = Rect(
            left = leftPx + endX - r,
            top = topPx - last,
            right = leftPx + endX + r,
            bottom = topPx + thumbDiamPx + last,
        ),
        startAngleDegrees = -90f,
        sweepAngleDegrees = 180f,
        forceMoveTo = false,
    )
    if (gapPx > 0.5f) {
        val waist = min(SlideSpec.NECK_SLOPE * gapPx, SlideSpec.NECK_PINCH * r)
        val mid = leftPx + a + gapPx / 2f
        val lowNeck = topPx + thumbDiamPx - waist
        path.cubicTo(mid, lowNeck, mid, lowNeck, leftPx + a, topPx + thumbDiamPx + rise(a))
    }
    if (a > r + 0.5f) {
        for (i in steps - 1 downTo 0) {
            val xL = r + (a - r) * (i.toFloat() / steps)
            path.lineTo(leftPx + xL, topPx + thumbDiamPx + rise(xL))
        }
    }
    path.arcTo(
        rect = Rect(
            left = leftPx,
            top = topPx - first,
            right = leftPx + thumbDiamPx,
            bottom = topPx + thumbDiamPx + first,
        ),
        startAngleDegrees = 90f,
        sweepAngleDegrees = 180f,
        forceMoveTo = false,
    )
    path.close()
    return path
}
