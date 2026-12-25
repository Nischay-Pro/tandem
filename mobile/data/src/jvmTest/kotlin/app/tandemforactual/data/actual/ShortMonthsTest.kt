package app.tandemforactual.data.actual

import app.tandemforactual.data.planning.CashFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

private class Case(
    val name: String,
    val config: String,
    val after: String,
    val count: Int,
    val lastDay: List<String>,
    val skip: List<String>,
)

private const val UNLIMITED = ""

private fun monthly(
    start: String,
    patterns: String = "",
    extra: String = UNLIMITED,
    interval: Int? = null,
) = """{"frequency":"monthly","start":"$start","patterns":[$patterns]${interval?.let { ""","interval":$it""" } ?: ""}$extra}"""

private fun yearly(
    start: String,
    extra: String = UNLIMITED,
    interval: Int? = null,
) = """{"frequency":"yearly","start":"$start","patterns":[]${interval?.let { ""","interval":$it""" } ?: ""}$extra}"""

private const val FIRST_FRIDAY = """{"type":"FR","value":1}"""

private fun day(value: Int) = """{"type":"day","value":$value}"""

private fun dates(vararg values: String) = values.toList()

private fun after(count: Int) = ""","endMode":"after_n_occurrences","endOccurrences":$count"""

private fun until(date: String) = ""","endMode":"on_date","endDate":"$date""""

