package com.onemorethink.liquidglass.engine

import kotlin.math.max
import kotlin.math.min

/**
 * Exact 1:1 port of every constant from `engine.ts` in https://github.com/bilalgursen/liquid-glass.
 * Do not tune casually — these constants define the optical & physical behavior of the kit.
 */
object GlassConstants {
    /** The lens is designed 120 units tall; every optic below is in those units. */
    const val DESIGN_HEIGHT = 120f

    /** Reference density ratio (device px per design unit of the hero slider on a typical display). */
    const val SHADER_DPR_REF = 2.27f

    /** Button swell & hover constants (`glass-layer.tsx`). */
    const val PRESS_SCALE = 1.08f
    const val HOVER_SCALE = 1.04f
    const val HOVER_GROW = 0.08f
    const val MAX_GROW_PX = 6f
    const val DROPLET_GAP = 0.25f
    const val PULSE_SECONDS = 0.16f
    const val NOD_AT = 0.15f
    const val PULSE_KICK_X = 24f
    const val PULSE_KICK_Y = 20f
}

/** Page or per-component motion tempo (`GlassTempo` in `engine.ts`). */
enum class GlassTempo {
    Default,
    Quick,
}

data class GlowConfig(
    val amount: Float = 3.55f,
    val stack: Float = 3f,
    val select: Float = 0.45f,
    val selectReach: Float = 1.6f,
    val selectSpread: Float = 1.2f,
    val selectLeave: Float = 0.5f,
    val reach: Float = 1.65f,
    val spread: Float = 3f,
    val hold: Float = 0.2f,
    val riseSpeed: Float = 60f,
    val fadeSpeed: Float = 5.5f,
    val spreadSpeed: Float = 5f,
    val cover: Float = 0.9f,
    val coverUntil: Float = 0.1f,
    val coverFadeSpeed: Float = 10f,
    val halo: Float = 0.35f,
)

/** Press flash constants (`GLOW`, `GLOW_SMALL`, `GLOW_BRIEF`, `MORPH_GLOW` in `engine.ts`). */
object GlassGlow {
    val Default = GlowConfig()
    val Small = Default.copy(reach = 0.7f, spread = 0.7f, riseSpeed = 24f, coverUntil = 0.5f)
    val Morph = Default.copy(stack = 3.5f, hold = 0.5f)
    val MorphSmall = Small.copy(stack = 3.5f, hold = 0.5f)

    fun brief(base: GlowConfig): GlowConfig = base.copy(
        hold = 0.05f,
        riseSpeed = 90f,
        fadeSpeed = 11f,
        spreadSpeed = 10f,
    )

    fun blend(small: Float, brief: Boolean = false, morph: Boolean = false): GlowConfig {
        val lo = if (morph) Morph else Default
        val hi = if (morph) MorphSmall else Small
        val mixed = when {
            small <= 0f -> lo
            small >= 1f -> hi
            else -> GlowConfig(
                amount = lerp(lo.amount, hi.amount, small),
                stack = lerp(lo.stack, hi.stack, small),
                select = lerp(lo.select, hi.select, small),
                selectReach = lerp(lo.selectReach, hi.selectReach, small),
                selectSpread = lerp(lo.selectSpread, hi.selectSpread, small),
                selectLeave = lerp(lo.selectLeave, hi.selectLeave, small),
                reach = lerp(lo.reach, hi.reach, small),
                spread = lerp(lo.spread, hi.spread, small),
                hold = lerp(lo.hold, hi.hold, small),
                riseSpeed = lerp(lo.riseSpeed, hi.riseSpeed, small),
                fadeSpeed = lerp(lo.fadeSpeed, hi.fadeSpeed, small),
                spreadSpeed = lerp(lo.spreadSpeed, hi.spreadSpeed, small),
                cover = lerp(lo.cover, hi.cover, small),
                coverUntil = lerp(lo.coverUntil, hi.coverUntil, small),
                coverFadeSpeed = lerp(lo.coverFadeSpeed, hi.coverFadeSpeed, small),
                halo = lerp(lo.halo, hi.halo, small),
            )
        }
        return if (brief) brief(mixed) else mixed
    }
}

