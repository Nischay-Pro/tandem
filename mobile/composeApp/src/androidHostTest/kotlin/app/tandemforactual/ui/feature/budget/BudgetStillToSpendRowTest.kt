package app.tandemforactual.ui.feature.budget

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.budget.components.BudgetStillToSpendRow
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BudgetStillToSpendRowTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(total: Long?) {
        val state = AppState().apply { selectedMonthId = platformTodayIsoDate().take(7) }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                BudgetStillToSpendRow(state, isLiveBudget = true, billsDue = BillsStillDue(0, 0), totalBalanceMinor = total)
            }
        }
    }

    @Test
    fun whatsLeftShowsWithItsDailyShare() {
        show(1_000)
        composeTestRule.onNodeWithText("You can still spend").assertExists()
        composeTestRule.onNodeWithText("Over budget this month").assertDoesNotExist()
        composeTestRule.onNodeWithText("a day", substring = true).assertExists()
    }

    @Test
    fun anOverspentMonthSaysSoWithoutADailyShare() {
        show(-5_000)
        composeTestRule.onNodeWithText("Over budget this month").assertExists()
        composeTestRule.onNodeWithText("You can still spend").assertDoesNotExist()
        composeTestRule.onNodeWithText("a day", substring = true).assertDoesNotExist()
    }

    @Test
    fun nothingShowsWithoutATotal() {
        show(null)
        composeTestRule.onNodeWithText("You can still spend").assertDoesNotExist()
    }
}
