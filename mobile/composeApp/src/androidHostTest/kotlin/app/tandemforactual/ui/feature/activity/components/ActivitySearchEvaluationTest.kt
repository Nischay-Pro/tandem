package app.tandemforactual.ui.feature.activity.components

import app.tandemforactual.ui.core.search.ActivitySearchRecord
import app.tandemforactual.ui.core.search.ActivitySortOrder
import app.tandemforactual.ui.core.state.ActivitySearchResultCache
import app.tandemforactual.ui.core.state.AppState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class ActivitySearchEvaluationTest {
    private val state = AppState().apply { selectedBudgetId = "budget" }

    @Test
    fun resultIndicesAlwaysTravelWithTheListTheyPointInto() {
        val before = listOf(record("a"), record("b"), record("c"))
        val after = listOf(record("c"))
        val evaluation = ActivitySearchEvaluationState(null, ActivitySortOrder.NEWEST_FIRST)

        runBlocking { evaluation.evaluate(state, "", emptyList(), before, emptyList()) }
        assertSame(before, evaluation.matches.records)
        assertEquals(listOf(0, 1, 2), evaluation.resultIndices)

        runBlocking { evaluation.evaluate(state, "", emptyList(), after, emptyList()) }
        assertSame(after, evaluation.matches.records)
        assertEquals(listOf(0), evaluation.resultIndices)

        runBlocking { evaluation.evaluate(state, "", emptyList(), after, emptyList()) }
        assertSame(after, evaluation.matches.records)
    }

    @Test
    fun quickFiltersArrivingLaterReplaceTheCachedSuggestions() {
        val records = listOf(record("a"))
        val quick = activityQuickFilters(records)
        val evaluation = ActivitySearchEvaluationState(null, ActivitySortOrder.NEWEST_FIRST)

        runBlocking { evaluation.evaluate(state, "", emptyList(), records, emptyList()) }
        assertTrue(evaluation.suggestions.isEmpty())
        assertTrue(quick.isNotEmpty())
        runBlocking { evaluation.evaluate(state, "", emptyList(), records, quick) }
        assertEquals(quick, evaluation.suggestions)
    }

    @Test
    fun receiptMarksKeepTheSameListWhenNothingChanges() {
        val records = listOf(record("a").copy(recordId = "a"), record("b").copy(recordId = "b"))
        val marked = receiptMarkedRecords(records, setOf("a"), null)

        assertSame(records, receiptMarkedRecords(records, emptySet(), null))
        assertEquals(listOf(true, false), marked.map { it.hasReceipt })
        assertSame(marked, receiptMarkedRecords(records, setOf("a"), marked))
    }

    @Test
    fun aCachedEvaluationStartsWithItsOwnRecords() {
        val records = listOf(record("a"), record("b"))
        val cache = ActivitySearchResultCache("budget", "", emptyList(), records, listOf(1), emptyList())
        val evaluation = ActivitySearchEvaluationState(cache, ActivitySortOrder.NEWEST_FIRST)

        assertSame(records, evaluation.sortedMatches.records)
        assertEquals(listOf(1), evaluation.sortedMatches.indices)
    }

    private fun record(payee: String) =
        ActivitySearchRecord(
            payee = payee,
            payeeId = null,
            account = "Checking",
            accountId = "checking",
            category = "Groceries",
            categoryId = "groceries",
            notes = "",
            dateIso = "2026-05-14",
            amountMinorUnits = -100,
        )
}
