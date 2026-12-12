package app.tandemforactual.ui.design.feedback

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RejectShakeTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private class RecordingHaptics : HapticFeedback {
        val played = mutableListOf<HapticFeedbackType>()

        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            played += hapticFeedbackType
        }
    }

    private fun showShake(
        reduceMotion: Boolean,
        recording: RecordingHaptics,
        shake: RejectShake,
        rejections: () -> Int,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = reduceMotion) {
                CompositionLocalProvider(LocalHapticFeedback provides recording) {
                    Box(Modifier.size(40.dp).shakeOnReject(rejections(), shake))
                }
            }
        }
    }

    /** Writes from the test thread reach composition only once the global snapshot's changes are announced. */
    private fun reject(bump: () -> Unit) {
        bump()
        Snapshot.sendApplyNotifications()
        repeat(2) { composeTestRule.mainClock.advanceTimeByFrame() }
    }

    /** Runs the shake to its end a frame at a time, returning the widest swing seen. */
    private fun widestSwing(shake: RejectShake): Float {
        var widest = 0f
        repeat(TandemMotion.REJECT_SHAKE_MILLIS / FRAME_MILLIS + 4) {
            composeTestRule.mainClock.advanceTimeByFrame()
            widest = maxOf(widest, abs(shake.offsetFraction))
        }
        return widest
    }

    @Test
    fun aFailedUnlockShakesAndRejects() {
        val recording = RecordingHaptics()
        val shake = RejectShake()
        var rejections by mutableIntStateOf(0)
        showShake(reduceMotion = false, recording, shake) { rejections }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.autoAdvance = false

        reject { rejections++ }

        assertEquals(listOf(HapticFeedbackType.Reject), recording.played)
        assertTrue(widestSwing(shake) > 0.3f)
        composeTestRule.mainClock.advanceTimeBy(TandemMotion.REJECT_SHAKE_MILLIS.toLong())
        assertEquals(1f, shake.progress.value)
        assertEquals(0f, shake.offsetFraction, 0.0001f)
    }

    @Test
    fun reducedMotionOnlyRejects() {
        val recording = RecordingHaptics()
        val shake = RejectShake()
        var rejections by mutableIntStateOf(0)
        showShake(reduceMotion = true, recording, shake) { rejections }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.autoAdvance = false

        reject { rejections++ }

        assertEquals(listOf(HapticFeedbackType.Reject), recording.played)
        assertEquals(0f, widestSwing(shake))
        assertEquals(1f, shake.progress.value)
    }

    @Test
    fun anErrorAlreadyShownOnOpenStaysStill() {
        val recording = RecordingHaptics()
        val shake = RejectShake()
        showShake(reduceMotion = false, recording, shake) { 2 }
        composeTestRule.waitForIdle()

        assertEquals(emptyList<HapticFeedbackType>(), recording.played)
        assertEquals(1f, shake.progress.value)
    }

    @Test
    fun aSecondRejectionInARowShakesAgain() {
        val recording = RecordingHaptics()
        val shake = RejectShake()
        var rejections by mutableIntStateOf(0)
        showShake(reduceMotion = false, recording, shake) { rejections }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.autoAdvance = false

        reject { rejections++ }
        assertTrue(widestSwing(shake) > 0.3f)
        composeTestRule.mainClock.advanceTimeBy(TandemMotion.REJECT_SHAKE_MILLIS * 2L)
        assertEquals(1f, shake.progress.value)

        reject { rejections++ }

        assertEquals(listOf(HapticFeedbackType.Reject, HapticFeedbackType.Reject), recording.played)
        assertTrue(widestSwing(shake) > 0.3f)
    }

    @Test
    fun theRejectHapticPlaysEvenWhenOtherHapticsAreOff() {
        val recording = RecordingHaptics()

        TandemHaptics(recording, enabled = false).performEvenWhenReduced(HapticEvent.REJECT)

        assertEquals(listOf(HapticFeedbackType.Reject), recording.played)
    }

    private companion object {
        const val FRAME_MILLIS = 16
    }
}
