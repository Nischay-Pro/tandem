package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.core.FULL_WEEKDAY_PATTERN
import app.tandemforactual.ui.core.NARROW_WEEKDAY_PATTERN
import app.tandemforactual.ui.core.SHORT_WEEKDAY_PATTERN
import java.util.Calendar
import java.util.Locale

internal actual fun platformFirstWeekday(): Int = Calendar.getInstance(Locale.getDefault()).firstDayOfWeek

internal actual fun platformWeekday(
    year: Int,
    month: Int,
    day: Int,
): Int = Calendar.getInstance(Locale.getDefault()).apply { time = calendarDate(year, month, day) }.get(Calendar.DAY_OF_WEEK)

internal actual fun platformWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String = patternFormat(NARROW_WEEKDAY_PATTERN, Locale.getDefault()).format(calendarDate(year, month, day))

internal actual fun platformNarrowWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String =
    android.icu.text
        .SimpleDateFormat(NARROW_WEEKDAY_PATTERN, Locale.getDefault())
        .format(calendarDate(year, month, day))

internal actual fun platformShortWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String = patternFormat(SHORT_WEEKDAY_PATTERN, Locale.getDefault()).format(calendarDate(year, month, day))

internal actual fun platformFullWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String = patternFormat(FULL_WEEKDAY_PATTERN, Locale.getDefault()).format(calendarDate(year, month, day))
