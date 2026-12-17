package app.tandemforactual.data.counting

import app.tandemforactual.data.planning.MonthStart
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
}
