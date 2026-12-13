package app.tandemforactual.data.formula

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.actual.ActualMonths
import app.tandemforactual.data.calendar.CivilCalendar
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Actual's report time frames (`calculateTimeRange`) for a formula's named queries, relative to [today]. */
internal class ReportTimeFrame(
    private val today: String,
) {
    private val month = today.take(CivilCalendar.MONTH_TEXT_LENGTH)
    private val year = today.take(CivilCalendar.YEAR_TEXT_LENGTH).toInt()

    /** The start and end a query's time frame covers, months collapsed for live ranges as formula cards collapse them. */
    fun range(frame: JsonObject): Pair<String, String> =
        when (frame.text("mode") ?: SLIDING_WINDOW) {
            "full" -> explicit(frame).first to month
            SLIDING_WINDOW -> explicit(frame).let { (start, end) -> sliding(start, end) }
            "lastMonth" -> ActualMonths.add(month, -1).let { it to it }
            "lastYear" -> "${year - 1}-01" to "${year - 1}-12"
            "yearToDate" -> "$year-01" to month
            "priorYearToDate" -> "${year - 1}-01" to yearAgo()
            "currentQuarter" -> quarter(month)
            "previousQuarter" -> quarter(ActualMonths.add(month, -MONTHS_PER_QUARTER))
            else -> explicit(frame)
        }

    /** The first and last day a query's time frame filters on. */
    fun days(frame: JsonObject): Pair<String, String> {
        val (start, end) = range(frame)
        val first = if (start.length == CivilCalendar.MONTH_TEXT_LENGTH) "$start-01" else start
        val last = if (end.length == CivilCalendar.MONTH_TEXT_LENGTH) ActualDates.addDays("${ActualMonths.add(end, 1)}-01", -1) else end
        return first to last
    }

    /** The frame's own start and end, cut to months when a sliding window gives both. */
    private fun explicit(frame: JsonObject): Pair<String, String> {
        val start = frame.text("start") ?: ActualMonths.add(month, -DEFAULT_WINDOW_MONTHS_BEFORE)
        val end = frame.text("end") ?: month
        val bothGiven = frame.text("start") != null && frame.text("end") != null
        return if (frame.text("mode") == SLIDING_WINDOW && bothGiven) {
            start.take(CivilCalendar.MONTH_TEXT_LENGTH) to end.take(CivilCalendar.MONTH_TEXT_LENGTH)
        } else {
            start to end
        }
    }

    private fun sliding(
        start: String,
        end: String,
    ): Pair<String, String> {
        if (start.length == CivilCalendar.DATE_TEXT_LENGTH && end.length == CivilCalendar.DATE_TEXT_LENGTH) {
            val offset = ActualDates.dayNumber(ActualDates.toInt(end)) - ActualDates.dayNumber(ActualDates.toInt(start))
            return ActualDates.addDays(today, -maxOf(offset, 0L).toInt()) to today
        }
        val offset = monthIndex(end) - monthIndex(start)
        return if (start > end) month to ActualMonths.add(month, offset) else ActualMonths.add(month, -offset) to month
    }

    private fun quarter(of: String): Pair<String, String> {
        val (ofYear, ofMonth) = yearAndMonth(of)
        val first = (ofMonth - 1) / MONTHS_PER_QUARTER * MONTHS_PER_QUARTER + 1
        return ActualMonths.of(ofYear, first) to ActualMonths.of(ofYear, first + MONTHS_PER_QUARTER - 1)
    }

    private fun yearAgo(): String {
        val day = today.split('-')[2].toInt()
        val target = ActualMonths.add(month, -CivilCalendar.MONTHS_PER_YEAR)
        val (targetYear, targetMonth) = yearAndMonth(target)
        val lastDay = CivilCalendar.daysInMonth(targetYear, targetMonth)
        return "$target-${minOf(day, lastDay).toString().padStart(2, '0')}"
    }

    private fun monthIndex(value: String): Int = yearAndMonth(value).let { (y, m) -> y * CivilCalendar.MONTHS_PER_YEAR + m }

    /** The year and month numbers of a `yyyy-MM` month or a `yyyy-MM-dd` date. */
    private fun yearAndMonth(value: String): Pair<Int, Int> {
        val parts = value.split('-')
        return parts[0].toInt() to parts[1].toInt()
    }

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotEmpty)
}

private const val SLIDING_WINDOW = "sliding-window"
private const val MONTHS_PER_QUARTER = 3

/** A sliding window with no start begins this many months before the current one. */
private const val DEFAULT_WINDOW_MONTHS_BEFORE = 5