/** Rim reflection constants (`MIRROR` in `engine.ts` lines 413-462). */
object GlassMirror {
    const val LINE = 1f
    const val BAND = 0.7f
    const val DEPTH = 0.58f
    const val FALL = 1f
    const val SOFT = 1f
    const val GAIN = 1.8f
    const val DIM = 0.65f
    const val UNDER = 0.08f
    const val UNDER_FULL = 0.24f
    const val REACH = 0.55f
    const val REACH_MIN = 24f
    const val REACH_MAX = 96f
    const val NEAR = 0.25f
    const val MID = 0.35f
    const val FAR = 0.4f
    const val BOUNCE = 0.6f
    const val TINT = 1f
    const val FADE_MS = 600f
}

/** Pointer press inner light (`LIGHT` in `engine.ts` lines 494-509). */
object GlassLight {
    var on: Boolean = true
    const val STRENGTH = 0.3f
    const val STRENGTH_DARK = 0.16f
    const val PRESS = 1f
    const val SIZE = 0.9f
    const val SIZE_MIN = 36f
    const val SIZE_MAX = 180f
    const val RISE = 0.24f
    const val RISE_BOUNCE = 0.2f
    const val FADE = 0.42f
}

/** Every core spring in the kit (`SPRINGS` in `engine.ts` lines 512-528). */
object GlassSprings {
    val Press = SpringSpec(omega = 16f, zeta = 0.6f)
    val HoverX = SpringSpec(omega = 17f, zeta = 0.42f)
    val HoverY = SpringSpec(omega = 12f, zeta = 0.34f)
    val DropletOut = SpringSpec(omega = 5f, zeta = 0.72f)
    val DropletIn = SpringSpec(omega = 13f, zeta = 0.7f)
    val BudBody = SpringSpec(omega = 9f, zeta = 0.6f)
    val BudOut = SpringSpec(omega = 10.8f, zeta = 0.75f)
    val BudIn = SpringSpec(omega = 31.46f, zeta = 1f)
    val Slide = SpringSpec(omega = 14f, zeta = 0.75f)
    val Drag = SpringSpec(omega = 40f, zeta = 0.999f)
}

/** Rubber-band pointer pull constants (`PULL` in `engine.ts` lines 541-577). */
object GlassPull {
    var on: Boolean = true
    const val SMALL_UNTIL = 72f
    const val SMALL_REACH = 4f
    const val SMALL_REACH_PER_PX = 0.15f
    const val REACH = 3f
    const val REACH_PER_PX = 0.04f
    const val REACH_MAX = 10f
    const val RESISTANCE = 0.55f
    const val FOLLOW = 0.18f
    const val FOLLOW_PER_PX = 5e-4f
    const val RELEASE = 0.5f
    const val RELEASE_BOUNCE = 0.42f
    const val STRETCH = 0.5f
    const val STRETCH_PER_SPEED = 7e-5f
    const val STRETCH_PER_DRIFT = 5e-5f
    const val SMALL_STRETCH_MAX = 0.2f
    const val STRETCH_MAX = 0.12f
    const val DRIFT_IN = 12f
    const val DRIFT_OUT = 10f
}

/** Adjacent-button liquid fusion constants (`COHESION` in `engine.ts` lines 595-619). */
object GlassCohesion {
    var on: Boolean = true
    const val REACH = 1.2f
    const val REACH_MIN = 2f
    const val REACH_MAX = 6f
    const val LIGHT = 0.07f
    const val LIGHT_FADE = 1f

    fun softness(heightDp: Float): Float {
        if (!on) return 0f
        return min(max(REACH * heightDp, REACH_MIN), max(REACH_MIN, REACH_MAX))
    }
}

/** Multi-droplet budding chain constants (`BUD` in `engine.ts` lines 630-649). */
object GlassBud {
    const val WAIT = 0.117f
    const val LEAD = 0.05f
    const val STAGGER = 0.02f
    const val FROM = 0.5f
    const val SEED = 0.35f
    const val GROWN = 0.55f
    const val GROWN_STEP = 0.05f
    const val OVERSHOOT = 0.06f
    const val SOFTNESS = 0.26f
}

