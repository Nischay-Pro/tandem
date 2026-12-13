package app.tandemforactual.ui.core.state

import app.tandemforactual.ui.core.format.CalendarDate
import app.tandemforactual.ui.core.format.ENGLISH_TRANSACTION_DATE_LABELS
import app.tandemforactual.ui.core.format.IsoCalendar.DATE_LENGTH
import app.tandemforactual.ui.core.format.IsoCalendar.DATE_PARTS
import app.tandemforactual.ui.core.format.IsoCalendar.DAYS_PER_ERA
import app.tandemforactual.ui.core.format.IsoCalendar.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.format.TransactionDateLabels
import app.tandemforactual.ui.core.format.daysInMonth
import app.tandemforactual.ui.core.format.formatDate
import app.tandemforactual.ui.core.format.platformTodayIsoDate

internal fun formatTransactionListDate(
    value: String?,
    todayIso: String = platformTodayIsoDate(),
    labels: TransactionDateLabels = ENGLISH_TRANSACTION_DATE_LABELS,
): String {
    val date = parseCalendarDate(value) ?: return formatLiveDate(value, labels.undated)
    val today = parseCalendarDate(todayIso) ?: return formatDate(date)
    return when (calendarDayNumber(today) - calendarDayNumber(date)) {
        0L -> labels.today
        1L -> labels.yesterday
        else -> formatDate(date)
    }
}

private fun parseCalendarDate(value: String?): CalendarDate? {
    val parts = value?.take(DATE_LENGTH)?.split('-') ?: return null
    if (parts.size != DATE_PARTS) return null
    val year = parts[0].toIntOrNull() ?: return null
    val month = parts[1].toIntOrNull() ?: return null
    val day = parts[2].toIntOrNull() ?: return null
    if (year < 1 || month !in 1..MONTHS_PER_YEAR || day !in 1..daysInMonth(year, month)) return null
    return CalendarDate(year, month, day)
}

internal fun calendarDayNumber(date: CalendarDate): Long {
    val adjustedYear = date.year - if (date.month <= 2) 1 else 0
    val era = adjustedYear / 400
    val yearOfEra = adjustedYear - era * 400
    val adjustedMonth = date.month + if (date.month > 2) -3 else 9
    val dayOfYear = (153 * adjustedMonth + 2) / 5 + date.day - 1
    val dayOfEra = yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + dayOfYear
    return era.toLong() * DAYS_PER_ERA + dayOfEra
}