private val CASES =
    listOf(
        Case(
            "day 31 skips or clamps each short month",
            monthly("2024-01-31", day(31)),
            "2024-01-30",
            7,
            dates("2024-01-31", "2024-02-29", "2024-03-31", "2024-04-30", "2024-05-31", "2024-06-30", "2024-07-31"),
            dates("2024-01-31", "2024-03-31", "2024-05-31", "2024-07-31", "2024-08-31", "2024-10-31", "2024-12-31"),
        ),
        Case(
            "day 31 in a non-leap February",
            monthly("2023-01-31", day(31)),
            "2023-01-30",
            2,
            dates("2023-01-31", "2023-02-28"),
            dates("2023-01-31", "2023-03-31"),
        ),
        Case(
            "day 30 never overshoots to day 31",
            monthly("2024-01-30", day(30)),
            "2024-01-29",
            3,
            dates("2024-01-30", "2024-02-29", "2024-03-30"),
            dates("2024-01-30", "2024-03-30", "2024-04-30"),
        ),
        Case(
            "day 29 in a leap year has one February date",
            monthly("2024-01-29", day(29)),
            "2024-01-28",
            3,
            dates("2024-01-29", "2024-02-29", "2024-03-29"),
            dates("2024-01-29", "2024-02-29", "2024-03-29"),
        ),
        Case(
            "day 29 in a non-leap February",
            monthly("2023-01-29", day(29)),
            "2023-01-28",
            2,
            dates("2023-01-29", "2023-02-28"),
            dates("2023-01-29", "2023-03-29"),
        ),
        Case(
            "day 31 after three occurrences keeps the count",
            monthly("2024-01-31", day(31), after(3)),
            "2024-01-30",
            4,
            dates("2024-01-31", "2024-02-29", "2024-03-31"),
            dates("2024-01-31", "2024-03-31", "2024-05-31"),
        ),
        Case(
            "day 31 until a date",
            monthly("2024-01-31", day(31), until("2024-06-15")),
            "2024-01-30",
            6,
            dates("2024-01-31", "2024-02-29", "2024-03-31", "2024-04-30", "2024-05-31"),
            dates("2024-01-31", "2024-03-31", "2024-05-31"),
        ),
        Case(
            "days 15 and 31 after three occurrences",
            monthly("2024-01-01", day(15) + "," + day(31), after(3)),
            "2023-12-31",
            5,
            dates("2024-01-15", "2024-01-31", "2024-02-15"),
            dates("2024-01-15", "2024-01-31", "2024-02-15"),
        ),
        Case(
            "a day and a weekday after three occurrences count together",
            monthly("2024-01-01", day(31) + "," + FIRST_FRIDAY, after(3)),
            "2023-12-31",
            8,
            dates("2024-01-05", "2024-01-31", "2024-02-02"),
            dates("2024-01-05", "2024-01-31", "2024-02-02", "2024-03-01", "2024-03-31", "2024-05-31"),
        ),
        Case(
            "days 30 and 31 until a date",
            monthly("2024-01-01", day(30) + "," + day(31), until("2024-06-15")),
            "2023-12-31",
            9,
            dates("2024-01-30", "2024-01-31", "2024-02-29", "2024-03-30", "2024-03-31", "2024-04-30", "2024-05-30", "2024-05-31"),
            dates("2024-01-30", "2024-01-31", "2024-03-30", "2024-03-31", "2024-04-30", "2024-05-30", "2024-05-31"),
        ),
        Case(
            "days 30 and 31 share one February date",
            monthly("2024-01-01", day(30) + "," + day(31)),
            "2023-12-31",
            3,
            dates("2024-01-30", "2024-01-31", "2024-02-29"),
            dates("2024-01-30", "2024-01-31", "2024-03-30"),
        ),
        Case(
            "the last day pattern never changes",
            monthly("2023-01-31", day(-1)),
            "2023-01-30",
            2,
            dates("2023-01-31", "2023-02-28"),
            dates("2023-01-31", "2023-02-28"),
        ),
        Case(
            "a day and a weekday union",
            monthly("2024-01-29", day(29) + "," + FIRST_FRIDAY),
            "2024-01-28",
            4,
            dates("2024-01-29", "2024-02-02", "2024-02-29", "2024-03-01"),
            dates("2024-01-29", "2024-02-02", "2024-02-29", "2024-03-01"),
        ),
        Case(
            "a start in the middle of a short month",
            monthly("2025-02-15", day(30)),
            "2025-02-14",
            1,
            dates("2025-02-28"),
            dates("2025-03-30"),
        ),
        Case(
            "day 31 every other month",
            monthly("2023-12-31", day(31), interval = 2),
            "2023-12-30",
            3,
            dates("2023-12-31", "2024-02-29", "2024-04-30"),
            dates("2023-12-31", "2024-08-31", "2024-10-31"),
        ),
        Case(
            "day 30 every other month never reaches a short month",
            monthly("2026-09-30", day(30), interval = 2),
            "2026-09-29",
            4,
            dates("2026-09-30", "2026-11-30", "2027-01-30", "2027-03-30"),
            dates("2026-09-30", "2026-11-30", "2027-01-30", "2027-03-30"),
        ),
        Case(
            "day 30 every other month from February",
            monthly("2027-02-28", day(30), interval = 2),
            "2027-02-27",
            3,
            dates("2027-02-28", "2027-04-30", "2027-06-30"),
            dates("2027-04-30", "2027-06-30", "2027-08-30"),
        ),
        Case(
            "day 31 every other month from October",
            monthly("2026-10-31", day(31), interval = 2),
            "2026-10-30",
            4,
            dates("2026-10-31", "2026-12-31", "2027-02-28", "2027-04-30"),
            dates("2026-10-31", "2026-12-31", "2027-08-31", "2027-10-31"),
        ),
        Case(
            "day 30 every ten months reaches February once",
            monthly("2026-04-30", day(30), interval = 10),
            "2026-04-29",
            4,
            dates("2026-04-30", "2027-02-28", "2027-12-30", "2028-10-30"),
            dates("2026-04-30", "2027-12-30", "2028-10-30", "2029-08-30"),
        ),
        Case(
            "day 29 every ten months counts the leap day once",
            monthly("2027-04-29", day(29), interval = 10),
            "2027-04-28",
            3,
            dates("2027-04-29", "2028-02-29", "2028-12-29"),
            dates("2027-04-29", "2028-02-29", "2028-12-29"),
        ),
        Case(
            "a bare monthly schedule from day 31",
            monthly("2026-10-31"),
            "2026-10-30",
            4,
            dates("2026-10-31", "2026-11-30", "2026-12-31", "2027-01-31"),
            dates("2026-10-31", "2026-12-31", "2027-01-31", "2027-03-31"),
        ),
        Case(
            "a bare monthly schedule from day 30",
            monthly("2024-01-30"),
            "2024-01-29",
            3,
            dates("2024-01-30", "2024-02-29", "2024-03-30"),
            dates("2024-01-30", "2024-03-30", "2024-04-30"),
        ),
        Case(
            "a bare monthly schedule from day 28",
            monthly("2023-02-28"),
            "2023-02-27",
            3,
            dates("2023-02-28", "2023-03-28", "2023-04-28"),
            dates("2023-02-28", "2023-03-28", "2023-04-28"),
        ),
        Case(
            "a bare day 30 schedule after three occurrences",
            monthly("2024-01-30", extra = after(3)),
            "2024-01-29",
            4,
            dates("2024-01-30", "2024-02-29", "2024-03-30"),
            dates("2024-01-30", "2024-03-30", "2024-04-30"),
        ),
        Case(
            "a bare day 31 schedule after three occurrences",
            monthly("2024-01-31", extra = after(3)),
            "2024-01-30",
            4,
            dates("2024-01-31", "2024-02-29", "2024-03-31"),
            dates("2024-01-31", "2024-03-31", "2024-05-31"),
        ),
        Case(
            "day 30 every five months after three occurrences",
            monthly("2026-09-30", day(30), after(3), interval = 5),
            "2026-09-29",
            4,
            dates("2026-09-30", "2027-02-28", "2027-07-30"),
            dates("2026-09-30", "2027-07-30", "2027-12-30"),
        ),
        Case(
            "day 29 after three occurrences counts the leap day once",
            monthly("2024-01-29", day(29), after(3)),
            "2024-01-28",
            4,
            dates("2024-01-29", "2024-02-29", "2024-03-29"),
            dates("2024-01-29", "2024-02-29", "2024-03-29"),
        ),
        Case(
            "February 29 falls back to February 28 in other years",
            yearly("2028-02-29"),
            "2028-02-28",
            4,
            dates("2028-02-29", "2029-02-28", "2030-02-28", "2031-02-28"),
            dates("2028-02-29", "2032-02-29", "2036-02-29", "2040-02-29"),
        ),
        Case(
            "February 29 every other year keeps its grid",
            yearly("2028-02-29", interval = 2),
            "2028-02-28",
            3,
            dates("2028-02-29", "2030-02-28", "2032-02-29"),
            dates("2028-02-29", "2032-02-29", "2036-02-29"),
        ),
        Case(
            "February 29 after three occurrences",
            yearly("2028-02-29", after(3)),
            "2028-02-28",
            4,
            dates("2028-02-29", "2029-02-28", "2030-02-28"),
            dates("2028-02-29", "2032-02-29", "2036-02-29"),
        ),
        Case(
            "a yearly date on May 15",
            yearly("2028-05-15"),
            "2028-05-14",
            3,
            dates("2028-05-15", "2029-05-15", "2030-05-15"),
            dates("2028-05-15", "2029-05-15", "2030-05-15"),
        ),
        Case(
            "a yearly date on February 28",
            yearly("2028-02-28"),
            "2028-02-27",
            3,
            dates("2028-02-28", "2029-02-28", "2030-02-28"),
            dates("2028-02-28", "2029-02-28", "2030-02-28"),
        ),
    )

