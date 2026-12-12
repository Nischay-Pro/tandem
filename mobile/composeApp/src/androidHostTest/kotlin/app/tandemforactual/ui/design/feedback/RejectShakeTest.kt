package app.tandemforactual.ui.design.feedback

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
        rejected: () -> Boolean,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = reduceMotion) {
                CompositionLocalProvider(LocalHapticFeedback provides recording) {
                    Box(Modifier.size(40.dp).shakeOnReject(rejected(), shake))
                }
            }
        }
    }

    @Test
    fun aFailedUnlockShakesAndRejects() {
        val recording = RecordingHaptics()
        val shake = RejectShake()
        var rejected by mutableStateOf(false)
        showShake(reduceMotion = false, recording, shake) { rejected }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.autoAdvance = false

        rejected = true
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeBy(TandemMotion.REJECT_SHAKE_MILLIS / 3L)

        assertEquals(listOf(HapticFeedbackType.Reject), recording.played)
        assertTrue(shake.progress.value in 0.05f..0.95f)

        composeTestRule.mainClock.advanceTimeBy(TandemMotion.REJECT_SHAKE_MILLIS.toLong())
        assertEquals(1f, shake.progress.value)
        assertEquals(0f, shake.offsetFraction, 0.0001f)
    }

    @Test
    fun reducedMotionOnlyRejects() {
        val recording = RecordingHaptics()
        val shake = RejectShake()
        var rejected by mutableStateOf(false)
        showShake(reduceMotion = true, recording, shake) { rejected }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.autoAdvance = false

        rejected = true
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeBy(TandemMotion.REJECT_SHAKE_MILLIS / 3L)

        assertEquals(listOf(HapticFeedbackType.Reject), recording.played)
        assertEquals(1f, shake.progress.value)
    }

    @Test
    fun anErrorAlreadyShownOnOpenStaysStill() {
        val recording = RecordingHaptics()
        val shake = RejectShake()
        showShake(reduceMotion = false, recording, shake) { true }
        composeTestRule.waitForIdle()

        assertEquals(emptyList<HapticFeedbackType>(), recording.played)
        assertEquals(1f, shake.progress.value)
    }

    @Test
    fun theRejectHapticPlaysEvenWhenOtherHapticsAreOff() {
        val recording = RecordingHaptics()

        TandemHaptics(recording, enabled = false).performEvenWhenReduced(HapticEvent.REJECT)

        assertEquals(listOf(HapticFeedbackType.Reject), recording.played)
    }
}
