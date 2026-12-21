package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UpcomingLengthTest {
    @Test
    fun presetsCountTheDaysActualCounts() {
        assertEquals(1, upcomingDays("1", "2026-12-21"))
        assertEquals(7, upcomingDays(DEFAULT_UPCOMING_LENGTH, "2026-12-21"))
        assertEquals(14, upcomingDays("14", "2026-12-21"))
        assertEquals(31, upcomingDays("oneMonth", "2026-12-21"))
        assertEquals(29, upcomingDays("oneMonth", "2028-02-10"))
        assertEquals(28, upcomingDays("oneMonth", "2027-02-10"))
        assertEquals(10, upcomingDays("currentMonth", "2026-12-21"))
        assertEquals(0, upcomingDays("currentMonth", "2026-12-31"))
        assertEquals(0, upcomingDays("currentMonth", "2028-02-29"))
    }

    @Test
    fun customLengthsCountDaysWeeksMonthsAndYears() {
        assertEquals(3, upcomingDays("3-day", "2026-12-21"))
        assertEquals(1, upcomingDays("0-day", "2026-12-21"))
        assertEquals(14, upcomingDays("2-week", "2026-12-21"))
        assertEquals(7, upcomingDays("0-week", "2026-12-21"))
        assertEquals(32, upcomingDays("1-month", "2026-12-21"))
        assertEquals(32, upcomingDays("1-month", "2026-12-31"))
        assertEquals(61, upcomingDays("2-month", "2028-01-31"))
        assertEquals(60, upcomingDays("2-month", "2027-01-31"))
        assertEquals(397, upcomingDays("13-month", "2026-12-21"))
        assertEquals(366, upcomingDays("1-year", "2026-12-21"))
        assertEquals(367, upcomingDays("1-year", "2028-02-29"))
        assertEquals(7, upcomingDays("2-fortnight", "2026-12-21"))
    }

    @Test
    fun numbersAreReadAsJavaScriptReadsThem() {
        assertEquals(30, upcomingDays(" 30", "2026-12-21"))
        assertEquals(30, upcomingDays("30 days", "2026-12-21"))
        assertEquals(5, upcomingDays("+5", "2026-12-21"))
        assertEquals(28, upcomingDays("4abc-week", "2026-12-21"))
    }

    @Test
    fun valuesActualCannotCountFallBackToAWeek() {
        assertEquals(7, upcomingDays("", "2026-12-21"))
        assertEquals(7, upcomingDays("custom", "2026-12-21"))
        assertEquals(7, upcomingDays("x-day", "2026-12-21"))
        assertEquals(7, upcomingDays("x-month", "2026-12-21"))
        assertEquals(7, upcomingDays("x-year", "2026-12-21"))
        assertEquals(7, upcomingDays("99999999999", "2026-12-21"))
        assertEquals(7, upcomingDays("999999999-week", "2026-12-21"))
        assertEquals(7, upcomingDays("999999999-year", "2026-12-21"))
    }

    @Test
    fun customLengthsSplitIntoNumberAndUnit() {
        assertTrue(UPCOMING_LENGTH_PRESETS.none(::isCustomUpcomingLength))
        assertEquals(listOf("day", "week", "month", "year"), UPCOMING_LENGTH_UNITS)
        assertTrue(isCustomUpcomingLength("3-week"))
        assertFalse(isCustomUpcomingLength("currentMonth"))
        assertEquals(3 to "week", customUpcomingLengthParts("3-week"))
        assertEquals(1 to "day", customUpcomingLengthParts("custom"))
        assertEquals(1 to "month", customUpcomingLengthParts("0-month"))
    }

    @Test
    fun theLengthIsSavedToActualsSyncedPreferences() {
        val f = editsFixture()
        val reader = ActualBudgetReader(f.db)
        assertEquals(DEFAULT_UPCOMING_LENGTH, reader.read(EDITS_TODAY).displaySettings.upcomingLength)
        f.edits.setUpcomingLength("2-week")
        assertEquals("2-week", f.one("SELECT value FROM preferences WHERE id = ?", UPCOMING_LENGTH_PREF)?.get("value"))
        assertEquals("2-week", reader.read(EDITS_TODAY).displaySettings.upcomingLength)
        f.edits.setUpcomingLength("")
        assertEquals(DEFAULT_UPCOMING_LENGTH, reader.read(EDITS_TODAY).displaySettings.upcomingLength)
    }
}
