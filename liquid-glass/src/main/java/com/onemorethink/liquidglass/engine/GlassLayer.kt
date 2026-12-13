package com.onemorethink.liquidglass.engine

import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.channels.Channel
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sqrt

/** Descriptor for one budding droplet child (`BUD` in `engine.ts`). */
data class GlassBudTarget(
    val xDp: Float,
    val yDp: Float,
    val radiusDp: Float,
)

/** Per-frame runtime state of one budding droplet (`--glass-drop-x/size/out`). */
data class GlassBudFrame(
    val offsetXDp: Float = 0f,
    val scale: Float = 0f,
    val outProgress: Float = 0f,
)

/**
 * Full physics & optical controller for [GlassLayerBox], matching `glass-layer.tsx` + `engine.ts`:
 * - Out-of-phase hover wobble springs (`hoverX`, `hoverY`) & press scale (`press`).
 * - Pointer pull (`PULL`): rubber-band drag translation + directional stretch / thinning + gel bounce.
 * - Single gooey droplet (`Apart`/`Merged`) + multi-droplet budding chain (`BUD`).
 * - `pulse` + `pulseHold` + content `--glass-bend`.
 * - Press flash (`GLOW`) + pointer press light (`LIGHT`).
 * - Neighbor button liquid fusion (`COHESION`).
 */
@Stable
class GlassLayerState {
    internal val pressSpring = Spring(0f, 0f)
    internal val scaleSpring = Spring(1f, 0f)
    internal val growXSpring = Spring(0f, 0f)
    internal val growYSpring = Spring(0f, 0f)
    internal val dropSpring = Spring(0f, 0f)
    internal val budSprings = Array(4) { Spring(0f, 0f) }

    // Pull springs (`PULL` in `engine.ts`)
    internal val pullXSpring = Spring(0f, 0f)
    internal val pullYSpring = Spring(0f, 0f)

    // Press GLOW flash (`flashes` in `engine.ts`)
    internal val glowSpring = Spring(0f, 0f)
    internal val glowSpreadSpring = Spring(0f, 0f)
    internal var glowX = 0f
    internal var glowY = 0f
    internal var glowHold = 0f
    internal var glowLevel = 0f
    internal var glowChoice = false
    internal var glowBrief = false
    internal var glowHalo = false

    // Pointer inner LIGHT (`lights` in `engine.ts`)
    internal val lightSpring = Spring(0f, 0f)
    internal var lightX = 0f
    internal var lightY = 0f

    // Pulse / nod / touch-tap swell timers
    internal var pulseTimer = 0f
    internal var tapSwellTimer = 0f
    internal var pressDownNanos = 0L
    internal var nodTimer = 0f
    internal var nodDue = false
    internal var bendAmount = 0f
    internal var budWaitTimer = 0f
    internal var closingAmount = 0f

    // Pointer interaction
    var isPressed by mutableStateOf(false)
        internal set
    var isHovered by mutableStateOf(false)
        internal set
    internal var pullActive = false
    internal var pullStartX = 0f
    internal var pullStartY = 0f
    internal var pullNowX = 0f
    internal var pullNowY = 0f

    // Outputs applied to host content
    var hostScaleX by mutableFloatStateOf(1f)
        internal set
    var hostScaleY by mutableFloatStateOf(1f)
        internal set
    var hostTranslateX by mutableFloatStateOf(0f)
        internal set
    var hostTranslateY by mutableFloatStateOf(0f)
        internal set
    var pullStretchX by mutableFloatStateOf(1f)
        internal set
    var pullStretchY by mutableFloatStateOf(1f)
        internal set
    var contentBendX by mutableFloatStateOf(1f)
        internal set
    var contentBendY by mutableFloatStateOf(1f)
        internal set

    var budFrames by mutableStateOf<List<GlassBudFrame>>(emptyList())
        internal set

    var frameCounter by mutableLongStateOf(0L)
        internal set
    internal val wakeChannel = Channel<Unit>(Channel.CONFLATED)

    internal var isAnimating: Boolean = false

    internal fun wake() {
        isAnimating = true
        wakeChannel.trySend(Unit)
    }

    /** Triggers one glass pulse (e.g., ActionButton success). */
    fun triggerPulse(holdSeconds: Float = GlassConstants.PULSE_SECONDS) {
        growXSpring.v += GlassConstants.PULSE_KICK_X * 0.85f
        growYSpring.v += GlassConstants.PULSE_KICK_Y * 0.85f
        pulseTimer = max(0f, holdSeconds)
        triggerGlow(0f, 0f, choice = false, brief = false, halo = false)
        wake()
    }

    /** Triggers a gentle hover nod (droplet split/merge). */
    fun triggerNod() {
        nodTimer = GlassConstants.PULSE_SECONDS
        wake()
    }

    /** Fires the press GLOW light (matching `engine.light(view)`). */
    fun triggerGlow(
        localXDp: Float = 0f,
        localYDp: Float = 0f,
        choice: Boolean = false,
        brief: Boolean = false,
        halo: Boolean = false,
    ) {
        if (glowSpring.x < 0.08f) glowSpreadSpring.snap(0f)
        glowX = localXDp
        glowY = localYDp
        glowChoice = choice
        glowBrief = brief
        glowHalo = halo
        val tune = GlassGlow.blend(0f, brief)
        glowLevel = min(max(glowSpring.x, 0f) + if (choice) tune.select else 1f, tune.stack)
        glowHold = tune.hold
        wake()
    }

    /** Surface choice light (matching `lightGlass(host)`). */
    fun lightChoice(localXDp: Float = 0f, localYDp: Float = 0f, brief: Boolean = false) {
        triggerGlow(localXDp, localYDp, choice = true, brief = brief, halo = false)
    }

