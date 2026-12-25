package app.tandemforactual.data.actual

import app.tandemforactual.data.json.intOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

private const val DAYS_FROM_MONDAY_TO_EPOCH = 3L
private const val DAYS_PER_WEEK = 7L
private const val FRIDAY = 5
private const val SATURDAY = 6
private const val ISO_DATE_LENGTH = 10
private const val NEXT_DATE_LOOKAHEAD = 7

/** A calendar day counted from 1970-01-01. */
internal data class Day(
    val epoch: Long,
) : Comparable<Day> {
    val year get() = civilFromDays(epoch).first
    val month get() = civilFromDays(epoch).second
    val dayOfMonth get() = civilFromDays(epoch).third

    /** 1 = Monday … 7 = Sunday. */
    val weekday get() = ((epoch + DAYS_FROM_MONDAY_TO_EPOCH).mod(DAYS_PER_WEEK) + 1).toInt()

    fun plus(days: Long) = Day(epoch + days)

    override fun compareTo(other: Day) = epoch.compareTo(other.epoch)

    override fun toString() = "${ActualMonths.of(year.toInt(), month.toInt())}-${dayOfMonth.toString().padStart(2, '0')}"

    companion object {
        private val YEAR_CHARACTERS = 0..3
        private val MONTH_CHARACTERS = 5..6
        private val DAY_CHARACTERS = 8..9

        fun of(
            year: Long,
            month: Long,
            day: Long,
        ) = Day(daysFromCivil(year, month, day))

        fun parse(iso: String): Day =
            of(iso.substring(YEAR_CHARACTERS).toLong(), iso.substring(MONTH_CHARACTERS).toLong(), iso.substring(DAY_CHARACTERS).toLong())
    }
}

