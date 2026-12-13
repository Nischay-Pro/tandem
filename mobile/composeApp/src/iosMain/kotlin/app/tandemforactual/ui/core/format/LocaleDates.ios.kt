package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.core.APPLE_REFERENCE_DATE_UNIX_SECONDS
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import app.tandemforactual.ui.core.MINUTES_PER_HOUR
import platform.Foundation.NSDate
import platform.Foundation.NSDateComponents
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterMediumStyle
import platform.Foundation.NSDateFormatterShortStyle

internal actual fun platformFormatDate(
    year: Int,
    month: Int,
    day: Int,
    includeYear: Boolean,
): String {
    val locale = appFormattingLocale()
    return withDateFormatter("date:$locale:$includeYear", {
        NSDateFormatter().apply {
            this.locale = locale
            dateStyle = if (includeYear) NSDateFormatterMediumStyle else NSDateFormatterShortStyle
        }
    }) { it.stringFromDate(calendarDate(year, month, day)) }
}

internal actual fun platformFormatDateAtEpochMilliseconds(epochMilliseconds: Long): String {
    val locale = appFormattingLocale()
    val date = NSDate(timeIntervalSinceReferenceDate = epochMilliseconds.toDouble() / MILLIS_PER_SECOND - APPLE_REFERENCE_DATE_UNIX_SECONDS)
    return withDateFormatter("date:$locale:medium", {
        NSDateFormatter().apply {
            this.locale = locale
            dateStyle = NSDateFormatterMediumStyle
        }
    }) { it.stringFromDate(date) }
}

internal actual fun platformFormatTimeAtEpochMilliseconds(epochMilliseconds: Long): String {
    val locale = appFormattingLocale()
    val date = NSDate(timeIntervalSinceReferenceDate = epochMilliseconds.toDouble() / MILLIS_PER_SECOND - APPLE_REFERENCE_DATE_UNIX_SECONDS)
    return withDateFormatter("time:$locale:short", {
        NSDateFormatter().apply {
            this.locale = locale
            timeStyle = NSDateFormatterShortStyle
        }
    }) { it.stringFromDate(date) }
}

internal actual fun platformFormatTimeOfDay(minuteOfDay: Int): String {
    val components =
        NSDateComponents().apply {
            year = 2001
            month = 1
            day = 1
            hour = (minuteOfDay / MINUTES_PER_HOUR).toLong()
            minute = (minuteOfDay % MINUTES_PER_HOUR).toLong()
        }
    val date = IosFormatterCache.withGregorian { it.dateFromComponents(components) } ?: NSDate()
    val locale = appFormattingLocale()
    return withDateFormatter("time:$locale:short", {
        NSDateFormatter().apply {
            this.locale = locale
            timeStyle = NSDateFormatterShortStyle
        }
    }) { it.stringFromDate(date) }
}