    fun onDown(localXDp: Float, localYDp: Float, swell: Boolean, pull: Boolean, isButton: Boolean) {
        isPressed = true
        pressDownNanos = System.nanoTime()
        tapSwellTimer = 0f
        lightX = localXDp
        lightY = localYDp
        if (swell) {
            // Immediate tactile touch impulse so buttons visibly swell with liquid elasticity
            scaleSpring.v += 1.6f
            growXSpring.v += 8.5f
            growYSpring.v += 5.5f
        }
        if (isButton) {
            triggerGlow(localXDp, localYDp, choice = false, brief = false, halo = false)
        }
        if (swell && pull && GlassPull.on) {
            pullActive = true
            pullStartX = localXDp
            pullStartY = localYDp
            pullNowX = localXDp
            pullNowY = localYDp
        }
        wake()
    }

    fun onMove(localXDp: Float, localYDp: Float) {
        if (pullActive) {
            pullNowX = localXDp
            pullNowY = localYDp
            wake()
        }
    }

    fun onUp(swell: Boolean = true) {
        val heldSec = if (pressDownNanos > 0L) (System.nanoTime() - pressDownNanos) / 1_000_000_000f else 0.2f
        isPressed = false
        pullActive = false
        if (swell) {
            // On quick taps (<130ms), hold the swell briefly so the button visibly swells and bounces back like liquid gel!
            if (heldSec < 0.13f) {
                tapSwellTimer = max(tapSwellTimer, 0.085f)
            }
            // Out-of-phase liquid jelly rebound kick on release
            scaleSpring.v -= 1.35f
            growXSpring.v += 10.5f
            growYSpring.v += 6.8f
        }
        wake()
    }

    /** Cancels an active press when a parent scrollable container (LazyColumn/Pager) takes over the gesture. */
    fun onCancel() {
        if (!isPressed && !pullActive && tapSwellTimer <= 0f) return
        isPressed = false
        pullActive = false
        tapSwellTimer = 0f
        wake()
    }
}

@Composable
fun rememberGlassLayerState(): GlassLayerState = remember { GlassLayerState() }

/**
 * Core liquid glass container (`GlassLayer` in `glass-layer.tsx`).
 * Wraps any button, pill, card, input, or surface with live GPU AGSL refraction,
 * environmental rim mirroring, spring swell/pull, gooey droplets, press glow, and cohesion.
 */
