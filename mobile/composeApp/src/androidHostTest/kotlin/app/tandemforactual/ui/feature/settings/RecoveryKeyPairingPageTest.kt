package app.tandemforactual.ui.feature.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.restoreStoredSession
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
import app.tandemforactual.ui.feature.sync.SyncCenterServices
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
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
    fun theAppLockGuardsTheKeyAsText() {
        state.biometricLockEnabled = true
        authResult = DeviceAuthResult.NOT_RECOGNIZED
        show(PlanningSyncStatus.SYNCED)
        val key = formatRecoveryKey(session.planning.keyring.recoveryKey(BUDGET))

        composeTestRule.onNode(hasText("Planning recovery key") and hasClickAction()).performClick()
        composeTestRule.onNodeWithText("Key from another device").assertExists()
        composeTestRule.onNodeWithText(key).assertDoesNotExist()
        composeTestRule.onNodeWithText("Show recovery key").performClick()
        assertEquals(1, authPrompts)
        composeTestRule.onNodeWithText(key).assertDoesNotExist()

        authResult = DeviceAuthResult.SUCCESS
        composeTestRule.onNodeWithText("Show recovery key").performClick()
        composeTestRule.onNodeWithText(key).assertExists()
    }

    @Test
    fun theAppLockGuardsCopyingAndSharingTheKey() {
        state.biometricLockEnabled = true
        show(PlanningSyncStatus.SYNCED)

        composeTestRule.onNode(hasText("Save your recovery key") and hasClickAction()).performClick()
        composeTestRule.onNodeWithText("Copy key").assertDoesNotExist()
        composeTestRule.onNodeWithText("Share key").assertDoesNotExist()
        composeTestRule.onNodeWithText("Show recovery key").performClick()
        assertEquals(1, authPrompts)
        composeTestRule.onNodeWithText("Copy key").assertExists()
        composeTestRule.onNodeWithText("Share key").assertExists()
    }

    @Test
    fun withoutTheAppLockTheKeyShowsStraightAway() {
        show(PlanningSyncStatus.SYNCED)
        val key = formatRecoveryKey(session.planning.keyring.recoveryKey(BUDGET))

        composeTestRule.onNode(hasText("Planning recovery key") and hasClickAction()).performClick()
        composeTestRule.onNodeWithText(key).assertExists()
        composeTestRule.onNodeWithText("Show recovery key").assertDoesNotExist()
        assertEquals(0, authPrompts)
    }

    @Test
    fun aKeyUnderAnotherBudgetPasswordOffersNoRecoveryKey() {
        state.selectedBudgetEncrypted = true
        show(PlanningSyncStatus.NEEDS_BUDGET_PASSWORD)

        composeTestRule.onNodeWithText("Scan QR code").assertDoesNotExist()
        composeTestRule.onNodeWithText("Enter recovery key").assertDoesNotExist()
        composeTestRule.onNodeWithText("This budget doesn’t use a planning recovery key", substring = true).assertExists()
    }

    @Test
    fun syncCenterAsksForTheBudgetPasswordInstead() {
        state.selectedBudgetEncrypted = true
        val signedIn = TandemMobileSession(TandemApiClient().also { runBlocking { it.restoreStoredSession(SESSION) } }, null, { 0L })
        signedIn.planning.syncStatus = PlanningSyncStatus.NEEDS_BUDGET_PASSWORD
        var asked = 0
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SyncCenterServices(state, signedIn, onRecoveryKey = {}, onSyncPreferences = {}, onReceiptPhotos = {}) { asked++ }
            }
        }

        composeTestRule.onNodeWithText("Scan QR code").assertDoesNotExist()
        composeTestRule.onNodeWithText("Enter recovery key").assertDoesNotExist()
        composeTestRule.onNodeWithText("Needs the current budget password").performClick()
        assertEquals(1, asked)
        state.lockEditing = true
        composeTestRule.onNodeWithText("Needs the current budget password").performClick()
        assertEquals(1, asked)
    }

    @Test
    fun aKeyUnderAnOlderBudgetPasswordSaysHowToGetPastIt() {
        state.selectedBudgetEncrypted = true
        session.planning.syncStatus = PlanningSyncStatus.NEEDS_KEY_MOVE
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SyncCenterServices(state, session, onRecoveryKey = {}, onSyncPreferences = {}, onReceiptPhotos = {}, onBudgetPassword = {})
            }
        }

        composeTestRule.onNodeWithText("Planning details use an older budget password").assertExists()
        composeTestRule.onNodeWithText("If no such device is left, start over in Sync Center", substring = true).assertExists()
        composeTestRule.onNodeWithText("Enter recovery key").assertDoesNotExist()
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
    fun anEncryptedBudgetNeverOffersReplacingTheKey() {
        state.selectedBudgetEncrypted = true
        show(PlanningSyncStatus.NEEDS_RECOVERY_KEY)

        composeTestRule.onNodeWithText("Enter recovery key").performClick()
        composeTestRule.onNodeWithText("Key from another device").assertExists()
        composeTestRule.onNodeWithText("Lost a device? Replace this key").assertDoesNotExist()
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
        const val SESSION =
            """{"serverUrl":"https://actual.example","token":"t","deviceId":"d","principalId":"p","budgetIds":["budget-1"]}"""
        const val QR_DESCRIPTION = "QR code of your planning recovery key"
    }
}
