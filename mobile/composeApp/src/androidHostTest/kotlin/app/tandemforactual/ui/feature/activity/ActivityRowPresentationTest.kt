package app.tandemforactual.ui.feature.activity

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.search.ActivitySortOrder
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.offBudgetAccountIds
import app.tandemforactual.ui.core.state.transactionCategoryName
import app.tandemforactual.ui.core.ui.activityTransactionSubtitle
import app.tandemforactual.ui.design.templates.transactionTypeIcon
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.HandCoins
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Receipt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ActivityRowPresentationTest {
    @Test
    fun onlyDateOrdersGroupRowsUnderDateHeaders() {
        assertEquals(
            listOf(ActivitySortOrder.NEWEST_FIRST, ActivitySortOrder.OLDEST_FIRST),
            ActivitySortOrder.entries.filter { it.groupsByDate },
        )
        val row =
            TransactionItem(payee = "Corner Market", category = "Groceries", dateLabel = "May 14", amountMinorUnits = -4_218, icon = "C")
        assertEquals("May 14 · Groceries", activityTransactionSubtitle(row, showAccount = false, TRANSFER, showDate = true))
        assertEquals("Groceries", activityTransactionSubtitle(row, showAccount = false, TRANSFER))
        val noted = row.copy(notes = "Rent for Marisol")
        assertEquals("Rent for Marisol · Groceries", activityTransactionSubtitle(noted, showAccount = false, TRANSFER))
        assertEquals("••••• · Groceries", activityTransactionSubtitle(noted, showAccount = false, TRANSFER, hideNote = true))
    }

    @Test
    fun offBudgetTransactionsHaveNoCategoryAsInActual() {
        val accounts =
            listOf(
                account("brokerage", """{"offbudget":true}"""),
                account("checking", """{"offbudget":false}"""),
            )
        val offBudget = offBudgetAccountIds(accounts)
        val categories = mapOf("food" to "Groceries")

        assertEquals(setOf("brokerage"), offBudget)
        assertEquals("", transactionCategoryName(null, "brokerage", categories, offBudget, "Deleted category"))
        assertEquals("Uncategorized", transactionCategoryName(null, "checking", categories, offBudget, "Deleted category"))
        assertEquals("Groceries", transactionCategoryName("food", "brokerage", categories, offBudget, "Deleted category"))
        assertEquals("Deleted category", transactionCategoryName("gone", "checking", categories, offBudget, "Deleted category"))
    }

    @Test
    fun theKeyboardOpensOnlyForANewBlankSearch() {
        val state = AppState()
        assertFalse(searchFocusesOnOpen(state))

        state.activitySearchFocusRequest += 1
        assertTrue(searchFocusesOnOpen(state))

        state.activitySearchFilters = listOf(ActivitySearchFilter(ActivitySearchField.TAG, "vacation", "#vacation".asUiText()))
        assertFalse(searchFocusesOnOpen(state))

        state.activitySearchFilters = emptyList()
        state.activitySearchFocusHandled = state.activitySearchFocusRequest
        assertFalse(searchFocusesOnOpen(state))
    }

    @Test
    fun eachTransactionTypeHasItsOwnIcon() {
        assertEquals(Lucide.Receipt, transactionTypeIcon(SPENDING))
        assertEquals(Lucide.HandCoins, transactionTypeIcon(INCOME))
        assertEquals(Lucide.ArrowLeftRight, transactionTypeIcon(TRANSFER))
    }

    private fun account(
        id: String,
        json: String,
    ) = BudgetRecordEntity(
        budgetId = "budget",
        recordType = "account",
        recordId = id,
        remoteJson = json,
        remoteRevision = "r",
        localJson = null,
        localDeleted = false,
        remoteDeleted = false,
        syncGeneration = "g",
        recordDate = null,
        accountId = null,
        categoryId = null,
        payeeId = null,
        amountMinor = null,
        budgetMonth = null,
    )
}
