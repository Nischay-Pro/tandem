package app.tandemforactual.ui.feature.home

import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HomeStillLoadingTest {
    private val accounts = listOf(LiveAccountSummary("a", "Checking", 1_000, AccountKind.BANK, offBudget = false))
    private val month = LiveBudgetMonthSummary(0, null, null, null, emptyList())

    @Test
    fun waitsWhileAccountsOrMonthAreBeingRead() {
        assertTrue(homeStillLoading(true, false, emptyList(), false, true, month))
        assertTrue(homeStillLoading(false, true, accounts, true, false, null))
    }

    @Test
    fun waitsWhileReadRecordsAreStillBeingSummarized() {
        assertTrue(homeStillLoading(false, true, emptyList(), false, true, month))
        assertTrue(homeStillLoading(false, true, accounts, false, true, null))
    }

    @Test
    fun loadedOnceEverythingIsSummarizedOrThereIsNothingToRead() {
        assertFalse(homeStillLoading(false, true, accounts, false, true, month))
        assertFalse(homeStillLoading(false, false, emptyList(), false, false, null))
    }
}
