package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.core.DAYS_PER_WEEK
import app.tandemforactual.ui.core.WEEKDAY_REFERENCE_MONTH
import app.tandemforactual.ui.core.WEEKDAY_REFERENCE_YEAR

internal expect fun platformFirstWeekday(): Int

internal expect fun platformWeekday(
    year: Int,
    month: Int,
    day: Int,
): Int

internal expect fun platformWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String

/** The one- or two-letter weekday a calendar column is headed with. */
internal expect fun platformNarrowWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String

/** The abbreviated weekday, such as "Mon". */
internal expect fun platformShortWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String

internal expect fun platformFullWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String

internal fun formatWeekday(
    year: Int,
    month: Int,
    day: Int,
): String = platformWeekdayName(year, month, day)

internal fun formatFirstWeekday(): String {
    val firstWeekday = platformFirstWeekday()
    val mayFirstWeekday = platformWeekday(WEEKDAY_REFERENCE_YEAR, WEEKDAY_REFERENCE_MONTH, 1)
    val representativeDay = 1 + ((firstWeekday - mayFirstWeekday + DAYS_PER_WEEK) % DAYS_PER_WEEK)
    return platformFullWeekdayName(WEEKDAY_REFERENCE_YEAR, WEEKDAY_REFERENCE_MONTH, representativeDay)
}

/** Blank cells before the 1st of [month], so weeks start on the locale's first weekday. */
internal fun leadingBlankDays(
    year: Int,
    month: Int,
): Int = (platformWeekday(year, month, 1) - platformFirstWeekday() + DAYS_PER_WEEK) % DAYS_PER_WEEK

/** Narrow weekday names in the locale's week order. */
internal fun weekdayHeaders(): List<String> {
    val referenceWeekday = platformWeekday(WEEKDAY_REFERENCE_YEAR, WEEKDAY_REFERENCE_MONTH, 1)
    val start = 1 + (platformFirstWeekday() - referenceWeekday + DAYS_PER_WEEK) % DAYS_PER_WEEK
    return (0 until DAYS_PER_WEEK).map { platformNarrowWeekdayName(WEEKDAY_REFERENCE_YEAR, WEEKDAY_REFERENCE_MONTH, start + it) }
}
