package app.tandemforactual.ui.feature.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.security.DeviceAuthResult
import app.tandemforactual.ui.core.security.DeviceAuthenticator
import app.tandemforactual.ui.core.security.LocalDeviceAuthenticator
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.formatRecoveryKey
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.core.state.RecoveryKeyRequest
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RecoveryKeyPairingPageTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private val session = TandemMobileSession(TandemApiClient(), null, { 0L })
    private var authResult = DeviceAuthResult.SUCCESS
    private var authPrompts = 0

    private val authenticator =
        object : DeviceAuthenticator {
            override fun isAvailable() = true

            override fun authenticate(
                title: String,
                onResult: (DeviceAuthResult) -> Unit,
            ) {
                authPrompts++
                onResult(authResult)
            }
        }

    private fun show(status: PlanningSyncStatus) {
        session.planning.syncStatus = status
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalDeviceAuthenticator provides authenticator) {
                    PlanningRecoveryKeyScreen(state, session)
                }
            }
        }
    }

    private fun qrCode() = composeTestRule.onNodeWithContentDescription(QR_DESCRIPTION)

    @Test
    fun theQrCodeShowsOnlyAfterConfirmingWithoutTheAppLock() {
        show(PlanningSyncStatus.SYNCED)

        composeTestRule.onNode(hasText("Show as QR") and hasClickAction()).performClick()
        composeTestRule.onNodeWithText("Anyone who sees this code can open your planning details", substring = true).assertExists()
        qrCode().assertDoesNotExist()

        composeTestRule.onNodeWithText("Show QR code").performClick()
        qrCode().assertExists()
        assertEquals(0, authPrompts)
        val groupedKey = formatRecoveryKey(session.planning.keyring.recoveryKey(BUDGET))
        composeTestRule.onNodeWithText(groupedKey).assertDoesNotExist()
        composeTestRule.onNodeWithText("Or enter the key manually").performClick()
        composeTestRule.onNodeWithText(groupedKey).assertExists()
    }

    @Test
    fun theAppLockGuardsTheQrCode() {
        state.biometricLockEnabled = true
        authResult = DeviceAuthResult.NOT_RECOGNIZED
        show(PlanningSyncStatus.SYNCED)

        composeTestRule.onNode(hasText("Show as QR") and hasClickAction()).performClick()
        composeTestRule.onNodeWithText("Show QR code").performClick()
        assertEquals(1, authPrompts)
        composeTestRule.onNodeWithText("Didn’t recognize you. Try again.").assertExists()
        qrCode().assertDoesNotExist()

        authResult = DeviceAuthResult.SUCCESS
        composeTestRule.onNodeWithText("Show QR code").performClick()
        qrCode().assertExists()
    }

    @Test
    fun aDeviceThatNeedsAKeyIsOfferedScanningOrTyping() {
        show(PlanningSyncStatus.NEEDS_RECOVERY_KEY)

        composeTestRule.onNodeWithText("Show as QR").assertDoesNotExist()
        composeTestRule.onNodeWithText("Enter recovery key").assertExists()
        composeTestRule.onNodeWithText("Scan QR code").performClick()
        composeTestRule.onNodeWithText("Scan the recovery key").assertExists()

        composeTestRule.onNodeWithText("Enter recovery key instead").performClick()
        composeTestRule.onNodeWithText("Key from another device").assertExists()
        composeTestRule.onNodeWithText("Scan the recovery key").assertDoesNotExist()
    }

    @Test
    fun anEncryptedBudgetOffersTheKeyOnlyWhileItsSharedKeyNeedsOne() {
        state.selectedBudgetEncrypted = true
        show(PlanningSyncStatus.NEEDS_RECOVERY_KEY)

        composeTestRule.onNodeWithText("Scan QR code").assertExists()
        composeTestRule.onNodeWithText("Enter recovery key").assertExists()
        composeTestRule.onNodeWithText("Save your recovery key").assertDoesNotExist()

        composeTestRule.runOnIdle { session.planning.syncStatus = PlanningSyncStatus.SYNCED }
        composeTestRule.onNodeWithText("Scan QR code").assertDoesNotExist()
        composeTestRule.onNodeWithText("Show as QR").assertDoesNotExist()
    }

    @Test
    fun aRequestFromANoticeOpensItsSheetOnce() {
        state.recoveryKeyRequest = RecoveryKeyRequest.ENTER
        show(PlanningSyncStatus.NEEDS_RECOVERY_KEY)

        composeTestRule.onNodeWithText("Key from another device").assertExists()
        composeTestRule.runOnIdle { assertNull(state.recoveryKeyRequest) }
    }

    @Test
    fun aScanRequestOpensTheScanner() {
        state.recoveryKeyRequest = RecoveryKeyRequest.SCAN
        show(PlanningSyncStatus.NEEDS_RECOVERY_KEY)

        composeTestRule.onNodeWithText("Scan the recovery key").assertExists()
        composeTestRule.onNodeWithText("Enter recovery key instead").assertExists()
    }

    private companion object {
        const val BUDGET = "budget-1"
        const val QR_DESCRIPTION = "QR code of your planning recovery key"
    }
}
