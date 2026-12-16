package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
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

    private fun showDialog(hasMore: Boolean = false) {
        val state = AppState().apply { budgetDisplaySettings = US_DOLLARS }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AccountReconcileDialog(
                    state = state,
                    accountName = "Everyday checking",
                    clearedBalanceMinor = 0,
                    transactions = listOf(transfer(), purchase()),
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
                    onConfirm = {},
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
