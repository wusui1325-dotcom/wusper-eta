package com.onemorethink.liquidglass.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.effects.LocalGlassSweep
import com.onemorethink.liquidglass.effects.SweepFrom
import com.onemorethink.liquidglass.engine.GlassDroplet
import com.onemorethink.liquidglass.engine.GlassLayerBox
import com.onemorethink.liquidglass.engine.GlassMaterial
import com.onemorethink.liquidglass.engine.GlassSwapText
import com.onemorethink.liquidglass.engine.GlassTempo
import com.onemorethink.liquidglass.engine.rememberGlassLayerState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max

enum class GlassActionState {
    Idle,
    Pending,
    Success,
}

enum class GlassActionSize(
    val heightDp: Dp,
    val startPad: Dp,
    val apartEndPad: Dp,
    val mergedEndPad: Dp,
    val fontSize: TextUnit,
    val iconSize: Dp,
) {
    Sm(32.dp, 16.dp, 52.dp, 30.dp, 13.sp, 14.dp),
    Md(40.dp, 20.dp, 65.dp, 36.dp, 14.sp, 16.dp),
    Lg(48.dp, 24.dp, 78.dp, 42.dp, 15.sp, 18.dp),
}

data class GlassActionSweep(
    val from: SweepFrom = SweepFrom.Center,
    val colors: List<String>? = null,
    val onChange: () -> Unit = {},
)

/**
 * Verb: **Merge** — 1:1 port of `glass-action-button.tsx`.
 * Async action button whose arrow sits in a separate gooey glass droplet (`Apart`) that melts
 * into the body on press (`Merged`), runs `Deploying…` spinner -> `Deployed ✓` stroke-drawn check
 * with a celebration `pulse` + content bend + optional Distortion Wave `sweep`!
 */