@Composable
fun GlassLayerBox(
    modifier: Modifier = Modifier,
    material: GlassMaterial = GlassMaterial.Clear,
    tintedColor: Color = Color(0xFF0A6CFF),
    tintedBorderColor: Color? = null,
    tint: Float = 0.6f,
    blur: Float = 0f,
    droplet: GlassDroplet = GlassDroplet.None,
    budTargets: List<GlassBudTarget> = emptyList(),
    budPullDp: Float = 0f,
    budRiseDp: Float = 0f,
    budSideDp: Float = 0f,
    cornerRadius: Dp? = null,
    cornersDp: FloatArray? = null,
    swell: Boolean = true,
    pull: Boolean = true,
    isButton: Boolean = swell,
    cohesionEnabled: Boolean = isButton,
    live: Boolean = false,
    restHeightDp: Float? = null,
    optics: GlassOptics = GlassOptics.Default,
    disabled: Boolean = false,
    enabled: Boolean = true,
    mirrorEnabled: Boolean = true,
    state: GlassLayerState = rememberGlassLayerState(),
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current.density
    val config = LocalConfiguration.current
    val viewportWDp = config.screenWidthDp.toFloat().coerceAtLeast(320f)
    val viewportHDp = config.screenHeightDp.toFloat().coerceAtLeast(560f)

    val backdrop = LocalGlassBackdrop.current
    val cohesion = if (cohesionEnabled) LocalGlassCohesion.current else null
    val surfaceColor = backdrop?.surfaceColor ?: LocalGlassSurfaceColor.current
    val isDark = backdrop?.isDark ?: LocalGlassIsDark.current

    val isStaticSurface = !swell && !pull && !isButton && !live && !cohesionEnabled &&
        droplet == GlassDroplet.None && budTargets.isEmpty()
    val preferFastShader = isStaticSurface &&
        material == GlassMaterial.Clear &&
        optics.bendMode == GlassBendMode.Bezel &&
        optics.shadow <= 0.001f &&
        !mirrorEnabled &&
        blur <= 0.001f
    val haptics = if (isStaticSurface) null else rememberGlassHaptics()
    val reducedMotion = LocalGlassReducedMotion.current
    val lensLayer = rememberGraphicsLayer()
    val lensCache = remember(lensLayer) { GlassLensCache() }
    val shader = remember(preferFastShader) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                if (preferFastShader) GlassEngineShader.acquireFast() else GlassEngineShader.acquire()
            }.getOrNull()
        } else {
            null
        }
    }
    val cohesionId = remember(cohesion, cohesionEnabled) {
        if (cohesionEnabled) cohesion?.allocateId() ?: 0 else 0
    }

    var sizePx by remember { mutableStateOf(IntSize.Zero) }
    val originHolder = remember {
        object {
            var offset: Offset = Offset.Zero
            var notified: Offset = Offset.Unspecified
        }
    }
    var originTick by remember { mutableLongStateOf(0L) }
    var lastDroplet by remember { mutableStateOf(droplet) }

    if (!isStaticSurface) {
    // Trigger nod when droplet transitions between Apart and Merged
    LaunchedEffect(droplet) {
        if (droplet != lastDroplet) {
            if (droplet == GlassDroplet.Apart) {
                state.budWaitTimer = GlassBud.WAIT
            }
            if (swell && !disabled && enabled) {
                if (droplet == GlassDroplet.Merged && state.dropSpring.x >= GlassConstants.NOD_AT) {
                    state.nodDue = true
                } else {
                    state.triggerNod()
                }
            }
            lastDroplet = droplet
            state.wake()
        }
    }

    // Initialize drop spring on first mount
    LaunchedEffect(Unit) {
        val initOut = if (droplet == GlassDroplet.Apart) 1f else 0f
        state.dropSpring.snap(initOut)
        for (i in 0 until 4) state.budSprings[i].snap(initOut)
    }

    // Unregister from Cohesion when disposed
    DisposableEffect(cohesion, cohesionId) {
        onDispose {
            if (cohesion != null && cohesionId != 0) cohesion.remove(cohesionId)
        }
    }

    // Continuous physics ticker — single never-restarting loop woken via conflated Channel (0% idle CPU!)
    val wantsApart = droplet == GlassDroplet.Apart
    val releaseScaleSpring = remember { SpringSpec(omega = 24f, zeta = 0.50f) }

    val curWantsApart by rememberUpdatedState(wantsApart)
    val curBudTargets by rememberUpdatedState(budTargets)
    val curSwell by rememberUpdatedState(swell)
    val curPull by rememberUpdatedState(pull)
    val curIsButton by rememberUpdatedState(isButton)
    val curDisabled by rememberUpdatedState(disabled)
    val curEnabled by rememberUpdatedState(enabled)
    val curLive by rememberUpdatedState(live)

    LaunchedEffect(live, wantsApart, budTargets.size) {
        if (live || wantsApart || state.dropSpring.x > 0.001f) {
            state.wake()
        }
    }

    LaunchedEffect(state) {
        while (true) {
            if (!curLive) {
                state.wakeChannel.receive()
            }
            var lastNanos = 0L
            while (true) {
                var keepRunning = false
                withFrameNanos { now ->
                    val dt = if (lastNanos == 0L) 1f / 60f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    lastNanos = now

                    val wDp = max(sizePx.width / density, 1f)
                    val hDp = max(sizePx.height / density, 1f)
                    val maxScale = 1f + (2f * GlassConstants.MAX_GROW_PX) / max(wDp, 1f)
                    val sw = curSwell
                    val pl = curPull
                    val btn = curIsButton
                    val dis = curDisabled
                    val en = curEnabled
                    val lv = curLive
                    val apart = curWantsApart
                    val buds = curBudTargets
                    val hasBudsNow = buds.isNotEmpty()

                    val pulsing = state.pulseTimer > 0f
                    val tapSwelling = state.tapSwellTimer > 0f
                    val nodding = state.nodTimer > 0f
                    if (pulsing) state.pulseTimer = max(0f, state.pulseTimer - dt)
                    if (tapSwelling) state.tapSwellTimer = max(0f, state.tapSwellTimer - dt)
                    if (nodding) state.nodTimer = max(0f, state.nodTimer - dt)

                    val activeHover = sw && en && !dis && (state.isHovered || state.isPressed || pulsing || tapSwelling || nodding)
                    val activePress = sw && en && !dis && (state.isPressed || pulsing || tapSwelling)

                    val targetScale = when {
                        activePress -> min(GlassConstants.PRESS_SCALE, maxScale)
                        activeHover -> min(GlassConstants.HOVER_SCALE, maxScale)
                        else -> 1f
                    }

                    val mPress = stepSpring(state.pressSpring, if (activePress) 1f else 0f, GlassSprings.Press, dt)
                    val mScale = stepSpring(state.scaleSpring, targetScale, if (activePress) GlassSprings.Press else releaseScaleSpring, dt)
                    val mGrowX = stepSpring(state.growXSpring, if (activeHover) 1f else 0f, GlassSprings.HoverX, dt)
                    val mGrowY = stepSpring(state.growYSpring, if (activeHover) 1f else 0f, GlassSprings.HoverY, dt)

                    // Droplet / Budding springs
                    val dropTarget = if (apart) 1f else 0f
                    val dropSpec = when {
                        hasBudsNow && apart -> GlassSprings.BudBody
                        hasBudsNow && !apart -> GlassSprings.BudIn
                        apart -> GlassSprings.DropletOut
                        else -> GlassSprings.DropletIn
                    }
                    val mDrop = stepSpring(state.dropSpring, dropTarget, dropSpec, dt)
                    state.closingAmount = if (!apart) clamp(state.closingAmount + dt * 12f) else clamp(state.closingAmount - dt * 12f)

                    if (state.nodDue && state.dropSpring.x < GlassConstants.NOD_AT) {
                        state.nodDue = false
                        state.triggerNod()
                    }

                    var mBuds = false
                    if (hasBudsNow) {
                        if (apart) state.budWaitTimer = max(0f, state.budWaitTimer - dt)
                        val count = min(4, buds.size)
                        val frames = ArrayList<GlassBudFrame>(count)
                        for (i in 0 until count) {
                            val bTarget = if (apart) {
                                val delay = GlassBud.WAIT + if (i == 0) 0f else GlassBud.LEAD + (i - 1) * GlassBud.STAGGER
                                if (GlassBud.WAIT - state.budWaitTimer >= delay - GlassBud.WAIT) 1f else 0f
                            } else {
                                0f
                            }
                            val bSpec = if (apart) GlassSprings.BudOut else GlassSprings.BudIn
                            if (stepSpring(state.budSprings[i], bTarget, bSpec, dt)) mBuds = true
                            val d = min(state.budSprings[i].x, 1f + GlassBud.OVERSHOOT)
                            val sz = lerp(GlassBud.SEED, 1f, smooth(0f, min(1f, GlassBud.GROWN + i * GlassBud.GROWN_STEP), d))
                            val b0x = buds[0].xDp
                            val bx = buds[i].xDp
                            val xNow = lerp(lerp(b0x, bx, GlassBud.FROM), bx, d)
                            frames.add(GlassBudFrame(offsetXDp = xNow - bx, scale = sz, outProgress = clamp(d)))
                        }
                        state.budFrames = frames
                    }

                    // Content bend during pulse (`PULSE_BEND` in `glass-layer.tsx`)
                    if (pulsing) {
                        state.bendAmount = clamp(state.bendAmount + (1f - state.bendAmount) * min(1f, dt * 30f))
                    } else if (state.bendAmount > 0.001f) {
                        state.bendAmount = max(0f, state.bendAmount - state.bendAmount * min(1f, dt * 12f))
                    }
                    if (state.bendAmount > 0.001f) {
                        val bAmt = 0.5f * state.bendAmount
                        state.contentBendX = 1f + (state.growXSpring.x * 0.08f) * bAmt
                        state.contentBendY = 1f + (state.growYSpring.x * 0.08f) * bAmt
                    } else {
                        state.contentBendX = 1f
                        state.contentBendY = 1f
                    }

                    // Rubber-band pointer pull (`stepPull` in `engine.ts` lines 2277-2344)
                    val longer = max(wDp, hDp)
                    val isSmall = longer <= GlassPull.SMALL_UNTIL
                    var tx = 0f
                    var ty = 0f
                    if (state.pullActive && sw && pl && GlassPull.on && en && !dis) {
                        val dx = if (isSmall) {
                            state.pullNowX - state.pullStartX
                        } else {
                            state.pullNowX - clamp(state.pullNowX, -wDp / 2f, wDp / 2f)
                        }
                        val dy = if (isSmall) {
                            state.pullNowY - state.pullStartY
                        } else {
                            state.pullNowY - clamp(state.pullNowY, -hDp / 2f, hDp / 2f)
                        }
                        val lim = if (isSmall) {
                            GlassPull.SMALL_REACH + GlassPull.SMALL_REACH_PER_PX * longer
                        } else {
                            min(GlassPull.REACH_MAX, GlassPull.REACH + GlassPull.REACH_PER_PX * longer)
                        }
                        tx = rubberBand(dx, lim, GlassPull.RESISTANCE)
                        ty = rubberBand(dy, lim, GlassPull.RESISTANCE)
                    }
                    val pullSpec = if (state.pullActive) {
                        SpringSpec(omega = (2f * PI.toFloat()) / (GlassPull.FOLLOW + GlassPull.FOLLOW_PER_PX * longer), zeta = 1f)
                    } else {
                        SpringSpec(omega = (2f * PI.toFloat()) / GlassPull.RELEASE, zeta = 1f - GlassPull.RELEASE_BOUNCE)
                    }
                    val mPullX = stepSpring(state.pullXSpring, tx, pullSpec, dt)
                    val mPullY = stepSpring(state.pullYSpring, ty, pullSpec, dt)
                    val maxStretch = if (isSmall) GlassPull.SMALL_STRETCH_MAX else GlassPull.STRETCH_MAX
                    val kx = min(maxStretch, (GlassPull.STRETCH * abs(state.pullXSpring.x)) / wDp + GlassPull.STRETCH_PER_SPEED * abs(state.pullXSpring.v))
                    val ky = min(maxStretch, (GlassPull.STRETCH * abs(state.pullYSpring.x)) / hDp + GlassPull.STRETCH_PER_SPEED * abs(state.pullYSpring.v))
                    val sx = (1f + kx) / sqrt(1f + ky)
                    val sy = (1f + ky) / sqrt(1f + kx)
                    state.pullStretchX = if (abs(sx - 1f) < 1e-4f) 1f else sx
                    state.pullStretchY = if (abs(sy - 1f) < 1e-4f) 1f else sy
                    state.hostTranslateX = if (abs(state.pullXSpring.x) > 0.01f) state.pullXSpring.x * density else 0f
                    state.hostTranslateY = if (abs(state.pullYSpring.x) > 0.01f) state.pullYSpring.x * density else 0f
                    // Combine press scale with subtle out-of-phase liquid aspect wobble (`growX` vs `growY`)
                    val jellyX = 1f + 0.022f * state.growXSpring.x
                    val jellyY = 1f + 0.022f * state.growYSpring.x
                    state.hostScaleX = state.scaleSpring.x * state.pullStretchX * jellyX
                    state.hostScaleY = state.scaleSpring.x * state.pullStretchY * jellyY

                    // Press GLOW flash (`stepFlash` in `engine.ts`)
                    val smallRatio = if (state.glowChoice) 0f else 1f - smooth(2f, 2.4f, wDp / max(hDp, 1f))
                    val gTune = GlassGlow.blend(smallRatio, state.glowBrief)
                    val gLit = (state.isPressed && btn) || state.glowHold > 0f
                    val gHolding = state.glowHold > 0f
                    state.glowHold = max(0f, state.glowHold - dt)
                    val mGlow = stepSpring(
                        state.glowSpring,
                        if (gLit) state.glowLevel else 0f,
                        SpringSpec(if (gLit) gTune.riseSpeed else gTune.fadeSpeed, 1f),
                        dt,
                    )
                    val mSpread = stepSpring(
                        state.glowSpreadSpring,
                        if (gLit || state.glowSpring.x > 0.004f) 1f else 0f,
                        SpringSpec(gTune.spreadSpeed, 1f),
                        dt,
                    )

                    // Pointer LIGHT (`stepLight` in `engine.ts`)
                    val lTarget = if (GlassLight.on && state.isPressed) GlassLight.PRESS else 0f
                    val lSpec = if (state.isPressed) {
                        SpringSpec((2f * PI.toFloat()) / max(GlassLight.RISE, 0.01f), clamp(1f - GlassLight.RISE_BOUNCE, 0.05f, 1f))
                    } else {
                        SpringSpec((2f * PI.toFloat()) / max(GlassLight.FADE, 0.01f), 1f)
                    }
                    val mLight = stepSpring(state.lightSpring, lTarget, lSpec, dt)

                    state.frameCounter++

                    keepRunning = lv || mPress || mScale || mGrowX || mGrowY || mDrop || mBuds ||
                        mPullX || mPullY || mGlow || (mSpread && state.glowSpring.x > 0.004f) || mLight ||
                        pulsing || tapSwelling || nodding || state.nodDue || gHolding || state.bendAmount > 0.001f ||
                        state.isPressed || state.pullActive
                    state.isAnimating = keepRunning
                }
                if (!keepRunning) break
            }
        }
    }
    } // end if (!isStaticSurface)

    // Resolve tint color and dark/light tone (`glass-layer.tsx` lines 791-811)
    val surfaceRgb = surfaceColor.toRgb()
    val surfLuma = srgbLuma(surfaceRgb)
    val isDarkPage = isDark || surfLuma <= 0.5f
    val resolvedTintColor: Rgb = if (material == GlassMaterial.Clear) {
        val custom = optics.tintColor ?: (if (isDarkPage) optics.dark?.tintColor else null)
        custom?.toRgb() ?: if (isDarkPage) Rgb.Black else Rgb.White
    } else {
        tintedColor.toRgb()
    }
    val darkGlass = material == GlassMaterial.Clear && srgbLuma(resolvedTintColor) <= 0.5f
    val autoTextColor = when {
        material == GlassMaterial.Tinted -> LocalContentColor.current
        darkGlass -> Color.White
        else -> Color(0xFF171717)
    }

    // Resolve border & outline for clear glass
    val effBorderColor: Rgb?
    val effBorderAlpha: Float
    val effOutline: GlassOutlineSpec?
    if (material == GlassMaterial.Clear) {
        val bCol = (if (darkGlass) optics.dark?.borderColor else null) ?: optics.borderColor
        val bAlpha = (if (darkGlass) optics.dark?.borderAlpha else null) ?: optics.borderAlpha
        effBorderColor = if (bCol != null && bAlpha > 0f) bCol.toRgb() else null
        effBorderAlpha = if (effBorderColor != null) clamp(bAlpha * (bCol?.alpha ?: 1f)) else 1f

        val oCol = (if (darkGlass) optics.dark?.outlineColor else null) ?: optics.outlineColor
        val oAlpha = (if (darkGlass) optics.dark?.outlineAlpha else null) ?: optics.outlineAlpha
        effOutline = if (oAlpha > 0f) {
            GlassOutlineSpec(
                color = (oCol ?: Color.Black).toRgb(),
                alpha = clamp(oAlpha * (oCol?.alpha ?: 1f)),
                width = max(0f, optics.outlineWidth),
            )
        } else {
            null
        }
    } else {
        effBorderColor = tintedBorderColor?.toRgb()
        effBorderAlpha = if (tintedBorderColor != null) tintedBorderColor.alpha else 1f
        effOutline = null
    }

    val hasBuds = budTargets.isNotEmpty()

    Box(
        modifier = modifier
            .onSizeChanged { sizePx = it }
            .onGloballyPositioned { coords ->
                if (!coords.isAttached) return@onGloballyPositioned
                val pos = coords.positionInRoot()
                originHolder.offset = pos
                val prev = originHolder.notified
                val step = if (backdrop?.isFrosted == true) 2f else 1f
                if (prev == Offset.Unspecified || abs(pos.x - prev.x) >= step || abs(pos.y - prev.y) >= step) {
                    originHolder.notified = pos
                    originTick++
                }
            }
            .then(
                if (isStaticSurface) {
                    Modifier
                } else {
                    Modifier
                        .graphicsLayer {
                            translationX = state.hostTranslateX
                            translationY = state.hostTranslateY
                            scaleX = state.hostScaleX
                            scaleY = state.hostScaleY
                        }
                        .pointerInput(swell, pull, isButton, enabled, disabled, reducedMotion, haptics) {
                            if (!enabled || disabled || (!swell && !isButton)) return@pointerInput
                            val touchSlopPx = viewConfiguration.touchSlop
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                if (isButton) {
                                    haptics?.fire(GlassHapticKind.Tap)
                                }
                    state.onDown(
                        localXDp = (down.position.x - cx) / density,
                        localYDp = (down.position.y - cy) / density,
                        swell = swell,
                        pull = pull && !reducedMotion,
                        isButton = isButton,
                    )
                    var cancelled = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            if (!cancelled) state.onUp(swell = swell)
                            break
                        }
                        if (!pull && hypot(change.position.x - down.position.x, change.position.y - down.position.y) > touchSlopPx) {
                            cancelled = true
                            state.onCancel()
                            break
                        }
                                state.onMove(
                                    localXDp = (change.position.x - cx) / density,
                                    localYDp = (change.position.y - cy) / density,
                                )
                            }
                        }
                    }
                },
            )
            .drawBehind {
                // Touch reactive states (including draw-only scroll originTick) so draw phase stays synced
                @Suppress("UNUSED_VARIABLE")
                val tick = state.frameCounter + (backdrop?.frameTick ?: 0L) + originTick

                val w = size.width / density
                val h = size.height / density
                if (w < 2f || h < 2f || disabled) return@drawBehind

                val p = clamp(state.pressSpring.x, -0.12f, 1.15f)
                val pc = clamp(state.pressSpring.x)
                val s = max(0.5f, state.scaleSpring.x)
                val maxScale = 1f + (2f * GlassConstants.MAX_GROW_PX) / max(w, 1f)
                val k = lerp(1f, min(GlassConstants.PRESS_SCALE, maxScale), p) / s
                val grow = (h * GlassConstants.HOVER_GROW) / s

                val hasSingleDrop = droplet != GlassDroplet.None && !hasBuds
                val t = if (droplet != GlassDroplet.None) clamp(state.dropSpring.x, 0f, if (hasBuds) 1.2f else 1.06f) else 0f
                val pullDrop = if (hasBuds) budPullDp * t else if (hasSingleDrop) h * (1f + GlassConstants.DROPLET_GAP) * t else 0f
                val rise = budRiseDp * (1f - t)
                val aside = abs(budSideDp) * (1f - t)
                val sideways = sign(budSideDp)

                val sh = max(1f, restHeightDp ?: h)
                val hy = (h / 2f) * k + grow * state.growYSpring.x
                val pxStretch = state.pullStretchX
                val pyStretch = state.pullStretchY
                val dropX = (w / 2f - h / 2f) * k + grow * lerp(state.growXSpring.x - state.growYSpring.x, state.growXSpring.x * 0.5f, smooth(0f, 0.15f, t))

                val isPill = cornerRadius == null && cornersDp == null
                val rawCorner = cornerRadius?.value ?: (min(w, h) / 2f)
                val cornerNull = isPill || rawCorner >= min(w, h) / 2f - 0.5f
                val scaledRadius = if (cornerNull) 999f else rawCorner * (hy / max(h / 2f, 1f))
                val scaledCorners = cornersDp?.let { arr ->
                    val ratio = hy / max(h / 2f, 1f)
                    FloatArray(4) { arr[it] * ratio }
                }

                // Bezel optics (Glisse mode)
                val bevelW = if (optics.bendMode == GlassBendMode.Bezel) {
                    val bd = optics.bendDepth
                    if (bd == null) min(0.3f * min(w, h), 36f) else clamp(bd) * min(w, h) / 2f
                } else {
                    0f
                }
                val bezelSpec = if (bevelW > 0f) {
                    GlassBezelSpec(
                        depth = bevelW,
                        bend = optics.refraction * 0.5f * bevelW,
                        zoom = optics.zoom,
                        split = 0.2f * max(0f, optics.dispersion),
                        shine = optics.rimShine,
                    )
                } else {
                    null
                }
                val outward = if (bezelSpec != null && bezelSpec.bend < 0f) ceil(-bezelSpec.bend) + 2f else 0f

                val castShadow = optics.shadow > 0f
                val softly = (if (swell) 34f else 34f * 0.6f) * max(0.05f, optics.shadowSoftness) * 1.5f
                val below = ((if (swell) 22f else 22f * 0.5f) * max(0f, optics.shadowOffset) * 1.6f + softly) / GlassConstants.DESIGN_HEIGHT
                val beside = if (castShadow && optics.shadowSoftness > 1f) ceil((sh * softly) / GlassConstants.DESIGN_HEIGHT) + 8f else 0f
                val meltPad = if (cohesionEnabled) ceil(GlassCohesion.softness(h) / 4f) + 3f else 0f

                // Extra padding so uBack contains surrounding pixels for live rim mirroring!
                val clear = material == GlassMaterial.Clear
                val effFrost = clamp(if (darkGlass) (optics.dark?.tint ?: tint) else tint)
                val strength = max(clamp(optics.light, 0f, 3f), 1e-4f)
                val mirrorReach = if (clear && mirrorEnabled && strength * max(0f, optics.mirror) * clamp((1f - effFrost) / 0.4f) > 1e-3f) {
                    clamp(sh * GlassMirror.REACH, GlassMirror.REACH_MIN, GlassMirror.REACH_MAX)
                } else {
                    0f
                }
                val mirrorPad = min(mirrorReach * 0.65f, 44f)

                val reachX = max((w / 2f) * k + grow * state.growXSpring.x, if (hasSingleDrop && t > 0.001f) dropX + hy else 0f)
                val padX = if (isStaticSurface && !castShadow && mirrorPad <= 0f) {
                    max(1f, outward)
                } else {
                    max(
                        max(8f, ceil(reachX - w / 2f + 4f)),
                        max(max(meltPad, beside), max(outward, max(mirrorPad, if (budSideDp != 0f) ceil(abs(budSideDp)) + 10f else 0f))),
                    )
                }
                val padTop = if (isStaticSurface && !castShadow && mirrorPad <= 0f) {
                    max(1f, outward)
                } else {
                    max(
                        max(10f, ceil(hy - h / 2f + 4f)),
                        max(max(meltPad, ceil(beside / 3f)), max(outward, max(mirrorPad, if (budRiseDp != 0f) ceil(budRiseDp) + 10f else 0f))),
                    )
                }
                val padBottom = if (isStaticSurface && !castShadow && mirrorPad <= 0f) {
                    max(1f, outward)
                } else {
                    max(
                        if (!castShadow) padTop else ceil(sh * max(0.8f, below + 0.08f) + 4f) + (if (beside > 0f) 8f else 0f),
                        max(outward, mirrorPad),
                    )
                }

                val unit = sh / GlassConstants.DESIGN_HEIGHT
                val baseBevel = lerp(GlassConstants.DESIGN_HEIGHT * 0.42f, 62f, pc)
                val effBevel = (if (cornerNull) baseBevel else min(baseBevel, (scaledRadius / unit) * 1.2f)) * max(0.05f, optics.bevel)
                val effBand = if (cornerNull || droplet != GlassDroplet.None) null else baseBevel * 0.35f * max(0.05f, optics.bendDepth ?: 1f)

                // Single droplet & gooey bridge
                val bridge = h * 0.34f * pyStretch * smooth(0f, 0.15f, t) * (1f - smooth(0.8f, 1f, t))
                val dip = hypot(hy * pyStretch, (pullDrop * k * pxStretch) / 2f) - hy * pyStretch
                val singleDropSpec = if (hasSingleDrop && t > 0.001f) {
                    GlassDropletSpec(
                        x = dropX * pxStretch,
                        y = 0f,
                        r = hy * pyStretch,
                        k = lerp(bridge, min(bridge, 4f * dip), state.closingAmount),
                    )
                } else {
                    null
                }

                // Multi-droplet budding chain (`BUD`)
                val budSpecs = if (hasBuds) {
                    budTargets.take(4).mapIndexedNotNull { i, b ->
                        val d = min(state.budSprings[i].x, 1f + GlassBud.OVERSHOOT)
                        if (d <= 0.001f) return@mapIndexedNotNull null
                        val sz = lerp(GlassBud.SEED, 1f, smooth(0f, min(1f, GlassBud.GROWN + i * GlassBud.GROWN_STEP), d))
                        val x = lerp(lerp(budTargets[0].xDp, b.xDp, GlassBud.FROM), b.xDp, d)
                        val soft = sh * GlassBud.SOFTNESS * smooth(0f, 0.15f, d) * (1f - smooth(0.8f, 1f, d))
                        GlassDropletSpec(x = x, y = b.yDp + rise / 2f, r = b.radiusDp * sz, k = soft * (1f - 0.6f * state.closingAmount))
                    }
                } else {
                    emptyList()
                }

                // Press GLOW uniform
                val glowSpec = if (state.glowSpring.x > 0.004f) {
                    val smallRatio = if (state.glowChoice) 0f else 1f - smooth(2f, 2.4f, w / max(h, 1f))
                    val gTune = GlassGlow.blend(smallRatio, state.glowBrief)
                    val far = clamp(state.glowSpreadSpring.x)
                    val gReach = if (state.glowChoice) gTune.selectReach + gTune.selectSpread * far else gTune.reach + gTune.spread * far
                    GlassGlowSpec(
                        x = state.glowX / s,
                        y = state.glowY / s,
                        r = h * gReach,
                        amount = max(0f, state.glowSpring.x) * gTune.amount,
                        blob = 1f,
                        haloAmount = if (state.glowHalo) gTune.halo else 0f,
                    )
                } else {
                    null
                }

                // Pointer LIGHT uniform
                val shine = if (GlassLight.on) clamp(state.lightSpring.x) else 0f
                val hxFinal = ((w / 2f - pullDrop / 2f) * k + grow * state.growXSpring.x) * pxStretch + aside / 2f
                val hyFinal = hy * pyStretch + rise / 2f
                val lightSpec = if (shine > 0.002f) {
                    val span = clamp(GlassLight.SIZE * 2f * max(hxFinal, hyFinal), GlassLight.SIZE_MIN, GlassLight.SIZE_MAX)
                    val lStr = lerp(GlassLight.STRENGTH_DARK, GlassLight.STRENGTH, smooth(0.25f, 0.6f, surfLuma))
                    GlassLightSpec(x = state.lightX, y = state.lightY, r = span, amount = shine * clamp(lStr))
                } else {
                    null
                }

                // Register with Cohesion ONLY when cohesionEnabled (buttons, never scrolling cards!)
                val neighbors = if (cohesionEnabled && cohesion != null && cohesionId != 0) {
                    val clampedR = max(0f, min(scaledRadius, min(hxFinal - 0.5f, hyFinal - 0.5f)))
                    val bandDp = (effBand ?: 0f) * unit
                    val fR = min(max(clampedR, bandDp), max(0f, min(hxFinal, hyFinal) - 0.5f))
                    val mirrorStr = if (clear) strength * max(0f, optics.mirror) * clamp((1f - effFrost) / 0.4f) else 0f
                    val mDeep = max(0.01f, GlassMirror.DEPTH) * max(1f, min(min(hxFinal, hyFinal), if (mirrorReach > 0f) mirrorReach else Float.POSITIVE_INFINITY))
                    cohesion.update(
                        CohesionEntry(
                            id = cohesionId,
                            zOrder = cohesionId,
                            cxDp = originHolder.offset.x / density + w / 2f + state.hostTranslateX / density,
                            cyDp = originHolder.offset.y / density + h / 2f + state.hostTranslateY / density,
                            hxDp = max(hxFinal, 0.5f * unit),
                            hyDp = max(hyFinal, 0.5f * unit),
                            radiusDp = clampedR,
                            fieldRadiusDp = fR,
                            restHeightDp = sh,
                            unitDp = unit,
                            bevel = effBevel,
                            isClear = clear,
                            tint = resolvedTintColor,
                            frost = effFrost,
                            borderColor = effBorderColor ?: resolvedTintColor,
                            borderAlpha = if (effBorderColor != null) effBorderAlpha else 0f,
                            borderWidthDp = if (effBorderColor != null) optics.borderWidth else 0f,
                            refract = if (clear) lerp(44f, 37f, pc) * max(0f, optics.refraction) else 0f,
                            shadow = (0.12f * lerp(0.55f, 1f, pc) * max(0f, optics.shadow)),
                            shadowSoft = 34f * lerp(0.6f, 1f, pc) * max(0.05f, optics.shadowSoftness),
                            shadowOffset = 22f * lerp(0.5f, 1f, pc) * max(0f, optics.shadowOffset),
                            mirrorStrength = mirrorStr,
                            mirrorDeepDp = mDeep,
                            mirrorReachDp = mirrorReach,
                            mirrorSoftDp = max(0f, GlassMirror.SOFT) * mirrorReach,
                            glowX = glowSpec?.x ?: 0f,
                            glowY = glowSpec?.y ?: 0f,
                            glowR = glowSpec?.r ?: 1f,
                            glowAmount = glowSpec?.amount ?: 0f,
                            lightX = lightSpec?.x ?: 0f,
                            lightY = lightSpec?.y ?: 0f,
                            lightR = lightSpec?.r ?: 1f,
                            lightAmount = lightSpec?.amount ?: 0f,
                        ),
                    )
                    cohesion.neighborsFor(cohesionId)
                } else {
                    emptyList()
                }

                val spec = GlassLensSpec(
                    canvasWidthDp = w + 2f * padX,
                    canvasHeightDp = h + padTop + padBottom,
                    unitDp = unit,
                    cxDp = padX + w / 2f,
                    cyDp = padTop + h / 2f - rise / 2f,
                    hxDp = hxFinal,
                    hyDp = hyFinal,
                    radiusDp = scaledRadius,
                    cornersDp = scaledCorners,
                    bodyXDp = (-pullDrop / 2f) * k * pxStretch + (sideways * aside) / 2f,
                    droplet = singleDropSpec,
                    droplets = budSpecs,
                    bevel = effBevel,
                    band = effBand,
                    shadow = (0.12f * lerp(0.55f, 1f, pc) * max(0f, optics.shadow)) / strength,
                    shadowSoftness = 34f * lerp(0.6f, 1f, pc) * max(0.05f, optics.shadowSoftness),
                    shadowOffset = 22f * lerp(0.5f, 1f, pc) * max(0f, optics.shadowOffset),
                    shadowFlush = optics.shadowFlush,
                    strength = strength,
                    color = resolvedTintColor,
                    surface = surfaceRgb,
                    edgeClear = 0.2f,
                    border = effBorderColor,
                    borderAlpha = effBorderAlpha,
                    borderWidthDp = optics.borderWidth,
                    outline = effOutline,
                    textured = clear,
                    refract = lerp(44f, 37f, pc) * max(0f, optics.refraction),
                    magnify = max(0f, optics.magnify),
                    dispersion = max(0f, optics.dispersion),
                    blurCenter = max(0f, optics.clearBlur),
                    blurEdge = max(0f, optics.clearBlurEdge),
                    frost = effFrost,
                    blurDp = blur,
                    blurMix = optics.frostMix,
                    radialFraction = if (optics.bendMode == GlassBendMode.Radial) 0.065f * max(0f, optics.refraction) else 0f,
                    viewportWidthDp = viewportWDp,
                    viewportHeightDp = viewportHDp,
                    bezel = bezelSpec,
                    mirrorHeightDp = if (clear && mirrorEnabled) sh else 0f,
                    optics = optics,
                    glow = glowSpec,
                    light = lightSpec,
                    nears = neighbors,
                )

                drawGlassLens(
                    spec = spec,
                    padLeftPx = padX * density,
                    padTopPx = padTop * density,
                    lensLayer = lensLayer,
                    shader = shader,
                    backdrop = backdrop,
                    hostOriginInRoot = originHolder.offset,
                    cache = lensCache,
                    forceRedraw = state.isAnimating || live,
                )
            },
        contentAlignment = contentAlignment,
    ) {
        CompositionLocalProvider(LocalContentColor provides autoTextColor) {
            content()
        }
    }
}

