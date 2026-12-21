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
    fun theWindowEndsAfterTheUpcomingDaysButNotPastTheYear9999() {
        assertEquals("2027-01-22", upcomingThrough("2026-12-21", 32))
        assertEquals("2028-02-29", upcomingThrough("2028-02-28", 1))
        assertEquals("9999-12-31", upcomingThrough("2026-12-21", Int.MAX_VALUE))
    }

    @Test
    fun previewDatesRunFromTheNextDateThroughTheWindowEnd() {
        val weekly = """{"frequency":"weekly","start":"2026-10-31"}"""
        assertEquals(
            listOf("2026-11-07", "2026-11-14", "2026-11-21", "2026-11-28"),
            schedulePreviewDates(weekly, "2026-11-07", "2026-11-28"),
        )
        assertEquals(listOf("2026-12-20"), schedulePreviewDates("\"2026-12-20\"", "2026-12-20", "2026-12-31"))
        val daily = schedulePreviewDates("""{"frequency":"daily","start":"2026-11-01"}""", "2026-11-21", "9999-12-31")
        assertEquals(MAX_UPCOMING_DATES, daily.size)
        assertEquals("2027-12-25", daily.last())
    }

    @Test
    fun aRepeatRuleTandemCannotReadHasNoDates() {
        listOf(
            """{"frequency":"fortnightly","start":"2026-11-01"}""",
            """{"frequency":"weekly"}""",
            """{"frequency":"weekly","start":"soon"}""",
            """{"frequency":"weekly","start":"2026-11-07","endMode":"on_date","endDate":"later"}""",
            """{"frequency":"monthly","start":"2026-11-01","patterns":[1]}""",
            """{"frequency":"monthly","start":"2026-11-01","patterns":[{"value":1}]}""",
            """{"frequency":"monthly","start":"2026-11-01","patterns":[{"type":"day","value":"x"}]}""",
            """{"frequency":"monthly","start":"2026-11-01","patterns":[{"type":"someday","value":1}]}""",
        ).forEach { assertEquals(emptyList(), schedulePreviewDates(it, "2026-11-21", "2026-11-28"), it) }
    }

    @Test
    fun aReadableRepeatRuleListsItsDates() {
        fun dates(json: String) = schedulePreviewDates(json, "2026-11-21", "2026-11-30")
        assertEquals(listOf("2026-11-21"), dates("""{"start":"2026-11-01"}"""))
        assertEquals(
            listOf("2026-11-21", "2026-11-30"),
            dates("""{"frequency":"monthly","start":"2026-11-01","patterns":[{"type":"day","value":-1},{"type":"friday","value":2}]}"""),
        )
        assertEquals(
            listOf("2026-11-21", "2026-11-28"),
            dates("""{"frequency":"weekly","start":"2026-11-07","patterns":[{"type":"someday","value":1}]}"""),
        )
        assertEquals(
            listOf("2026-11-21"),
            dates("""{"frequency":"weekly","start":"2026-11-07","endMode":"on_date","endDate":"2026-11-25"}"""),
        )
        assertEquals(listOf("2026-11-21", "2026-11-28"), dates("""{"frequency":"weekly","start":"2026-11-07","endMode":"on_date"}"""))
    }

    @Test
    fun aSchedulesOwnLengthIsReadOnlyWhenItHasOne() {
        val f = editsFixture()

        fun schedules() = ActualBudgetReader(f.db).read(EDITS_TODAY).records.filter { it.type == "schedule" }
        assertTrue(schedules().isNotEmpty())
        assertTrue(schedules().none { CUSTOM_UPCOMING_LENGTH_FIELD in it.body })
        f.db.execute("UPDATE schedules SET custom_upcoming_length = '2-week'")
        assertTrue(schedules().all { it.body[CUSTOM_UPCOMING_LENGTH_FIELD]?.toString() == "\"2-week\"" })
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
