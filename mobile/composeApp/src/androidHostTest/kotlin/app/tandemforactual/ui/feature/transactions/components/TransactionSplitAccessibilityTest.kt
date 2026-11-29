package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TransactionSplitAccessibilityTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun splitAmountsAreIdentifiedByTheirCategory() {
        val state =
            AppState().apply {
                transactionSplit =
                    TransactionSplitDraft(
                        listOf(
                            SplitLine(1, "30.00", "food", "Food"),
                            SplitLine(2, "20.00", "home", "Home"),
                        ),
                    )
            }
        val navigation = noOpNavigation()

        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TransactionSplitCard(state, navigation, totalMinor = 5_000, onDismissKeypad = {})
            }
        }

        composeTestRule.onNodeWithContentDescription("Amount for Food").assertExists()
        composeTestRule.onNodeWithContentDescription("Amount for Home").assertExists()
    }

    private fun noOpNavigation() =
        AppNavigation(
            open = {},
            reset = {},
            replaceTop = {},
            newTransaction = {},
            selectTab = {},
            back = {},
            backToList = {},
        )
}
