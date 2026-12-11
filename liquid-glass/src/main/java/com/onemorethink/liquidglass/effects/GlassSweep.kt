package com.onemorethink.liquidglass.effects

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import com.onemorethink.liquidglass.engine.LocalGlassReducedMotion
import com.onemorethink.liquidglass.engine.clamp
import com.onemorethink.liquidglass.engine.easeSmooth
import com.onemorethink.liquidglass.engine.hexToRgb
import com.onemorethink.liquidglass.engine.recordContentSafe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

enum class SweepFrom {
    Top,
    Bottom,
    Left,
    Right,
    Center,
}

enum class SweepLook {
    Wave,
    Band,
}

/** Exact tuning defaults from `SWEEP` in `glass-sweep.ts`, `LANDING_TURN`, and `TURN` in `theme.ts`. */
data class SweepTune(
    val look: SweepLook = SweepLook.Wave,
    val letGoMs: Float = 240f,
    val drag: Float = 0.2f,
    val dragCurve: Float = 3f,
    val dragHaze: Float = 1f,
    val gatherMs: Float = 550f,
    val hold: Float = 1.35f,
    val strike: Float = 1.8f,
    val sink: Float = 0f,
    val beatMs: Float = 0f,
    val snapMs: Float = 320f,
    val releaseMs: Float = 1200f,
    val runMs: Float = 1700f,
    val peek: Float = 0.08f,
    val tight: Float = 15f,
    val curve: Float = 0.4f,
    val alpha: Float = 1.1f,
    val brightness: Float = 1.8f,
    val swell: Float = 0.3f,
    val soft: Float = 0f,
    val dusk: Float = 0f,
    val cosinePalette: CosinePalette = WavePalettes.DefaultSweepCosine,
) {
    companion object {
        val Default = SweepTune()

        /** Exact `LANDING_TURN` overrides from `src/site/landing-turn.ts` (`beat = 380ms`, `sink = 1`). */
        val LandingTurn = SweepTune(
            look = SweepLook.Wave,
            gatherMs = 260f,
            beatMs = 380f,
            snapMs = 240f,
            sink = 1f,
            cosinePalette = WavePalettes.DefaultSweepCosine,
        )

        /** Exact `TURN` + `PALETTE.dark / PALETTE.light` from `src/site/theme.ts` (`gather = 620`, `run = 2700`, `release = 220`, `soft = 1.2`, `dusk = 0.09`). */
        fun themeTurn(toDark: Boolean) = SweepTune(
            look = SweepLook.Band,
            gatherMs = 620f,
            hold = 1f,
            strike = 1f,
            snapMs = 0f, // anticipate (`hold >= strike`): no extra blow after 620ms lean!
            releaseMs = 220f,
            runMs = 2700f,
            peek = 0.08f,
            tight = 28f,
            curve = 0.12f,
            alpha = 1.1f,
            brightness = 1.15f,
            swell = 0.15f,
            soft = 1.2f,
            dusk = 0.09f,
            cosinePalette = if (toDark) WavePalettes.ThemeDarkCosine else WavePalettes.ThemeLightCosine,
        )
    }
}

/**
 * Verb: **Turn** — Controller powering `sweepPage`, `pullPage`, and `gatherPage` across the
 * entire Android screen (`GlassSweepHost`).
 */
