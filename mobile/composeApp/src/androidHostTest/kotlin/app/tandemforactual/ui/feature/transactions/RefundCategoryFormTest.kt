package app.tandemforactual.ui.feature.transactions

import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.core.state.newParts
import app.tandemforactual.ui.core.state.transactionTypeForSelection
import kotlin.math.roundToLong
import kotlin.test.Test
import kotlin.test.assertEquals

/** A refund is an income entry in a spending category, and nothing in the form drops the category or the sign. */
class RefundCategoryFormTest {
    private fun parse(text: String): Long? = text.toDoubleOrNull()?.let { (it * 100).roundToLong() }

    @Test
    fun switchingTheTypeKeepsTheChosenCategory() {
        val state = AppState()
        state.transactionCategory = "Groceries"
        state.newTransactionCategoryId = "groceries"

        selectTransactionType(state, INCOME)
        assertEquals("groceries", state.newTransactionCategoryId)
        assertEquals("Groceries", state.transactionCategory)

        selectTransactionType(state, SPENDING)
        assertEquals("groceries", state.newTransactionCategoryId)
    }

    @Test
    fun aPositiveEntryReopensAsIncomeAndAnEmptyOneAsSpending() {
        assertEquals(INCOME, transactionTypeForSelection(isTransfer = false, amountMinor = 4_250L))
        assertEquals(SPENDING, transactionTypeForSelection(isTransfer = false, amountMinor = -4_250L))
        assertEquals(SPENDING, transactionTypeForSelection(isTransfer = false, amountMinor = 0L))
    }

    @Test
    fun theLinesOfARefundSplitStayPositiveInTheirSpendingCategories() {
        val draft =
            TransactionSplitDraft(
                listOf(
                    SplitLine(1, "30.00", "groceries", "Groceries"),
                    SplitLine(2, "12.50", "household", "Household"),
                ),
            )

        val parts = draft.newParts(::parse, income = true)

        assertEquals(listOf(3_000L to "groceries", 1_250L to "household"), parts.map { it.amountMinor to it.categoryId })
        assertEquals(
            listOf(-3_000L to "groceries", -1_250L to "household"),
            draft.newParts(::parse, income = false).map { it.amountMinor to it.categoryId },
        )
    }
}
