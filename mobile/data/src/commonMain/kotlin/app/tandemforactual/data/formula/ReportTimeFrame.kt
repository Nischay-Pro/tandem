package app.tandemforactual.data.formula

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.actual.ActualMonths
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Actual's report time frames (`calculateTimeRange`) for a formula's named queries, relative to [today]. */
internal class ReportTimeFrame(
    private val today: String,
) {
    private val month = today.take(7)
    private val year = today.take(4).toInt()

    /** The start and end a query's time frame covers, months collapsed for live ranges as formula cards collapse them. */
    fun range(frame: JsonObject): Pair<String, String> {
        val mode = frame.text("mode") ?: "sliding-window"
        var start = frame.text("start") ?: ActualMonths.add(month, -5)
        var end = frame.text("end") ?: month
        if (frame.text("mode") == "sliding-window" && frame.text("start") != null && frame.text("end") != null) {
            start = start.take(7)
            end = end.take(7)
        }
        return when (mode) {
            "full" -> start to month
            "sliding-window" -> sliding(start, end)
            "lastMonth" -> ActualMonths.add(month, -1).let { it to it }
            "lastYear" -> "${year - 1}-01" to "${year - 1}-12"
            "yearToDate" -> "$year-01" to month
            "priorYearToDate" -> "${year - 1}-01" to yearAgo()
            "currentQuarter" -> quarter(month)
            "previousQuarter" -> quarter(ActualMonths.add(month, -3))
            else -> start to end
        }
    }

    /** The first and last day a query's time frame filters on. */
    fun days(frame: JsonObject): Pair<String, String> {
        val (start, end) = range(frame)
        val first = if (start.length == 7) "$start-01" else start
        val last = if (end.length == 7) ActualDates.addDays("${ActualMonths.add(end, 1)}-01", -1) else end
        return first to last
    }

    private fun sliding(
        start: String,
        end: String,
    ): Pair<String, String> {
        if (start.length == 10 && end.length == 10) {
            val offset = ActualDates.dayNumber(ActualDates.toInt(end)) - ActualDates.dayNumber(ActualDates.toInt(start))
            return ActualDates.addDays(today, -maxOf(offset, 0L).toInt()) to today
        }
        val offset = monthIndex(end) - monthIndex(start)
        return if (start > end) month to ActualMonths.add(month, offset) else ActualMonths.add(month, -offset) to month
    }

    private fun quarter(of: String): Pair<String, String> {
        val first = (of.substring(5, 7).toInt() - 1) / 3 * 3 + 1
        return ActualMonths.of(of.take(4).toInt(), first) to ActualMonths.of(of.take(4).toInt(), first + 2)
    }

    private fun yearAgo(): String {
        val day = today.substring(8, 10).toInt()
        val target = ActualMonths.add(month, -12)
        val lastDay = ActualDates.addDays("${ActualMonths.add(target, 1)}-01", -1).substring(8, 10).toInt()
        return "$target-${minOf(day, lastDay).toString().padStart(2, '0')}"
    }

    private fun monthIndex(value: String): Int = value.take(4).toInt() * 12 + value.substring(5, 7).toInt()

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotEmpty)
}
