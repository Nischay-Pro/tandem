package app.tandemforactual.ui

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
    ) {
        val mobileSession = TandemMobileSession(TandemApiClient(), null, { 0L })
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                FirstSyncScreen(state, mobileSession, navigation, onRetrySync = {}, notifications = notifications)
            }
        }
    }

    @Test
    fun turningOnAnAlertAsksForPermissionOnlyWhenNotGranted() {
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        var asked = 0
        show(state, SetupNotificationPermission(granted = false) { asked++ })

        composeTestRule
            .onNodeWithText("Upcoming bills")
            .performScrollTo()
            .assertIsOff()
            .performClick()
        composeTestRule.onNodeWithText("Upcoming bills").assertIsOn()
        assertTrue(state.upcomingBillAlerts)
        assertEquals(1, asked)
        composeTestRule.onNodeWithText("Upcoming bills").performClick()
        assertEquals(1, asked)
        composeTestRule.onNodeWithText("Overspending").performScrollTo().performClick()
        composeTestRule.onNodeWithText("New transactions to categorize").performScrollTo().performClick()
        assertTrue(state.overspendingAlerts && state.uncategorizedAlerts)
        assertEquals(3, asked)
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
