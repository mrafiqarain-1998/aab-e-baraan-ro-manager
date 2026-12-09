package com.example.util

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Lightweight, subtle haptic feedback helpers for key user actions:
 * - Save / Confirm: crisp confirmation pulse
 * - Filter / Selection: ultra-light tick
 * - Delete / Destructive: gentle warning pulse
 */
object AppHaptics {
    fun performSave(view: View) {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        view.performHapticFeedback(code)
    }

    fun performFilter(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun performDelete(view: View) {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        view.performHapticFeedback(code)
    }
}
