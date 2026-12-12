@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.feedback

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import app.tandemforactual.ui.design.theme.tandemReduceMotion

/** The moments Tandem answers with a haptic, each with one feel so the same kind of action always feels the same. */
internal enum class HapticEvent {
    /** A tab, toggle, keypad key, segment or pill was chosen. */
    SELECTION,

    /** A long press started selecting rows or picked up a row to drag. */
    LONG_PRESS,

    /** A gesture crossed the point where letting go acts: pull to refresh, swipe to delete. */
    THRESHOLD,

    /** A save, assignment, move or reconciliation went through. */
    CONFIRM,

    /** A save was refused. */
    REJECT,
}

internal val HapticEvent.feedbackType: HapticFeedbackType
    get() =
        when (this) {
            HapticEvent.SELECTION -> HapticFeedbackType.SegmentTick
            HapticEvent.LONG_PRESS -> HapticFeedbackType.LongPress
            HapticEvent.THRESHOLD -> HapticFeedbackType.GestureThresholdActivate
            HapticEvent.CONFIRM -> HapticFeedbackType.Confirm
            HapticEvent.REJECT -> HapticFeedbackType.Reject
        }

/** Plays [HapticEvent]s, staying still while motion is reduced. */
@Stable
internal class TandemHaptics(
    private val feedback: HapticFeedback,
    private val enabled: Boolean,
) {
    fun perform(event: HapticEvent) {
        if (enabled) feedback.performHapticFeedback(event.feedbackType)
    }

    /** Plays [event] even while motion is reduced, where the haptic stands in for motion the screen leaves out. */
    fun performEvenWhenReduced(event: HapticEvent) = feedback.performHapticFeedback(event.feedbackType)

    /** Confirms a save, assignment or move that went through, or rejects one that didn't. */
    fun performResult(succeeded: Boolean) = perform(if (succeeded) HapticEvent.CONFIRM else HapticEvent.REJECT)
}

@Composable
internal fun rememberTandemHaptics(): TandemHaptics {
    val feedback = LocalHapticFeedback.current
    val reduceMotion = tandemReduceMotion
    return remember(feedback, reduceMotion) { TandemHaptics(feedback, enabled = !reduceMotion) }
}

/** Plays [event] each time [reached] turns true, but not when it's already true on first show. */
@Composable
internal fun HapticWhenReached(
    reached: Boolean,
    event: HapticEvent = HapticEvent.CONFIRM,
) {
    val haptics = rememberTandemHaptics()
    val last = remember { booleanArrayOf(reached) }
    SideEffect {
        if (reached && !last[0]) haptics.perform(event)
        last[0] = reached
    }
}
