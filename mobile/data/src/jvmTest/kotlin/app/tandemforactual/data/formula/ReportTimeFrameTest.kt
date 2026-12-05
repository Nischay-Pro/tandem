package app.tandemforactual.data.formula

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

class ReportTimeFrameTest {
    private val frames = ReportTimeFrame("2026-03-15")

    private fun range(json: String) = frames.range(Json.parseToJsonElement(json) as JsonObject)

    @Test
    fun liveRangesSlideToEndThisMonth() {
        assertEquals("2025-10" to "2026-03", range("{}"))
        assertEquals("2025-10" to "2026-03", range("""{"mode":""}"""))
        assertEquals("2025-12" to "2026-03", range("""{"start":"2025-10","end":"2026-01","mode":"sliding-window"}"""))
        assertEquals("2025-12" to "2026-03", range("""{"start":"2025-10-05","end":"2026-01-20","mode":"sliding-window"}"""))
        assertEquals("2026-03" to "2025-12", range("""{"start":"2026-05","end":"2026-02","mode":"sliding-window"}"""))
        assertEquals("2026-03-06" to "2026-03-15", range("""{"start":"2026-03-01","end":"2026-03-10"}"""))
        assertEquals("2026-03-15" to "2026-03-15", range("""{"start":"2026-03-10","end":"2026-03-01"}"""))
        assertEquals("2025-01" to "2026-03", range("""{"start":"2025-01","end":"2025-06","mode":"full"}"""))
    }

    @Test
    fun namedRangesFollowTheCalendar() {
        assertEquals("2026-02" to "2026-02", range("""{"mode":"lastMonth"}"""))
        assertEquals("2025-01" to "2025-12", range("""{"mode":"lastYear"}"""))
        assertEquals("2026-01" to "2026-03", range("""{"mode":"yearToDate"}"""))
        assertEquals("2025-01" to "2025-03-15", range("""{"mode":"priorYearToDate"}"""))
        assertEquals("2026-01" to "2026-03", range("""{"mode":"currentQuarter"}"""))
        assertEquals("2025-10" to "2025-12", range("""{"mode":"previousQuarter"}"""))
        assertEquals("2024-01" to "2024-06", range("""{"start":"2024-01","end":"2024-06","mode":"static"}"""))
        val leap = ReportTimeFrame("2024-02-29").range(Json.parseToJsonElement("""{"mode":"priorYearToDate"}""") as JsonObject)
        assertEquals("2023-01" to "2023-02-28", leap)
    }

    @Test
    fun queriesFilterFromTheFirstDayToTheLastDay() {
        val months = Json.parseToJsonElement("""{"start":"2024-01","end":"2024-02","mode":"static"}""") as JsonObject
        assertEquals("2024-01-01" to "2024-02-29", frames.days(months))
        val days = Json.parseToJsonElement("""{"start":"2024-01-05","end":"2024-01-20","mode":"static"}""") as JsonObject
        assertEquals("2024-01-05" to "2024-01-20", frames.days(days))
    }
}
