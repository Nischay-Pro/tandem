package app.tandemforactual.ui.feature.reports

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
import app.tandemforactual.data.planning.ReportRange
import app.tandemforactual.ui.core.state.AppCounting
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

    @Test
    fun thisMonthRunsFromPaydayWhileFixedDatesStayReal() {
        val transactions = listOf(spent("2026-11-20"), spent("2026-11-26"))
        val payday = MonthStart(25, previousWorkingDay = false)
        val thisMonth = CustomReport("r", "This month", ReportRange.THIS_MONTH)
        assertEquals(1_000, runInPeriods(thisMonth, transactions, counting(transactions, payday), "2026-11-28").totalMinor)
        assertEquals(2_000, runInPeriods(thisMonth, transactions, counting(transactions, MonthStart(1, false)), "2026-11-28").totalMinor)
        val fixed = CustomReport("r", "Fixed", ReportRange.CUSTOM, startDate = "2026-11-01", endDate = "2026-11-30")
        assertEquals(2_000, runInPeriods(fixed, transactions, counting(transactions, payday), "2026-11-28").totalMinor)
    }

    @Test
    fun periodReportsShowTheRealDatesTheyCover() {
        val payday = MonthStart(25, previousWorkingDay = false)
        val calendar = MonthStart(1, false)

        fun dates(
            range: ReportRange,
            monthStart: MonthStart,
        ) = runInPeriods(CustomReport("r", "Report", range), emptyList(), counting(emptyList(), monthStart), "2026-11-28")
            .let { it.from to it.to }

        assertEquals("2026-11-25" to "2026-11-28", dates(ReportRange.THIS_MONTH, payday))
        assertEquals("2026-10-25" to "2026-11-24", dates(ReportRange.LAST_MONTH, payday))
        assertEquals("2026-10-01" to "2026-10-31", dates(ReportRange.LAST_MONTH, calendar))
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
