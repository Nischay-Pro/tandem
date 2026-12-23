package app.tandemforactual.ui.feature.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SecurityScreenLockTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val secrets = mutableMapOf<String, String>()
    private var turnedOn = 0
    private var storeResult = DeviceAuthResult.SUCCESS

    private fun show(
        state: AppState,
        result: DeviceAuthResult,
    ) {
        val authenticator =
            object : DeviceAuthenticator {
                override fun canStoreSecrets() = true

                override fun hasStoredSecret(id: String) = id in secrets

                override fun storeSecret(
                    id: String,
                    secret: String,
                    title: String,
                    onResult: (DeviceAuthResult) -> Unit,
                ) {
                    if (storeResult == DeviceAuthResult.SUCCESS) secrets[id] = secret
                    onResult(storeResult)
                }

                override fun deleteSecret(id: String) {
                    secrets -= id
                }

                override fun deleteAllSecrets() = secrets.clear()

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
                    SecurityScreen(state, TandemMobileSession(TandemApiClient(), null, { 0L })) { turnedOn++ }
                }
            }
        }
    }

    @Test
    fun aFailedCheckSaysWhyAndLeavesTheLockOff() {
        val state = AppState()
        show(state, DeviceAuthResult.NOT_RECOGNIZED)

        composeTestRule.onNodeWithText("Asks for your fingerprint, face or screen lock when you open Tandem").assertExists()
        composeTestRule.onNodeWithText("Biometric unlock").performClick()

        composeTestRule.onNodeWithText("Didn’t recognize you. Try again.").assertExists()
        assertFalse(state.biometricLockEnabled)
        composeTestRule.onNodeWithText("Lock after").assertDoesNotExist()
    }

    @Test
    fun theAppLockAndABudgetsBiometricsNeverSwitchEachOther() {
        val state =
            AppState().apply {
                selectedBudgetId = "b1"
                selectedBudget = "Home"
                selectedBudgetEncrypted = true
                encryptedPassword = "secret"
            }
        secrets["budget-password:b2"] = "other"
        show(state, DeviceAuthResult.SUCCESS)
        val budgetChoice = composeTestRule.onNodeWithText("Use biometrics to unlock this budget")
        composeTestRule.onNodeWithText("Lock after").assertExists()

        budgetChoice.performScrollTo().performClick()
        composeTestRule.runOnIdle {
            assertEquals(setOf("budget-password:b1", "budget-password:b2"), secrets.keys)
            assertEquals(setOf("b1"), state.biometricBudgetIds)
            assertFalse(state.biometricLockEnabled)
        }

        composeTestRule.onNodeWithText("Biometric unlock").performScrollTo().performClick()
        composeTestRule.runOnIdle {
            assertTrue(state.biometricLockEnabled)
            assertEquals(1, turnedOn)
        }
        composeTestRule.onNodeWithText("Biometric unlock").performScrollTo().performClick()
        composeTestRule.runOnIdle {
            assertFalse(state.biometricLockEnabled)
            assertEquals(setOf("budget-password:b1", "budget-password:b2"), secrets.keys, "turning the app lock off keeps saved passwords")
        }

        budgetChoice.performScrollTo().performClick()
        composeTestRule.runOnIdle {
            assertEquals(setOf("budget-password:b2"), secrets.keys)
            assertEquals(emptySet(), state.biometricBudgetIds)
        }
    }

    @Test
    fun aBudgetsBiometricsSaysWhySavingFailedButStaysSilentWhenTheCheckIsDismissed() {
        val state =
            AppState().apply {
                selectedBudgetId = "b1"
                selectedBudget = "Home"
                selectedBudgetEncrypted = true
                encryptedPassword = "secret"
            }
        show(state, DeviceAuthResult.SUCCESS)
        val budgetChoice = composeTestRule.onNodeWithText("Use biometrics to unlock this budget")
        val saveFailed = "Couldn’t save the password on this device, so this stays off. Try again."

        storeResult = DeviceAuthResult.UNAVAILABLE
        budgetChoice.performScrollTo().performClick()
        composeTestRule.onNodeWithText(saveFailed).assertExists()
        assertEquals(emptySet(), state.biometricBudgetIds)

        storeResult = DeviceAuthResult.CANCELLED
        budgetChoice.performScrollTo().performClick()
        composeTestRule.onNodeWithText(saveFailed).assertDoesNotExist()
        assertEquals(emptySet(), state.biometricBudgetIds)

        storeResult = DeviceAuthResult.LOCKED_OUT
        budgetChoice.performScrollTo().performClick()
        composeTestRule.onNodeWithText("Too many tries. Unlock your device with its screen lock, then try again.").assertExists()

        storeResult = DeviceAuthResult.UNAVAILABLE
        budgetChoice.performScrollTo().performClick()
        storeResult = DeviceAuthResult.SUCCESS
        budgetChoice.performScrollTo().performClick()
        composeTestRule.onNodeWithText(saveFailed).assertDoesNotExist()
        composeTestRule.runOnIdle { assertEquals(setOf("b1"), state.biometricBudgetIds) }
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
