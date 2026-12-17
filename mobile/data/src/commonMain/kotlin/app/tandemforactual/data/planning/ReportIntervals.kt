package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.actual.Day
import app.tandemforactual.data.calendar.CivilCalendar

/**
 * How a custom report splits its period over time; [NONE] gives one total per group and counts like Actual's monthly
 * interval. [defaultRange] is the period Actual moves to when the chosen one isn't offered with the interval.
 */
enum class ReportInterval(
    val defaultRange: ReportRange,
) {
    NONE(ReportRange.LAST_6_MONTHS),
    DAILY(ReportRange.THIS_MONTH),
    WEEKLY(ReportRange.LAST_3_MONTHS),
    MONTHLY(ReportRange.LAST_6_MONTHS),
    QUARTERLY(ReportRange.LAST_12_MONTHS),
    YEARLY(ReportRange.YEAR_TO_DATE),
    ;

    /** Whether Actual's custom reports offer [range] with this interval. */
    fun offers(range: ReportRange): Boolean = range.offeredWith(this)

    /** Whether the server's [release] has this interval; Actual 26.11 has no quarterly one. */
    fun offeredOn(release: ActualRelease): Boolean = this != QUARTERLY || release.quarterlyReports

    /** Whether Actual reads this interval's transactions by day rather than by whole month or year. */
    val byDay: Boolean get() = this == DAILY || this == WEEKLY

    /** The interval Actual counts with: [NONE] counts month by month. */
    internal val counted: ReportInterval get() = if (this == NONE) MONTHLY else this
}

/**
 * Calendar buckets for a report, keyed by day (2026-04-09), a week's first day (2026-04-05), month (2026-04), a
 * quarter's first month (2026-04) or year (2026). Weeks start on `weekStart`, 0 for Sunday to 6 for Saturday, as Actual's
 * first day of the week setting.
 */
object ReportIntervals {
    private const val MAX_INTERVALS = 1100
    internal const val MONTHS_PER_QUARTER = 3

    fun keyOf(
        interval: ReportInterval,
        date: String,
        weekStart: Int = SUNDAY,
    ): String =
        when (interval) {
            ReportInterval.NONE -> ""
            ReportInterval.DAILY -> IsoText.date(date)
            ReportInterval.WEEKLY -> weekOf(date, weekStart)
            ReportInterval.MONTHLY -> IsoText.month(date)
            ReportInterval.QUARTERLY -> quarterStart(IsoText.month(date))
            ReportInterval.YEARLY -> date.take(IsoText.YEAR_LENGTH)
        }

    /** Every bucket from [from]'s to [to]'s, both included, even when the period only covers part of the first or last. */
    fun between(
        interval: ReportInterval,
        from: String,
        to: String,
        weekStart: Int = SUNDAY,
    ): List<String> {
        if (interval == ReportInterval.NONE) return emptyList()
        val last = keyOf(interval, to, weekStart)
        return generateSequence(keyOf(interval, from, weekStart)) { next(interval, it) }
            .takeWhile { it <= last }
            .take(MAX_INTERVALS)
            .toList()
    }

    /** The first day of [date]'s week, as Actual's `weekFromDate`. */
    fun weekOf(
        date: String,
        weekStart: Int,
    ): String {
        val day = Day.parse(IsoText.date(date))
        val back = (day.weekday % CivilCalendar.DAYS_PER_WEEK - weekStart).mod(CivilCalendar.DAYS_PER_WEEK)
        return day.plus(-back.toLong()).toString()
    }

    /** The last day of [date]'s week, as Actual's `getWeekEnd`. */
    fun weekEnd(
        date: String,
        weekStart: Int,
    ): String = addDays(weekOf(date, weekStart), CivilCalendar.DAYS_PER_WEEK - 1)

    internal fun addDays(
        date: String,
        days: Int,
    ): String = Day.parse(date).plus(days.toLong()).toString()

    internal fun quarterStart(month: String): String {
        val first = (IsoText.monthNumber(month) - 1) / MONTHS_PER_QUARTER * MONTHS_PER_QUARTER + 1
        return "${month.take(IsoText.YEAR_LENGTH)}-${first.toString().padStart(2, '0')}"
    }

    internal fun quarterEnd(month: String): String = SpendingInsights.shiftMonth(quarterStart(month), MONTHS_PER_QUARTER - 1)

    private fun next(
        interval: ReportInterval,
        key: String,
    ): String =
        when (interval) {
            ReportInterval.DAILY -> addDays(key, 1)
            ReportInterval.WEEKLY -> addDays(key, CivilCalendar.DAYS_PER_WEEK)
            ReportInterval.YEARLY -> (key.toInt() + 1).toString()
            ReportInterval.QUARTERLY -> SpendingInsights.shiftMonth(key, MONTHS_PER_QUARTER)
            else -> SpendingInsights.shiftMonth(key, 1)
        }
}
