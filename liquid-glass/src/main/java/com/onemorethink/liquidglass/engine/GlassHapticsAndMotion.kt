package com.onemorethink.liquidglass.engine

import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView

/**
 * Global toggle for subtle tactile haptic feedback across all Liquid Glass interactive components
 * (buttons, tabs scrubbing, switches, checkboxes, slider detents, date reel wheel, slide-to-confirm).
 */
val LocalGlassHapticsEnabled = compositionLocalOf { true }

/**
 * Global accessibility flag respecting Android's system "Remove Animations" (`ANIMATOR_DURATION_SCALE == 0`)
 * or an explicit user preference. When `true`, high-motion effects (marquee badges, carousel autoplay,
 * whole-screen distortion waves) switch to calm, accessible transitions without removing visual clarity.
 */
val LocalGlassReducedMotion = compositionLocalOf { false }

enum class GlassHapticKind {
    /** Crisp subtle tap (buttons, chips, menu items). */
    Tap,
    /** Mechanical switch/checkbox flip confirmation. */
    Toggle,
    /** Light mechanical detent tick (tab crossing, date reel slot, slider notch). */
    Tick,
    /** Positive completion pulse (slide-to-confirm success, action button done). */
    Confirm,
    /** Firm threshold cue (crossing slide-to-confirm commit threshold). */
    Threshold,
}

@Stable
class GlassHapticPerformer(
    private val enabled: Boolean,
    private val perform: (GlassHapticKind) -> Unit,
) {
    fun fire(kind: GlassHapticKind) {
        if (enabled) perform(kind)
    }
}

/**
 * Remembers a lightweight zero-permission native Android haptic performer backed by
 * `View.performHapticFeedback` with API-level safe constants across Android 8–15 (API 26–35).
 */
@Composable
fun rememberGlassHaptics(): GlassHapticPerformer {
    val enabled = LocalGlassHapticsEnabled.current
    val view = LocalView.current
    return remember(enabled, view) {
        GlassHapticPerformer(enabled = enabled) { kind ->
            val code = when (kind) {
                GlassHapticKind.Tap ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        HapticFeedbackConstants.VIRTUAL_KEY
                    } else {
                        HapticFeedbackConstants.KEYBOARD_TAP
                    }
                GlassHapticKind.Toggle ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        HapticFeedbackConstants.TOGGLE_ON
                    } else {
                        HapticFeedbackConstants.CONTEXT_CLICK
                    }
                GlassHapticKind.Tick -> HapticFeedbackConstants.CLOCK_TICK
                GlassHapticKind.Confirm ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        HapticFeedbackConstants.CONFIRM
                    } else {
                        HapticFeedbackConstants.CONTEXT_CLICK
                    }
                GlassHapticKind.Threshold ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        HapticFeedbackConstants.TEXT_HANDLE_MOVE
                    } else {
                        HapticFeedbackConstants.CLOCK_TICK
                    }
            }
            view.performHapticFeedback(code)
        }
    }
}

/**
 * Reads Android's system `Settings.Global.ANIMATOR_DURATION_SCALE` so Liquid Glass automatically
 * adapts when the user enables "Remove animations" in Android Accessibility settings.
 */
@Composable
fun rememberSystemReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
            scale <= 0.01f
        } catch (_: Throwable) {
            false
        }
    }
}
