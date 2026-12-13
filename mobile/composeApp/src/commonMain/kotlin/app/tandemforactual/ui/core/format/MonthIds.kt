package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.core.format.IsoCalendar.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.format.IsoCalendar.MONTH_LENGTH
import app.tandemforactual.ui.core.format.IsoCalendar.MONTH_START
import app.tandemforactual.ui.core.format.IsoCalendar.YEAR_LENGTH

internal fun currentMonthId(): String = platformTodayIsoDate().take(MONTH_LENGTH).takeIf { it.length == MONTH_LENGTH } ?: "2026-05"

internal fun currentMonthLabel(): String {
    val parts = currentMonthId().split('-')
    val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
    val month = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..MONTHS_PER_YEAR } ?: 5
    return formatMonth(year, month)
}

internal fun daysInMonth(monthId: String): Int? {
    val year = monthId.substringBefore('-').toIntOrNull() ?: return null
    val month = monthId.substringAfter('-', "").toIntOrNull()?.takeIf { it in 1..MONTHS_PER_YEAR } ?: return null
    return daysInMonth(year, month)
}

internal fun reportMonthLabel(monthId: String): String = parseReportMonth(monthId)?.let { formatMonth(it.year, it.month) } ?: monthId

internal data class ReportMonth(
    val year: Int,
    val month: Int,
)

internal fun parseReportMonth(monthId: String): ReportMonth? {
    if (monthId.length != MONTH_LENGTH || monthId[YEAR_LENGTH] != '-') return null
    val year = monthId.take(YEAR_LENGTH).toIntOrNull() ?: return null
    val month = monthId.takeLast(2).toIntOrNull() ?: return null
    return ReportMonth(year, month).takeIf { year in 1..IsoCalendar.MAX_YEAR && month in 1..MONTHS_PER_YEAR }
}

/** A month a number of months after the current one, written out, such as “March 2027”. */
internal fun monthFromNow(
    today: String,
    offset: Int,
): String {
    val index = today.take(YEAR_LENGTH).toInt() * MONTHS_PER_YEAR + today.substring(MONTH_START, MONTH_LENGTH).toInt() - 1 + offset
    return platformFormatMonth(index / MONTHS_PER_YEAR, index % MONTHS_PER_YEAR + 1, abbreviated = false)
}

/** The month [offset] months after the month of [today], written out in full. */
internal fun monthLabel(
    today: String,
    offset: Int,
): String {
    val (y, m) = today.split('-').let { it[0].toInt() to it[1].toInt() }
    val index = y * MONTHS_PER_YEAR + (m - 1) + offset
    return platformFormatMonth(index / MONTHS_PER_YEAR, index % MONTHS_PER_YEAR + 1, abbreviated = false)
}
