package app.tandemforactual.ui.design.feedback

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.design.buttons.SegmentedSelector
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TandemHapticsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private class RecordingHaptics : HapticFeedback {
        val played = mutableListOf<HapticFeedbackType>()

        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            played += hapticFeedbackType
        }
    }

    @Test
    fun eachEventHasItsOwnFeel() {
        val types = HapticEvent.entries.map { it.feedbackType }

        assertEquals(types.size, types.toSet().size)
        assertEquals(HapticFeedbackType.Confirm, HapticEvent.CONFIRM.feedbackType)
        assertEquals(HapticFeedbackType.Reject, HapticEvent.REJECT.feedbackType)
    }

    @Test
    fun aResultConfirmsSuccessAndRejectsFailure() {
        val recording = RecordingHaptics()
        val haptics = TandemHaptics(recording, enabled = true)

        haptics.performResult(true)
        haptics.performResult(false)

        assertEquals(listOf(HapticFeedbackType.Confirm, HapticFeedbackType.Reject), recording.played)
    }

    @Test
    fun reducedMotionKeepsThePhoneStill() {
        val recording = RecordingHaptics()

        TandemHaptics(recording, enabled = false).perform(HapticEvent.CONFIRM)

        assertEquals(emptyList<HapticFeedbackType>(), recording.played)
    }

    @Test
    fun choosingASegmentTicks() {
        val recording = RecordingHaptics()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = false) {
                CompositionLocalProvider(LocalHapticFeedback provides recording) {
                    SegmentedSelector(listOf("Spent" to true, "Received" to false)) {}
                }
            }
        }

        composeTestRule.onNodeWithText("Received").performClick()

        assertEquals(listOf(HapticFeedbackType.SegmentTick), recording.played)
    }

    @Test
    fun reachingAGoalConfirmsOnlyWhenItIsReached() {
        val recording = RecordingHaptics()
        var reached by mutableStateOf(true)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = false) {
                CompositionLocalProvider(LocalHapticFeedback provides recording) {
                    HapticWhenReached(reached)
                }
            }
        }
        composeTestRule.waitForIdle()
        assertEquals(emptyList<HapticFeedbackType>(), recording.played)

        reached = false
        composeTestRule.waitForIdle()
        reached = true
        composeTestRule.waitForIdle()

        assertEquals(listOf(HapticFeedbackType.Confirm), recording.played)
    }
}
