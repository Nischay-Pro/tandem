package app.tandemforactual.ui.feature.budget.components

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BudgetMonthLoadingCardTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun theLoadingMonthShowsPlaceholderRowsAnnouncedOnce() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                BudgetMonthLoadingCard("March 2026")
            }
        }

        composeTestRule.onNodeWithContentDescription("Loading March 2026").assertExists()
        composeTestRule.onAllNodesWithContentDescription("Loading").assertCountEquals(0)
    }
}
