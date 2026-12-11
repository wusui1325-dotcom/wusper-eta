package com.onemorethink.liquidglass.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemorethink.liquidglass.engine.GlassLayerBox
import com.onemorethink.liquidglass.engine.GlassMaterial
import com.onemorethink.liquidglass.engine.GlassOptics
import com.onemorethink.liquidglass.engine.GlassTempo
import com.onemorethink.liquidglass.engine.LocalGlassTempo
import com.onemorethink.liquidglass.engine.Spring
import com.onemorethink.liquidglass.engine.clamp
import com.onemorethink.liquidglass.engine.rememberGlassLayerState
import com.onemorethink.liquidglass.engine.stepMassSpring

enum class GlassAccordionVariant {
    Pills,
    Tiles,
}

data class GlassAccordionItemData(
    val id: String,
    val title: String,
    val content: String,
)

/**
 * Verb: **Expand / Part** — 1:1 port of `glass-accordion.tsx`.
 * - `Pills`: compact `56dp` pills (`rounded-[28dp]`) that morph into a frosted glass card
 *   accompanied by `36dp` Previous / Next / Close `GlassButton` discs.
 * - `Tiles`: stacked block of frosted tiles that physically part (`GAP = 10dp`, `CORNER = 18dp`)
 *   on Euler sub-stepped springs (`stiffness = 300`, `bounce = 20 / flat = 35`) while the answer
 *   clears from a `2dp` blur (`300ms cubic-bezier(0.22,1,0.36,1)`).
 */
