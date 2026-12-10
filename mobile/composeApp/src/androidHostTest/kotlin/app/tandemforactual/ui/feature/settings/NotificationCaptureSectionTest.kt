package app.tandemforactual.ui.feature.settings

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.core.automation.NotificationAccess
import app.tandemforactual.ui.core.automation.NotificationSourceApp
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotificationCaptureSectionTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private class FakeAccess(
        var allowed: Boolean = false,
    ) : NotificationAccess {
        var opened = 0
        val updates = mutableListOf<Boolean>()

        override fun granted(): Boolean = allowed

        override fun openSettings() {
            opened++
        }

        override fun apps(): List<NotificationSourceApp> =
            listOf(NotificationSourceApp("com.bank.app", "My Bank"), NotificationSourceApp("com.wallet.app", "Wallet"))

        override fun update(enabled: Boolean) {
            updates += enabled
        }
    }

    private fun show(
        state: AppState,
        access: NotificationAccess,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                NotificationCaptureSection(state, access)
            }
        }
    }

    @Test
    fun captureStaysOffUntilTheDisclosureIsAccepted() {
        val state = AppState()
        val access = FakeAccess()
        show(state, access)

        composeTestRule.onNodeWithText("Read payment notifications").assertIsOff().performClick()
        composeTestRule.onNodeWithText("never the notification’s text", substring = true).assertExists()
        assertFalse(state.notificationCaptureEnabled)
        composeTestRule.onNodeWithText("Not now").performClick()
        composeTestRule.waitForIdle()
        assertFalse(state.notificationCaptureEnabled)
        assertEquals(0, access.opened)
        composeTestRule.onNodeWithText("Read payment notifications").assertIsOff()
    }

    @Test
    fun agreeingTurnsCaptureOnOpensAndroidSettingsAndThenTheAppPicker() {
        val state = AppState()
        val access = FakeAccess()
        show(state, access)

        composeTestRule.onNodeWithText("Read payment notifications").performClick()
        composeTestRule.onNodeWithText("Agree and continue").performClick()
        composeTestRule.waitForIdle()
        assertTrue(state.notificationCaptureEnabled)
        assertEquals(1, access.opened)
        assertTrue(access.updates.last())

        composeTestRule.onNodeWithText("My Bank").assertIsOff().performClick()
        assertEquals("com.bank.app", state.notificationCaptureApps)
        composeTestRule.onNodeWithText("My Bank").assertIsOn()
        composeTestRule.onNodeWithText("Wallet").assertIsOff()
    }

    @Test
    fun revokedAccessIsShownWithAWayBack() {
        val state =
            AppState().apply {
                notificationCaptureEnabled = true
                notificationCaptureApps = "com.bank.app,com.wallet.app"
            }
        val access = FakeAccess(allowed = false)
        show(state, access)

        composeTestRule.onNodeWithText("Read payment notifications").assertIsOn()
        composeTestRule.onNodeWithText("2 apps").assertExists()
        composeTestRule.onNodeWithText("Notification access is off", substring = true).assertExists()
        composeTestRule.onNodeWithText("Allow access").performClick()
        assertEquals(1, access.opened)
    }

    @Test
    fun grantedAccessShowsNoWarningAndTurningOffStopsListening() {
        val state = AppState().apply { notificationCaptureEnabled = true }
        val access = FakeAccess(allowed = true)
        show(state, access)

        composeTestRule.onNodeWithText("None chosen").assertExists()
        composeTestRule.onNodeWithText("Notification access is off", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Read payment notifications").performClick()
        composeTestRule.waitForIdle()
        assertFalse(state.notificationCaptureEnabled)
        assertFalse(access.updates.last())
        composeTestRule.onNodeWithText("Apps to read").assertDoesNotExist()
    }

    @Test
    fun theSampleBudgetCannotTurnCaptureOn() {
        val state = AppState().apply { selectedBudgetId = "demo-envelope" }
        show(state, FakeAccess())

        composeTestRule.onNodeWithText("Read payment notifications").assertIsOff().assertIsNotEnabled()
        composeTestRule.onNodeWithText("Not available with sample data").assertExists()
    }
}