/**
 * 1:1 port of `GlassSwap` (`glass-layer.tsx` lines 357-385):
 * Plain text enters letter-by-letter out of a 10dp blur + darkness with 10ms stagger per glyph.
 * Respects `GlassTempo.Default` (400ms ease-out) vs `GlassTempo.Quick` (250ms cubic-bezier(0.23,1,0.32,1)).
 */
@Composable
fun GlassSwapText(
    text: String,
    modifier: Modifier = Modifier,
    tempo: GlassTempo = LocalGlassTempo.current,
    style: androidx.compose.ui.text.TextStyle = androidx.compose.material3.LocalTextStyle.current,
    color: Color = LocalContentColor.current,
) {
    val durationMs = if (tempo == GlassTempo.Quick) 250 else 400
    val easing = if (tempo == GlassTempo.Quick) {
        CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
    } else {
        CubicBezierEasing(0f, 0f, 0.58f, 1f)
    }

    val lastRef = remember { object { var value: String = text } }
    var animating by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(text) {
        if (lastRef.value == text) return@LaunchedEffect
        lastRef.value = text
        animating = true
        progress = 0f
        val totalMs = durationMs + max(0, text.length - 1) * 10
        val start = withFrameNanos { it }
        while (true) {
            val elapsedMs = withFrameNanos { (it - start) / 1_000_000f }
            progress = elapsedMs
            if (elapsedMs >= totalMs) break
        }
        animating = false
    }

    if (!animating) {
        Text(text = text, modifier = modifier, style = style, color = color, maxLines = 1)
        return
    }

    Row(modifier = modifier) {
        text.forEachIndexed { idx, ch ->
            val localT = clamp((progress - idx * 10f) / durationMs.toFloat(), 0f, 1f)
            val eased = easing.transform(localT)
            val blurDp = ((1f - eased) * 10f).dp
            Text(
                text = ch.toString(),
                style = style,
                color = color,
                maxLines = 1,
                modifier = Modifier
                    .alpha(eased)
                    .then(if (blurDp > 0.2.dp) Modifier.blur(blurDp) else Modifier),
            )
        }
    }
}