@Composable
fun GlassAccordion(
    items: List<GlassAccordionItemData>,
    modifier: Modifier = Modifier,
    variant: GlassAccordionVariant = GlassAccordionVariant.Pills,
    multiple: Boolean = false,
    initialOpenIds: Set<String> = emptySet(),
    tempo: GlassTempo = LocalGlassTempo.current,
) {
    var openIds by remember { mutableStateOf(initialOpenIds) }

    fun toggle(id: String) {
        openIds = if (id in openIds) {
            openIds - id
        } else {
            if (multiple) openIds + id else setOf(id)
        }
    }

    when (variant) {
        GlassAccordionVariant.Pills -> {
            val activeIndex = items.indexOfFirst { it.id in openIds }
            val openDur = if (tempo == GlassTempo.Quick) 300 else 450
            val morphEase = remember { CubicBezierEasing(0.645f, 0.045f, 0.355f, 1f) }

            Row(
                modifier = modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items.forEach { item ->
                        val isOpen = item.id in openIds
                        val layerState = rememberGlassLayerState()
                        LaunchedEffect(isOpen) {
                            if (isOpen) layerState.lightChoice()
                        }

                        GlassLayerBox(
                            modifier = Modifier
                                .widthIn(max = 400.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { toggle(item.id) },
                            material = GlassMaterial.Clear,
                            tint = 0.6f,
                            blur = 10.25f,
                            cornerRadius = 28.dp,
                            swell = false,
                            pull = false,
                            isButton = false,
                            optics = GlassOptics.Surface,
                            state = layerState,
                            contentAlignment = Alignment.TopStart,
                        ) {
                            Column(
                                modifier = Modifier.padding(
                                    start = if (isOpen) 24.dp else 14.dp,
                                    end = if (isOpen) 24.dp else 28.dp,
                                    top = if (isOpen) 22.dp else 14.dp,
                                    bottom = if (isOpen) 22.dp else 14.dp,
                                ),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    if (!isOpen) {
                                        Icon(
                                            imageVector = Icons.Rounded.AddCircleOutline,
                                            contentDescription = null,
                                            modifier = Modifier.size(26.dp),
                                        )
                                    }
                                    Text(
                                        text = item.title,
                                        fontSize = 16.sp,
                                        fontWeight = if (isOpen) FontWeight.SemiBold else FontWeight.Medium,
                                    )
                                }

                                AnimatedVisibility(
                                    visible = isOpen,
                                    enter = expandVertically(tween(openDur, easing = morphEase)) + fadeIn(tween(openDur, delayMillis = 100)),
                                    exit = shrinkVertically(tween(openDur, easing = morphEase)) + fadeOut(tween(150)),
                                ) {
                                    Text(
                                        text = item.content,
                                        fontSize = 15.sp,
                                        lineHeight = 22.sp,
                                        color = LocalContentColor.current.copy(alpha = 0.78f),
                                        modifier = Modifier.padding(top = 10.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Prev / Next / Close floating GlassButton discs (`size-9`, 36dp)
                AnimatedVisibility(
                    visible = activeIndex >= 0,
                    enter = fadeIn(tween(200)),
                    exit = fadeOut(tween(150)),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassButton(
                            onClick = {
                                val prev = (activeIndex - 1 + items.size) % items.size
                                openIds = setOf(items[prev].id)
                            },
                            size = GlassButtonSize.Sm,
                            pull = false,
                            modifier = Modifier.size(36.dp),
                            icon = { Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Previous", modifier = Modifier.size(20.dp)) },
                        )
                        GlassButton(
                            onClick = {
                                val next = (activeIndex + 1) % items.size
                                openIds = setOf(items[next].id)
                            },
                            size = GlassButtonSize.Sm,
                            pull = false,
                            modifier = Modifier.size(36.dp),
                            icon = { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Next", modifier = Modifier.size(20.dp)) },
                        )
                        GlassButton(
                            onClick = { openIds = emptySet() },
                            size = GlassButtonSize.Sm,
                            pull = false,
                            modifier = Modifier.size(36.dp),
                            icon = { Icon(Icons.Rounded.Close, contentDescription = "Close", modifier = Modifier.size(18.dp)) },
                        )
                    }
                }
            }
        }

        GlassAccordionVariant.Tiles -> {
            val stiffness = if (tempo == GlassTempo.Quick) 545f else 300f
            val bounceDamping = if (tempo == GlassTempo.Quick) 35f else 20f
            val flatDamping = if (tempo == GlassTempo.Quick) 47f else 35f

            Column(modifier = modifier.fillMaxWidth()) {
                items.forEachIndexed { idx, item ->
                    val isOpen = item.id in openIds
                    val prevOpen = idx > 0 && items[idx - 1].id in openIds
                    val nextOpen = idx < items.lastIndex && items[idx + 1].id in openIds
                    val topFree = idx == 0 || isOpen || prevOpen
                    val bottomFree = idx == items.lastIndex || isOpen || nextOpen

                    val layerState = rememberGlassLayerState()
                    val gapTopSpring = remember { Spring(0f, 0f) }
                    val gapBotSpring = remember { Spring(0f, 0f) }
                    val topCornerSpring = remember { Spring(if (topFree) 18f else 0f, 0f) }
                    val botCornerSpring = remember { Spring(if (bottomFree) 18f else 0f, 0f) }

                    var gapTop by remember { mutableFloatStateOf(0f) }
                    var gapBot by remember { mutableFloatStateOf(0f) }
                    var topR by remember { mutableFloatStateOf(if (topFree) 18f else 0f) }
                    var botR by remember { mutableFloatStateOf(if (bottomFree) 18f else 0f) }

                    val targetTopGap = if (isOpen && idx > 0) 10f else 0f
                    val targetBotGap = if (isOpen && idx < items.lastIndex) 10f else 0f
                    val targetTopR = if (topFree) 18f else 2f
                    val targetBotR = if (bottomFree) 18f else 2f

                    LaunchedEffect(isOpen) {
                        if (isOpen) layerState.lightChoice()
                    }

                    LaunchedEffect(targetTopGap, targetBotGap, targetTopR, targetBotR, stiffness) {
                        var lastNanos = 0L
                        while (true) {
                            var moving = false
                            withFrameNanos { now ->
                                val dt = if (lastNanos == 0L) 1f / 60f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                                lastNanos = now
                                val damp = if (isOpen) bounceDamping else flatDamping
                                if (stepMassSpring(gapTopSpring, targetTopGap, stiffness, damp, 1f, dt)) moving = true
                                if (stepMassSpring(gapBotSpring, targetBotGap, stiffness, damp, 1f, dt)) moving = true
                                if (stepMassSpring(topCornerSpring, targetTopR, stiffness, flatDamping, 1f, dt)) moving = true
                                if (stepMassSpring(botCornerSpring, targetBotR, stiffness, flatDamping, 1f, dt)) moving = true
                                gapTop = gapTopSpring.x.coerceAtLeast(0f)
                                gapBot = gapBotSpring.x.coerceAtLeast(0f)
                                topR = topCornerSpring.x.coerceAtLeast(0f)
                                botR = botCornerSpring.x.coerceAtLeast(0f)
                            }
                            if (!moving) break
                        }
                    }

                    val chevronRot by animateFloatAsState(
                        targetValue = if (isOpen) 180f else 0f,
                        animationSpec = tween(200),
                        label = "tileChevron",
                    )
                    val answerAlpha by animateFloatAsState(
                        targetValue = if (isOpen) 1f else 0f,
                        animationSpec = tween(300, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
                        label = "tileAnswerAlpha",
                    )
                    val answerBlur by animateDpAsState(
                        targetValue = if (isOpen) 0.dp else 2.dp,
                        animationSpec = tween(300, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
                        label = "tileAnswerBlur",
                    )

                    Spacer(Modifier.height(gapTop.dp))
                    GlassLayerBox(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { toggle(item.id) },
                        material = GlassMaterial.Clear,
                        tint = 0.6f,
                        blur = 10.25f,
                        cornersDp = floatArrayOf(topR, topR, botR, botR),
                        swell = false,
                        pull = false,
                        isButton = false,
                        optics = GlassOptics.Surface,
                        state = layerState,
                        contentAlignment = Alignment.TopStart,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = item.title,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .alpha(0.6f)
                                        .graphicsLayer { rotationZ = chevronRot },
                                )
                            }

                            AnimatedVisibility(
                                visible = isOpen,
                                enter = expandVertically(tween(320, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f))),
                                exit = shrinkVertically(tween(240, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f))),
                            ) {
                                Text(
                                    text = item.content,
                                    fontSize = 15.sp,
                                    lineHeight = 22.sp,
                                    color = LocalContentColor.current.copy(alpha = 0.72f),
                                    modifier = Modifier
                                        .padding(top = 8.dp, bottom = 4.dp)
                                        .alpha(answerAlpha)
                                        .then(if (answerBlur > 0.2.dp) Modifier.blur(answerBlur) else Modifier),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(gapBot.dp))
                }
            }
        }
    }
}
