package com.eren.muzik.ui.gesture

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/** Yalnız sistem sabitleri; kullanıcının dokunma titreşimi kapalıysa sistem kendisi susar. */
class Haptics(private val view: View) {
    fun click() = play(HapticFeedbackConstants.CONTEXT_CLICK)
    fun confirm() = play(HapticFeedbackConstants.CONFIRM)
    fun reject() = play(HapticFeedbackConstants.REJECT)
    fun tick() = play(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK)
    fun edge() = play(HapticFeedbackConstants.SEGMENT_TICK)
    fun longPress() = play(HapticFeedbackConstants.LONG_PRESS)

    /** "Bırakırsan olacak" ve vazgeçme. */
    fun threshold(passed: Boolean) = play(
        if (passed) HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE else HapticFeedbackConstants.GESTURE_THRESHOLD_DEACTIVATE,
    )

    private fun play(constant: Int) {
        view.performHapticFeedback(constant)
    }
}

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    return remember(view) { Haptics(view) }
}
