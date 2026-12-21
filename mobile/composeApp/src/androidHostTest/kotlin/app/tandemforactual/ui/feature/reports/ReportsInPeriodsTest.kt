package app.tandemforactual.ui.feature.reports

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.data.counting.CountedAccount
import app.tandemforactual.data.counting.CountedCategory
import app.tandemforactual.data.counting.CountedTransaction
import app.tandemforactual.data.counting.CountingBook
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.planning.ReportGrouping
import app.tandemforactual.data.planning.ReportInterval
import app.tandemforactual.data.planning.ReportRange
import app.tandemforactual.ui.core.state.AppCounting
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_custom_enter_dates
import app.tandemforactual.ui.generated.resources.reports_custom_quarterly_needs_newer_actual
import kotlin.test.Test
import kotlin.test.assertEquals

class ReportsInPeriodsTest {
    private fun spent(date: String) =
        SearchableBudgetTransaction("id-$date", date, "checking", "dining", null, -1_000, null, null, null, null, null, false, false)

    private fun counting(
        transactions: List<SearchableBudgetTransaction>,
        monthStart: MonthStart,
    ) = AppCounting(
        CountingBook(
            mapOf("checking" to CountedAccount("checking", false, false, AccountClass.EVERYDAY, null)),
            mapOf("dining" to CountedCategory("dining", false, false, false)),
            transactions.map { CountedTransaction(it.recordId, "checking", it.recordDate.orEmpty(), -1_000, "dining", null, false, false) },
        ),
        CountingCurrency("USD", emptyList()),
        CountingOptions(),
        monthStart,
    )

    private fun run(
        report: CustomReport,
        transactions: List<SearchableBudgetTransaction>,
        monthStart: MonthStart,
    ) = runInPeriods(report, transactions, counting(transactions, monthStart), "2026-11-28", ActualRelease.ACTUAL_26_12)

    @Test
    fun thisMonthRunsFromPaydayWhileFixedDatesStayReal() {
        val transactions = listOf(spent("2026-11-20"), spent("2026-11-26"))
        val payday = MonthStart(25, previousWorkingDay = false)
        val thisMonth = CustomReport("r", "This month", ReportRange.THIS_MONTH)
        assertEquals(-1_000, run(thisMonth, transactions, payday).totalMinor)
        assertEquals(-2_000, run(thisMonth, transactions, MonthStart(1, false)).totalMinor)
        val fixed = CustomReport("r", "Fixed", ReportRange.CUSTOM, startDate = "2026-11-01", endDate = "2026-11-30")
        assertEquals(-2_000, run(fixed, transactions, payday).totalMinor)
    }

    @Test
    fun periodReportsShowTheRealDatesTheyCover() {
        val payday = MonthStart(25, previousWorkingDay = false)
        val calendar = MonthStart(1, false)

        fun dates(
            range: ReportRange,
            monthStart: MonthStart,
        ) = run(CustomReport("r", "Report", range), emptyList(), monthStart).let { it.from to it.to }

        assertEquals("2026-11-25" to "2026-12-24", dates(ReportRange.THIS_MONTH, payday))
        assertEquals("2026-10-25" to "2026-12-24", dates(ReportRange.LAST_MONTH, payday))
        assertEquals("2026-10-01" to "2026-11-30", dates(ReportRange.LAST_MONTH, calendar))
        assertEquals("2026-10-30" to "2026-11-28", dates(ReportRange.LAST_30_DAYS, payday))
        val weekly = CustomReport("r", "Weekly", ReportRange.THIS_MONTH, interval = ReportInterval.WEEKLY)
        assertEquals("2026-11-01" to "2026-11-30", run(weekly, emptyList(), payday).let { it.from to it.to })
    }

    @Test
    fun intervalRowsOpenOnTheRealDaysOfTheirPeriods() {
        val payday = MonthStart(25, previousWorkingDay = false)
        val report = CustomReport("r", "Months", ReportRange.LAST_3_MONTHS, ReportGrouping.INTERVAL)
        val result = run(report, listOf(spent("2026-10-01"), spent("2026-11-26")), payday)
        val days = result.intervals.map(result.intervalDays::getValue)
        assertEquals(true, days.size > 1)
        assertEquals(result.from, days.first().first)
        assertEquals(result.to, days.last().second)
        assertEquals(setOf("25"), days.map { it.first.takeLast(2) }.toSet())
        assertEquals(days.drop(1).map { it.first }, days.dropLast(1).map { ActualDates.addDays(it.second, 1) })
    }

    @Test
    fun anIntervalEndingOnTodaysClampedPeriodDayStillEndsOnItsRealLastDay() {
        val workingDay = MonthStart(1, previousWorkingDay = true)
        val transactions = listOf(spent("2026-11-10"), spent("2027-01-05"))
        val report = CustomReport("r", "All", ReportRange.ALL_TIME, ReportGrouping.INTERVAL)
        val result = runInPeriods(report, transactions, counting(transactions, workingDay), "2026-11-29", ActualRelease.ACTUAL_26_12)
        assertEquals("2026-10-30" to "2026-11-30", result.intervalDays["2026-11"])
        val thisMonth = CustomReport("r", "This month", ReportRange.THIS_MONTH, ReportGrouping.INTERVAL)
        val current = runInPeriods(thisMonth, transactions, counting(transactions, workingDay), "2026-11-29", ActualRelease.ACTUAL_26_12)
        assertEquals(
            current.to,
            current.intervalDays.values
                .last()
                .second,
        )
    }

    @Test
    fun aReportSaysWhyItCantRunYet() {
        val quarterly = CustomReport("r", "Quarters", ReportRange.LAST_12_MONTHS, interval = ReportInterval.QUARTERLY)
        assertEquals(Res.string.reports_custom_quarterly_needs_newer_actual, quarterly.notice(true, ActualRelease.ACTUAL_26_11))
        assertEquals(null, quarterly.notice(true, ActualRelease.ACTUAL_26_12))
        assertEquals(Res.string.reports_custom_enter_dates, quarterly.notice(false, ActualRelease.ACTUAL_26_12))
    }

    @Test
    fun aJustNamedReportStaysOnScreenUntilItReachesTheList() {
        val named = CustomReport("new-id", "Dining")
        val stored = named.copy(name = "Dining out")
        assertEquals(named, customReportDraft("new-id", null, named))
        assertEquals(stored, customReportDraft("new-id", stored, named))
        assertEquals(CustomReport("", ""), customReportDraft("other", null, named))
        assertEquals(CustomReport("", ""), customReportDraft("", null, null))
    }
}
