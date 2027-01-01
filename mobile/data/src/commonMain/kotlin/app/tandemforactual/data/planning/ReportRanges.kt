package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.actual.Day
import app.tandemforactual.data.calendar.CivilCalendar

/** Actual's custom report periods, in the order its menu lists them. */
enum class ReportRange {
    THIS_WEEK,
    LAST_WEEK,
    THIS_MONTH,
    LAST_MONTH,
    CURRENT_QUARTER,
    PREVIOUS_QUARTER,
    LAST_30_DAYS,
    LAST_3_MONTHS,
    LAST_6_MONTHS,
    LAST_12_MONTHS,
    YEAR_TO_DATE,
    LAST_YEAR,
    PRIOR_YEAR_TO_DATE,
    ALL_TIME,
    CUSTOM,
    ;

    /** Whether Actual lets "include the current period" change for this period; it greys the switch out for the rest. */
    val includeCurrentEditable: Boolean
        get() = this == LAST_WEEK || this == LAST_3_MONTHS || this == LAST_6_MONTHS || this == LAST_12_MONTHS

    /** Whether Actual counts this period in weeks or days rather than months, which names its switch "current period". */
    val shortPeriod: Boolean get() = this == THIS_WEEK || this == LAST_WEEK || this == LAST_30_DAYS

    internal fun offeredWith(interval: ReportInterval): Boolean =
        when (this) {
            CUSTOM -> true
            THIS_WEEK, LAST_WEEK -> interval.byDay
            THIS_MONTH, LAST_MONTH, LAST_30_DAYS, LAST_3_MONTHS -> interval.byDay || interval == ReportInterval.MONTHLY
            CURRENT_QUARTER, PREVIOUS_QUARTER -> interval != ReportInterval.YEARLY
            LAST_6_MONTHS, LAST_12_MONTHS -> interval == ReportInterval.MONTHLY || interval == ReportInterval.QUARTERLY
            YEAR_TO_DATE, LAST_YEAR, PRIOR_YEAR_TO_DATE, ALL_TIME -> interval != ReportInterval.DAILY
        }
}

/** The days a report reads: [today], the budget's first and last transaction days, and the first day of the week. */
internal data class ReportCalendar(
    val today: String,
    val firstDay: String?,
    val lastDay: String?,
    val weekStart: Int,
)

/**
 * The first and last day of [range] as Actual's `getLiveRange` gives them: weeks and months run to their last day, "Last
 * week" and "Last N months" take in the current one while [include], and the periods Actual bounds start no earlier
 * than the budget's first transaction. [release] decides whether "Last month" is one of those.
 */
internal fun liveDates(
    range: ReportRange,
    calendar: ReportCalendar,
    include: Boolean,
    release: ActualRelease,
): Pair<String, String> {
    if (range == ReportRange.ALL_TIME) return (calendar.firstDay ?: calendar.today) to (calendar.lastDay ?: calendar.today)
    val dates = boundedDates(range, calendar.today, release) ?: return countedBack(range, calendar, include)
    // From 27.1 a budget that starts after the period leaves it as it is rather than turning it around.
    val keep = release.lastMonthEndsLastMonth
    val first = calendar.firstDay?.takeIf { it > dates.first && !(keep && it > dates.second) } ?: return dates
    return first to dates.second
}

/** The periods Actual starts at the first transaction when that's later. */
private fun boundedDates(
    range: ReportRange,
    today: String,
    release: ActualRelease,
): Pair<String, String>? {
    val month = IsoText.month(today)
    val year = IsoText.year(today)
    return when (range) {
        ReportRange.LAST_MONTH -> monthDates(SpendingInsights.shiftMonth(month, -1)).takeIf { release.lastMonthEndsLastMonth }
        ReportRange.CURRENT_QUARTER -> quarterDates(month)
        ReportRange.PREVIOUS_QUARTER -> quarterDates(SpendingInsights.shiftMonth(month, -ReportIntervals.MONTHS_PER_QUARTER))
        ReportRange.LAST_30_DAYS -> ReportIntervals.addDays(today, -(LAST_DAYS - 1)) to today
        ReportRange.YEAR_TO_DATE -> "$year-01-01" to today
        ReportRange.LAST_YEAR -> "${year - 1}-01-01" to "${year - 1}-12-31"
        ReportRange.PRIOR_YEAR_TO_DATE -> "${year - 1}-01-01" to yearBefore(today)
        else -> null
    }
}

/** The periods counted back from this week or month, which Actual never bounds. */
private fun countedBack(
    range: ReportRange,
    calendar: ReportCalendar,
    include: Boolean,
): Pair<String, String> {
    val month = IsoText.month(calendar.today)
    val thisWeek = ReportIntervals.weekOf(calendar.today, calendar.weekStart)

    fun monthsBack(count: Int): Pair<String, String> {
        val last = if (include) month else SpendingInsights.shiftMonth(month, -1)
        return "${SpendingInsights.shiftMonth(month, -count)}-01" to monthEnd(last)
    }
    return when (range) {
        ReportRange.THIS_WEEK -> thisWeek to ReportIntervals.weekEnd(thisWeek, calendar.weekStart)
        ReportRange.LAST_WEEK -> lastWeek(thisWeek, calendar.weekStart, include)
        ReportRange.LAST_MONTH -> monthsBack(count = 1)
        ReportRange.LAST_3_MONTHS -> monthsBack(count = 3)
        ReportRange.LAST_6_MONTHS -> monthsBack(count = 6)
        ReportRange.LAST_12_MONTHS -> monthsBack(count = 12)
        else -> monthDates(month)
    }
}

private fun monthDates(month: String) = "$month-01" to monthEnd(month)

private fun quarterDates(month: String) = "${ReportIntervals.quarterStart(month)}-01" to monthEnd(ReportIntervals.quarterEnd(month))

private fun lastWeek(
    thisWeek: String,
    weekStart: Int,
    include: Boolean,
): Pair<String, String> {
    val start = ReportIntervals.addDays(thisWeek, -CivilCalendar.DAYS_PER_WEEK)
    return start to ReportIntervals.weekEnd(if (include) thisWeek else start, weekStart)
}

/** [date] a year earlier, on the month's last day when it has no such day, as date-fns `subMonths(date, 12)`. */
private fun yearBefore(date: String): String {
    val month = SpendingInsights.shiftMonth(IsoText.month(date), -CivilCalendar.MONTHS_PER_YEAR)
    return minOf("$month-${date.takeLast(2)}", monthEnd(month))
}

internal fun monthEnd(monthId: String): String = Day.parse("${SpendingInsights.shiftMonth(monthId, 1)}-01").plus(-1L).toString()

private const val LAST_DAYS = 30
