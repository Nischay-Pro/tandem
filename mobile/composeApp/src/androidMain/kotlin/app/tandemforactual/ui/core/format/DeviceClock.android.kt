package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.core.ISO_DATE_PATTERN
import app.tandemforactual.ui.core.MINUTES_PER_HOUR
import app.tandemforactual.ui.core.MIN_MILLIS_UNTIL_NEXT_DAY
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal actual fun platformMinuteOfDay(): Int =
    Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * MINUTES_PER_HOUR + it.get(Calendar.MINUTE) }

internal actual fun platformMillisUntilNextDay(): Long = millisUntilNextLocalMidnight(System.currentTimeMillis(), TimeZone.getDefault())

internal fun millisUntilNextLocalMidnight(
    nowMillis: Long,
    zone: TimeZone,
): Long {
    val next =
        Calendar.getInstance(zone).apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    return (next.timeInMillis - nowMillis).coerceAtLeast(MIN_MILLIS_UNTIL_NEXT_DAY)
}

internal actual fun platformIsoDateAtEpochMilliseconds(epochMilliseconds: Long): String =
    patternFormat(ISO_DATE_PATTERN, Locale.US).format(Date(epochMilliseconds))

internal actual fun platformTodayIsoDate(): String = platformIsoDateAtEpochMilliseconds(System.currentTimeMillis())
