package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.counting.countingBook
import app.tandemforactual.data.database.SearchableBudgetTransaction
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
                accountIds = listOf("card"),
                categoryIds = listOf("food"),
                payeeIds = listOf("cafe"),
                interval = ReportInterval.MONTHLY,
            ),
            budgeted,
        )
        val back = budgeted.withBalance(ReportBalance.PAYMENT)
        assertEquals(listOf("card") to listOf("cafe"), back.accountIds to back.payeeIds)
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
            listOf(ReportGrouping.CATEGORY, ReportGrouping.GROUP, ReportGrouping.CATEGORY_GROUP, ReportGrouping.INTERVAL),
            ReportGrouping.entries.filter { ReportBalance.BUDGETED.offers(it) },
        )
        assertEquals(ReportGrouping.entries, ReportGrouping.entries.filter { ReportBalance.NET.offers(it) })
        assertEquals(
            listOf(ReportInterval.MONTHLY, ReportInterval.QUARTERLY, ReportInterval.YEARLY),
            ReportInterval.entries.filter { ReportBalance.BUDGETED.offers(it) },
        )
        assertEquals(ReportInterval.entries, ReportInterval.entries.filter { ReportBalance.PAYMENT.offers(it) })
    }

    @Test
    fun budgetedIgnoresTheAccountAndPayeeFiltersItKeeps() {
        fun total(report: CustomReport) =
            CustomReports
                .run(
                    report,
                    OPTION_TRANSACTIONS,
                    optionBook(),
                    CountingCurrency("USD", emptyList()),
                    "2026-12-17",
                    ActualRelease.ACTUAL_26_12,
                    ReportExtras(OPTION_TAGS, ReportBudgets.of(OPTION_MONTHS), 1),
                ).totalMinor
        val plain = CustomReport("r", "R", ReportRange.LAST_6_MONTHS, interval = ReportInterval.MONTHLY)
        val filtered = plain.copy(accountIds = listOf("card"), payeeIds = listOf("cafe"))
        val budgeted = filtered.withBalance(ReportBalance.BUDGETED)
        assertEquals(total(plain.withBalance(ReportBalance.BUDGETED)), total(budgeted))
        assertEquals(total(filtered), total(budgeted.withBalance(ReportBalance.PAYMENT)))
        assertEquals(false, total(filtered) == total(plain))
    }

    @Test
    fun namesWhatOpeningItsTransactionsLeavesOutWhenTheReportHidesIt() {
        fun hidden(options: ReportOptions) =
            CustomReports
                .run(
                    CustomReport("r", "R", ReportRange.ALL_TIME, options = options),
                    OPTION_TRANSACTIONS,
                    optionBook(),
                    CountingCurrency("USD", emptyList()),
                    "2026-12-17",
                    ActualRelease.ACTUAL_26_12,
                ).hidden
        assertEquals(ReportHidden(), hidden(ReportOptions(showOffBudget = true, showHiddenCategories = true)))
        assertEquals(
            ReportHidden(listOf("gifts"), listOf("brokerage")),
            hidden(ReportOptions(showOffBudget = false, showHiddenCategories = false)),
        )
    }

    @Test
    fun aTagReportNamesTheVisibleTagsItReads() {
        fun scope(report: CustomReport) =
            CustomReports
                .run(
                    report,
                    OPTION_TRANSACTIONS,
                    optionBook(),
                    CountingCurrency("USD", emptyList()),
                    "2026-12-17",
                    ActualRelease.ACTUAL_26_12,
                    ReportExtras(OPTION_TAGS),
                ).tagScope
        val byTag = CustomReport("r", "R", ReportRange.ALL_TIME, ReportGrouping.TAG)
        assertEquals(listOf("trip", "Weekly", "food10", "food9"), scope(byTag))
        assertEquals(listOf("Weekly"), scope(byTag.copy(tagIds = listOf("t2", "t5"))))
        assertEquals(emptyList(), scope(byTag.copy(grouping = ReportGrouping.PAYEE)))
    }

    @Test
    fun eachIntervalRowOpensOnTheDaysActualGivesIt() {
        fun run(report: CustomReport) =
            CustomReports.run(
                report,
                OPTION_TRANSACTIONS,
                optionBook(),
                CountingCurrency("USD", emptyList()),
                "2026-12-17",
                ActualRelease.ACTUAL_26_12,
            )
        val yearly = run(CustomReport("r", "R", ReportRange.ALL_TIME, ReportGrouping.INTERVAL, interval = ReportInterval.YEARLY))
        assertEquals(
            mapOf(
                "2025" to (yearly.from to "2025-12-31"),
                "2026" to ("2026-01-01" to "2026-12-31"),
                "2027" to ("2027-01-01" to yearly.to),
            ),
            yearly.intervalDays,
        )
        val monthly = run(CustomReport("r", "R", ReportRange.LAST_6_MONTHS, ReportGrouping.INTERVAL))
        assertEquals("2026-10-01" to "2026-10-31", monthly.intervalDays["2026-10"])
        val weekly = run(CustomReport("r", "R", ReportRange.LAST_30_DAYS, ReportGrouping.INTERVAL, interval = ReportInterval.WEEKLY))
        val weeks = weekly.intervals
        assertEquals(weekly.from, weekly.intervalDays.getValue(weeks.first()).first)
        assertEquals(weeks[1] to ReportIntervals.addDays(weeks[2], -1), weekly.intervalDays[weeks[1]])
        assertEquals(weekly.to, weekly.intervalDays.getValue(weeks.last()).second)
        assertEquals(emptyMap(), run(CustomReport("r", "R", ReportRange.LAST_6_MONTHS)).intervalDays)
    }

    @Test
    fun aQuarterlyReportRunsOnlyWhereActualHasQuarters() {
        val quarterly = CustomReport("r", "R", ReportRange.LAST_12_MONTHS, interval = ReportInterval.QUARTERLY)
        assertEquals(false, quarterly.runsOn(ActualRelease.ACTUAL_26_11))
        assertEquals(true, quarterly.runsOn(ActualRelease.ACTUAL_26_12))
        assertEquals(true, quarterly.withInterval(ReportInterval.MONTHLY).runsOn(ActualRelease.ACTUAL_26_11))
        assertEquals(false, quarterly.withBalance(ReportBalance.BUDGETED).runsOn(ActualRelease.ACTUAL_26_11))
        assertEquals(quarterly, CustomReport.fromJson("r", quarterly.toJson()))
    }

    @Test
    fun meetsSameDayTagsInTheTransactionsOwnOrder() {
        fun row(
            id: String,
            notes: String,
        ) = SearchableBudgetTransaction(id, "2026-12-10", "checking", "food", "market", -1000, notes, null, null, null, null, null)

        fun order(transactions: List<SearchableBudgetTransaction>) =
            CustomReports
                .run(
                    CustomReport("r", "R", ReportRange.ALL_TIME, ReportGrouping.TAG, ReportBalance.NET, sortBy = ReportSort.BUDGET),
                    transactions,
                    countingBook(transactions, optionSources(), emptyMap(), emptyMap()),
                    CountingCurrency("USD", emptyList()),
                    "2026-12-17",
                    ActualRelease.ACTUAL_26_12,
                    ReportExtras(OPTION_TAGS),
                ).rows
                .map { it.key }
        val trip = row("b", "#trip")
        val weekly = row("a", "#Weekly")
        assertEquals(listOf("tag-group:t1", "tag-group:t2"), order(listOf(trip, weekly)))
        assertEquals(listOf("tag-group:t2", "tag-group:t1"), order(listOf(weekly, trip)))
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
        val result = CustomReportResult("x", "y", rows, 6, 3, emptyList(), emptyList(), emptyMap())
        val byName = CustomReport("r", "R", sortBy = ReportSort.NAME)
        assertEquals(listOf("a", "b", "B"), result.sortedForReport(byName) { _, row -> row.key.orEmpty() }.rows.map { it.key })
        assertEquals(result, result.sortedForReport(byName.copy(grouping = ReportGrouping.INTERVAL)) { _, row -> row.key.orEmpty() })
        assertEquals(result, result.sortedForReport(byName.copy(sortBy = ReportSort.BUDGET)) { _, row -> row.key.orEmpty() })
    }
}
