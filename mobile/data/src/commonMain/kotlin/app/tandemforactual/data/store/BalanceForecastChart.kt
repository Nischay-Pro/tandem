package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualMonths
import app.tandemforactual.data.calendar.CivilCalendar

/** One point on a balance forecast card's chart: a day or a month (`yyyy-MM`), and the balance then in minor units. */
data class BalanceForecastPoint(
    val date: String,
    val balance: Long,
)

/** Adds up accounts' balances, by account id, as they stand on a date. */
internal fun interface ForecastTotal {
    fun of(
        balances: Map<String, Long>,
        date: String,
    ): Long
}

/**
 * `buildBalanceForecastChartData`: the accounts' balances added up for each day or month the card shows. A day or a month
 * without a point keeps the balance before it; a daily chart starts from the last balance before its first day.
 */
internal fun forecastChart(
    points: List<ForecastDataPoint>,
    start: String,
    end: String,
    daily: Boolean,
    total: ForecastTotal,
): List<BalanceForecastPoint> =
    when {
        points.isEmpty() -> emptyList()
        daily -> dailyChart(points, start, end, total)
        else -> monthlyChart(points, start, end, total)
    }

private fun dailyChart(
    points: List<ForecastDataPoint>,
    start: String,
    end: String,
    total: ForecastTotal,
): List<BalanceForecastPoint> {
    val byDate = LinkedHashMap<String, MutableMap<String, Long>>()
    points.forEach { byDate.getOrPut(it.date) { LinkedHashMap() }[it.account] = it.balance }
    val (first, last) = visibleDays(start, end, daily = true)
    var running =
        byDate.keys
            .filter { it < first }
            .maxOrNull()
            ?.let { total.of(byDate.getValue(it), it) } ?: 0L
    return forecastDays(first, last).map { day ->
        byDate[day]?.let { running = total.of(it, day) }
        BalanceForecastPoint(day, running)
    }
}

private fun monthlyChart(
    points: List<ForecastDataPoint>,
    start: String,
    end: String,
    total: ForecastTotal,
): List<BalanceForecastPoint> {
    val byMonth = LinkedHashMap<String, MutableMap<String, Long>>()
    val lastDate = HashMap<String, String>()
    points.forEach {
        val month = it.date.take(CivilCalendar.MONTH_TEXT_LENGTH)
        byMonth.getOrPut(month) { LinkedHashMap() }[it.account] = it.balance
        lastDate[month] = maxOf(lastDate[month].orEmpty(), it.date)
    }
    var running = 0L
    return ActualMonths
        .rangeInclusive(start.take(CivilCalendar.MONTH_TEXT_LENGTH), end.take(CivilCalendar.MONTH_TEXT_LENGTH))
        .map { month ->
            byMonth[month]?.let { running = total.of(it, lastDate.getValue(month)) }
            BalanceForecastPoint(month, running)
        }
}

/** `countForecastScheduledOccurrences`: the scheduled payments in the days the chart shows, each counted once. */
internal fun forecastScheduledCount(
    points: List<ForecastDataPoint>,
    start: String,
    end: String,
    daily: Boolean,
): Int {
    val (first, last) = visibleDays(start, end, daily)
    return points.filter { it.date in first..last }.flatMapTo(HashSet()) { it.scheduled }.size
}

/** `getForecastRange`: a daily chart keeps day-shaped bounds, and anything else covers whole months. */
private fun visibleDays(
    start: String,
    end: String,
    daily: Boolean,
): Pair<String, String> {
    val month = CivilCalendar.MONTH_TEXT_LENGTH
    val first = if (daily && start.length != month) start else "${start.take(month)}-01"
    val last = if (daily && end.length != month) end else lastDayOfMonth(end.take(month))
    return first to last
}
