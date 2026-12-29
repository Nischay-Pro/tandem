package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.core.DAYS_PER_WEEK
import app.tandemforactual.ui.core.WEEKDAY_REFERENCE_MONTH
import app.tandemforactual.ui.core.WEEKDAY_REFERENCE_YEAR

/** Weekdays numbered 1 for Monday to 7 for Sunday, starting on the locale's first day of the week. */
internal fun weekdaysInLocaleOrder(): List<Int> {
    val first =
        1 + (platformFirstWeekday() - platformWeekday(WEEKDAY_REFERENCE_YEAR, WEEKDAY_REFERENCE_MONTH, 1) + DAYS_PER_WEEK) % DAYS_PER_WEEK
    return (0 until DAYS_PER_WEEK).map { (first + it - REFERENCE_MONDAY).mod(DAYS_PER_WEEK) + 1 }
}

internal fun shortWeekdayName(weekday: Int): String =
    formatWeekday(
        WEEKDAY_REFERENCE_YEAR,
        WEEKDAY_REFERENCE_MONTH,
        REFERENCE_MONDAY + weekday - 1,
    )

internal fun abbreviatedWeekdayName(weekday: Int): String =
    platformShortWeekdayName(WEEKDAY_REFERENCE_YEAR, WEEKDAY_REFERENCE_MONTH, REFERENCE_MONDAY + weekday - 1)

internal fun fullWeekdayName(weekday: Int): String =
    platformFullWeekdayName(WEEKDAY_REFERENCE_YEAR, WEEKDAY_REFERENCE_MONTH, REFERENCE_MONDAY + weekday - 1)

private const val REFERENCE_MONDAY = 4
