package app.tandemforactual.ui.core.search

import app.tandemforactual.ui.core.format.IsoCalendar.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.format.IsoCalendar.MONTH_LENGTH
import app.tandemforactual.ui.core.format.IsoCalendar.MONTH_START
import app.tandemforactual.ui.core.format.daysInMonth
import app.tandemforactual.ui.core.format.transactionIsoDate

internal fun daysInSearchMonth(
    year: Int,
    month: Int,
): Int = daysInMonth(year, month)

internal fun searchDateMonthId(dateQuery: ActivitySearchDateQuery): String? {
    val start = dateQuery.startInclusive ?: return null
    val end = dateQuery.endInclusive ?: return null
    val monthId = start.take(7)
    val parts = monthId.split('-')
    val year = parts.getOrNull(0)?.toIntOrNull() ?: return null
    val month = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..12 } ?: return null
    val lastDay = daysInSearchMonth(year, month)
    return monthId.takeIf { start == "$monthId-01" && end == "$monthId-${lastDay.toString().padStart(2, '0')}" }
}

internal fun String.substringOrNull(
    startIndex: Int,
    endIndex: Int,
): String? = takeIf { length >= endIndex }?.substring(startIndex, endIndex)

internal fun validIsoDate(
    year: Int,
    month: Int,
    day: Int,
): String? {
    if (year < 1 || month !in 1..MONTHS_PER_YEAR) return null
    if (day !in 1..daysInMonth(year, month)) return null
    return transactionIsoDate(year, month, day)
}

/** The month of an ISO date, from both of its digits. */
internal fun monthOf(dateIso: String): Int? = dateIso.substringOrNull(MONTH_START, MONTH_LENGTH)?.toIntOrNull()
