package com.celtaury.cura.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * Shared haptic feedback helper so button taps, toggles, and swipe thresholds
 * feel consistent and intentional across every Cura screen.
 */
@Immutable
class CuraHaptics(private val haptic: HapticFeedback) {
    fun click() = haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
    fun confirm() = haptic.performHapticFeedback(HapticFeedbackType.Confirm)
    fun reject() = haptic.performHapticFeedback(HapticFeedbackType.Reject)
    fun threshold() = haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
    fun release() = haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
    fun tick() = haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
    fun toggle(on: Boolean) = haptic.performHapticFeedback(
        if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
    )
}

@Composable
fun rememberCuraHaptics(): CuraHaptics {
    val haptic = LocalHapticFeedback.current
    return remember(haptic) { CuraHaptics(haptic) }
}
