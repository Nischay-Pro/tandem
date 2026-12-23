package app.tandemforactual.ui

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.BudgetReorderStatus
import app.tandemforactual.ui.core.session.SampleBudget
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.budget.components.budgetOverviewItems
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BudgetOverviewSampleTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private fun show(budgetId: String) {
        val state = AppState().apply { selectedBudgetId = budgetId }
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                LazyColumn { budgetOverviewItems(state, navigation, session, true, null, BudgetReorderStatus(), {}, {}) }
            }
        }
    }

    @Test
    fun aSampleSaysItStaysOnThisDeviceInsteadOfAskingToSignIn() {
        show(SampleBudget.ENVELOPE.budgetId)

        composeTestRule.onNodeWithText("Sample data \u00b7 stays on this device").assertExists()
        composeTestRule.onAllNodesWithText("Sign in to sync").assertCountEquals(0)
    }

    @Test
    fun anOwnBudgetThatIsSignedOutStillAsksToSignIn() {
        show("home")

        composeTestRule.onNodeWithText("Sign in to sync").assertExists()
        composeTestRule.onAllNodesWithText("Sample data \u00b7 stays on this device").assertCountEquals(0)
    }
}
