package app.tandemforactual.ui.core.format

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
): String = patternFormat("EEEEE", Locale.getDefault()).format(calendarDate(year, month, day))

internal actual fun platformNarrowWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String =
    android.icu.text
        .SimpleDateFormat("EEEEE", Locale.getDefault())
        .format(calendarDate(year, month, day))

internal actual fun platformFullWeekdayName(
    year: Int,
    month: Int,
    day: Int,
): String = patternFormat("EEEE", Locale.getDefault()).format(calendarDate(year, month, day))
