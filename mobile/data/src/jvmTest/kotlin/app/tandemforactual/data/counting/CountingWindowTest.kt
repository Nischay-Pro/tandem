package app.tandemforactual.data.counting

import app.tandemforactual.data.planning.MONTH_START_DAY_KEY
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.planning.monthStartOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CountingWindowTest {
    private val calendar = MonthStart(1, previousWorkingDay = false)

    @Test
    fun aPastMonthIsCountedWhole() {
        assertEquals(CountingWindow("2026-11-01", "2026-11-30", soFar = false), countingWindow("2026-11", calendar, "2026-12-15"))
    }

    @Test
    fun theCurrentMonthStopsAtToday() {
        assertEquals(CountingWindow("2026-12-01", "2026-12-15", soFar = true), countingWindow("2026-12", calendar, "2026-12-15"))
    }

    @Test
    fun theLastDayOfTheMonthIsWhole() {
        assertEquals(CountingWindow("2026-12-01", "2026-12-31", soFar = false), countingWindow("2026-12", calendar, "2026-12-31"))
    }

    @Test
    fun aCustomMonthStartIsUsed() {
        val payday = MonthStart(25, previousWorkingDay = false)
        assertEquals(CountingWindow("2026-11-25", "2026-12-24", soFar = false), countingWindow("2026-11", payday, "2026-12-30"))
        assertEquals(CountingWindow("2026-11-25", "2026-12-15", soFar = true), countingWindow("2026-11", payday, "2026-12-15"))
    }

    @Test
    fun aStartMovedBackFromTheWeekendMovesTheEndToo() {
        val payday = MonthStart(25, previousWorkingDay = true)
        assertEquals(CountingWindow("2026-10-23", "2026-11-24", soFar = false), countingWindow("2026-10", payday, "2026-12-15"))
    }

    @Test
    fun aFuturePeriodHoldsNothing() {
        val window = countingWindow("2027-01", calendar, "2026-12-15")
        assertTrue(window.soFar)
        assertFalse(window.contains("2027-01-01"))
        assertFalse(window.contains("2026-12-15"))
    }

    @Test
    fun aRangeIsCutAtToday() {
        assertEquals(CountingWindow("2026-01-01", "2026-12-15", soFar = true), countingRange("2026-01-01", "2026-12-31", "2026-12-15"))
        assertEquals(CountingWindow("2025-01-01", "2025-12-31", soFar = false), countingRange("2025-01-01", "2025-12-31", "2026-12-15"))
    }

    @Test
    fun containsReadsTheDateOfATimestamp() {
        val window = CountingWindow("2026-12-01", "2026-12-15", soFar = true)
        assertTrue(window.contains("2026-12-15T23:59:59"))
        assertTrue(window.contains("2026-12-01"))
        assertFalse(window.contains("2026-11-30"))
        assertFalse(window.contains("2026-12-16"))
    }

    @Test
    fun daysToGoCountTodayThroughThePeriodsLastDay() {
        val calendar = MonthStart(1, previousWorkingDay = false)
        assertEquals("2026-12-31", periodEnd("2026-12", calendar))
        assertEquals(17, daysToGo("2026-12", calendar, "2026-12-15"))
        assertEquals(1, daysToGo("2026-12", calendar, "2026-12-31"))
        assertEquals(0, daysToGo("2026-12", calendar, "2027-01-02"))
        assertEquals(10, daysToGo("2026-12", MonthStart(25, previousWorkingDay = false), "2027-01-15"))
    }

    @Test
    fun spendingDaysFollowTheCalendarMonthByDefault() {
        assertEquals(SpendingDays(21, 31), spendingDays("2026-12-21", calendar))
        assertEquals(11, spendingDays("2026-12-21", calendar).left)
        assertEquals(SpendingDays(29, 29), spendingDays("2028-02-29", calendar))
        assertEquals(1, spendingDays("2028-02-29", calendar).left)
        assertEquals(SpendingDays(1, 28), spendingDays("2027-02-01", calendar))
    }

    @Test
    fun spendingDaysUseThePeriodHoldingToday() {
        val payday = MonthStart(25, previousWorkingDay = false)
        assertEquals(SpendingDays(27, 30), spendingDays("2026-12-21", payday))
        assertEquals(4, spendingDays("2026-12-21", payday).left)
        assertEquals(SpendingDays(1, 31), spendingDays("2026-12-25", payday))
        assertEquals(1, spendingDays("2026-12-24", payday).left)
    }

    @Test
    fun spendingDaysHandleTheEndOfFebruary() {
        val late = monthStartOf(mapOf(MONTH_START_DAY_KEY to "31"))
        assertEquals(MonthStart(MonthStart.MAX_DAY, previousWorkingDay = false), late)
        assertEquals(SpendingDays(31, 31), spendingDays("2027-02-27", late))
        assertEquals(SpendingDays(1, 28), spendingDays("2027-02-28", late))
        assertEquals(SpendingDays(1, 29), spendingDays("2028-02-28", late))
        assertEquals(SpendingDays(4, 31), spendingDays("2026-12-31", late))
    }

    @Test
    fun onlyTheCurrentBudgetMonthHasSpendingDays() {
        val payday = MonthStart(25, previousWorkingDay = false)
        assertEquals(SpendingDays(27, 30), spendingDaysIn("2026-12", "2026-12-21", payday))
        assertNull(spendingDaysIn("2026-11", "2026-12-21", payday))
        assertNull(spendingDaysIn("2027-01", "2026-12-21", payday))
        assertEquals(SpendingDays(21, 31), spendingDaysIn("2026-12", "2026-12-21", calendar))
    }
}