@Stable
class GlassSweepController(
    private val scope: CoroutineScope,
    internal val rootLayer: GraphicsLayer,
) {
    internal var rootSizePx: IntSize = IntSize.Zero
    internal var density: Float = 3f
    internal var reducedMotion: Boolean = false

    // Active Gather / Lean state
    internal var gatherFrame by mutableStateOf(GatherFrame(active = false))

    // Active Wave / Band transition state
    internal var captureRequested by mutableStateOf(false)
    internal var sweepActive by mutableStateOf(false)
    internal var sweepLook by mutableStateOf(SweepLook.Wave)
    internal var sweepFrom by mutableStateOf(SweepFrom.Center)
    internal var sweepOriginPx by mutableStateOf(Offset.Zero)
    internal var sweepTune by mutableStateOf(SweepTune.Default)
    internal var sweepProgress by mutableFloatStateOf(0f)
    internal var sweepFade by mutableFloatStateOf(1f)
    internal var sweepTimeSec by mutableFloatStateOf(0f)
    internal var sweepHueSeed by mutableFloatStateOf(0.15f)
    internal var sweepLeanRelease by mutableFloatStateOf(0f)
    internal var waveStyle by mutableStateOf(WaveStyle.defaultFor(WaveType.Center))
    internal var waveType by mutableStateOf(WaveType.Center)
    internal var waveFront by mutableStateOf<WaveFront?>(null)
    internal var waveLumps by mutableStateOf<List<WaveLump>>(emptyList())
    internal var waveParticles by mutableStateOf<List<ParticleDot>>(emptyList())
    internal var oldBitmapShader by mutableStateOf<BitmapShader?>(null)
    internal var oldBitmap: Bitmap? = null

    private var activeJob: Job? = null
    private var gatherJob: Job? = null

    /**
     * `pullPage(along)`: bends the whole screen toward [originPx] as the hero slider is dragged.
     * Exact formula: `k = along^3`, `gather = 0.2 * k`, `haze = 1.0 * k`.
     */
    fun updatePull(along: Float, originPx: Offset, keepBounds: FloatArray? = null) {
        if (sweepActive) return
        val a = clamp(along)
        if (a <= 0.005f) {
            if (gatherFrame.active) gatherFrame = GatherFrame(active = false)
            return
        }
        val k = a.pow(SweepTune.Default.dragCurve)
        val spanPx = min(rootSizePx.width.toFloat(), rootSizePx.height.toFloat()).coerceAtLeast(320f)
        gatherFrame = GatherFrame(
            active = true,
            originXPx = originPx.x,
            originYPx = originPx.y,
            spanPx = spanPx,
            gather = SweepTune.Default.drag * k,
            haze = SweepTune.Default.dragHaze * k,
            keepCxPx = keepBounds?.getOrNull(0) ?: 0f,
            keepCyPx = keepBounds?.getOrNull(1) ?: 0f,
            keepHxPx = keepBounds?.getOrNull(2) ?: 0f,
            keepHyPx = keepBounds?.getOrNull(3) ?: 0f,
            keepRPx = keepBounds?.getOrNull(4) ?: 0f,
            keepSoftPx = keepBounds?.getOrNull(5) ?: 0f,
        )
    }

    /** Clears pull lean when slider releases without confirming. */
    fun clearPull() {
        if (!sweepActive && gatherFrame.active) {
            gatherFrame = GatherFrame(active = false)
        }
    }

    /**
     * `gatherPage(point)`: triggers the toast-arrival inward page lean + refractive shockwave ripple!
     */
    fun triggerGather(originPx: Offset) {
        if (sweepActive) return
        gatherJob?.cancel()
        val spanPx = (GlassGatherConstants.SPAN * density).coerceAtLeast(120f * density)
        gatherJob = scope.launch {
            delay(48L) // LEAD = 48ms in glass-toast.tsx
            val startNanos = withFrameNanos { it }
            while (true) {
                val elapsedMs = withFrameNanos { (it - startNanos) / 1_000_000f }
                val f = evaluateGatherCurve(elapsedMs, spanPx)
                if (f == null) {
                    gatherFrame = GatherFrame(active = false)
                    break
                }
                gatherFrame = f.copy(originXPx = originPx.x, originYPx = originPx.y)
            }
        }
    }

    /**
     * `sweepPage(...)`: leans the screen inward while [work] runs, snaps into a blow, captures the
     * outgoing screen into a GPU `BitmapShader`, invokes [onChange] to swap screens or theme, and
     * sweeps the live incoming screen behind a Distortion Wave or 1:1 Cosine Band!
     */
    fun sweep(
        from: SweepFrom = SweepFrom.Center,
        originPx: Offset? = null,
        fourColorsHex: List<String>? = null,
        tune: SweepTune = SweepTune.Default,
        work: (suspend () -> Unit)? = null,
        onChange: () -> Unit = {},
    ) {
        activeJob?.cancel()
        gatherJob?.cancel()
        if (reducedMotion) {
            activeJob = scope.launch {
                work?.invoke()
                onChange()
            }
            return
        }
        activeJob = scope.launch {
            val w = rootSizePx.width.toFloat().coerceAtLeast(320f)
            val h = rootSizePx.height.toFloat().coerceAtLeast(560f)
            val origin = originPx ?: when (from) {
                SweepFrom.Top -> Offset(w * 0.5f, 0f)
                SweepFrom.Bottom -> Offset(w * 0.5f, h)
                SweepFrom.Left -> Offset(0f, h * 0.5f)
                SweepFrom.Right -> Offset(w, h * 0.5f)
                SweepFrom.Center -> Offset(w * 0.5f, h * 0.5f)
            }
            val spanPx = min(w, h).coerceAtLeast(320f)

            // Phase 1: Waiting lean (`gatherMs + beatMs`) + optional async work
            val leanStart = gatherFrame.gather
            val workJob = if (work != null) launch { work() } else null
            val waitStart = withFrameNanos { it }
            val minWaitMs = tune.gatherMs + tune.beatMs
            if (minWaitMs > 0f || workJob != null) {
                while (true) {
                    val elapsed = withFrameNanos { (it - waitStart) / 1_000_000f }
                    val pull = if (minWaitMs > 0f) clamp(elapsed / minWaitMs) else 1f
                    val g = leanStart + max(0f, tune.hold - leanStart) * easeSmooth(pull)
                    gatherFrame = GatherFrame(
                        active = true,
                        originXPx = origin.x,
                        originYPx = origin.y,
                        spanPx = spanPx,
                        gather = g,
                        haze = min(1f, g * 0.65f),
                    )
                    if (elapsed >= minWaitMs && (workJob == null || workJob.isCompleted)) break
                }
            }

            // Phase 2: Blow / Snap peak (skipped for anticipate turns where hold >= strike or snapMs == 0)
            val snapFrom = gatherFrame.gather
            val top = max(tune.strike, snapFrom)
            if (tune.snapMs > 0f && top > snapFrom + 0.01f) {
                val snapStart = withFrameNanos { it }
                while (true) {
                    val elapsed = withFrameNanos { (it - snapStart) / 1_000_000f }
                    val blow = clamp(elapsed / tune.snapMs)
                    val g = snapFrom + (top - snapFrom) * (1f - (1f - blow).pow(3f))
                    gatherFrame = gatherFrame.copy(
                        gather = g,
                        haze = clamp(0.65f + 0.35f * easeSmooth(blow)),
                    )
                    if (blow >= 1f) break
                }
            }

            // Capture outgoing screen cleanly ONCE into BitmapShader for GPU blending
            val peakLean = gatherFrame.gather
            gatherFrame = GatherFrame(active = false)
            captureRequested = true
            withFrameNanos { } // allow one clean un-warped frame to record into rootLayer
            val bmp = try {
                rootLayer.toImageBitmap().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
            } catch (_: Throwable) {
                null
            }
            captureRequested = false
            oldBitmap?.recycle()
            oldBitmap = bmp
            oldBitmapShader = bmp?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }

            // Swap destination screen / theme!
            onChange()

            // Phase 3: Run Distortion Wave or Cosine Band across live incoming screen!
            val wType = when (from) {
                SweepFrom.Center -> WaveType.Center
                SweepFrom.Left, SweepFrom.Right -> WaveType.Horizontal
                SweepFrom.Top, SweepFrom.Bottom -> WaveType.Vertical
            }
            val scaleK = clamp(sqrt((w / density) * (h / density) / (393f * 852f)), 0.6f, 2.2f)
            val vw = (w / density) / scaleK
            val vh = (h / density) / scaleK

            val baseStyle = WaveStyle.defaultFor(wType)
            val pal = if (fourColorsHex != null && fourColorsHex.size >= 4) {
                WavePalettes.fromFourColors(
                    hexToRgb(fourColorsHex[0]),
                    hexToRgb(fourColorsHex[1]),
                    hexToRgb(fourColorsHex[2]),
                    hexToRgb(fourColorsHex[3]),
                )
            } else {
                WavePalettes.fromCosine(tune.cosinePalette)
            }
            val style = baseStyle.copy(
                palette = pal,
                hairlineWidth = baseStyle.hairlineWidth / sqrt(scaleK),
                particleSize = baseStyle.particleSize / sqrt(scaleK),
            )
            val flipX = from == SweepFrom.Right
            val flipY = from == SweepFrom.Top
            val oPtX = (if (flipX) w - origin.x else origin.x) / density / scaleK
            val oPtY = (if (flipY) h - origin.y else origin.y) / density / scaleK
            val src = when (wType) {
                WaveType.Center -> WaveSourceRect(oPtX - 29f, oPtY - 29f, 58f, 58f)
                WaveType.Horizontal -> {
                    val lh = min(vh * 0.5f, 240f)
                    WaveSourceRect(-20f, oPtY - lh / 2f, 40f, lh)
                }
                WaveType.Vertical -> {
                    val lw = min(vw - 48f, 345f)
                    WaveSourceRect(oPtX - lw / 2f, vh - 20f, lw, 40f)
                }
            }
            val lumps = WaveEngine.buildRimLumps(vw, vh, style.cornerRadius)
            val particles = WaveEngine.makeParticles(style)

            sweepLook = tune.look
            sweepFrom = from
            sweepOriginPx = origin
            sweepTune = tune
            sweepHueSeed = 0.14f
            sweepFade = 1f
            sweepLeanRelease = peakLean
            waveType = wType
            waveStyle = style
            waveLumps = lumps
            sweepActive = true

            val totalMs = if (tune.look == SweepLook.Wave) {
                min(style.durationSeconds() * 1000f, 1650f)
            } else {
                tune.runMs
            }

            val runStart = withFrameNanos { it }
            while (true) {
                val elapsedMs = withFrameNanos { (it - runStart) / 1_000_000f }
                val k = clamp(elapsedMs / max(totalMs, 1f))
                sweepTimeSec = elapsedMs / 1000f
                if (tune.look == SweepLook.Wave) {
                    sweepProgress = k
                    val front = WaveEngine.evaluateFront(wType, style, vw, vh, src, k)
                    waveFront = front
                    waveParticles = WaveEngine.sampleParticles(particles, front, style).map { d ->
                        val sx = (if (flipX) vw - d.x else d.x) * scaleK * density
                        val sy = (if (flipY) vh - d.y else d.y) * scaleK * density
                        d.copy(x = sx, y = sy)
                    }
                    if (k >= 1f) break
                } else {
                    // Exact glimm travel `1 - (1 - k)^2.4`, fade `(1 - k)^1.2`, smooth `releaseMs` lean decay
                    val eased = 1f - (1f - k).pow(2.4f)
                    sweepProgress = tune.peek + (1f - tune.peek) * eased
                    sweepFade = (1f - k).pow(1.2f)
                    sweepLeanRelease = if (tune.releaseMs > 0f) {
                        peakLean * (1f - easeSmooth(clamp(elapsedMs / tune.releaseMs)))
                    } else {
                        0f
                    }
                    // Finish early once the band's trailing soft dissolve has fully crossed the screen (`pos > 1 + curve + softHalf`)
                    val pos = -0.25f + sweepProgress * (1.50f + tune.curve)
                    val softHalf = tune.soft * sqrt(0.693147f / max(tune.tight, 1f))
                    if (k >= 1f || pos > 1.04f + tune.curve + softHalf) break
                }
            }

            sweepActive = false
            waveFront = null
            waveParticles = emptyList()
            oldBitmapShader = null
            sweepLeanRelease = 0f
            withFrameNanos { }
            oldBitmap?.recycle()
            oldBitmap = null
        }
    }
}

