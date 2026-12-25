package app.tandemforactual.ui.feature.transactions

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.transactions.components.EditTransactionForm
import app.tandemforactual.ui.feature.transactions.components.TransactionFormPickerState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class OffBudgetSplitEditTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(offBudget: Boolean): AppState {
        val account = LiveAccountSummary("statement", "Index fund", 1_204_000, AccountKind.BANK, offBudget)
        val split =
            TransactionSplitDraft(
                listOf(SplitLine(1, formatAmount(4_000), id = "c1"), SplitLine(2, formatAmount(2_500), id = "c2")),
            )
        val state =
            AppState().apply {
                selectedTransactionRecordId = "statement-fee"
                selectedTransactionAccountId = "statement"
                selectedTransactionAmountMinor = -6_500L
                newTransactionAccountId = "statement"
                transactionType = SPENDING
                transactionAmount = formatAmount(6_500)
                selectedTransactionDate = transactionDate
                selectedTransactionSplit = split
                transactionSplit = split
            }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                EditTransactionForm(
                    state,
                    AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {}),
                    TandemMobileSession(TandemApiClient(), null, { 0L }),
                    listOf(account),
                    TransactionFormPickerState(),
                    onSaveTransaction = { _, _ -> },
                    onDeleteTransaction = {},
                )
            }
        }
        return state
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun aSplitOnAnOffBudgetAccountWithNoCategoriesCanBeSavedAfterAChangeToItsNotes() {
        val state = show(offBudget = true)

        composeTestRule.onNodeWithContentDescription("Save transaction").assertIsNotEnabled()
        composeTestRule.runOnIdle { state.transactionNotes = "Monthly statement fee" }

        composeTestRule.onNodeWithContentDescription("Save transaction").assertIsEnabled()
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun theSameSplitOnABudgetAccountAsksForItsCategoriesBeforeSave() {
        val state = show(offBudget = false)

        composeTestRule.runOnIdle { state.transactionNotes = "Monthly statement fee" }

        composeTestRule.onNodeWithContentDescription("Save transaction").assertIsNotEnabled()
    }
}
