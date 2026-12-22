package app.tandemforactual.ui.feature.schedules

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UpcomingLengthSaveTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun aLengthThatCantBeSavedSaysWhy() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        session.feedback.setBudgetActionRoute(AppRouteEntry(AppRoute.SCHEDULES, 1))
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { UpcomingLengthCard(state, session) }
        }

        composeTestRule.onNodeWithText("Upcoming length").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("1 month").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("Save").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Sign in and open a budget before changing it.").assertExists()
    }
}
