package app.tandemforactual.data.actual

import app.tandemforactual.data.calendar.CivilCalendar
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** Actual's synced preference for how far ahead scheduled transactions show as upcoming. */
const val UPCOMING_LENGTH_PREF = "upcomingScheduledTransactionLength"

/** A schedule's own upcoming length in Actual, which wins over the budget's. */
const val CUSTOM_UPCOMING_LENGTH_FIELD = "custom_upcoming_length"

/** Actual's `DEFAULT_UPCOMING_SCHEDULE_DAYS`. */
const val DEFAULT_UPCOMING_LENGTH = "7"

private const val ONE_MONTH = "oneMonth"
private const val CURRENT_MONTH = "currentMonth"
private const val DAY_UNIT = "day"
private const val WEEK_UNIT = "week"
private const val MONTH_UNIT = "month"
private const val YEAR_UNIT = "year"

/** Actual's `UPCOMING_LENGTH_PRESET_VALUES`, in its menu order. */
val UPCOMING_LENGTH_PRESETS = listOf("1", DEFAULT_UPCOMING_LENGTH, "14", ONE_MONTH, CURRENT_MONTH)

/** The units Actual's custom upcoming length offers, in its menu order. */
val UPCOMING_LENGTH_UNITS = listOf(DAY_UNIT, WEEK_UNIT, MONTH_UNIT, YEAR_UNIT)

/** The most dates one schedule lists as upcoming, so a huge length on a daily schedule can't fill memory. */
const val MAX_UPCOMING_DATES = 400

/** The last date that still sorts as text: later window ends stop here. */
private const val LAST_TEXT_DATE = "9999-12-31"

/** The last day [days] after [today] that counts as upcoming, no later than the year 9999. */
fun upcomingThrough(
    today: String,
    days: Int,
): String {
    val end = Day.parse(today).plus(days.toLong())
    return if (end > Day.parse(LAST_TEXT_DATE)) LAST_TEXT_DATE else end.toString()
}

/**
 * The dates Actual's `computeSchedulePreviewTransactions` lists for a schedule: its [nextDate], then for a repeating rule
 * each occurrence from [nextDate] through [through], missed ones included. At most [MAX_UPCOMING_DATES], so the work
 * follows how often the schedule repeats, not how long the window is. A repeating rule Tandem can't read has no dates.
 */
fun schedulePreviewDates(
    dateJson: String,
    nextDate: String,
    through: String,
): List<String> {
    val value = Json.parseToJsonElement(dateJson)
    if (value !is JsonObject || value["frequency"] == null) return listOf(nextDate)
    val config = readableRecurConfig(value) ?: return emptyList()
    val repeats =
        ActualRecurrence
            .occurrencesBetween(config, Day.parse(nextDate), Day.parse(through).plus(1), MAX_UPCOMING_DATES)
            .map(Day::toString)
    return (listOf(nextDate) + repeats).distinct().take(MAX_UPCOMING_DATES)
}

/** Saves the budget's upcoming length to Actual's synced preferences, as its Change upcoming length dialog does. */
fun ActualBudgetEdits.setUpcomingLength(length: String) = writer.update("preferences", UPCOMING_LENGTH_PREF, mapOf("value" to length))

/** Actual's `isCustomUpcomingLength`. */
fun isCustomUpcomingLength(length: String): Boolean = length !in UPCOMING_LENGTH_PRESETS

/** The number and unit of a custom length such as `3-week`, as Actual's custom length control reads it. */
fun customUpcomingLengthParts(length: String): Pair<Int, String> {
    val parts = length.split('-')
    return (parseLeadingInt(parts[0])?.takeIf { it > 0 } ?: 1) to (parts.getOrNull(1) ?: UPCOMING_LENGTH_UNITS.first())
}

/**
 * Actual's `getUpcomingDays`: how many days after [today] a schedule still counts as upcoming. Month and year lengths
 * count from the first of this month and add one, as Actual does. A value Actual can't turn into a number, where its
 * date maths would fail, counts as the default week.
 */
fun upcomingDays(
    length: String,
    today: String,
): Int {
    val (year, month, day) = today.split('-').map(String::toLong)
    val monthDays = daysInMonth(year, month)
    return when {
        length == CURRENT_MONTH -> monthDays - day
        length == ONE_MONTH -> monthDays
        '-' in length -> customDays(length, year, month)
        else -> parseLeadingInt(length)?.toLong()
    }?.toInt() ?: DEFAULT_UPCOMING_LENGTH.toInt()
}

private fun customDays(
    length: String,
    year: Long,
    month: Long,
): Long? {
    val parts = length.split('-')
    val value = parseLeadingInt(parts[0])?.coerceAtLeast(1)?.toLong()
    return when (parts[1]) {
        DAY_UNIT -> value
        WEEK_UNIT -> value?.times(CivilCalendar.DAYS_PER_WEEK)
        MONTH_UNIT -> value?.let { daysToMonthStart(year, month, it) }
        YEAR_UNIT -> value?.let { daysToMonthStart(year, month, it * CivilCalendar.MONTHS_PER_YEAR) }
        else -> DEFAULT_UPCOMING_LENGTH.toLong()
    }?.takeIf { it <= Int.MAX_VALUE }
}

/** Days from the first of this month to the first of the month [months] later, plus one. */
private fun daysToMonthStart(
    year: Long,
    month: Long,
    months: Long,
): Long {
    val index = month - 1 + months
    val target = daysFromCivil(year + index / CivilCalendar.MONTHS_PER_YEAR, index % CivilCalendar.MONTHS_PER_YEAR + 1, 1)
    return target - daysFromCivil(year, month, 1) + 1
}

/** JavaScript's `parseInt` for base ten: optional spaces and plus sign, then the digits that follow; null without any. */
private fun parseLeadingInt(text: String): Int? {
    val match = LEADING_INT.find(text.trimStart()) ?: return null
    return match.value.toIntOrNull()
}

private val LEADING_INT = Regex("^\\+?\\d+")
