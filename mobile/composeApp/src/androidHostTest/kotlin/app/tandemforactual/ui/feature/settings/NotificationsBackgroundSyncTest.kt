package app.tandemforactual.ui.feature.settings

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotificationsBackgroundSyncTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val state = AppState().apply { selectedBudgetId = "budget-1" }

    private fun show(supported: Boolean = true) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                NotificationsScreen(state, null, null, true, {}, backgroundSyncSupported = supported)
            }
        }
    }

    private fun row(title: String) = composeTestRule.onNodeWithText(title).performScrollTo()

    @Test
    fun alertsThatNeedBackgroundSyncWaitUntilThePersonTurnsItOnHere() {
        show()

        composeTestRule.onNodeWithText("Background sync is off. The dimmed alerts need it.").assertExists()
        composeTestRule.onNodeWithText("Schedule background sync").assertExists()
        row("Overspending alerts").assertIsNotEnabled()
        row("Rejected edit alerts").assertIsNotEnabled()
        row("Upcoming schedules").assertIsEnabled()
        row("New transactions to categorize").assertIsEnabled()
        row("Bank sync failures").assertIsEnabled()
        assertFalse(state.backgroundSyncEnabled)

        row("Schedule background sync").performClick()

        assertTrue(state.backgroundSyncEnabled)
        composeTestRule.onNodeWithText("Background sync is off", substring = true).assertDoesNotExist()
        row("Overspending alerts").assertIsEnabled().performClick()
        assertTrue(state.overspendingAlerts)
    }

    @Test
    fun anAlertLeftOnWithoutBackgroundSyncCanStillBeTurnedOff() {
        state.overspendingAlerts = true
        show()

        row("Overspending alerts").assertIsEnabled().performClick()

        assertFalse(state.overspendingAlerts)
        row("Overspending alerts").assertIsNotEnabled()
    }

    @Test
    fun aDeviceWithoutBackgroundSyncOffersOnlyWhatItCanCheckWhileOpen() {
        state.backgroundSyncEnabled = true
        show(supported = false)

        composeTestRule.onNodeWithText("Background sync isn’t available here", substring = true).assertExists()
        composeTestRule.onNodeWithText("Schedule background sync").assertDoesNotExist()
        row("Overspending alerts").assertIsNotEnabled()
        row("Upcoming schedules").assertIsEnabled()
    }
}
