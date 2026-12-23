package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.core.platform.CameraAccess
import app.tandemforactual.ui.core.platform.CameraAccessStatus
import app.tandemforactual.ui.core.session.RecoveryKeyScan
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.recovery_key_scan_newer
import app.tandemforactual.ui.generated.resources.recovery_key_scan_not_key
import app.tandemforactual.ui.generated.resources.recovery_key_scan_other_budget
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RecoveryKeyScanTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var requests = 0

    private fun show(status: CameraAccessStatus): (CameraAccessStatus) -> Unit {
        var current by mutableStateOf(status)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ScanRecoveryKeyBody(CameraAccess(current) { requests++ }, "budget-1") {}
            }
        }
        return { current = it }
    }

    @Test
    fun theCameraIsAskedForOnlyAfterSayingWhy() {
        show(CameraAccessStatus.ASK)

        composeTestRule.onNodeWithText("Tandem uses the camera only to read the QR code", substring = true).assertExists()
        composeTestRule.onNodeWithText("Nothing is recorded or kept.", substring = true).assertExists()
        assertEquals(0, requests)
        composeTestRule.onNodeWithText("Allow camera").performClick()
        assertEquals(1, requests)
    }

    @Test
    fun aTurnedDownCameraPointsToSettingsAndTyping() {
        val change = show(CameraAccessStatus.ASK)
        composeTestRule.runOnIdle { change(CameraAccessStatus.DENIED) }

        composeTestRule.onNodeWithText("Camera access is off. Turn it on, or enter the key.", substring = true).assertExists()
        composeTestRule.onNodeWithText("Allow camera").assertDoesNotExist()
        composeTestRule.onNodeWithText("Open settings").performClick()
        assertEquals(1, requests)
    }

    @Test
    fun aDeviceWithoutACameraSaysSo() {
        show(CameraAccessStatus.UNAVAILABLE)

        composeTestRule.onNodeWithText("No usable camera. Enter the recovery key instead.", substring = true).assertExists()
        composeTestRule.onNodeWithText("Allow camera").assertDoesNotExist()
    }

    @Test
    fun theSheetAlwaysOffersTypingTheKey() {
        var typed = false
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ScanRecoveryKeySheet(true, "budget-1", onKey = {}, onEnterInstead = { typed = true }, onDismiss = {})
            }
        }

        composeTestRule.onNodeWithText("Scan the recovery key").assertExists()
        composeTestRule.onNodeWithText("Enter recovery key instead").performClick()
        assertEquals(true, typed)
    }

    @Test
    fun eachRejectedCodeSaysWhy() {
        assertNull(scanProblem(RecoveryKeyScan.Key(ByteArray(32))))
        assertEquals(Res.string.recovery_key_scan_other_budget, scanProblem(RecoveryKeyScan.OtherBudget))
        assertEquals(Res.string.recovery_key_scan_newer, scanProblem(RecoveryKeyScan.NewerVersion))
        assertEquals(Res.string.recovery_key_scan_not_key, scanProblem(RecoveryKeyScan.NotRecoveryKey))
    }
}
