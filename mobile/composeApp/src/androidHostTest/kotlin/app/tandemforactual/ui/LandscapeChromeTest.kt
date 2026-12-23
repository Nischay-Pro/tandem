package app.tandemforactual.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.app.AppHeader
import app.tandemforactual.ui.app.SideNavigationRail
import app.tandemforactual.ui.app.shell.offersQuickAdd
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.core.state.MainCloudStatus
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.buttons.PeriodStepper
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
class LandscapeChromeTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun preparingBudgetHeaderExposesBackAction() {
        var backRequested = false
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    AppHeader(
                        route = AppRoute.FIRST_SYNC,
                        state = AppState(),
                        showBack = true,
                        onBack = { backRequested = true },
                        onSync = {},
                        syncStatus = MainCloudStatus.OFF,
                        pendingWriteStatuses = emptyList(),
                        onBudget = {},
                        onOpenRoute = {},
                        actualConnected = false,
                        liveAccounts = emptyList(),
                        liveBudgetMonth = null,
                        activitySelectionTotalMinor = null,
                        conflictTitle = null,
                    )
                    PeriodStepper("November 2026", "Previous month", "Next month", {}, {})
                }
            }
        }

        composeTestRule
            .onNodeWithContentDescription("Back")
            .assertWidthIsEqualTo(MIN_TOUCH_TARGET)
            .assertHeightIsEqualTo(MIN_TOUCH_TARGET)
            .performClick()
        composeTestRule
            .onNodeWithContentDescription("Previous month")
            .assertWidthIsEqualTo(MIN_TOUCH_TARGET)
            .assertHeightIsEqualTo(MIN_TOUCH_TARGET)

        assertTrue(backRequested)
    }

    @Test
    fun sideRailExposesAllPrimaryTabsAccessibly() {
        val mode = androidx.compose.runtime.mutableStateOf(InterfaceMode.MINIMAL)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true, interfaceMode = mode.value) {
                SideNavigationRail(AppRoute.BUDGET, {})
            }
        }

        listOf("Home", "Activity", "Budget", "Settings").forEach { composeTestRule.onNodeWithContentDescription(it).assertExists() }
        composeTestRule.onNodeWithContentDescription("Accounts").assertDoesNotExist()
        composeTestRule.runOnIdle { mode.value = InterfaceMode.ADVANCED }
        listOf(
            "Home",
            "Accounts",
            "Activity",
            "Budget",
            "Reports",
        ).forEach { composeTestRule.onNodeWithContentDescription(it).assertExists() }
    }

    @Test
    fun shortWindowHeadersAddTransactionsOnEveryMainPage() {
        var added = 0
        var route by androidx.compose.runtime.mutableStateOf(AppRoute.BUDGET)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AppHeader(
                    route = route,
                    state = AppState(),
                    showBack = false,
                    onBack = {},
                    onSync = {},
                    syncStatus = MainCloudStatus.OFF,
                    pendingWriteStatuses = emptyList(),
                    onBudget = {},
                    onOpenRoute = {},
                    actualConnected = true,
                    liveAccounts = emptyList(),
                    liveBudgetMonth = null,
                    activitySelectionTotalMinor = null,
                    conflictTitle = null,
                    compactHeight = true,
                    onAddTransaction = { added++ },
                )
            }
        }

        val pages = listOf(AppRoute.BUDGET, AppRoute.HOME, AppRoute.ACTIVITY, AppRoute.ACCOUNTS)
        pages.forEach { page ->
            route = page
            composeTestRule.onNodeWithContentDescription("Add transaction").performClick()
        }
        assertEquals(pages.size, added)
    }

    @Test
    fun onlyTheMainPagesOfAnOpenBudgetOfferToAdd() {
        val state = AppState()
        assertFalse(offersQuickAdd(state, AppRoute.HOME))
        state.selectedBudgetId = "budget"
        assertTrue(offersQuickAdd(state, AppRoute.HOME))
        assertTrue(offersQuickAdd(state, AppRoute.ACCOUNTS))
        assertFalse(offersQuickAdd(state, AppRoute.SETTINGS))
        state.selectedBudgetEncrypted = true
        assertFalse(offersQuickAdd(state, AppRoute.HOME))
    }
}
