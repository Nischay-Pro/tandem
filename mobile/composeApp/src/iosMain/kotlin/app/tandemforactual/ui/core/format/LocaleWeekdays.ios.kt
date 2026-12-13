package app.tandemforactual.ui.core.format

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
            dateFormat = "EEEEE"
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
            dateFormat = "EEEE"
        }
    }) { it.stringFromDate(calendarDate(year, month, day)) }
}
