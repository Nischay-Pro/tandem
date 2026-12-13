package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.core.APPLE_REFERENCE_DATE_UNIX_SECONDS
import app.tandemforactual.ui.core.ISO_DATE_PATTERN
import app.tandemforactual.ui.core.MILLIS_PER_HOUR
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import app.tandemforactual.ui.core.MINUTES_PER_HOUR
import app.tandemforactual.ui.core.MIN_MILLIS_UNTIL_NEXT_DAY
import app.tandemforactual.ui.core.POSIX_LOCALE_ID
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSCalendarUnitHour
import platform.Foundation.NSCalendarUnitMinute
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.timeIntervalSince1970

internal actual fun platformMinuteOfDay(): Int {
    val components = NSCalendar.currentCalendar.components(NSCalendarUnitHour or NSCalendarUnitMinute, fromDate = NSDate())
    return (components.hour * MINUTES_PER_HOUR + components.minute).toInt()
}

internal actual fun platformMillisUntilNextDay(): Long {
    val calendar = NSCalendar.currentCalendar
    val now = NSDate()
    val tomorrow = calendar.dateByAddingUnit(NSCalendarUnitDay, value = 1, toDate = now, options = 0u) ?: return MILLIS_PER_HOUR
    val millis = ((calendar.startOfDayForDate(tomorrow).timeIntervalSince1970 - now.timeIntervalSince1970) * MILLIS_PER_SECOND).toLong()
    return millis.coerceAtLeast(MIN_MILLIS_UNTIL_NEXT_DAY)
}

internal actual fun platformIsoDateAtEpochMilliseconds(epochMilliseconds: Long): String {
    val date = NSDate(timeIntervalSinceReferenceDate = epochMilliseconds.toDouble() / MILLIS_PER_SECOND - APPLE_REFERENCE_DATE_UNIX_SECONDS)
    return formatIsoDate(date)
}

internal actual fun platformTodayIsoDate(): String = formatIsoDate(NSDate())

private fun formatIsoDate(date: NSDate): String {
    val locale = NSLocale(localeIdentifier = POSIX_LOCALE_ID)
    return withDateFormatter("date:iso", {
        NSDateFormatter().apply {
            this.locale = locale
            calendar = gregorianCalendar()
            dateFormat = ISO_DATE_PATTERN
        }
    }) { it.stringFromDate(date) }
}
