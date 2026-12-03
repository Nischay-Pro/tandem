package app.tandemforactual.ui.feature.accounts

import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.design.feedback.LoadState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AccountEmptyStateTest {
    @Test
    fun loadingAccountShowsNoEmptyState() {
        assertEquals(LoadState.Loading, accountActivityLoadState(loaded = false, shown = emptyList()))
    }

    @Test
    fun loadedAccountWithoutActivityIsEmpty() {
        assertEquals(LoadState.Empty, accountActivityLoadState(loaded = true, shown = emptyList()))
    }

    @Test
    fun activityShowsAsSoonAsItIsThere() {
        val shown = listOf(TransactionItem("Payee", "Category", "Nov 1", -1200, "", recordId = "t1"))

        assertEquals(LoadState.Ready(shown), accountActivityLoadState(loaded = false, shown = shown))
        assertEquals(LoadState.Ready(shown), accountActivityLoadState(loaded = true, shown = shown))
    }

    @Test
    fun accountsAreUnknownWhileTheBudgetLoads() {
        assertFalse(accountsAreKnown(hasLoadedBudget = false, isSyncing = true, hasSyncState = false))
        assertFalse(accountsAreKnown(hasLoadedBudget = false, isSyncing = false, hasSyncState = true))
    }

    @Test
    fun accountsAreKnownOnceLoadedOrNeverSynced() {
        assertTrue(accountsAreKnown(hasLoadedBudget = true, isSyncing = true, hasSyncState = true))
        assertTrue(accountsAreKnown(hasLoadedBudget = false, isSyncing = false, hasSyncState = false))
    }
}
