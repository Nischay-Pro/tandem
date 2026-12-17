package app.tandemforactual.data.planning

import kotlin.test.Test
import kotlin.test.assertEquals

/** How custom reports move between Actual's options and keep them. */
class CustomReportOptionsTest {
    @Test
    fun budgetedMovesTheReportToWhatActualOffersWithIt() {
        val daily =
            CustomReport(
                "r",
                "R",
                ReportRange.THIS_WEEK,
                ReportGrouping.PAYEE,
                accountIds = listOf("card"),
                categoryIds = listOf("food"),
                payeeIds = listOf("cafe"),
                interval = ReportInterval.DAILY,
            )
        val budgeted = daily.withBalance(ReportBalance.BUDGETED)
        assertEquals(
            CustomReport(
                "r",
                "R",
                ReportRange.LAST_6_MONTHS,
                ReportGrouping.CATEGORY,
                ReportBalance.BUDGETED,
                categoryIds = listOf("food"),
                interval = ReportInterval.MONTHLY,
            ),
            budgeted,
        )
        val groups = CustomReport("r", "R", ReportRange.THIS_MONTH, ReportGrouping.GROUP, interval = ReportInterval.WEEKLY)
        assertEquals(
            ReportRange.THIS_MONTH to ReportGrouping.GROUP,
            groups.withBalance(ReportBalance.BUDGETED).let {
                it.range to
                    it.grouping
            },
        )
        assertEquals(daily.copy(balanceType = ReportBalance.NET), daily.withBalance(ReportBalance.NET))
        assertEquals(budgeted, CustomReport.fromJson("r", daily.copy(balanceType = ReportBalance.BUDGETED).toJson()))
        assertEquals(
            listOf(ReportGrouping.CATEGORY, ReportGrouping.GROUP, ReportGrouping.INTERVAL),
            ReportGrouping.entries.filter { ReportBalance.BUDGETED.offers(it) },
        )
        assertEquals(ReportGrouping.entries, ReportGrouping.entries.filter { ReportBalance.NET.offers(it) })
        assertEquals(
            listOf(ReportInterval.NONE, ReportInterval.MONTHLY, ReportInterval.QUARTERLY, ReportInterval.YEARLY),
            ReportInterval.entries.filter { ReportBalance.BUDGETED.offers(it) },
        )
        assertEquals(ReportInterval.entries, ReportInterval.entries.filter { ReportBalance.PAYMENT.offers(it) })
    }

    @Test
    fun keepsTheNewOptionsAsJson() {
        val report =
            CustomReport(
                "r",
                "Tags",
                ReportRange.ALL_TIME,
                ReportGrouping.TAG,
                ReportBalance.NET,
                categoryIds = listOf("food"),
                payeeIds = listOf("cafe"),
                interval = ReportInterval.WEEKLY,
                options = ReportOptions(trimIntervals = true),
                sortBy = ReportSort.NAME,
                tagIds = listOf("t1"),
                matchAny = true,
            )
        assertEquals(report, CustomReport.fromJson("r", report.toJson()))
        assertEquals(report.copy(matchAny = false), CustomReport.fromJson("r", report.copy(matchAny = false).toJson()))
        assertEquals(
            listOf(ReportRange.THIS_WEEK, ReportRange.LAST_WEEK, ReportRange.LAST_30_DAYS),
            ReportRange.entries.filter { it.shortPeriod },
        )
    }

    @Test
    fun namesSortOnlyRowsThatAreNotIntervals() {
        val rows = listOf(ReportRow("b", 1, 1), ReportRow("B", 2, 1), ReportRow("a", 3, 1))
        val result = CustomReportResult("x", "y", rows, emptyList(), 6, 3, emptyList(), emptyList(), emptyMap())
        val byName = CustomReport("r", "R", sortBy = ReportSort.NAME)
        assertEquals(listOf("a", "b", "B"), result.sortedForReport(byName) { it.key.orEmpty() }.rows.map { it.key })
        assertEquals(result, result.sortedForReport(byName.copy(grouping = ReportGrouping.INTERVAL)) { it.key.orEmpty() })
        assertEquals(result, result.sortedForReport(byName.copy(sortBy = ReportSort.BUDGET)) { it.key.orEmpty() })
    }
}
