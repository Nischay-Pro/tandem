package app.tandemforactual.ui

import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.budget.components.AssignedAmountSheet
import app.tandemforactual.ui.feature.budget.components.rememberCategoryDetailSheetState
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h900dp")
class ToBudgetLeftRowTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun toBudgetLeftIsARowWithItsAmountOnTheRightThatFollowsTheTyping() {
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        val gym = LiveCategorySummary("gym", "Gym", assignedMinor = 0, activityMinor = 0, balanceMinor = 0)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val shown = rememberCategoryDetailSheetState("budget-1", "gym", "2026-12", "fun")
                AssignedAmountSheet(true, state, session, gym, shown, rememberCoroutineScope(), toBudgetMinor = 10_000L)
            }
        }
        composeTestRule.onNodeWithText("To budget left").assertExists()
        composeTestRule.onNodeWithText("100.00", substring = true).assertExists()
        assertTrue(composeTestRule.onAllNodes(hasText("To budget left:", substring = true)).fetchSemanticsNodes().isEmpty())

        composeTestRule.pressNumber("Amount", "15000")
        composeTestRule.onNodeWithText("-50.00", substring = true).assertTextContains("50.00", substring = true)
    }

    @Test
    fun toBudgetLeftHidesItsAmountInPrivacyMode() {
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        state.privacyModeEnabled = true
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        val gym = LiveCategorySummary("gym", "Gym", assignedMinor = 0, activityMinor = 0, balanceMinor = 0)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val shown = rememberCategoryDetailSheetState("budget-1", "gym", "2026-12", "fun")
                AssignedAmountSheet(true, state, session, gym, shown, rememberCoroutineScope(), toBudgetMinor = 10_000L)
            }
        }
        composeTestRule.onNodeWithText("To budget left").assertExists()
        assertTrue(composeTestRule.onAllNodes(hasText("100.00", substring = true)).fetchSemanticsNodes().isEmpty())
    }
}
