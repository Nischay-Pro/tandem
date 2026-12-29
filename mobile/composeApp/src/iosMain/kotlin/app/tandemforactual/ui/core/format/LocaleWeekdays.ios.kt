package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.core.FULL_WEEKDAY_PATTERN
import app.tandemforactual.ui.core.NARROW_WEEKDAY_PATTERN
import app.tandemforactual.ui.core.SHORT_WEEKDAY_PATTERN
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarUnitWeekday
import platform.Foundation.NSDateFormatter

internal actual fun platformFirstWeekday(): Int = NSCalendar.currentCalendar.firstWeekday.toInt()

internal actual fun platformWeekday(
    year: Int,
    month: Int,
    day: Int,
): Int = NSCalendar.currentCalendar.component(NSCalendarUnitWeekday, fromDate = calendarDate(year, month, day)).toInt()

internal actual fun platformNarrowWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String = platformWeekdayName(year, month, day)

internal actual fun platformWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String {
    val locale = appFormattingLocale()
    return withDateFormatter("weekday:$locale", {
        NSDateFormatter().apply {
            this.locale = locale
            calendar = gregorianCalendar()
            dateFormat = NARROW_WEEKDAY_PATTERN
        }
    }) { it.stringFromDate(calendarDate(year, month, day)) }
}

internal actual fun platformShortWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String {
    val locale = appFormattingLocale()
    return withDateFormatter("weekday-short:$locale", {
        NSDateFormatter().apply {
            this.locale = locale
            calendar = gregorianCalendar()
            dateFormat = SHORT_WEEKDAY_PATTERN
        }
    }) { it.stringFromDate(calendarDate(year, month, day)) }
}

internal actual fun platformFullWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String {
    val locale = appFormattingLocale()
    return withDateFormatter("weekday-full:$locale", {
        NSDateFormatter().apply {
            this.locale = locale
            calendar = gregorianCalendar()
            dateFormat = FULL_WEEKDAY_PATTERN
        }
    }) { it.stringFromDate(calendarDate(year, month, day)) }
}