class ShortMonthsTest {
    private fun occurrences(
        case: Case,
        rule: ShortMonths,
    ): List<String> {
        val config = RecurConfig.parse(Json.parseToJsonElement(case.config).jsonObject, rule)
        val found = mutableListOf<String>()
        var cursor = Day.parse(case.after)
        repeat(case.count) {
            val next = ActualRecurrence.nextDateAfter(config, cursor) ?: return found
            found += next.toString()
            cursor = next
        }
        return found
    }

    @Test
    fun actual27_1UsesTheLastDayOfAShortMonth() {
        for (case in CASES) assertEquals(case.lastDay, occurrences(case, ShortMonths.LAST_DAY), case.name)
    }

    @Test
    fun actual26_12StillSkipsTheMonth() {
        for (case in CASES) assertEquals(case.skip, occurrences(case, ShortMonths.SKIP), case.name)
    }

    @Test
    fun theFirstDateAfterTodayFollowsTheRule() {
        val value = Json.parseToJsonElement(monthly("2026-01-31", day(31)))
        val today = Day.parse("2026-02-10")
        assertEquals("2026-03-31", ActualRecurrence.nextDateFrom(value, today, ShortMonths.SKIP).toString())
        assertEquals("2026-02-28", ActualRecurrence.nextDateFrom(value, today, ShortMonths.LAST_DAY).toString())
        assertEquals("2026-04-30", ActualRecurrence.nextDateAfter(value, Day.parse("2026-03-31"), ShortMonths.LAST_DAY).toString())
        assertEquals("2026-05-31", ActualRecurrence.nextDateAfter(value, Day.parse("2026-03-31"), ShortMonths.SKIP).toString())
    }

