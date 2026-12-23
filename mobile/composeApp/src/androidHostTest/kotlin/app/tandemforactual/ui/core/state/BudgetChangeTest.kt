package app.tandemforactual.ui.core.state

import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BudgetChangeTest {
    private fun stateWithDraft(): AppState =
        AppState().apply {
            selectedBudgetId = "household"
            selectedAccountId = "household-account"
            newTransactionAccountId = "household-account"
            transactionPayee = "Household Cafe"
            transactionNotes = "kept"
            activitySearchQuery = "cafe"
            actualPassword = "server-secret"
        }

    @Test
    fun anyChangeOfTheOpenBudgetForgetsItsDraftSelectionAndSearch() {
        for (target in listOf("private", "")) {
            val state = stateWithDraft()
            var cleared = 0
            state.onBudgetChange = { cleared += 1 }

            state.selectedBudgetId = target

            assertEquals("", state.newTransactionAccountId)
            assertEquals("", state.selectedAccountId)
            assertEquals("", state.transactionPayee)
            assertEquals("", state.transactionNotes)
            assertEquals("", state.activitySearchQuery)
            assertEquals("server-secret", state.actualPassword)
            assertEquals(1, cleared)
        }
    }

    @Test
    fun choosingTheOpenBudgetAgainChangesNothing() {
        val state = stateWithDraft()
        var cleared = 0
        state.onBudgetChange = { cleared += 1 }

        state.selectedBudgetId = "household"

        assertEquals("household-account", state.newTransactionAccountId)
        assertEquals("cafe", state.activitySearchQuery)
        assertEquals(0, cleared)
    }

    @Test
    fun aSwitchThatFailsGivesBackTheSearchOfTheBudgetThatStaysOpen() {
        val state = stateWithDraft()
        val filters = listOf<ActivitySearchFilter>()
        state.activitySearchFilters = filters
        state.pendingBudgetSelectionOrigin = BudgetSelectionSnapshot("household", "Household", false)

        state.selectedBudgetId = "private"
        assertEquals("", state.activitySearchQuery)
        state.restorePendingBudgetSelectionOrigin()

        assertEquals("household", state.selectedBudgetId)
        assertEquals("cafe", state.activitySearchQuery)
        assertEquals(filters, state.activitySearchFilters)
    }

    @Test
    fun signingOutForgetsEveryBudgetsViewsForGood() {
        val state = stateWithDraft()
        state.selectedBudgetId = "private"

        state.clearBudgetSession()

        assertNull(state.leftBudgetViews)
        assertEquals("", state.selectedBudgetId)
        assertTrue(state.activitySearchQuery.isEmpty())
        assertEquals("", state.actualPassword)
    }

    private val household = BudgetCatalogItem("household", "Household", false)
    private val privateBudget = BudgetCatalogItem("private", "Private", false)

    @Test
    fun anIdleAppOrAViewedTransactionNeverAsks() {
        val state = AppState().apply { selectedBudgetId = "household" }
        assertFalse(state.askToDiscardDraft(privateBudget, emptyList()))

        state.selectedTransactionRecordId = "txn"
        state.selectedTransactionAmountMinor = 500L
        assertFalse(state.askToDiscardDraft(privateBudget, listOf(AppRoute.HOME, AppRoute.TRANSACTION_DETAIL)))
        assertNull(state.budgetAwaitingDiscard)
    }

    @Test
    fun aNewFormLeftUntouchedNeverAsks() {
        val state =
            AppState().apply {
                selectedBudgetId = "household"
                newTransactionInitialAccountId = "checking"
                newTransactionAccountId = "checking"
                newTransactionInitialAccountName = "Checking"
                transactionAccount = "Checking"
                newTransactionInitialDate = "2026-12-23"
                transactionDate = "2026-12-23"
            }

        assertFalse(state.askToDiscardDraft(privateBudget, listOf(AppRoute.HOME, AppRoute.NEW_TRANSACTION)))
    }

    @Test
    fun aTypedNoteAsksOnceAndKeepingChangesNothing() {
        val state = AppState().apply { selectedBudgetId = "household" }
        state.transactionNotes = "lunch"
        val routes = listOf(AppRoute.HOME, AppRoute.NEW_TRANSACTION)

        assertTrue(state.askToDiscardDraft(privateBudget, routes))
        assertEquals(privateBudget, state.budgetAwaitingDiscard)
        state.budgetAwaitingDiscard = null

        assertEquals("household", state.selectedBudgetId)
        assertEquals("lunch", state.transactionNotes)
        assertFalse(state.askToDiscardDraft(household, routes))
    }

    @Test
    fun discardingTheDraftDropsItWhenTheBudgetChanges() {
        val state = AppState().apply { selectedBudgetId = "household" }
        state.transactionNotes = "lunch"
        state.askToDiscardDraft(privateBudget, listOf(AppRoute.NEW_TRANSACTION))

        state.selectedBudgetId = checkNotNull(state.budgetAwaitingDiscard).budgetId

        assertEquals("", state.transactionNotes)
    }
}
