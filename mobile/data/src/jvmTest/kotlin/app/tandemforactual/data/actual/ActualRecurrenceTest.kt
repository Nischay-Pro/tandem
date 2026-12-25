package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class ActualRecurrenceTest {
    @Test
    fun nextDatesMatchActual() {
        val cases = Json.parseToJsonElement(checkNotNull(javaClass.getResource("/actual/schedule-dates.json")).readText()).jsonArray
        var checked = 0
        for (case in cases) {
            val config = RecurConfig.parse(case.jsonObject.getValue("config").jsonObject, ShortMonths.SKIP)
            for (result in case.jsonObject.getValue("results").jsonArray) {
                val row = result.jsonObject
                val day = Day.parse(row.getValue("day").jsonPrimitive.content)
                val label = "${case.jsonObject["config"]} on $day"
                assertEquals(row["next"]?.jsonPrimitive?.contentOrNull, ActualRecurrence.nextDate(config, day)?.toString(), "next $label")
                assertEquals(
                    row["from"]?.jsonPrimitive?.contentOrNull,
                    ActualRecurrence.nextDateFrom(config, day)?.toString(),
                    "from $label",
                )
                assertEquals(
                    row["after"]?.jsonPrimitive?.contentOrNull,
                    ActualRecurrence.nextDateAfter(config, day)?.toString(),
                    "after $label",
                )
                checked++
            }
        }
        assertEquals(16 * 56, checked)
    }

    @Test
    fun conditionValuesCoverFixedAndUnknownDates() {
        val today = Day.parse("2026-11-21")
        assertEquals("2026-12-01", ActualRecurrence.nextDateFrom(JsonPrimitive("2026-12-01"), today, ShortMonths.SKIP).toString())
        assertEquals("2026-12-01", ActualRecurrence.nextDateAfter(JsonPrimitive("2026-12-01"), today, ShortMonths.SKIP).toString())
        assertEquals(null, ActualRecurrence.nextDateFrom(JsonPrimitive("2026-12"), today, ShortMonths.SKIP))
        assertEquals(null, ActualRecurrence.nextDateAfter(JsonNull, today, ShortMonths.SKIP))
        assertEquals(7, Day.parse("2026-11-22").weekday)

        fun config(json: String) = RecurConfig.parse(Json.parseToJsonElement(json).jsonObject, ShortMonths.SKIP)
        assertEquals(
            null,
            ActualRecurrence.nextDate(
                config("""{"frequency":"monthly","start":"2026-02-01","interval":12,"patterns":[{"type":"day","value":30}]}"""),
                today,
            ),
        )
        assertEquals(
            null,
            ActualRecurrence.nextDate(
                config("""{"frequency":"monthly","start":"2026-01-01","patterns":[{"type":"friday","value":0}]}"""),
                today,
            ),
        )
        assertEquals(
            null,
            ActualRecurrence.nextDateAfter(
                config("""{"frequency":"monthly","start":"2026-01-01","patterns":[{"type":"friday","value":0}]}"""),
                today,
            ),
        )
    }

    @Test
    fun longRunningSchedulesKeepTheirDates() {
        fun config(json: String) = RecurConfig.parse(Json.parseToJsonElement(json).jsonObject, ShortMonths.SKIP)
        val today = Day.parse("2026-11-21")
        val daily = config("""{"frequency":"daily","start":"2010-01-01"}""")
        assertEquals("2026-11-21", ActualRecurrence.nextDate(daily, today).toString())
        assertEquals("2026-11-22", ActualRecurrence.nextDateAfter(daily, today).toString())
        assertEquals(true, ActualRecurrence.occursBetween(daily, today, today))
        assertEquals(
            "2026-11-30",
            ActualRecurrence.nextDate(config("""{"frequency":"weekly","start":"1900-01-01","interval":2}"""), today).toString(),
        )
        assertEquals(
            "2024-12-31",
            ActualRecurrence
                .nextDate(config("""{"frequency":"daily","start":"2000-01-01","endMode":"on_date","endDate":"2024-12-31"}"""), today)
                .toString(),
        )
        assertEquals(
            "2016-06-04",
            ActualRecurrence
                .nextDate(
                    config("""{"frequency":"daily","start":"2000-01-01","endMode":"after_n_occurrences","endOccurrences":6000}"""),
                    today,
                ).toString(),
        )
        assertEquals(
            null,
            ActualRecurrence.nextDate(
                config(
                    """{"frequency":"monthly","start":"2000-01-01","patterns":[{"type":"friday","value":0}],"endMode":"on_date","endDate":"2001-01-01"}""",
                ),
                today,
            ),
        )
    }

    @Test
    fun upcomingDatesListTheNextOccurrencesLikeActual() {
        val firstAndThirdFriday =
            """{"frequency":"monthly","start":"2026-11-01","interval":1,"skipWeekend":true,"weekendSolveMode":"before",""" +
                """"patterns":[{"type":"FR","value":1},{"type":"FR","value":3},{"type":"day","value":-1}],"endMode":"never"}"""
        assertEquals(
            listOf("2026-11-20", "2026-11-30", "2026-12-04", "2026-12-18"),
            upcomingScheduleDates(firstAndThirdFriday, "2026-11-19", 4),
        )
        assertEquals(
            listOf("2026-11-27", "2026-12-11"),
            upcomingScheduleDates("""{"frequency":"weekly","start":"2026-11-13","interval":2}""", "2026-11-21", 2),
        )
        assertEquals(listOf("2026-12-24"), upcomingScheduleDates("\"2026-12-24\"", "2026-11-21", 3))
        assertEquals(emptyList(), upcomingScheduleDates("\"2026-10-24\"", "2026-11-21", 3))
        assertEquals(emptyList(), upcomingScheduleDates("5", "2026-11-21", 3))
        assertEquals(emptyList(), upcomingScheduleDates("[]", "2026-11-21", 3))
        assertEquals(emptyList(), upcomingScheduleDates("{", "2026-11-21", 3))
    }
}
