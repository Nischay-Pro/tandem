package app.tandemforactual.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.BudgetSelectionSnapshot
import app.tandemforactual.ui.core.ui.DevicePermission
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.onboarding.FirstSyncScreen
import app.tandemforactual.ui.feature.onboarding.PermissionsStepScreen
import app.tandemforactual.ui.feature.settings.PermissionsScreen
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.permissions_notifications
import app.tandemforactual.ui.generated.resources.permissions_notifications_reason
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.Lucide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SetupChoicesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var openedRoute: AppRoute? = null
    private var wentBack = false

    private val navigation =
        AppNavigation(
            open = { openedRoute = it },
            reset = {},
            replaceTop = {},
            newTransaction = {},
            selectTab = {},
            back = { wentBack = true },
            backToList = {},
        )

    private fun notifications(
        allowed: Boolean,
        allow: () -> Unit,
    ) = DevicePermission(
        "notifications",
        Lucide.Bell,
        Res.string.permissions_notifications,
        Res.string.permissions_notifications_reason,
        allowed,
        allow,
    )

    private fun showStep(
        state: AppState,
        notificationsAllowed: () -> Boolean,
        permissions: () -> List<DevicePermission>,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                PermissionsStepScreen(state, navigation, notificationsAllowed(), permissions(), backgroundSyncSupported = true)
            }
        }
    }

    @Test
    fun allowingNotificationsRevealsTheAlertsWithEveryOneStillOff() {
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        var allowed by mutableStateOf(false)
        var asked = 0
        showStep(state, { allowed }) { listOf(notifications(allowed) { asked++ }) }

        composeTestRule.onNodeWithText("Not allowed").assertExists()
        composeTestRule.onNodeWithText("Upcoming schedules").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Allow Notifications").performScrollTo().performClick()
        assertEquals(1, asked)
        allowed = true
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Allowed").assertExists()
        composeTestRule.onNodeWithContentDescription("Allow Notifications").assertDoesNotExist()
        composeTestRule.onNodeWithText("Background sync is off. The dimmed alerts need it.").assertExists()
        val overspending = composeTestRule.onNodeWithText("Overspending")
        overspending.performScrollTo().assertIsOff()
        overspending.assertIsNotEnabled()
        composeTestRule.onNodeWithText("Upcoming schedules").performScrollTo().assertIsOff()
        assertFalse(state.upcomingBillAlerts || state.overspendingAlerts || state.uncategorizedAlerts)
        composeTestRule.onNodeWithText("Upcoming schedules").performClick().assertIsOn()
        assertTrue(state.upcomingBillAlerts)
        composeTestRule.onNodeWithText("Schedule background sync").performScrollTo().performClick()
        overspending.performScrollTo().performClick()
        overspending.assertIsOn()
    }

    @Test
    fun notNowHidesTheButtonsAndContinueCarriesOnWithSetup() {
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        var asked = 0
        showStep(state, { false }) { listOf(notifications(false) { asked++ }) }

        composeTestRule.waitForIdle()
        assertTrue(state.permissionsReviewed)
        composeTestRule.onNodeWithContentDescription("Not now for Notifications").performScrollTo().performClick()
        composeTestRule.onNodeWithContentDescription("Allow Notifications").assertDoesNotExist()
        composeTestRule.onNodeWithText("Not allowed").assertExists()
        composeTestRule.onNodeWithText("Continue").performClick()
        assertEquals(0, asked)
        assertEquals(AppRoute.PERSONALIZE, openedRoute)
    }

    @Test
    fun shownAtLaunchItReturnsToTheApp() {
        val state =
            AppState().apply {
                selectedBudgetId = "budget-1"
                permissionsFromStartup = true
            }
        showStep(state, { false }) { emptyList() }

        composeTestRule.onNodeWithText("Continue").performClick()
        assertTrue(wentBack)
        assertNull(openedRoute)
        assertFalse(state.permissionsFromStartup)
    }

    @Test
    fun settingsOffersAllowWithoutNotNow() {
        var asked = 0
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                PermissionsScreen(listOf(notifications(false) { asked++ }))
            }
        }

        composeTestRule.onNodeWithContentDescription("Not now for Notifications").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Allow Notifications").performClick()
        assertEquals(1, asked)
    }

    @Test
    fun firstSyncLeavesAlertsToThePermissionsStepAndAutomationStartsOff() {
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        showFirstSync(state)

        composeTestRule.onNodeWithText("Upcoming schedules").assertDoesNotExist()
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
    fun anEncryptedBudgetSetsUpAutomationLater() {
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        state.selectedBudgetEncrypted = true
        showFirstSync(state)

        composeTestRule.onNodeWithText("Add transactions").assertDoesNotExist()
    }

    @Test
    fun openingAnotherBudgetAfterSetupLeavesTheAppWideExtrasAlone() {
        val state = AppState().apply { selectedBudgetId = "budget-2" }
        state.hasCompletedSyncOnboarding = true
        showFirstSync(state)

        composeTestRule.onNodeWithText("Add transactions").assertDoesNotExist()
        composeTestRule.onNodeWithText("Connections to other services").assertDoesNotExist()
    }

    @Test
    fun aDownloadedBudgetStaysOpenOnBack() {
        val state = AppState().apply { selectedBudgetId = "budget-2" }
        state.hasCompletedSyncOnboarding = true
        state.pendingBudgetSelectionOrigin = BudgetSelectionSnapshot("budget-1", "Demo household", false)
        val mobileSession = TandemMobileSession(TandemApiClient(), null, { 0L })
        showFirstSync(state, mobileSession)
        composeTestRule.onNodeWithText("Opening your budget").assertExists()
        assertEquals("budget-1", state.pendingBudgetSelectionOrigin?.budgetId)

        mobileSession.syncCompleteBudgetId = "budget-2"

        composeTestRule.waitForIdle()
        assertNull(state.pendingBudgetSelectionOrigin)
    }

    private fun showFirstSync(
        state: AppState,
        mobileSession: TandemMobileSession = TandemMobileSession(TandemApiClient(), null, { 0L }),
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                FirstSyncScreen(state, mobileSession, navigation, onRetrySync = {})
            }
        }
    }
}
