package app.tandemforactual.ui.core.format

import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSCalendarUnitHour
import platform.Foundation.NSCalendarUnitMinute
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.timeIntervalSince1970

private const val MINUTES_PER_HOUR = 60
private const val MILLIS_PER_HOUR = 3_600_000L
private const val MIN_MILLIS_UNTIL_NEXT_DAY = 1_000L

internal actual fun platformMinuteOfDay(): Int {
    val components = NSCalendar.currentCalendar.components(NSCalendarUnitHour or NSCalendarUnitMinute, fromDate = NSDate())
    return (components.hour * MINUTES_PER_HOUR + components.minute).toInt()
}

internal actual fun platformMillisUntilNextDay(): Long {
    val calendar = NSCalendar.currentCalendar
    val now = NSDate()
    val tomorrow = calendar.dateByAddingUnit(NSCalendarUnitDay, value = 1, toDate = now, options = 0u) ?: return MILLIS_PER_HOUR
    val millis = ((calendar.startOfDayForDate(tomorrow).timeIntervalSince1970 - now.timeIntervalSince1970) * 1_000.0).toLong()
    return millis.coerceAtLeast(MIN_MILLIS_UNTIL_NEXT_DAY)
}

internal actual fun platformIsoDateAtEpochMilliseconds(epochMilliseconds: Long): String {
    val date = NSDate(timeIntervalSinceReferenceDate = epochMilliseconds.toDouble() / 1_000.0 - APPLE_REFERENCE_DATE_UNIX_SECONDS)
    return formatIsoDate(date)
}

internal actual fun platformTodayIsoDate(): String = formatIsoDate(NSDate())

private fun formatIsoDate(date: NSDate): String {
    val locale = NSLocale(localeIdentifier = "en_US_POSIX")
    return withDateFormatter("date:iso", {
        NSDateFormatter().apply {
            this.locale = locale
            calendar = gregorianCalendar()
            dateFormat = "yyyy-MM-dd"
        }
    }) { it.stringFromDate(date) }
}
