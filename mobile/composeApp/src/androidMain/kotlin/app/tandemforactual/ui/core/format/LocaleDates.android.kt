package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.core.format.ClockUnits.MINUTES_PER_HOUR
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal actual fun platformFormatDate(
    year: Int,
    month: Int,
    day: Int,
    includeYear: Boolean,
): String = dateFormat(if (includeYear) DateFormat.MEDIUM else DateFormat.SHORT).format(calendarDate(year, month, day))

internal actual fun platformFormatDateAtEpochMilliseconds(epochMilliseconds: Long): String =
    dateFormat(DateFormat.MEDIUM).format(Date(epochMilliseconds))

internal actual fun platformFormatTimeAtEpochMilliseconds(epochMilliseconds: Long): String =
    shortTimeFormat().format(Date(epochMilliseconds))

private fun dateFormat(style: Int): DateFormat {
    val locale = Locale.getDefault()
    return cachedFormat(FormatKey("date", locale, defaultZone(), digits = style)) { DateFormat.getDateInstance(style, locale) }
}

private fun shortTimeFormat(): DateFormat {
    val locale = Locale.getDefault()
    return cachedFormat(FormatKey("time", locale, defaultZone())) { DateFormat.getTimeInstance(DateFormat.SHORT, locale) }
}

internal actual fun platformFormatTimeOfDay(minuteOfDay: Int): String =
    shortTimeFormat().format(
        Calendar
            .getInstance()
            .apply {
                set(Calendar.HOUR_OF_DAY, minuteOfDay / MINUTES_PER_HOUR)
                set(Calendar.MINUTE, minuteOfDay % MINUTES_PER_HOUR)
            }.time,
    )
