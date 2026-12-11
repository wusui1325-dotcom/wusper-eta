package com.liquidglass.ui.engine

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import kotlin.math.abs
import kotlin.math.sign

/**
 * Exact spring physics presets ported from `SPRINGS` & `PULL` in `engine.ts`.
 *
 * Conversion from angular frequency `omega` and damping ratio `zeta`:
 * Compose `stiffness = omega * omega`, `dampingRatio = zeta`.
 */
object GlassSprings {
    fun <T> press(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.60f, stiffness = 256f, visibilityThreshold = visibilityThreshold)

    fun <T> hoverX(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.42f, stiffness = 289f, visibilityThreshold = visibilityThreshold)

    fun <T> hoverY(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.34f, stiffness = 144f, visibilityThreshold = visibilityThreshold)

    /** A droplet separating from the body: slow, one small overshoot. */
    fun <T> dropletOut(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.72f, stiffness = 25f, visibilityThreshold = visibilityThreshold)

    /** The droplet melting back in when pressed or released. */
    fun <T> dropletIn(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.70f, stiffness = 169f, visibilityThreshold = visibilityThreshold)

    /** Multi-droplet budding chain (used by GlassSearch & GlassInput). */
    fun <T> budBody(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.60f, stiffness = 81f, visibilityThreshold = visibilityThreshold)

    fun <T> budOut(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.75f, stiffness = 116.64f, visibilityThreshold = visibilityThreshold)

    fun <T> budIn(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 1.0f, stiffness = 989.73f, visibilityThreshold = visibilityThreshold)

    /** A lens sliding to the newly selected tab/option. */
    fun <T> slide(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.75f, stiffness = 196f, visibilityThreshold = visibilityThreshold)

    /** A dragged lens tracking the user's finger. */
    fun <T> drag(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.999f, stiffness = 1600f, visibilityThreshold = visibilityThreshold)

    /** Gel-like release bounce after rubber-band pull. */
    fun <T> release(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.58f, stiffness = 210f, visibilityThreshold = visibilityThreshold)

    /**
     * Rubber-band resistance curve from `PULL` (`resistance = 0.55`).
     * Maps raw drag distance `deltaPx` into a bounded displacement up to `maxReachPx`.
     */
    fun rubberBand(deltaPx: Float, maxReachPx: Float = 10f, resistance: Float = 0.55f): Float {
        if (deltaPx == 0f || maxReachPx <= 0f) return 0f
        val d = abs(deltaPx)
        val damped = (1f - 1f / (d * resistance / maxReachPx + 1f)) * maxReachPx
        return damped * sign(deltaPx)
    }
}
