package app.tandemforactual.ui.feature.activity

import app.tandemforactual.ui.core.search.ActivitySearchRecord
import app.tandemforactual.ui.core.search.ActivitySortOrder
import app.tandemforactual.ui.core.state.ActivitySearchResultCache
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.feature.activity.components.ActivitySearchMatches
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class ActivitySortOrderTest {
    private val newestFirst =
        listOf(
            record("Lunch", "2026-05-14", -1_500),
            record("Coffee", "2026-05-14", -400),
            record("Rent", "2026-05-01", -90_000),
        )

    @Test
    fun oldestFirstReversesADaysTransactions() {
        assertEquals(listOf(2, 1, 0), sortActivitySearchIndices(newestFirst.indices.toList(), newestFirst, ActivitySortOrder.OLDEST_FIRST))
        assertEquals(listOf(0, 1, 2), sortActivitySearchIndices(newestFirst.indices.toList(), newestFirst, ActivitySortOrder.NEWEST_FIRST))
        val items = newestFirst.map { TransactionItem(it.payee, "", it.dateIso, it.amountMinorUnits, "", dateIso = it.dateIso) }
        assertEquals(listOf("Rent", "Coffee", "Lunch"), sortActivityTransactions(items, ActivitySortOrder.OLDEST_FIRST).map { it.payee })
        val byAmount = sortActivityTransactions(items, ActivitySortOrder.AMOUNT_LOW_TO_HIGH)
        assertEquals(listOf("Coffee", "Lunch", "Rent"), byAmount.map { it.payee })
    }

    @Test
    fun searchNeverShowsAnotherOrderWhileTheChosenSortRuns() {
        val matches = ActivitySearchMatches(newestFirst, listOf(0, 1, 2))
        val sorted = listOf(2, 1, 0)
        val cache = ActivitySearchResultCache("budget", "", emptyList(), newestFirst, matches.indices, emptyList())

        assertSame(matches, initialSortedMatches(cache, matches, ActivitySortOrder.NEWEST_FIRST))
        assertEquals(emptyList(), initialSortedMatches(null, matches, ActivitySortOrder.OLDEST_FIRST).indices)
        assertEquals(emptyList(), initialSortedMatches(cache, matches, ActivitySortOrder.OLDEST_FIRST).indices)
        val sortedCache = cache.copy(sortedIndices = ActivitySortOrder.OLDEST_FIRST to sorted)
        assertEquals(sorted, initialSortedMatches(sortedCache, matches, ActivitySortOrder.OLDEST_FIRST).indices)
        assertEquals(emptyList(), initialSortedMatches(sortedCache, matches, ActivitySortOrder.PAYEE_A_TO_Z).indices)
    }

    private fun record(
        payee: String,
        date: String,
        amount: Long,
    ) = ActivitySearchRecord(payee, null, "Cash wallet", "cash", "", null, "", date, amount)
}