/**
 * 1:1 port of `GlassSwap` for non-text elements (icons): rises 4dp from a 3dp blur.
 */
@Composable
fun GlassSwapContent(
    key: Any?,
    modifier: Modifier = Modifier,
    tempo: GlassTempo = LocalGlassTempo.current,
    content: @Composable () -> Unit,
) {
    val durationMs = if (tempo == GlassTempo.Quick) 250 else 380
    val easing = if (tempo == GlassTempo.Quick) {
        CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
    } else {
        CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
    }

    val lastRef = remember { object { var value: Any? = key } }
    var animating by remember { mutableStateOf(false) }
    var eased by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(key) {
        if (lastRef.value == key) return@LaunchedEffect
        lastRef.value = key
        animating = true
        eased = 0f
        val start = withFrameNanos { it }
        while (true) {
            val elapsed = withFrameNanos { (it - start) / 1_000_000f }
            val t = clamp(elapsed / durationMs.toFloat(), 0f, 1f)
            eased = easing.transform(t)
            if (t >= 1f) break
        }
        animating = false
    }

    if (!animating) {
        Box(modifier = modifier) { content() }
        return
    }

    val blurDp = ((1f - eased) * 3f).dp
    Box(
        modifier = modifier
            .graphicsLayer {
                alpha = eased
                translationY = (1f - eased) * 4.dp.toPx()
            }
            .then(if (blurDp > 0.2.dp) Modifier.blur(blurDp) else Modifier),
    ) {
        content()
    }
}

