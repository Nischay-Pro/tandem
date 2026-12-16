package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SchedulePaymentTest {
    private val rest = ""","interval":1,"patterns":[],"skipWeekend":false,"weekendSolveMode":"after","endMode":"never"}"""
    private val monthly = """{"frequency":"monthly","start":"2026-01-15"$rest"""
    private val daily = """{"frequency":"daily","start":"2026-01-01"$rest"""

    @Test
    fun matchStartFollowsActual() {
        assertEquals("2026-12-15", scheduleMatchStartDate("2026-12-15", monthly, "is", false))
        assertEquals("2026-12-15", scheduleMatchStartDate("2026-12-15", monthly, "isapprox", true))
        assertEquals("2026-12-13", scheduleMatchStartDate("2026-12-15", monthly, "isapprox", false))
        assertEquals("2026-12-15", scheduleMatchStartDate("2026-12-15", daily, null, false))
    }

    @Test
    fun paidOccurrenceMovesOn() {
        assertEquals("2026-12-15", owedScheduleDate("2026-12-15", monthly, null, false, emptyList(), "2026-12-16"))
        assertEquals("2026-12-15", owedScheduleDate("2026-12-15", monthly, null, false, listOf("2026-11-15"), "2026-12-16"))
        assertEquals("2027-01-15", owedScheduleDate("2026-12-15", monthly, null, false, listOf("2026-12-15"), "2026-12-16"))
        assertEquals("2027-01-15", owedScheduleDate("2026-12-15", monthly, null, false, listOf("2026-12-14"), "2026-12-15"))
        assertEquals("2027-02-15", owedScheduleDate("2026-12-15", monthly, null, false, listOf("2026-12-15"), "2027-02-01"))
    }

    @Test
    fun paidOneTimeScheduleIsComplete() {
        assertNull(owedScheduleDate("2026-12-15", "\"2026-12-15\"", "is", false, listOf("2026-12-15"), "2026-12-16"))
    }
}
