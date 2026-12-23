package app.tandemforactual.ui.feature.budget.grid

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GridBulkTest {
    private val key = GridKey("food", "2026-03")
    private val figures =
        mapOf(
            GridKey("food", "2026-02") to MonthFigures(40_000, -30_000),
            GridKey("food", "2026-01") to MonthFigures(40_000, -45_001),
            GridKey("food", "2025-12") to MonthFigures(40_000, -60_000),
            GridKey("food", "2025-03") to MonthFigures(35_000, -20_000),
        )
    private val history = BulkHistory(figures, mapOf("food" to "2025-03"), "2026-12")

    private fun fill(
        fill: BulkFill,
        percent: Long,
        amount: Long? = null,
    ) = bulkAmount(fill, key, 50_000, amount, percent, history)

    @Test
    fun aSetAmountIsUsedAsTypedAndNeverBelowZero() {
        assertEquals(12_300, fill(BulkFill.SET, 10, amount = 12_300))
        assertEquals(0, fill(BulkFill.SET, 0, amount = -5))
        assertNull(fill(BulkFill.SET, 0))
    }

    @Test
    fun aChangeByPercentStartsFromWhatIsBudgeted() {
        assertEquals(55_000, fill(BulkFill.PERCENT, 10))
        assertEquals(45_000, fill(BulkFill.PERCENT, -10))
        assertEquals(0, fill(BulkFill.PERCENT, -150))
    }

    @Test
    fun lastYearUsesTheSameMonthAYearBack() {
        assertEquals(35_000, fill(BulkFill.LAST_YEAR, 0))
        assertEquals(36_750, fill(BulkFill.LAST_YEAR, 5))
    }

    @Test
    fun averagesCountEveryMonthBackToTheFirstActivityAsActualDoes() {
        assertEquals(45_000, fill(BulkFill.AVERAGE_3, 0))
        assertEquals(22_500, fill(BulkFill.AVERAGE_6, 0))
        assertEquals(12_917, fill(BulkFill.AVERAGE_12, 0))
        assertEquals(0, bulkAmount(BulkFill.AVERAGE_6, GridKey("rent", "2026-03"), 9_000, null, 0, history))
        assertEquals(
            listOf("2026-02", "2026-01", "2025-12", "2025-11"),
            averageMonths("2026-03", 4, "2026-12", "2025-11"),
        )
        assertEquals(listOf("2026-11", "2026-10"), averageMonths("2027-04", 2, "2026-12", null))
        assertEquals(listOf("2026-11"), averageMonths("2026-12", 1, "2026-12", "2026-12"))
        assertEquals(listOf("2026-02", "2026-01", "2025-12"), averageMonths("2026-03", 3, "2026-12", "2026-03"))
        assertEquals(listOf("2026-02"), averageMonths("2026-03", 3, "2026-12", "2026-02"))
        assertEquals(emptyList(), averageMonths("bad", 3, "2026-12", null))
    }

    @Test
    fun anAverageRoundsHalfUpLikeActualAndARefundCountsAgainstSpending() {
        val refund = BulkHistory(spending(-5, 10), currentMonth = "2026-12")
        assertEquals(-2, bulkAmount(BulkFill.AVERAGE_3, key, 0, null, 0, refund))
        val half = BulkHistory(spending(-3, -2), mapOf("food" to "2026-01"), "2026-12")
        assertEquals(2, bulkAmount(BulkFill.AVERAGE_3, key, 0, null, 0, half))
    }

    @Test
    fun aClearedFieldLeavesTheCellUnchanged() {
        val parse = { text: String -> text.toLongOrNull() }
        assertEquals(45_000, bulkTarget(null, parse) { 45_000 })
        assertEquals(12_000, bulkTarget("12000", parse) { 45_000 })
        assertNull(bulkTarget("", parse) { 45_000 })
        assertNull(bulkTarget("  ", parse) { 45_000 })
        assertNull(bulkTarget("abc", parse) { 45_000 })
    }

    @Test
    fun theYearBeforeEveryTargetMonthIsLoaded() {
        val months = bulkHistoryMonths(setOf("2026-03"), "2026-12")
        assertEquals(12, months.size)
        val ahead = bulkHistoryMonths(setOf("2027-04"), "2026-12")
        assertEquals(setOf("2026-11", "2025-12", "2026-04"), ahead.filter { it in setOf("2026-11", "2025-12", "2026-04") }.toSet())
        assertEquals(setOf("2025-03", "2026-02"), months.filter { it == "2025-03" || it == "2026-02" }.toSet())
        assertEquals("2025-11", monthsBefore("2026-01", 2))
    }

    private fun spending(
        february: Long,
        january: Long,
    ) = mapOf(GridKey("food", "2026-02") to MonthFigures(0, february), GridKey("food", "2026-01") to MonthFigures(0, january))
}