val LocalGlassSweep = compositionLocalOf<GlassSweepController?> { null }

/**
 * Root wrapper that renders the app content through `GlassGatherShader` (lean & toast ripple)
 * and `GlassWaveShader` / `GlassBandShader` (page sweep & theme toggle transitions) on Android 13+.
 *
 * Architecture & stability:
 * - Idle: zero offscreen overhead (direct draw).
 * - Live gather / wave / band: applies `RenderEffect` directly via native `Modifier.graphicsLayer`
 *   (no nested `GraphicsLayer.record { drawContent() }` re-entrancy with child `GlassBackdropHost`s!).
 * - Outgoing snapshot (`captureRequested`): records `rootLayer` for a single clean frame only.
 */
@Composable
fun GlassSweepHost(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val safeDensity = LocalDensity.current
    val density = safeDensity.density
    val reducedMotion = LocalGlassReducedMotion.current
    val rootLayer = rememberGraphicsLayer()
    val controller = remember(scope, rootLayer) { GlassSweepController(scope, rootLayer) }
    controller.density = density
    controller.reducedMotion = reducedMotion

    // Lazy shader cache: NEVER compile Gather/Wave/Band AGSL (~800 lines of SkSL) on Frame 0!
    // Shaders are compiled on demand ONLY if a sweep or gather animation is actually triggered.
    val lazyShaders = remember {
        object {
            var gather: android.graphics.RuntimeShader? = null
            var gatherTried = false
            var wave: android.graphics.RuntimeShader? = null
            var waveTried = false
            var band: android.graphics.RuntimeShader? = null
            var bandTried = false
        }
    }

    CompositionLocalProvider(LocalGlassSweep provides controller) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .onSizeChanged { controller.rootSizePx = it },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val gf = controller.gatherFrame
                        val activeEffect = controller.sweepActive || gf.active
                        if (!activeEffect || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                            renderEffect = null
                            return@graphicsLayer
                        }
                        val w = size.width
                        val h = size.height
                        if (w < 2f || h < 2f) {
                            renderEffect = null
                            return@graphicsLayer
                        }
                        val oldSh = controller.oldBitmapShader
                        val front = controller.waveFront
                        renderEffect = when {
                            controller.sweepActive && oldSh != null && controller.sweepLook == SweepLook.Wave && front != null -> {
                                if (!lazyShaders.waveTried) {
                                    lazyShaders.waveTried = true
                                    lazyShaders.wave = runCatching { GlassWaveShader.acquireWave() }.getOrNull()
                                }
                                lazyShaders.wave?.let { waveShader ->
                                    val flipX = controller.sweepFrom == SweepFrom.Right
                                    val flipY = controller.sweepFrom == SweepFrom.Top
                                    GlassWaveShader.bindWaveUniforms(
                                        shader = waveShader,
                                        oldBitmapShader = oldSh,
                                        viewWPt = front.width,
                                        viewHPt = front.height,
                                        pxW = w,
                                        pxH = h,
                                        flipX = flipX,
                                        flipY = flipY,
                                        front = front,
                                        style = controller.waveStyle,
                                        lumps = controller.waveLumps,
                                    )
                                    RenderEffect.createRuntimeShaderEffect(waveShader, "uNew").asComposeRenderEffect()
                                }
                            }
                            controller.sweepActive && oldSh != null && controller.sweepLook == SweepLook.Band -> {
                                if (!lazyShaders.bandTried) {
                                    lazyShaders.bandTried = true
                                    lazyShaders.band = runCatching { GlassWaveShader.acquireBand() }.getOrNull()
                                }
                                lazyShaders.band?.let { bandShader ->
                                    GlassWaveShader.bindBandUniforms(
                                        shader = bandShader,
                                        oldBitmapShader = oldSh,
                                        pxW = w,
                                        pxH = h,
                                        originXPx = controller.sweepOriginPx.x,
                                        originYPx = controller.sweepOriginPx.y,
                                        progress = controller.sweepProgress,
                                        fade = controller.sweepFade,
                                        timeSec = controller.sweepTimeSec,
                                        hueSeed = controller.sweepHueSeed,
                                        leanRelease = controller.sweepLeanRelease,
                                        from = controller.sweepFrom,
                                        tune = controller.sweepTune,
                                        palette = controller.sweepTune.cosinePalette,
                                    )
                                    RenderEffect.createRuntimeShaderEffect(bandShader, "uNew").asComposeRenderEffect()
                                }
                            }
                            gf.active -> {
                                if (!lazyShaders.gatherTried) {
                                    lazyShaders.gatherTried = true
                                    lazyShaders.gather = runCatching { GlassGatherShader.acquire() }.getOrNull()
                                }
                                lazyShaders.gather?.let { gatherShader ->
                                    GlassGatherShader.bindUniforms(gatherShader, w, h, density, gf)
                                    RenderEffect.createRuntimeShaderEffect(gatherShader, "uPage").asComposeRenderEffect()
                                }
                            }
                            else -> null
                        }
                    }
                    .drawWithContent {
                        if (controller.captureRequested && size.width >= 1f && size.height >= 1f && !rootLayer.isReleased) {
                            rootLayer.renderEffect = null
                            if (recordContentSafe(rootLayer, size.width.toInt(), size.height.toInt())) {
                                drawLayer(rootLayer)
                            } else {
                                this@drawWithContent.drawContent()
                            }
                        } else {
                            this@drawWithContent.drawContent()
                        }
                    },
                content = content,
            )

            // Twinkling Distortion Wave particle dot pass (`DOT_FRAG`)
            if (controller.sweepActive && controller.waveParticles.isNotEmpty()) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    for (dot in controller.waveParticles) {
                        drawCircle(
                            color = Color.White.copy(alpha = dot.alpha),
                            radius = max(1.2f, dot.sizePt * density * 0.65f),
                            center = Offset(dot.x, dot.y),
                        )
                    }
                }
            }
        }
    }
}