/** Quick tempo multipliers (`QUICK` in `engine.ts` lines 667-674). */
object GlassQuick {
    const val STRETCH_OPEN = 2.12f
    const val STRETCH_CLOSE = 1.12f
    const val MORPH_OPEN = 3.4f
    const val MORPH_CLOSE = 2.08f
    const val MENU_OPEN = 0.4f
    const val MENU_CLOSE = 0.27f
}

/** Stretching popup physics (`GOOEY` in `engine.ts` lines 714-753). */
object GlassGooey {
    const val WEIGHT = 6f
    const val OPEN_SPEED = 11f
    const val OPEN_DAMPING = 1f
    const val CLOSE_SPEED = 26f
    const val DETACH_AT = 0.1f
    const val SNAP_SPEED = 5.6f
    const val NECK_SOFTNESS = 50f
    const val NECK_PULL = 11f
    const val KICK = 6f
    const val RECOIL_SPEED = 4f
    const val RECOIL_DAMPING = 1f
    const val TRIGGER_JOLT = 0f
    const val PANEL_JOLT = 0f
    const val TRIGGER_SAG = 6f
    const val ITEMS_AT = 0.85f
    const val ITEMS_GAP = 0.06f
    const val ITEMS_FADE = 0.22f
    const val SMALL_NECK_SOFTNESS = 14f
    const val SMALL_EDGE_FADE = 1f
    const val SMALL_EDGE_REACH = 0.5f
    const val SMALL_NECK = 0.6f
    const val SMALL_NECK_WIDE = 1.2f
}

/** Morphing popup physics (`MORPH` in `engine.ts` lines 763-839). */
object GlassMorph {
    const val OPEN_SPEED = 30f
    const val OPEN_DAMPING = 1f
    const val CROSS_SPEED = 16f
    const val CROSS_DAMPING = 0.58f
    const val PINCH = 0f
    const val CALM_SPEED = 12f
    const val CLOSE_PACE = 1.7f
    const val LABEL_OUT = 0.02f
    const val CONTENT_FADE = 0.75f
    const val LABEL_BLUR = 0f
    const val CONTENT_BLUR = 5.5f
    const val ZOOM = 1f
    const val GOOEY = 0f
    const val SOFTNESS = 40f
    const val SEED = 1f
    const val CORNERS_FROM = 0.3f
    const val WEIGHT = 8f
    const val KICK = 8f
    const val SWING_SPEED = 17.5f
    const val SWING_DAMPING = 0.6f
    const val THROW = 80f
    const val OPEN_DELAY = 0.1f
    const val DROP = 60f
    const val DROP_DELAY = 0.2f
    const val DROP_SPEED = 9f
    const val DROP_DAMPING = 1f
    const val CLOSE_DELAY = 0f
    const val CLOSE_SOFT = 1f
    const val CLOSE_SPEED = 14f
    const val CLOSE_FADE = 0.12f
    const val CLOSE_GLOW_REACH = 1f
    const val CLOSE_KICK = 1f
    const val FROST_FROM = 0f
    const val FROST_TO = 0.05f
}

/** Growing menu physics (`MENU` in `engine.ts` lines 853-889). */
object GlassMenuMotion {
    const val OPEN = 0.94f
    const val OPEN_BOUNCE = 0.18f
    const val CLOSE = 0.56f
    const val CLOSE_BOUNCE = 0.1f
    const val LEAD = 1.6f
    const val FOLLOW = 1.4f
    const val ROUND = 0.34f
    const val ROUND_FROM = 0.35f
    const val ROUND_UNTIL = 0.8f
    const val LABEL_FROM = 0.02f
    const val LABEL_TO = 0.3f
    const val LABEL_BLUR = 3f
    const val CONTENT_FROM = 0.4f
    const val CONTENT_TO = 0.9f
    const val CLOSE_FADE = 0.12f
    const val CONTENT_BLUR = 6f
    const val FROST_FROM = 0f
    const val FROST_TO = 0.3f
}