@Composable
fun GlassActionButton(
    label: String,
    onAction: suspend () -> Unit,
    modifier: Modifier = Modifier,
    pendingLabel: String = "Deploying",
    successLabel: String = "Deployed",
    errorLabel: String? = null,
    resetAfterMs: Long = 0L,
    resetKey: Any? = null,
    material: GlassMaterial = GlassMaterial.Clear,
    tintedColor: Color = Color(0xFF0A6CFF),
    contentColor: Color? = null,
    size: GlassActionSize = GlassActionSize.Md,
    tint: Float = 0.6f,
    enabled: Boolean = true,
    sweep: GlassActionSweep? = null,
    icon: (@Composable () -> Unit)? = null,
    onActionError: ((Throwable) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val sweepController = LocalGlassSweep.current
    val layerState = rememberGlassLayerState()

    var actionState by remember { mutableStateOf(GlassActionState.Idle) }
    var failed by remember { mutableStateOf(false) }
    var runId by remember { mutableIntStateOf(0) }
    var buttonCenterPx by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(resetKey) {
        if (resetKey != null) {
            runId++
            actionState = GlassActionState.Idle
            failed = false
        }
    }

    LaunchedEffect(actionState, resetAfterMs) {
        if (actionState == GlassActionState.Success && resetAfterMs > 0L) {
            val captured = runId
            delay(resetAfterMs)
            if (runId == captured) {
                actionState = GlassActionState.Idle
            }
        }
    }

    val isIdle = actionState == GlassActionState.Idle
    val dropletState = if (isIdle) GlassDroplet.Apart else GlassDroplet.Merged
    val ease = remember { CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f) }
    val spacerW by animateDpAsState(
        targetValue = if (isIdle) (size.apartEndPad - size.mergedEndPad) else 0.dp,
        animationSpec = tween(300, easing = ease),
        label = "actionSpacer",
    )
    val dropShift by animateDpAsState(
        targetValue = if (isIdle) 0.dp else (-3).dp,
        animationSpec = tween(300, easing = ease),
        label = "actionDropShift",
    )

    val displayedText = when (actionState) {
        GlassActionState.Idle -> if (failed && errorLabel != null) errorLabel else label
        GlassActionState.Pending -> pendingLabel
        GlassActionState.Success -> successLabel
    }

    fun triggerAction() {
        if (actionState != GlassActionState.Idle || !enabled) return
        val id = ++runId
        failed = false
        actionState = GlassActionState.Pending

        val entranceSec = 0.25f + 0.01f * max(0, successLabel.length - 1)
        val pulseHoldSec = max(entranceSec, 0.54f) + 0.6f

        if (sweep != null && sweepController != null) {
            sweepController.sweep(
                from = sweep.from,
                originPx = buttonCenterPx,
                fourColorsHex = sweep.colors,
                work = {
                    try {
                        onAction()
                    } catch (e: Throwable) {
                        if (runId == id) {
                            failed = true
                            actionState = GlassActionState.Idle
                            onActionError?.invoke(e)
                        }
                        throw e
                    }
                },
                onChange = {
                    if (runId == id) {
                        actionState = GlassActionState.Success
                        layerState.triggerPulse(pulseHoldSec)
                        sweep.onChange()
                    }
                },
            )
        } else {
            scope.launch {
                try {
                    onAction()
                    if (runId == id) {
                        actionState = GlassActionState.Success
                        layerState.triggerPulse(pulseHoldSec)
                    }
                } catch (e: Throwable) {
                    if (runId == id) {
                        failed = true
                        actionState = GlassActionState.Idle
                        onActionError?.invoke(e)
                    }
                }
            }
        }
    }

    GlassLayerBox(
        modifier = modifier
            .height(size.heightDp)
            .alpha(if (enabled) 1f else 0.4f)
            .onGloballyPositioned { coords ->
                if (!coords.isAttached) return@onGloballyPositioned
                val p = coords.positionInRoot()
                buttonCenterPx = Offset(p.x + coords.size.width / 2f, p.y + coords.size.height / 2f)
            }
            .clickable(
                enabled = enabled && isIdle,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { triggerAction() },
        material = material,
        tintedColor = tintedColor,
        tint = tint,
        droplet = dropletState,
        state = layerState,
        enabled = enabled,
    ) {
        val fg = contentColor ?: if (material == GlassMaterial.Tinted) Color.White else LocalContentColor.current
        CompositionLocalProvider(LocalContentColor provides fg) {
            Row(
                modifier = Modifier
                    .padding(start = size.startPad, end = size.mergedEndPad),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.graphicsLayer {
                        scaleX = layerState.contentBendX
                        scaleY = layerState.contentBendY
                    },
                ) {
                    GlassSwapText(
                        text = displayedText,
                        tempo = GlassTempo.Quick,
                        color = fg,
                        style = TextStyle(
                            fontSize = size.fontSize,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
                Spacer(Modifier.width(spacerW))
            }

            // Droplet slot pinned to the end (`data-glass-drop`)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(size.heightDp)
                    .graphicsLayer {
                        translationX = dropShift.toPx()
                        scaleX = layerState.contentBendX
                        scaleY = layerState.contentBendY
                    },
                contentAlignment = Alignment.Center,
            ) {
                when (actionState) {
                    GlassActionState.Idle -> {
                        if (icon != null) {
                            Box(modifier = Modifier.size(size.iconSize), contentAlignment = Alignment.Center) { icon() }
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = fg,
                                modifier = Modifier.size(size.iconSize),
                            )
                        }
                    }
                    GlassActionState.Pending -> {
                        GlassSpinner(color = fg, size = size.iconSize)
                    }
                    GlassActionState.Success -> {
                        GlassDrawnCheck(color = fg, size = size.iconSize)
                    }
                }
            }
        }
    }
}

@Composable
internal fun GlassSpinner(color: Color, size: Dp) {
    val inf = rememberInfiniteTransition(label = "glassSpin")
    val angle by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Restart),
        label = "glassSpinAngle",
    )
    Canvas(modifier = Modifier.size(size)) {
        drawArc(
            color = color,
            startAngle = angle,
            sweepAngle = 280f,
            useCenter = false,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

@Composable
internal fun GlassDrawnCheck(color: Color, size: Dp) {
    var triggered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { triggered = true }
    val progress by animateFloatAsState(
        targetValue = if (triggered) 1f else 0f,
        animationSpec = tween(
            durationMillis = 420,
            delayMillis = 120,
            easing = CubicBezierEasing(0.65f, 0f, 0.35f, 1f),
        ),
        label = "glassCheckDraw",
    )
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val full = Path().apply {
            moveTo(w * (4.5f / 24f), h * (12.75f / 24f))
            lineTo(w * (10.5f / 24f), h * (18.75f / 24f))
            lineTo(w * (19.5f / 24f), h * (5.25f / 24f))
        }
        val pm = PathMeasure()
        pm.setPath(full, false)
        val seg = Path()
        pm.getSegment(0f, pm.length * progress, seg, true)
        drawPath(
            path = seg,
            color = color,
            style = Stroke(width = 2.25.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}
