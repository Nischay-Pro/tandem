package app.tandemforactual.data.actual

import app.tandemforactual.data.calendar.CivilCalendar

/** Actual's synced preference for how far ahead scheduled transactions show as upcoming. */
const val UPCOMING_LENGTH_PREF = "upcomingScheduledTransactionLength"

/** Actual's `DEFAULT_UPCOMING_SCHEDULE_DAYS`. */
const val DEFAULT_UPCOMING_LENGTH = "7"

/** Actual's `UPCOMING_LENGTH_PRESET_VALUES`, in its menu order. */
val UPCOMING_LENGTH_PRESETS = listOf("1", DEFAULT_UPCOMING_LENGTH, "14", "oneMonth", "currentMonth")

/** The units Actual's custom upcoming length offers, in its menu order. */
val UPCOMING_LENGTH_UNITS = listOf("day", "week", "month", "year")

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
        length == "currentMonth" -> monthDays - day
        length == "oneMonth" -> monthDays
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
        "day" -> value
        "week" -> value?.times(CivilCalendar.DAYS_PER_WEEK)
        "month" -> value?.let { daysToMonthStart(year, month, it) }
        "year" -> value?.let { daysToMonthStart(year, month, it * CivilCalendar.MONTHS_PER_YEAR) }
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
