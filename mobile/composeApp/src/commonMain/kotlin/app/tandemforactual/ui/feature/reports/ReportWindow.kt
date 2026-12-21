package app.tandemforactual.ui.feature.reports

import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.format.daysInMonth
import app.tandemforactual.ui.core.format.monthIdOf
import app.tandemforactual.ui.core.format.parseReportMonth
import app.tandemforactual.ui.core.state.ReportPeriodMode
import app.tandemforactual.ui.core.state.ReportRangePreset

private const val ALL_DATES_START = "0000-01-01"

/** A report's months; [exactDays] when [startDate] and [throughDate] are the very days, as on Actual's dashboard cards. */
internal data class ReportWindow(
    val startDate: String,
    val throughDate: String,
    val startMonthId: String,
    val endMonthId: String,
    val monthIds: List<String>,
    val allDates: Boolean = false,
    val exactDays: Boolean = false,
) {
    val monthCount: Int get() = monthIds.size
}

internal fun createReportWindow(
    endMonthId: String,
    mode: ReportPeriodMode,
    rangeMonths: Int,
): ReportWindow? {
    val end = parseReportMonth(endMonthId) ?: return null
    val count = if (mode == ReportPeriodMode.MONTH) 1 else rangeMonths.coerceIn(3, 36)
    val months = (count - 1 downTo 0).map { offset -> reportMonthId(shiftReportMonth(end, -offset)) }
    val start = parseReportMonth(months.first()) ?: return null
    val firstDate = "${months.first()}-01"
    val lastDay = daysInMonth(end.year, end.month)
    val throughDate = "${months.last()}-${lastDay.toString().padStart(2, '0')}"
    return ReportWindow(firstDate, throughDate, reportMonthId(start), reportMonthId(end), months)
}

internal fun createReportWindow(
    endMonthId: String,
    mode: ReportPeriodMode,
    rangePreset: ReportRangePreset,
    todayIsoDate: String,
    availableMonthIds: List<String> = emptyList(),
    currentPeriod: String = monthIdOf(todayIsoDate),
): ReportWindow? {
    if (mode == ReportPeriodMode.MONTH) return createReportWindow(endMonthId, mode, 1)
    rangePreset.monthCount?.let { count -> return createReportWindow(endMonthId, ReportPeriodMode.RANGE, count) }
    return when (rangePreset) {
        ReportRangePreset.YEAR_TO_DATE -> createYearToDateWindow(todayIsoDate, currentPeriod)
        ReportRangePreset.LAST_YEAR -> createLastYearWindow(todayIsoDate)
        else -> createReportHistoryWindow(availableMonthIds, todayIsoDate, currentPeriod)
    }
}

/** This year's periods up to [currentPeriod]; in January before the start day, only the period still running from December. */
private fun createYearToDateWindow(
    todayIsoDate: String,
    currentPeriod: String,
): ReportWindow? {
    val today = todayIsoDate.takeIf { it.length >= 10 } ?: return null
    val year = parseReportMonth(monthIdOf(today))?.year ?: return null
    val yearStart = "${year.toString().padStart(4, '0')}-01"
    val startMonthId = if (currentPeriod.startsWith(yearStart.take(4))) yearStart else currentPeriod
    return ReportWindow("$startMonthId-01", today, startMonthId, currentPeriod, reportMonthsBetween(startMonthId, currentPeriod))
}

private fun createLastYearWindow(todayIsoDate: String): ReportWindow? {
    val year = parseReportMonth(monthIdOf(todayIsoDate))?.year?.minus(1) ?: return null
    val paddedYear = year.toString().padStart(4, '0')
    return createReportWindow("$paddedYear-12", ReportPeriodMode.RANGE, MONTHS_PER_YEAR)
}

/** The months the net worth report covers: the chosen run of months up to this one, or the budget's whole history. */
internal fun netWorthReportWindow(
    rangePreset: ReportRangePreset,
    todayIsoDate: String,
    availableMonthIds: List<String>,
    currentPeriod: String = monthIdOf(todayIsoDate),
): ReportWindow? =
    rangePreset.monthCount?.let { count -> createReportWindow(currentPeriod, ReportPeriodMode.RANGE, count) }
        ?: createReportHistoryWindow(availableMonthIds, todayIsoDate, currentPeriod)

/** Every month the budget has, through [currentPeriod], the period holding today. */
internal fun createReportHistoryWindow(
    availableMonthIds: List<String>,
    todayIsoDate: String,
    currentPeriod: String = monthIdOf(todayIsoDate),
): ReportWindow? {
    val today = todayIsoDate.takeIf { it.length >= 10 } ?: return null
    val todayMonthId = currentPeriod
    if (parseReportMonth(todayMonthId) == null) return null
    val startMonthId =
        availableMonthIds
            .filter { parseReportMonth(it) != null && it <= todayMonthId }
            .minOrNull()
            ?.takeIf { it <= todayMonthId } ?: todayMonthId
    return ReportWindow(
        startDate = ALL_DATES_START,
        throughDate = today,
        startMonthId = startMonthId,
        endMonthId = todayMonthId,
        monthIds = reportMonthsBetween(startMonthId, todayMonthId),
        allDates = true,
    )
}

/** A window covering just [monthId], for opening one month's transactions from a chart. */
internal fun reportMonthWindow(monthId: String): ReportWindow? =
    parseReportMonth(monthId)?.let { month ->
        val lastDay = daysInMonth(month.year, month.month).toString().padStart(2, '0')
        ReportWindow("$monthId-01", "$monthId-$lastDay", monthId, monthId, listOf(monthId))
    }
