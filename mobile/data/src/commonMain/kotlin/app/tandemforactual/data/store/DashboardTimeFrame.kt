package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.actual.ActualMonths
import app.tandemforactual.data.calendar.CivilCalendar
import app.tandemforactual.data.formula.DEFAULT_WINDOW_MONTHS_BEFORE
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.formula.ReportTimeFrame
import app.tandemforactual.data.formula.SLIDING_WINDOW
import app.tandemforactual.data.formula.field
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The time frame a dashboard card falls back on for what it doesn't save. */
internal class DashboardTimeFrame(
    val start: String,
    val end: String,
    val mode: String,
)

/** Summary and calendar cards: this month up to today, reaching the latest transaction. */
internal fun thisMonthTimeFrame(budget: FormulaBudget): DashboardTimeFrame =
    DashboardTimeFrame("${budget.today.take(CivilCalendar.MONTH_TEXT_LENGTH)}-01", budget.today, FULL_MODE)

/** Actual's report default: the last six months, sliding with today. */
internal fun lastMonthsTimeFrame(budget: FormulaBudget): DashboardTimeFrame {
    val month = budget.today.take(CivilCalendar.MONTH_TEXT_LENGTH)
    return DashboardTimeFrame(ActualMonths.add(month, -DEFAULT_WINDOW_MONTHS_BEFORE), month, SLIDING_WINDOW)
}

/** The first and last month a card covers: Actual's report time range with the card's defaults filled in. */
internal fun dashboardMonths(
    frame: JsonObject,
    budget: FormulaBudget,
    defaults: DashboardTimeFrame,
): Pair<String, String> {
    val month = budget.today.take(CivilCalendar.MONTH_TEXT_LENGTH)
    val start = frame.field("start") ?: defaults.start
    val end = frame.field("end") ?: defaults.end
    val bounds = mapOf("start" to JsonPrimitive(start), "end" to JsonPrimitive(end))
    val range =
        when (val mode = frame.field("mode") ?: defaults.mode) {
            FULL_MODE -> start to maxOf(month, budget.transactions.maxOfOrNull { it.date }.orEmpty())
            SLIDING_WINDOW -> ReportTimeFrame(budget.today).range(JsonObject(bounds))
            else -> ReportTimeFrame(budget.today).range(JsonObject(bounds + ("mode" to JsonPrimitive(mode))))
        }
    return range.first.take(CivilCalendar.MONTH_TEXT_LENGTH) to range.second.take(CivilCalendar.MONTH_TEXT_LENGTH)
}

/** The last day of [month], `yyyy-MM-dd`. */
internal fun lastDayOfMonth(month: String): String = ActualDates.addDays("${ActualMonths.add(month, 1)}-01", -1)

internal const val FULL_MODE = "full"
