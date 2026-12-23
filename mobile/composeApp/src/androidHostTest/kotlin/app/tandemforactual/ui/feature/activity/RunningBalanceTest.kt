package app.tandemforactual.ui.feature.activity

import app.tandemforactual.ui.core.search.ActivitySearchRecord
import kotlin.test.Test
import kotlin.test.assertEquals

class RunningBalanceTest {
    @Test
    fun eachRowShowsTheBalanceRightAfterIt() {
        assertEquals(listOf(1_000L, 1_200L, 700L), runningBalances(listOf(-200L, 500L, -300L), 1_000))
        assertEquals(emptyList(), runningBalances(emptyList(), 1_000))
    }

    @Test
    fun aFutureDatedRowIsAlreadyInTheBalanceAsInActual() {
        assertEquals(listOf(50_000L, 100_000L, 101_000L), runningBalances(listOf(-50_000L, -1_000L, 2_000L), 50_000))
    }

    private fun row(
        id: String,
        amount: Long,
        parts: List<String>? = null,
    ) = ActivitySearchRecord("Shop", null, "Checking", null, "Food", null, "", "2026-12-01", amount, recordId = id, splitPartIds = parts)

    @Test
    fun aSplitWhosePartsDontAddUpTakesItsOwnTotalOffOnceAtItsLastLine() {
        val split = row("split", -3_000, listOf("a", "b"))
        val rows = listOf(row("plain", -500), row("a", -1_900), row("b", -600), row("old", -100))
        val steps = registerSteps(rows, rows + split)
        assertEquals(listOf(-500L, 0L, -3_000L, -100L), steps)
        assertEquals(listOf(10_000L, 10_500L, 10_500L, 13_500L), runningBalances(steps, 10_000))
        assertEquals(10_000 + 500 + 3_000 + 100L, runningBalances(steps, 10_000).last() - steps.last())
    }
}