/** Actual's recurring date config (`RecurConfig`), as stored in a schedule's date condition. */
internal data class RecurConfig(
    val frequency: String,
    val start: Day,
    val interval: Int,
    val patterns: List<Pair<String, Int>>,
    val skipWeekend: Boolean,
    val weekendSolveMode: String,
    val count: Int?,
    val end: Day?,
    val shortMonths: ShortMonths,
) {
    companion object {
        /** A date from a schedule record, which carries the rule of the budget it came from. */
        fun parseRecord(json: JsonObject): RecurConfig = parse(json, ShortMonths.markedIn(json))

        fun parse(
            json: JsonObject,
            shortMonths: ShortMonths,
        ): RecurConfig {
            fun text(key: String) = (json[key] as? JsonPrimitive)?.contentOrNull
            val endMode = text("endMode")
            return RecurConfig(
                frequency = text("frequency") ?: error("frequency is required"),
                start = Day.parse(text("start") ?: error("start is required")),
                interval = (json["interval"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 } ?: 1,
                patterns =
                    (json["patterns"] as? JsonArray).orEmpty().map {
                        val pattern = it as JsonObject
                        (pattern["type"] as JsonPrimitive).content to (pattern["value"] as JsonPrimitive).content.toInt()
                    },
                skipWeekend = (json["skipWeekend"] as? JsonPrimitive)?.contentOrNull == "true",
                weekendSolveMode = text("weekendSolveMode") ?: "after",
                count = if (endMode == "after_n_occurrences") (json["endOccurrences"] as? JsonPrimitive)?.intOrNull else null,
                end = if (endMode == "on_date") text("endDate")?.let(Day::parse) else null,
                shortMonths = shortMonths,
            )
        }
    }
}

/**
 * Actual's schedule dates (`shared/schedules.ts` on `@rschedule/core`): each recurrence rule generates RFC 5545-style
 * occurrences, a monthly config with both day and weekday patterns is the union of two rules, and occurrences on a
 * weekend move to the nearest weekday when the config asks for it.
 */
internal object ActualRecurrence {
    private fun skipWeekend(
        day: Day,
        mode: String,
    ): Day =
        when {
            day.weekday < SATURDAY -> day
            mode == "after" -> day.plus(DAYS_PER_WEEK + 1 - day.weekday)
            else -> day.plus((FRIDAY - day.weekday).toLong())
        }

    /** `occursBetween`, both ends included, before any weekend adjustment. */
    fun occursBetween(
        config: RecurConfig,
        from: Day,
        to: Day,
    ): Boolean = RecurrenceRule.of(config).any { rule -> rule.occurrences(from).firstOrNull()?.let { it <= to } == true }

    /** `getNextDate`: the first occurrence on or after [from], or the final occurrence of a finished schedule. */
    fun nextDate(
        config: RecurConfig,
        from: Day,
        noSkipWeekend: Boolean = false,
    ): Day? {
        val all = RecurrenceRule.of(config)
        val date =
            all.mapNotNull { rule -> rule.occurrences(from).firstOrNull() }.minOrNull()
                ?: all.mapNotNull(RecurrenceRule::last).maxOrNull()
                ?: return null
        return if (config.skipWeekend && !noSkipWeekend) skipWeekend(date, config.weekendSolveMode) else date
    }

    /**
     * `getOccurrencesBetween`: every occurrence moved off a weekend when asked that lands in [start, end), the first [limit]
     * of them. A Saturday and a Sunday moved onto the same Monday both count.
     */
    fun occurrencesBetween(
        config: RecurConfig,
        start: Day,
        end: Day,
        limit: Int,
    ): List<Day> {
        val last = end.plus(RecurrenceRule.WEEKEND_PAD - 1)
        val padding = 2 * RecurrenceRule.WEEKEND_PAD.toInt()
        val perRule = limit.coerceAtMost(Int.MAX_VALUE - padding) + padding
        val from = start.plus(-RecurrenceRule.WEEKEND_PAD)
        return RecurrenceRule
            .of(config)
            .flatMap { rule ->
                rule
                    .occurrences(from)
                    .takeWhile { it <= last }
                    .take(perRule)
                    .toList()
            }.distinct()
            .sorted()
            .map { if (config.skipWeekend) skipWeekend(it, config.weekendSolveMode) else it }
            .filter { it >= start && it < end }
            .take(limit)
    }

    /** `schedule/get-upcoming-dates`: the first [count] occurrences on or after [from], each moved off a weekend when asked. */
    fun upcoming(
        config: RecurConfig,
        from: Day,
        count: Int,
    ): List<Day> =
        RecurrenceRule
            .of(config)
            .flatMap { it.occurrences(from).take(count).toList() }
            .distinct()
            .sorted()
            .take(count)
            .map { if (config.skipWeekend) skipWeekend(it, config.weekendSolveMode) else it }

    /** `getNextDateAfter`: the next weekday-adjusted date strictly after [after], looking a few occurrences ahead. */
    fun nextDateAfter(
        config: RecurConfig,
        after: Day,
    ): Day? {
        var start = after.plus(-1)
        return (0 until NEXT_DATE_LOOKAHEAD).firstNotNullOfOrNull {
            val occurrence = nextDate(config, start, noSkipWeekend = true)
            if (occurrence == null || occurrence < start) return null
            val next = nextDate(config, start)
            if (next != null && next > after) {
                next
            } else {
                start = occurrence.plus(1)
                null
            }
        }
    }

    /** `getNextDateFrom` in `schedules/app.ts`: also catches an earlier occurrence moved onto [today] by weekend skipping. */
    fun nextDateFrom(
        config: RecurConfig,
        today: Day,
    ): Day? {
        val next = nextDate(config, today)
        val moved = nextDateAfter(config, today.plus(-1))
        return if (moved != null && (next == null || moved < next)) moved else next
    }

    /** A schedule date condition's value: a fixed `YYYY-MM-DD` date or a recurring config; anything else has no next date. */
    fun nextDateFrom(
        value: JsonElement?,
        today: Day,
        shortMonths: ShortMonths,
    ): Day? =
        when {
            value is JsonPrimitive && value.isString && value.content.length == ISO_DATE_LENGTH -> Day.parse(value.content)
            value is JsonObject && value["frequency"] != null -> nextDateFrom(RecurConfig.parse(value, shortMonths), today)
            else -> null
        }

    fun nextDateAfter(
        value: JsonElement?,
        after: Day,
        shortMonths: ShortMonths,
    ): Day? =
        when {
            value is JsonPrimitive && value.isString && value.content.length == ISO_DATE_LENGTH -> Day.parse(value.content)
            value is JsonObject && value["frequency"] != null -> nextDateAfter(RecurConfig.parse(value, shortMonths), after)
            else -> null
        }
}

/**
 * The next [count] dates a schedule's date rule falls on from [today], as `YYYY-MM-DD`: a one-time date on or after
 * [today], or the occurrences of a repeating rule. A rule Actual couldn't read has no dates.
 */
fun upcomingScheduleDates(
    dateJson: String,
    today: String,
    count: Int,
): List<String> =
    runCatching {
        when (val value = Json.parseToJsonElement(dateJson)) {
            is JsonObject -> ActualRecurrence.upcoming(RecurConfig.parseRecord(value), Day.parse(today), count).map(Day::toString)
            is JsonPrimitive -> listOf(value.content).filter { value.isString && isIsoDate(it) && it >= today }
            else -> emptyList()
        }
    }.getOrDefault(emptyList())
