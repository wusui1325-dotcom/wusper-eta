package com.onemorethink.liquidglass.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.onemorethink.liquidglass.engine.GlassLayerBox
import com.onemorethink.liquidglass.engine.GlassMaterial
import com.onemorethink.liquidglass.engine.GlassOptics
import com.onemorethink.liquidglass.engine.GlassSprings
import com.onemorethink.liquidglass.engine.LocalGlassIsDark
import com.onemorethink.liquidglass.engine.Spring
import com.onemorethink.liquidglass.engine.clamp
import com.onemorethink.liquidglass.engine.lerp
import com.onemorethink.liquidglass.engine.stepSpring

enum class GlassDialogActionVariant {
    Quiet,
    Solid,
    Destructive,
}

data class GlassDialogAction(
    val label: String,
    val variant: GlassDialogActionVariant = GlassDialogActionVariant.Quiet,
    val onClick: () -> Unit,
)

/**
 * Verb: **Rise** — 1:1 port of `glass-dialog.tsx`.
 * Apple HIG-proportioned frosted glass dialog / alert (`rounded-[38dp]`, `px=22dp, pt=23dp, pb=14dp`,
 * `DIM = 0.3`, `TINT = 0.6`, `BLUR = 10.25dp`, `scale` spring `ω = 16, ζ = 0.6` from `0.92 -> 1.0`).
 * Supports both full-screen modal (`inline = false`) and frame-scoped overlay (`inline = true`).
 */
@Composable
fun GlassDialog(
    open: Boolean,
    onDismissRequest: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    alert: Boolean = false,
    inline: Boolean = false,
    dismissOnBackdropClick: Boolean = !alert,
    icon: (@Composable () -> Unit)? = null,
    actions: List<GlassDialogAction> = emptyList(),
    body: (@Composable ColumnScope.() -> Unit)? = null,
) {
    var mounted by remember { mutableStateOf(open) }
    val scaleSpring = remember { Spring(if (open) 1f else 0.92f, 0f) }
    var opacity by remember { mutableFloatStateOf(if (open) 1f else 0f) }

    LaunchedEffect(open) {
        if (open) {
            mounted = true
            scaleSpring.snap(0.92f)
            var lastNanos = 0L
            while (true) {
                var moving = false
                withFrameNanos { now ->
                    val dt = if (lastNanos == 0L) 1f / 60f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    lastNanos = now
                    moving = stepSpring(scaleSpring, 1f, GlassSprings.Press, dt)
                    opacity = clamp(opacity + dt / 0.2f)
                }
                if (!moving && opacity >= 1f) break
            }
        } else if (mounted) {
            val startScale = scaleSpring.x
            val startAlpha = opacity
            val start = withFrameNanos { it }
            while (true) {
                val elapsed = withFrameNanos { (it - start) / 1_000_000_000f }
                val t = clamp(elapsed / 0.15f)
                scaleSpring.x = lerp(startScale, 0.97f, t)
                opacity = lerp(startAlpha, 0f, t)
                if (t >= 1f) break
            }
            mounted = false
        }
    }

    if (!mounted) return

    val paneContent: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.3f * opacity))
                .clickable(
                    enabled = dismissOnBackdropClick,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onDismissRequest() },
            contentAlignment = Alignment.Center,
        ) {
            val maxW = if (alert) 320.dp else 448.dp
            GlassLayerBox(
                modifier = modifier
                    .padding(16.dp)
                    .widthIn(min = 260.dp, max = maxW)
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = scaleSpring.x
                        scaleY = scaleSpring.x
                        alpha = opacity
                    }
                    .shadow(
                        elevation = 28.dp,
                        shape = RoundedCornerShape(38.dp),
                        ambientColor = Color.Black.copy(alpha = 0.16f),
                        spotColor = Color.Black.copy(alpha = 0.16f),
                        clip = false,
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { /* absorb backdrop taps */ },
                material = GlassMaterial.Clear,
                tint = 0.6f,
                blur = 10.25f,
                cornerRadius = 38.dp,
                swell = false,
                pull = false,
                isButton = false,
                optics = GlassOptics.Surface,
                contentAlignment = Alignment.TopStart,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 22.dp, end = 22.dp, top = 23.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (icon != null) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(LocalContentColor.current.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                                icon()
                            }
                        }
                    }

                    Text(
                        text = title,
                        fontSize = 17.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                    )

                    if (description != null) {
                        Text(
                            text = description,
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            color = LocalContentColor.current.copy(alpha = 0.7f),
                        )
                    }

                    if (body != null) {
                        body()
                    }

                    if (actions.isNotEmpty()) {
                        val stacked = actions.size > 2
                        if (stacked) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                actions.forEach { act ->
                                    GlassDialogActionButton(act, Modifier.fillMaxWidth())
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                actions.forEach { act ->
                                    GlassDialogActionButton(act, Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (inline) {
        paneContent()
    } else {
        Dialog(
            onDismissRequest = { if (dismissOnBackdropClick) onDismissRequest() },
            properties = DialogProperties(
                dismissOnBackPress = !alert,
                dismissOnClickOutside = dismissOnBackdropClick,
                usePlatformDefaultWidth = false,
            ),
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                com.onemorethink.liquidglass.engine.LocalGlassBackdrop provides null,
                com.onemorethink.liquidglass.engine.LocalGlassCohesion provides null,
            ) {
                paneContent()
            }
        }
    }
}

@Composable
private fun GlassDialogActionButton(
    action: GlassDialogAction,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalGlassIsDark.current
    val bg = when (action.variant) {
        GlassDialogActionVariant.Quiet -> LocalContentColor.current.copy(alpha = 0.10f)
        GlassDialogActionVariant.Solid -> if (isDark) Color(0xFF0091FF) else Color(0xFF0088FF)
        GlassDialogActionVariant.Destructive -> if (isDark) Color.White.copy(alpha = 0.10f) else Color(0xFF171717).copy(alpha = 0.10f)
    }
    val fg = when (action.variant) {
        GlassDialogActionVariant.Quiet -> LocalContentColor.current
        GlassDialogActionVariant.Solid -> Color.White
        GlassDialogActionVariant.Destructive -> if (isDark) Color(0xFFFF4245) else Color(0xFFFF383C)
    }

    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .clickable(onClick = action.onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = action.label,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
        )
    }
}
