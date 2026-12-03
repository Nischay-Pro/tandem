package app.tandemforactual.ui.feature.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.security.AppLockDelay
import app.tandemforactual.ui.core.security.BiometricKind
import app.tandemforactual.ui.core.security.DeviceAuthResult
import app.tandemforactual.ui.core.security.DeviceAuthenticator
import app.tandemforactual.ui.core.security.LocalDeviceAuthenticator
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SecurityScreenLockTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(
        state: AppState,
        result: DeviceAuthResult,
    ) {
        val authenticator =
            object : DeviceAuthenticator {
                override fun isAvailable() = true

                override fun biometricKind() = BiometricKind.FINGERPRINT

                override fun authenticate(
                    title: String,
                    onResult: (DeviceAuthResult) -> Unit,
                ) = onResult(result)
            }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalDeviceAuthenticator provides authenticator) {
                    SecurityScreen(state, TandemMobileSession(TandemApiClient(), null, { 0L }))
                }
            }
        }
    }

    @Test
    fun aFailedCheckSaysWhyAndLeavesTheLockOff() {
        val state = AppState()
        show(state, DeviceAuthResult.NOT_RECOGNIZED)

        composeTestRule.onNodeWithText("Unlock with your fingerprint").assertExists()
        composeTestRule.onNodeWithText("Biometric unlock").performClick()

        composeTestRule.onNodeWithText("Didn’t recognize you. Try again.").assertExists()
        assertFalse(state.biometricLockEnabled)
        composeTestRule.onNodeWithText("Lock after").assertDoesNotExist()
    }

    @Test
    fun theLockDelayIsChosenOnceBiometricUnlockIsOn() {
        val state = AppState().apply { biometricLockEnabled = true }
        show(state, DeviceAuthResult.SUCCESS)

        composeTestRule.onNodeWithText("Lock after").assertExists()
        composeTestRule.onNodeWithContentDescription("5 min").performClick()

        assertEquals(AppLockDelay.FIVE_MINUTES, state.appLockDelay)
    }
}