    @Test
    fun weekendMovesAndEndDatesApplyAfterTheClampedDate() {
        val config = """{"frequency":"monthly","start":"2026-01-31","patterns":[${day(
            31,
        )}],"skipWeekend":true,"weekendSolveMode":"before"}"""
        val clamped = RecurConfig.parse(Json.parseToJsonElement(config).jsonObject, ShortMonths.LAST_DAY)
        assertEquals("2026-02-27", ActualRecurrence.nextDate(clamped, Day.parse("2026-02-01")).toString())
        assertEquals(
            listOf("2026-02-27", "2026-03-31", "2026-04-30"),
            ActualRecurrence.upcoming(clamped, Day.parse("2026-02-01"), 3).map(Day::toString),
        )
        val finished =
            RecurConfig.parse(
                Json.parseToJsonElement(monthly("2026-01-31", day(31), until("2026-03-01"))).jsonObject,
                ShortMonths.LAST_DAY,
            )
        assertEquals("2026-02-28", ActualRecurrence.nextDate(finished, Day.parse("2026-06-01")).toString())
    }

    @Test
    fun aRecordsDateCarriesItsBudgetsRuleToEveryReader() {
        val plain = monthly("2026-01-31", day(31))
        val marked = ShortMonths.LAST_DAY.markDate(plain)
        assertEquals(plain, ShortMonths.SKIP.markDate(plain))
        assertEquals("\"2026-02-01\"", ShortMonths.LAST_DAY.markDate("\"2026-02-01\""))
        assertEquals(ShortMonths.LAST_DAY, ShortMonths.markedIn(Json.parseToJsonElement(marked)))
        assertEquals(ShortMonths.SKIP, ShortMonths.markedIn(Json.parseToJsonElement(plain)))
        assertEquals(ShortMonths.SKIP, ShortMonths.markedIn(null))
        assertEquals(listOf("2026-03-31"), upcomingScheduleDates(plain, "2026-02-10", 1))
        assertEquals(listOf("2026-02-28"), upcomingScheduleDates(marked, "2026-02-10", 1))
        assertEquals(listOf("2026-03-31"), CashFlow.scheduleDates(plain, "2026-02-10", "2026-03-31"))
        assertEquals(listOf("2026-02-28", "2026-03-31"), CashFlow.scheduleDates(marked, "2026-02-10", "2026-03-31"))
        assertEquals(Json.parseToJsonElement(plain), Json.parseToJsonElement(marked).withoutShortMonthsMark())
        assertEquals(JsonPrimitive("2026-02-01"), JsonPrimitive("2026-02-01").withoutShortMonthsMark())
        assertEquals(JsonPrimitive("2026-02-01"), ShortMonths.LAST_DAY.marking(JsonPrimitive("2026-02-01")))
    }

    @Test
    fun aRulesRecurringDatesAreMarkedAndNothingElse() {
        val rule =
            Json
                .parseToJsonElement(
                    """{"conditions":[{"field":"date","op":"is","value":${monthly("2026-01-31", day(31))}},""" +
                        """{"field":"date","op":"is","value":"2026-02-01"},{"field":"amount","op":"is","value":-5},{"field":"date"}]}""",
                ).jsonObject
        assertEquals(rule, ShortMonths.SKIP.markingRule(rule))
        val conditions =
            ShortMonths.LAST_DAY
                .markingRule(rule)
                .getValue("conditions")
                .jsonArray
        assertEquals(ShortMonths.LAST_DAY, ShortMonths.markedIn(conditions[0].jsonObject["value"]))
        assertEquals(JsonPrimitive("2026-02-01"), conditions[1].jsonObject["value"])
        assertEquals(rule.getValue("conditions").jsonArray[2], conditions[2])
        assertEquals(rule.getValue("conditions").jsonArray[3], conditions[3])
        assertEquals(JsonObject(emptyMap()), ShortMonths.LAST_DAY.markingRule(JsonObject(emptyMap())))
    }

