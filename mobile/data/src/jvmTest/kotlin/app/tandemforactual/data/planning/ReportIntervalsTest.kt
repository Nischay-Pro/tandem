package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.database.SearchableBudgetTransaction
import kotlin.test.Test
import kotlin.test.assertEquals

class ReportIntervalsTest {
    private fun spent(
        date: String,
        amount: Long,
        category: String,
    ) = SearchableBudgetTransaction(
        "$date-$category",
        date,
        "checking",
        category,
        null,
        -amount,
        null,
        null,
        null,
        null,
        null,
        false,
        false,
    )

    private fun run(
        report: CustomReport,
        transactions: List<SearchableBudgetTransaction>,
    ) = CustomReports.run(
        report,
        transactions,
        reportBook(transactions),
        CountingCurrency("USD", emptyList()),
        "2026-11-21",
        ActualRelease.ACTUAL_26_12,
    )

    @Test
    fun keysDatesByCalendarBucket() {
        assertEquals("", ReportIntervals.keyOf(ReportInterval.NONE, "2026-05-14"))
        assertEquals("2026-05", ReportIntervals.keyOf(ReportInterval.MONTHLY, "2026-05-14"))
        assertEquals("2026-01", ReportIntervals.keyOf(ReportInterval.QUARTERLY, "2026-03-31"))
        assertEquals("2026-04", ReportIntervals.keyOf(ReportInterval.QUARTERLY, "2026-05-14"))
        assertEquals("2026-10", ReportIntervals.keyOf(ReportInterval.QUARTERLY, "2026-12-01"))
        assertEquals("2026", ReportIntervals.keyOf(ReportInterval.YEARLY, "2026-05-14"))
    }

    @Test
    fun coversPartialFirstAndLastBuckets() {
        assertEquals(emptyList(), ReportIntervals.between(ReportInterval.NONE, "2026-01-01", "2026-12-31"))
        assertEquals(
            listOf("2025-11", "2025-12", "2026-01"),
            ReportIntervals.between(ReportInterval.MONTHLY, "2025-11-20", "2026-01-03"),
        )
        assertEquals(
            listOf("2025-10", "2026-01", "2026-04"),
            ReportIntervals.between(ReportInterval.QUARTERLY, "2025-12-15", "2026-04-01"),
        )
        assertEquals(listOf("2024", "2025", "2026"), ReportIntervals.between(ReportInterval.YEARLY, "2024-12-31", "2026-01-01"))
        assertEquals(372, ReportIntervals.between(ReportInterval.MONTHLY, "2000-01-01", "2030-12-31").size)
        assertEquals(1100, ReportIntervals.between(ReportInterval.DAILY, "2000-01-01", "2030-12-31").size)
    }

    @Test
    fun splitsEachGroupAcrossIntervals() {
        val transactions =
            listOf(
                spent("2026-01-10", 100, "food"),
                spent("2026-03-31", 50, "food"),
                spent("2026-04-01", 30, "rent"),
                spent("2026-11-20", 20, "food"),
            )
        val report = CustomReport("r", "R", ReportRange.YEAR_TO_DATE, interval = ReportInterval.QUARTERLY)
        val result = run(report, transactions)
        assertEquals(listOf("2026-01", "2026-04", "2026-07", "2026-10"), result.intervals)
        assertEquals(
            listOf(ReportRow("food", -170, 3, listOf(-150, 0, 0, -20)), ReportRow("rent", -30, 1, listOf(0, -30, 0, 0))),
            result.rows,
        )
        assertEquals(listOf(-150L, -30, 0, -20), result.intervalTotals)

        val none = run(report.copy(interval = ReportInterval.NONE), transactions)
        assertEquals(emptyList(), none.intervals)
        assertEquals(emptyList(), none.intervalTotals)
        assertEquals(ReportRow("food", -170, 3), none.rows.first())
    }

    @Test
    fun leavesOutDaysPastTheLastShownInterval() {
        val report =
            CustomReport(
                "r",
                "R",
                ReportRange.CUSTOM,
                startDate = "2000-01-01",
                endDate = "2030-12-31",
                interval = ReportInterval.DAILY,
            )
        val result = run(report, listOf(spent("2000-02-01", 10, "a"), spent("2030-06-01", 5, "a")))
        assertEquals(-15, result.totalMinor)
        assertEquals(-10L, result.intervalTotals.sum())
        assertEquals(ReportSpecialRow.UNCATEGORIZED, result.rows.single().special)
    }
}
