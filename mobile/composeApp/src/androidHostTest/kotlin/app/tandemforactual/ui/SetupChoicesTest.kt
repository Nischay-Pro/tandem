package app.tandemforactual.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.onboarding.FirstSyncScreen
import app.tandemforactual.ui.feature.onboarding.SetupNotificationPermission
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SetupChoicesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private fun show(
        state: AppState,
        notifications: SetupNotificationPermission?,
    ) = show(state) { notifications }

    private fun show(
        state: AppState,
        notifications: () -> SetupNotificationPermission?,
    ) {
        val mobileSession = TandemMobileSession(TandemApiClient(), null, { 0L })
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                FirstSyncScreen(state, mobileSession, navigation, onRetrySync = {}, notifications = notifications())
            }
        }
    }

    @Test
    fun anAlertTurnsOnOnlyOnceNotificationsAreAllowed() {
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        var asked = 0
        var granted by mutableStateOf(false)
        show(state) { SetupNotificationPermission(granted) { asked++ } }

        composeTestRule
            .onNodeWithText("Upcoming bills")
            .performScrollTo()
            .assertIsOff()
            .performClick()
        assertEquals(1, asked)
        composeTestRule.onNodeWithText("Upcoming bills").assertIsOff()
        assertFalse(state.upcomingBillAlerts)
        composeTestRule.onNodeWithText("Allow notifications for Tandem", substring = true).assertExists()

        composeTestRule.onNodeWithText("Overspending").performScrollTo().performClick()
        assertEquals(2, asked)
        granted = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Upcoming bills").assertIsOn()
        assertTrue(state.upcomingBillAlerts && state.overspendingAlerts)
        assertFalse(state.uncategorizedAlerts)
        composeTestRule.onNodeWithText("Allow notifications for Tandem", substring = true).assertDoesNotExist()
    }

    @Test
    fun aDeniedPermissionLeavesTheAlertOff() {
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        show(state, SetupNotificationPermission(granted = false) {})

        composeTestRule.onNodeWithText("Upcoming bills").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Upcoming bills").performClick()
        composeTestRule.onNodeWithText("Upcoming bills").assertIsOff()
        assertFalse(state.upcomingBillAlerts)
    }

    @Test
    fun grantedPermissionIsNotAskedAgainAndAutomationStartsOff() {
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        var asked = 0
        show(state, SetupNotificationPermission(granted = true) { asked++ })

        composeTestRule.onNodeWithText("Overspending").performScrollTo().performClick()
        assertEquals(0, asked)
        composeTestRule
            .onNodeWithText("Add transactions")
            .performScrollTo()
            .assertIsOff()
            .performClick()
        composeTestRule
            .onNodeWithText("Read balances")
            .performScrollTo()
            .assertIsOff()
            .performClick()
        assertTrue(state.automationWritesEnabled && state.automationReadsEnabled)
    }

    @Test
    fun withoutNotificationsOrForAnEncryptedBudgetThoseSectionsStayHidden() {
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        state.selectedBudgetEncrypted = true
        show(state, null)

        composeTestRule.onNodeWithText("Upcoming bills").assertDoesNotExist()
        composeTestRule.onNodeWithText("Add transactions").assertDoesNotExist()
    }
}
