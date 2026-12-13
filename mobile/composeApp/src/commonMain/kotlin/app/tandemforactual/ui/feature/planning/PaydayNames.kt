package app.tandemforactual.ui.feature.planning

import app.tandemforactual.data.planning.PayFrequency
import app.tandemforactual.ui.core.DATE_LENGTH
import app.tandemforactual.ui.core.DAYS_PER_WEEK
import app.tandemforactual.ui.core.DAY_START
import app.tandemforactual.ui.core.MONTH_LENGTH
import app.tandemforactual.ui.core.MONTH_START
import app.tandemforactual.ui.core.WEEKDAY_REFERENCE_MONTH
import app.tandemforactual.ui.core.WEEKDAY_REFERENCE_YEAR
import app.tandemforactual.ui.core.YEAR_LENGTH
import app.tandemforactual.ui.core.format.CalendarDate
import app.tandemforactual.ui.core.format.formatShortDate
import app.tandemforactual.ui.core.format.formatWeekday
import app.tandemforactual.ui.core.format.platformFirstWeekday
import app.tandemforactual.ui.core.format.platformFullWeekdayName
import app.tandemforactual.ui.core.format.platformWeekday
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.paycheck_biweekly
import app.tandemforactual.ui.generated.resources.paycheck_from_schedule
import app.tandemforactual.ui.generated.resources.paycheck_irregular
import app.tandemforactual.ui.generated.resources.paycheck_monthly
import app.tandemforactual.ui.generated.resources.paycheck_semimonthly
import app.tandemforactual.ui.generated.resources.paycheck_weekly

private const val REFERENCE_MONDAY = 4

internal fun PayFrequency.label() =
    when (this) {
        PayFrequency.WEEKLY -> Res.string.paycheck_weekly
        PayFrequency.BIWEEKLY -> Res.string.paycheck_biweekly
        PayFrequency.SEMIMONTHLY -> Res.string.paycheck_semimonthly
        PayFrequency.MONTHLY -> Res.string.paycheck_monthly
        PayFrequency.IRREGULAR -> Res.string.paycheck_irregular
        PayFrequency.SCHEDULE -> Res.string.paycheck_from_schedule
    }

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

internal fun fullWeekdayName(weekday: Int): String =
    platformFullWeekdayName(WEEKDAY_REFERENCE_YEAR, WEEKDAY_REFERENCE_MONTH, REFERENCE_MONDAY + weekday - 1)

internal fun shortDate(iso: String): String =
    formatShortDate(
        CalendarDate(
            iso.take(YEAR_LENGTH).toInt(),
            iso.substring(MONTH_START, MONTH_LENGTH).toInt(),
            iso.substring(DAY_START, DATE_LENGTH).toInt(),
        ),
    )
