package app.tandemforactual.ui.core.format

import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

class TodayDateTest {
    private val zoneId = ZoneId.of("America/New_York")
    private val zone = TimeZone.getTimeZone(zoneId)

    private fun at(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int = 0,
    ): Long = ZonedDateTime.of(year, month, day, hour, minute, second, 0, zoneId).toInstant().toEpochMilli()

    @Test
    fun wakesAtTheNextLocalMidnight() {
        assertEquals(24 * 60 * 60_000L, millisUntilNextLocalMidnight(at(2026, 6, 10, 0, 0), zone))
        assertEquals(60 * 60_000L, millisUntilNextLocalMidnight(at(2026, 6, 10, 23, 0), zone))
        assertEquals(60_000L, millisUntilNextLocalMidnight(at(2026, 6, 10, 23, 59), zone))
    }

    @Test
    fun aSpringForwardDayIsAnHourShorter() {
        assertEquals(23 * 60 * 60_000L, millisUntilNextLocalMidnight(at(2026, 3, 8, 0, 0), zone))
    }

    @Test
    fun aFallBackDayIsAnHourLonger() {
        assertEquals(25 * 60 * 60_000L, millisUntilNextLocalMidnight(at(2026, 11, 1, 0, 0), zone))
    }

    @Test
    fun neverSleepsForLessThanASecond() {
        assertEquals(1_000L, millisUntilNextLocalMidnight(at(2026, 6, 10, 23, 59, 59) + 999, zone))
    }
}