/**
 * 1:1 port of `GlassReveal` (`glass-layer.tsx` lines 393-465):
 * 320ms `cubic-bezier(0.4, 0, 0.6, 1)` smooth reveal from icon to word.
 */
@Composable
fun GlassReveal(
    word: String,
    shown: Boolean,
    modifier: Modifier = Modifier,
    keepIcon: Boolean = false,
    wordWidthDp: Dp = 68.dp,
    iconWidthDp: Dp = 20.dp,
    gapDp: Dp = 6.dp,
    textStyle: androidx.compose.ui.text.TextStyle = androidx.compose.material3.LocalTextStyle.current,
    icon: @Composable () -> Unit,
) {
    val revealEasing = remember { CubicBezierEasing(0.4f, 0f, 0.6f, 1f) }
    val alphaAnim by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(durationMillis = 320, easing = revealEasing),
        label = "glassRevealAlpha",
    )

    if (keepIcon) {
        val revealedW by animateDpAsState(
            targetValue = if (shown) wordWidthDp + gapDp else 0.dp,
            animationSpec = tween(durationMillis = 320, easing = revealEasing),
            label = "glassRevealKeepW",
        )
        Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
            icon()
            Box(
                modifier = Modifier
                    .width(revealedW)
                    .clipToBounds()
                    .alpha(alphaAnim),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(text = word, style = textStyle, maxLines = 1, softWrap = false)
            }
        }
    } else {
        val targetW by animateDpAsState(
            targetValue = if (shown) wordWidthDp else iconWidthDp,
            animationSpec = tween(durationMillis = 320, easing = revealEasing),
            label = "glassRevealSwapW",
        )
        Box(
            modifier = modifier
                .width(targetW)
                .clipToBounds(),
            contentAlignment = Alignment.Center,
        ) {
            Box(modifier = Modifier.alpha(1f - alphaAnim)) { icon() }
            Text(
                text = word,
                style = textStyle,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.alpha(alphaAnim),
            )
        }
    }
}
