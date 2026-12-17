package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.actual.ActualMonths
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.calendar.CivilCalendar
import app.tandemforactual.data.formula.ReportTimeFrame
import app.tandemforactual.data.formula.SLIDING_WINDOW
import app.tandemforactual.data.formula.field
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The range a balance forecast card shows, as Actual works it out. [start] and [end] are months or days, as the card's
 * time frame gives them, and [startDate] and [endDate] the days the forecast runs over: whole months for a saved range,
 * or exactly [start] to [end] for one that starts today.
 */
internal class ForecastRange(
    val start: String,
    val end: String,
    val fromToday: Boolean,
    val startDate: String,
    val endDate: String,
)

/** `resolveBalanceForecastRange`, or the card's time frame alone before Actual 26.12 added ranges that start today. */
internal fun forecastRange(
    meta: BalanceForecastCardMeta,
    trackingBudget: Boolean,
    release: ActualRelease,
    today: String,
): ForecastRange {
    val months = meta.monthsFromToday?.takeIf { release.forecastLines && !trackingBudget }
    if (months != null) {
        val end = dayBeforeMonthsLater(today, months)
        return ForecastRange(today, end, true, today, end)
    }
    val saved = meta.timeFrame ?: savedDates(meta).takeIf { release.forecastLines }
    val month = today.take(CivilCalendar.MONTH_TEXT_LENGTH)
    val (start, end) =
        timeRange(
            saved?.field("start") ?: month,
            saved?.field("end") ?: ActualMonths.add(month, CivilCalendar.MONTHS_PER_YEAR - 1),
            saved?.field("mode") ?: STATIC_MODE,
            today,
        )
    val first = "${start.take(CivilCalendar.MONTH_TEXT_LENGTH)}-01"
    return ForecastRange(start, end, false, first, lastDayOfMonth(end.take(CivilCalendar.MONTH_TEXT_LENGTH)))
}

/** The range Actual 26.12 reads from `startDate` and `endDate` when a card saves no time frame. */
private fun savedDates(meta: BalanceForecastCardMeta): JsonObject =
    JsonObject(
        listOfNotNull(meta.startDate?.let { "start" to JsonPrimitive(it) }, meta.endDate?.let { "end" to JsonPrimitive(it) }).toMap(),
    )

/** `calculateTimeRange` with every bound given: a sliding window keeps day-shaped bounds, as Actual's reports do. */
private fun timeRange(
    start: String,
    end: String,
    mode: String,
    today: String,
): Pair<String, String> {
    val bounds = mapOf("start" to JsonPrimitive(start), "end" to JsonPrimitive(end))
    val frame = if (mode == SLIDING_WINDOW) bounds else bounds + ("mode" to JsonPrimitive(mode))
    return ReportTimeFrame(today).range(JsonObject(frame))
}

/** `getForecastRangeFromToday`'s end: the day before the date [months] months after [day], a short month clamping the day. */
internal fun dayBeforeMonthsLater(
    day: String,
    months: Int,
): String {
    val (year, month, date) = day.split('-').map(String::toInt)
    val target = ActualMonths.add(ActualMonths.of(year, month), months)
    val (targetYear, targetMonth) = target.split('-').map(String::toInt)
    val clamped = minOf(date, CivilCalendar.daysInMonth(targetYear, targetMonth))
    return ActualDates.addDays("$target-${clamped.toString().padStart(2, '0')}", -1)
}

private const val STATIC_MODE = "static"
