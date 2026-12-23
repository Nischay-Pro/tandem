package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h800dp")
class AccountReconcileDialogTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var statement by mutableStateOf("")
    private var selected by mutableStateOf(setOf<String>())
    private val confirmed = mutableListOf<Long>()

    private fun showDialog(
        hasMore: Boolean = false,
        transactions: List<TransactionItem> = listOf(transfer(), purchase()),
        settings: BudgetDisplaySettings = US_DOLLARS,
        clearedBalanceMinor: Long = 0,
        reduceMotion: Boolean = true,
    ) {
        val state = AppState().apply { budgetDisplaySettings = settings }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = reduceMotion) {
                AccountReconcileDialog(
                    state = state,
                    accountName = "Everyday checking",
                    clearedBalanceMinor = clearedBalanceMinor,
                    transactions = transactions,
                    hasMoreTransactions = hasMore,
                    loadingMoreTransactions = false,
                    onLoadMoreTransactions = {},
                    selectedIds = selected,
                    statementBalance = statement,
                    busy = false,
                    message = null,
                    onStatementBalanceChange = { statement = it },
                    onSelectedChange = { id, tick -> selected = if (tick) selected + id else selected - id },
                    onDismiss = {},
                    onConfirm = { differenceMinor, _ -> confirmed += differenceMinor },
                )
            }
        }
    }

    @Test
    fun transferRowsSayTheyAreTransfersInTheTransactionsCard() {
        showDialog()

        composeTestRule.onNodeWithText("Transactions").assertExists()
        composeTestRule.onNodeWithText("Select the items on this statement").assertExists()
        composeTestRule.onNodeWithText("Cash wallet").assertExists()
        composeTestRule.onNodeWithText("Nov 1 · Transfer").assertExists()
        composeTestRule.onNodeWithText("Nov 2 · Groceries").assertExists()
    }

    @Test
    fun aDifferenceIsOnlyAddedOnceItsAmountIsConfirmed() {
        statement = "-65.00"
        selected = setOf("transfer", "purchase")
        showDialog()

        composeTestRule.onNodeWithText("Mark reconciled").performClick()
        composeTestRule.onNodeWithText("Add an adjustment?").assertExists()
        composeTestRule.onNode(hasText("Cleared balance") and hasText("-$62.50")).assertExists()
        composeTestRule.onNode(hasText("Statement balance") and hasText("-$65.00")).assertExists()
        composeTestRule.onNode(hasText("Adjustment") and hasText("-$2.50")).assertExists()
        composeTestRule.onNode(hasText("Cancel") and hasAnyAncestor(hasAnyDescendant(hasText("Add and reconcile")))).performClick()
        composeTestRule.runOnIdle { assertEquals(emptyList(), confirmed) }

        composeTestRule.onNodeWithText("Mark reconciled").performClick()
        composeTestRule.onNodeWithText("Add and reconcile").performClick()
        composeTestRule.runOnIdle { assertEquals(listOf(-250L), confirmed) }
    }

    @Test
    fun aDifferenceThatAddsMoneyShowsAPlus() {
        statement = "12.34"
        showDialog(transactions = emptyList())

        composeTestRule.onNodeWithText("Transactions").assertDoesNotExist()
        composeTestRule.onNodeWithText("Mark reconciled").performClick()
        composeTestRule.onNode(hasText("Adjustment") and hasText("+$12.34")).assertExists()
    }

    @Test
    fun aDoubleTapAddsTheDifferenceOnce() {
        statement = "12.34"
        showDialog(transactions = emptyList(), reduceMotion = false)

        composeTestRule.onNodeWithText("Mark reconciled").performClick()
        composeTestRule.onNodeWithText("Add and reconcile").performTouchInput { doubleClick() }

        composeTestRule.runOnIdle { assertEquals(listOf(1_234L), confirmed) }
    }

    @Test
    fun theQuestionShowsCentsWhenTheBudgetHidesThem() {
        statement = "0.40"
        showDialog(transactions = emptyList(), settings = US_DOLLARS.copy(hideFraction = true))

        composeTestRule.onNodeWithText("Mark reconciled").performClick()
        composeTestRule.onNode(hasText("Cleared balance") and hasText("$0.00")).assertExists()
        composeTestRule.onNode(hasText("Statement balance") and hasText("$0.40")).assertExists()
        composeTestRule.onNode(hasText("Adjustment") and hasText("+$0.40")).assertExists()
    }

    @Test
    fun theQuestionShowsAStoredFractionInACurrencyWithoutDecimals() {
        statement = "100"
        val yen = US_DOLLARS.copy(currencyCode = "JPY", currencySymbol = "¥", currencyFractionDigits = 0)
        showDialog(transactions = emptyList(), settings = yen, clearedBalanceMinor = 9_950)

        composeTestRule.onNodeWithText("Mark reconciled").performClick()
        composeTestRule.onNode(hasText("Cleared balance") and hasText("¥99.50")).assertExists()
        composeTestRule.onNode(hasText("Statement balance") and hasText("¥100")).assertExists()
        composeTestRule.onNode(hasText("Adjustment") and hasText("+¥0.50")).assertExists()
    }

    @Test
    fun theQuestionStaysClosedOnceTheBalancesMatched() {
        statement = "12.34"
        showDialog(transactions = emptyList())

        composeTestRule.onNodeWithText("Mark reconciled").performClick()
        statement = "0"
        composeTestRule.waitForIdle()
        statement = "5"
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Add an adjustment?").assertDoesNotExist()
        composeTestRule.runOnIdle { assertEquals(emptyList(), confirmed) }
    }

    @Test
    fun aMatchingBalanceIsMarkedReconciledWithoutAsking() {
        statement = "-62.50"
        selected = setOf("transfer", "purchase")
        showDialog()

        composeTestRule.onNodeWithText("Mark reconciled").performClick()

        composeTestRule.onNodeWithText("Add an adjustment?").assertDoesNotExist()
        composeTestRule.runOnIdle { assertEquals(listOf(0L), confirmed) }
    }

    @Test
    fun tappingARowTicksIt() {
        showDialog()

        composeTestRule.onNodeWithText("Cash wallet").assertIsOff().performClick()

        assertEquals(setOf("transfer"), selected)
        composeTestRule.onNodeWithText("Cash wallet").assertIsOn()
    }

    @Test
    fun flippingTheSignKeepsTheStatementBalanceFormatted() {
        showDialog()
        typeStatementBalance()

        composeTestRule.onNodeWithContentDescription("Make the balance negative").performClick()

        composeTestRule.runOnIdle { assertEquals("-7,155.37", statement) }
    }

    @Test
    fun theKeyboardDoneKeyLeavesTheStatementBalanceFormatted() {
        showDialog()
        typeStatementBalance()

        composeTestRule.onNodeWithContentDescription("Statement balance").performImeAction()
        composeTestRule.onNodeWithContentDescription("Statement balance").assertIsNotFocused()

        composeTestRule.runOnIdle { assertEquals("7,155.37", statement) }
    }

    @Test
    fun tappingElsewhereInTheSheetLeavesTheStatementBalanceFormatted() {
        showDialog()
        typeStatementBalance()

        composeTestRule.onNodeWithText("Everyday checking").performClick()

        composeTestRule.onNodeWithContentDescription("Statement balance").assertIsNotFocused()
        composeTestRule.runOnIdle { assertEquals("7,155.37", statement) }
    }

    @Test
    fun tickingARowLeavesTheStatementBalanceFormatted() {
        showDialog()
        typeStatementBalance()

        composeTestRule.onNodeWithText("Cash wallet").performClick()

        composeTestRule.runOnIdle {
            assertEquals("7,155.37", statement)
            assertEquals(setOf("transfer"), selected)
        }
    }

    private fun typeStatementBalance() {
        composeTestRule
            .onNodeWithContentDescription("Statement balance")
            .performClick()
            .assertIsFocused()
            .performTextReplacement("7155.37")
        composeTestRule.runOnIdle { assertEquals("7155.37", statement) }
    }

    @Test
    fun loadOlderClosesTheCardWhenMoreArePaged() {
        showDialog(hasMore = true)

        composeTestRule
            .onAllNodes(hasScrollAction() and hasAnyDescendant(hasText("Transactions")))
            .onLast()
            .performScrollToNode(hasText("Load older transactions"))
        composeTestRule.onNodeWithText("Load older transactions").assertExists()
    }

    private fun transfer() =
        TransactionItem(
            payee = "Cash wallet",
            category = "",
            dateLabel = "Nov 1",
            amountMinorUnits = -2_000,
            icon = "C",
            recordId = "transfer",
            isTransfer = true,
        )

    private fun purchase() =
        TransactionItem(
            payee = "Corner Market",
            category = "Groceries",
            dateLabel = "Nov 2",
            amountMinorUnits = -4_250,
            icon = "C",
            recordId = "purchase",
            categoryId = "groceries",
        )

    private companion object {
        val US_DOLLARS =
            BudgetDisplaySettings(
                currencyCode = "USD",
                currencySymbol = "$",
                currencyFractionDigits = 2,
                numberFormat = "comma-dot",
                hideFraction = false,
                currencySymbolPosition = null,
                currencySpaceBetweenAmountAndSymbol = false,
            )
    }
}
