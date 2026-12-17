package app.tandemforactual.data.planning

import app.tandemforactual.data.counting.CountedTransaction
import app.tandemforactual.data.counting.Counting
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.counting.DEFAULT_ACCOUNTS
import app.tandemforactual.data.counting.USD
import app.tandemforactual.data.counting.account
import app.tandemforactual.data.counting.book
import app.tandemforactual.data.counting.countingWindow
import app.tandemforactual.data.counting.firstFlowDate
import app.tandemforactual.data.counting.tx
import kotlin.test.Test
import kotlin.test.assertEquals

class TypicalMonthTest {
    private val calendar = MonthStart(1, previousWorkingDay = false)

    private fun typical(
        rows: List<CountedTransaction>,
        chosenMonthId: String = "2026-11",
        today: String = "2026-11-10",
        months: Int = 3,
        monthStart: MonthStart = calendar,
    ): TypicalMonth {
        val book = book(rows, DEFAULT_ACCOUNTS + account("yen", currency = "JPY"))
        return TypicalMonths.of(
            { Counting.flows(book, countingWindow(it, monthStart, today), USD, CountingOptions()) },
            book.firstFlowDate()?.let(monthStart::monthOf),
            chosenMonthId,
            monthStart.monthOf(today),
            months,
        )
    }

    @Test
    fun usesAFinishedMonthAsItIs() {
        assertEquals(
            TypicalMonth(MonthMoney(2_000, 5_000), TypicalMonthSource.CHOSEN_MONTH, 0, emptyMap()),
            typical(listOf(tx("a", -5_000, "food", date = "2026-10-01"), tx("b", 2_000, "salary", date = "2026-10-02")), "2026-10"),
        )
    }

    @Test
    fun fallsBackToTheMonthSoFarWithoutEarlierMonths() {
        val nothing = TypicalMonth(MonthMoney(0, 0), TypicalMonthSource.MONTH_SO_FAR, 0, emptyMap())
        assertEquals(nothing, typical(emptyList()))
        assertEquals(
            TypicalMonth(MonthMoney(0, 300), TypicalMonthSource.MONTH_SO_FAR, 0, emptyMap()),
            typical(listOf(tx("a", -300, "food", date = "2026-11-02"), tx("b", -900, "food", "brokerage", "2026-10-02"))),
        )
    }

    @Test
    fun averagesRecentFullMonthsAsTheBudgetSheetCounts() {
        val rows =
            listOf(
                tx("1", 3_000, "salary", date = "2026-09-03"),
                tx("2", -1_000, "food", date = "2026-09-04"),
                tx("3", 5_000, "salary", date = "2026-10-03"),
                tx("4", -2_000, "food", date = "2026-10-04"),
                tx("5", 200, "food", date = "2026-10-05"),
                tx("6", 400, date = "2026-10-06"),
                tx("7", -700, date = "2026-10-06"),
                tx("8", -1_500, date = "2026-10-08", transfer = "savings"),
                tx("9", 50_000, "starting", date = "2026-10-09"),
                tx("10", -9_000, "food", "brokerage", "2026-10-10"),
                tx("11", -2_500, date = "2026-10-12", parent = true),
                tx("12", -300, "gifts", date = "2026-10-13"),
                tx("13", 9_999, "salary", date = "2026-11-02"),
            )
        assertEquals(
            TypicalMonth(MonthMoney(4_200, 1_550), TypicalMonthSource.RECENT_FULL_MONTHS, 2, emptyMap()),
            typical(rows),
        )
        assertEquals(
            TypicalMonth(MonthMoney(5_400, 2_100), TypicalMonthSource.RECENT_FULL_MONTHS, 1, emptyMap()),
            typical(rows, today = "2026-11-30", months = 1),
        )
    }

    @Test
    fun countsEachMonthFromTheMonthStart() {
        val payday = MonthStart(25, previousWorkingDay = false)
        val rows = listOf(tx("a", -1_000, "food", date = "2026-10-26"), tx("b", -500, "food", date = "2026-11-24"))
        assertEquals(
            TypicalMonth(MonthMoney(0, 1_500), TypicalMonthSource.RECENT_FULL_MONTHS, 1, emptyMap()),
            typical(rows, today = "2026-11-26", monthStart = payday),
        )
    }

    @Test
    fun namesWhatHadNoRate() {
        val rows =
            listOf(
                tx("a", -1_000, "food", "yen", "2026-09-04"),
                tx("b", -2_000, "food", "yen", "2026-10-04"),
                tx("c", -600, "food", date = "2026-10-05"),
            )
        assertEquals(
            TypicalMonth(MonthMoney(0, 300), TypicalMonthSource.RECENT_FULL_MONTHS, 2, mapOf("JPY" to -3_000L)),
            typical(rows),
        )
    }

    @Test
    fun averagesThreeMonthsUnlessToldOtherwise() {
        val rows = (7..10).map { tx("m$it", -it * 100L, "food", date = "2026-${it.toString().padStart(2, '0')}-05") }
        val book = book(rows)
        val typical =
            TypicalMonths.of(
                { Counting.flows(book, countingWindow(it, calendar, "2026-11-10"), USD, CountingOptions()) },
                "2026-07",
                "2026-11",
                "2026-11",
            )
        assertEquals(TypicalMonth(MonthMoney(0, 900), TypicalMonthSource.RECENT_FULL_MONTHS, 3, emptyMap()), typical)
    }

    @Test
    fun neverReportsNegativeMoney() {
        assertEquals(
            TypicalMonth(MonthMoney(0, 0), TypicalMonthSource.RECENT_FULL_MONTHS, 1, emptyMap()),
            typical(listOf(tx("a", -500, "salary", date = "2026-10-03"), tx("b", 800, "food", date = "2026-10-04"))),
        )
    }
}
