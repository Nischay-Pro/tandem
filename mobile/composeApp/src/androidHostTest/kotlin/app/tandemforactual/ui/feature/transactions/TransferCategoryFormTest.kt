package app.tandemforactual.ui.feature.transactions

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.WithNumberKeypad
import app.tandemforactual.ui.app.routes.CategoryPickerModel
import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.record
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.transactions.components.EditTransactionForm
import app.tandemforactual.ui.feature.transactions.components.NewTransactionForm
import app.tandemforactual.ui.feature.transactions.components.TransactionFormPickerState
import app.tandemforactual.ui.feature.transactions.components.TransactionSplitCard
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class TransferCategoryFormTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private fun session() =
        TandemMobileSession(TandemApiClient(), null, { 0L }).apply {
            accountRecords =
                listOf(
                    record("account", "checking", "Checking", """{"offbudget":false}"""),
                    record("account", "savings", "Savings", """{"offbudget":false}"""),
                    record("account", "brokerage", "Brokerage", """{"offbudget":true}"""),
                )
            payeeRecords =
                listOf(
                    record("payee", "to-savings", "Savings", """{"transfer_acct":"savings"}"""),
                    record("payee", "to-brokerage", "Brokerage", """{"transfer_acct":"brokerage"}"""),
                )
        }

    private fun transfer(payeeId: String) =
        AppState().apply {
            newTransactionAccountId = "checking"
            transactionAccount = "Checking"
            newTransactionPayeeId = payeeId
            transactionPayee = payeeId.removePrefix("to-")
            transactionType = TRANSFER
            transactionAmount = formatAmount(25_000)
        }

    private fun showNew(state: AppState): List<String> {
        val saved = mutableListOf<String>()
        val session = session()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                NewTransactionForm(
                    state,
                    navigation,
                    session,
                    emptyList(),
                    TransactionFormPickerState(),
                    receiptCategories = { CategoryPickerModel(emptyList(), emptyList(), emptyList(), emptyList()) },
                    onCreateTransaction = { _, _ -> saved += state.newTransactionCategoryId },
                )
            }
        }
        return saved
    }

    @Test
    fun aTransferThatLeavesTheBudgetNeedsACategoryBeforeItSaves() {
        val state = transfer("to-brokerage")
        val saved = showNew(state)

        composeTestRule.onNodeWithText("Choose category").assertExists()
        composeTestRule.onNodeWithContentDescription("Save transaction").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Choose a category to save this transaction.").assertExists()
        assertEquals(emptyList(), saved)

        state.newTransactionCategoryId = "investing"
        state.transactionCategory = "Investing"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Save transaction").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("investing"), saved)
    }

    @Test
    fun aTransferBetweenBudgetAccountsSavesWithoutACategoryRow() {
        val saved = showNew(transfer("to-savings"))

        composeTestRule.onNodeWithText("Choose category").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Save transaction").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf(""), saved)
    }

    @Test
    fun theCategoryRowWaitsForADestination() {
        val state = transfer("")
        showNew(state)

        composeTestRule.onNodeWithText("Choose category").assertDoesNotExist()
        state.newTransactionPayeeId = "to-brokerage"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Choose category").assertExists()
    }

    @Test
    fun anEditedTransferShowsTheCategoryItHas() {
        val state =
            transfer("to-brokerage").apply {
                selectedTransactionRecordId = "invested"
                selectedTransactionIsTransfer = true
                selectedTransactionAmountMinor = -25_000L
                newTransactionCategoryId = "investing"
                transactionCategory = "Investing"
            }
        val session = session()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                EditTransactionForm(
                    state,
                    navigation,
                    session,
                    emptyList(),
                    TransactionFormPickerState(),
                    onSaveTransaction = { _, _ -> },
                    onDeleteTransaction = {},
                )
            }
        }

        composeTestRule.onNodeWithText("Investing").assertExists()
        state.newTransactionPayeeId = "to-savings"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Investing").assertDoesNotExist()
    }

    @Test
    fun changingTheTypeToTransferKeepsTheCategory() {
        val state =
            AppState().apply {
                transactionType = SPENDING
                newTransactionPayeeId = "shop"
                newTransactionCategoryId = "investing"
                transactionCategory = "Investing"
            }
        selectTransactionType(state, TRANSFER)
        assertEquals("", state.newTransactionPayeeId)
        assertEquals("investing", state.newTransactionCategoryId)
        assertEquals("Investing", state.transactionCategory)
    }

    @Test
    fun aSplitPartBetweenBudgetAccountsReadsTransferAndNeedsNoCategory() {
        val state =
            AppState().apply {
                transactionSplit =
                    TransactionSplitDraft(listOf(SplitLine(1, "30.00", "food", "Food"), SplitLine(2, "20.00", budgetTransfer = true)))
            }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                WithNumberKeypad(
                    state.budgetDisplaySettings,
                ) { TransactionSplitCard(state, navigation, totalMinor = 5_000, onDismissKeypad = {}) }
            }
        }

        composeTestRule.onNodeWithText("Transfer").assertExists()
        composeTestRule.onNodeWithContentDescription("Amount for Transfer", substring = true).assertExists()
        composeTestRule.onNodeWithText("Every part is assigned").assertExists()
        composeTestRule.onNodeWithText("Choose category").assertDoesNotExist()
    }
}