    @Test
    fun aDatabaseKnowsItsOwnRuleAndSkipsUntilItDoes() {
        val db =
            ActualDatabase(
                androidx.sqlite.driver.bundled
                    .BundledSQLiteDriver()
                    .open(":memory:"),
            )
        assertEquals(ShortMonths.SKIP, db.rule)
        db.shortMonths = ShortMonths.LAST_DAY
        assertEquals(ShortMonths.LAST_DAY, db.rule)
    }

    @Test
    fun aMarkNeverSurvivesIntoAScheduleFormsDate() {
        val fields = buildJsonObject { put("date", Json.parseToJsonElement(ShortMonths.LAST_DAY.markDate(monthly("2026-01-31", day(31))))) }
        assertEquals(Json.parseToJsonElement(monthly("2026-01-31", day(31))), fields.withoutDateMark().getValue("date"))
        assertEquals(JsonObject(emptyMap()), JsonObject(emptyMap()).withoutDateMark())
    }

    @Test
    fun aMarkNeverSurvivesIntoARuleWrittenToActual() {
        val date = Json.parseToJsonElement(ShortMonths.LAST_DAY.markDate(monthly("2026-01-31", day(31))))
        val condition =
            buildJsonObject {
                put("field", "date")
                put("op", "is")
                put("value", date)
            }
        val written = RuleWire.internal(kotlinx.serialization.json.JsonArray(listOf(condition, buildJsonObject { put("field", "notes") })))
        assertEquals(false, written.contains(ShortMonths.MARK))
        assertEquals(true, written.contains("frequency"))
    }

    @Test
    fun aMarkIsReadFromTheJsonTextOfADate() {
        val plain = monthly("2026-01-31", day(31))
        assertEquals(ShortMonths.LAST_DAY, ShortMonths.markedInJson(ShortMonths.LAST_DAY.markDate(plain)))
        assertEquals(ShortMonths.SKIP, ShortMonths.markedInJson(plain))
        assertEquals(ShortMonths.SKIP, ShortMonths.markedInJson("not json"))
    }

    @Test
    fun endingOnADateKeepsTheEndDayLikeActual() {
        fun dates(config: String): List<String> {
            val value = Json.parseToJsonElement(config)
            val found = mutableListOf<String>()
            var next = ActualRecurrence.nextDateFrom(value, Day.parse("2026-12-01"), ShortMonths.SKIP)
            while (next != null && found.size < 8) {
                found += next.toString()
                next = ActualRecurrence.nextDateAfter(value, next, ShortMonths.SKIP)
            }
            return found
        }

        fun ending(
            frequency: String,
            start: String,
            end: String,
            skipWeekend: Boolean = false,
        ) = """{"frequency":"$frequency","start":"$start","patterns":[],"interval":1,"skipWeekend":$skipWeekend,""" +
            """"weekendSolveMode":"after","endMode":"on_date","endDate":"$end"}"""
        assertEquals(listOf("2027-01-15", "2027-02-15", "2027-03-15"), dates(ending("monthly", "2027-01-15", "2027-03-15")))
        assertEquals(
            listOf("2027-01-04", "2027-01-11", "2027-01-18", "2027-01-25"),
            dates(ending("weekly", "2027-01-04", "2027-01-25")),
        )
        assertEquals(
            listOf("2027-01-04", "2027-01-05", "2027-01-06", "2027-01-07"),
            dates(ending("daily", "2027-01-04", "2027-01-07")),
        )
        assertEquals(listOf("2027-01-11", "2027-02-09", "2027-03-09"), dates(ending("monthly", "2027-01-09", "2027-03-09", true)))
    }
}
