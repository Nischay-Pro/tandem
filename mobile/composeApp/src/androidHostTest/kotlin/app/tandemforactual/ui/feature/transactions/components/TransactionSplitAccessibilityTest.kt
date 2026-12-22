package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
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

    @Test
    fun incompleteSplitDoesNotSayEveryPartIsAssigned() {
        val state =
            AppState().apply {
                transactionSplit = TransactionSplitDraft.start("50.00", "food", "Food")
            }

        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TransactionSplitCard(state, noOpNavigation(), totalMinor = 5_000, onDismissKeypad = {})
            }
        }

        composeTestRule.onNodeWithText("Complete each part before saving").assertExists()
        composeTestRule.onNodeWithText("Every part is assigned").assertDoesNotExist()
        composeTestRule.onNodeWithText("Left to split").assertExists()
    }

    @Test
    fun leavingAPartFormatsItAndUseRemainingFillsTheFocusedPart() {
        val state =
            AppState().apply {
                transactionSplit = TransactionSplitDraft(listOf(SplitLine(1, "30", "food", "Food"), SplitLine(2, "", "home", "Home")))
            }

        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TransactionSplitCard(state, noOpNavigation(), totalMinor = 5_000, onDismissKeypad = {})
            }
        }

        composeTestRule.onNodeWithText("${state.formatCurrency(2_000)} left to assign").assertExists()
        composeTestRule.onNodeWithContentDescription("Amount for Food").performTextReplacement("18")
        composeTestRule.onNodeWithContentDescription("Amount for Home").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(state.formatAmount(1_800), ""), state.transactionSplit?.lines?.map { it.amountText })
        composeTestRule.onNodeWithText("${state.formatCurrency(3_200)} left to assign").assertExists()

        composeTestRule.onNodeWithText("Use remaining: ${state.formatCurrency(3_200)}").performClick()
        composeTestRule.waitForIdle()

        assertEquals(
            listOf(state.formatAmount(1_800), state.formatAmount(3_200)),
            state.transactionSplit?.lines?.map { it.amountText },
        )
        composeTestRule.onNodeWithText("Every part is assigned").assertExists()
        composeTestRule.onNodeWithText("Use remaining: ${state.formatCurrency(0)}").assertIsNotEnabled()
        composeTestRule.onNodeWithText(state.formatCurrency(0)).assertExists()
    }

    @Test
    fun useRemainingOffersWhatIsLeftToAssignAndAddsItToThePartWithAnAmount() {
        val state =
            AppState().apply {
                transactionSplit = TransactionSplitDraft(listOf(SplitLine(1, "10.00", "food", "Food"), SplitLine(2, "", "home", "Home")))
            }

        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TransactionSplitCard(state, noOpNavigation(), totalMinor = 1_239, onDismissKeypad = {})
            }
        }

        composeTestRule.onNodeWithText("${state.formatCurrency(239)} left to assign").assertExists()
        composeTestRule.onNodeWithContentDescription("Amount for Food").performClick()
        composeTestRule.onNodeWithText("Use remaining: ${state.formatCurrency(1_239)}").assertDoesNotExist()
        composeTestRule.onNodeWithText("Use remaining: ${state.formatCurrency(239)}").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(state.formatAmount(1_239), ""), state.transactionSplit?.lines?.map { it.amountText })
        composeTestRule.onNodeWithText("Use remaining: ${state.formatCurrency(0)}").assertIsNotEnabled()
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
