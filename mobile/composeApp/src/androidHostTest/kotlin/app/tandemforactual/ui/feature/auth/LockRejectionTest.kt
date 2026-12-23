package app.tandemforactual.ui.feature.auth

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.security.DeviceAuthResult
import app.tandemforactual.ui.core.security.DeviceAuthenticator
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LockRejectionTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private class RecordingHaptics : HapticFeedback {
        val played = mutableListOf<HapticFeedbackType>()

        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            played += hapticFeedbackType
        }
    }

    private class AnsweringAuthenticator(
        private val answer: DeviceAuthResult,
    ) : DeviceAuthenticator {
        var prompts = 0

        override fun isAvailable() = true

        override fun authenticate(
            title: String,
            onResult: (DeviceAuthResult) -> Unit,
        ) {
            prompts++
            onResult(answer)
        }
    }

    private fun showLock(answer: DeviceAuthResult): Pair<RecordingHaptics, AnsweringAuthenticator> {
        val recording = RecordingHaptics()
        val authenticator = AnsweringAuthenticator(answer)
        val state = AppState().apply { biometricLockEnabled = true }
        val session = TandemMobileSession(TandemApiClient(), null, { 1_000L })
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalHapticFeedback provides recording) {
                    AppLockGate(
                        state = state,
                        mobileSession = session,
                        route = AppRoute.BUDGET,
                        authenticator = authenticator,
                        lockState = AppLockState(),
                        appInForeground = true,
                        onChooseBudget = {},
                        startupLoaded = true,
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        return recording to authenticator
    }

    @Test
    fun onlyARealRejectionShakesTheLock() {
        val shakes = DeviceAuthResult.entries.filter { it.rejectsUnlock() }

        assertEquals(listOf(DeviceAuthResult.NOT_RECOGNIZED, DeviceAuthResult.LOCKED_OUT), shakes)
    }

    @Test
    fun eachUnrecognizedUnlockRejects() {
        val (recording, authenticator) = showLock(DeviceAuthResult.NOT_RECOGNIZED)
        assertEquals(1, authenticator.prompts)
        assertEquals(listOf(HapticFeedbackType.Reject), recording.played)

        composeTestRule.onNodeWithText("Unlock").performClick()
        composeTestRule.waitForIdle()

        assertEquals(2, authenticator.prompts)
        assertEquals(listOf(HapticFeedbackType.Reject, HapticFeedbackType.Reject), recording.played)
    }

    @Test
    fun unavailableBiometricsDontReject() {
        val (recording, authenticator) = showLock(DeviceAuthResult.UNAVAILABLE)
        composeTestRule.onNodeWithText("Unlock").performClick()
        composeTestRule.waitForIdle()

        assertEquals(2, authenticator.prompts)
        assertEquals(emptyList<HapticFeedbackType>(), recording.played)
    }
}
