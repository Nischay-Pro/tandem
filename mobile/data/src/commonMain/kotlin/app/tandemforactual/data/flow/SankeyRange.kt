package app.tandemforactual.data.flow

import app.tandemforactual.data.calendar.CivilCalendar
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.store.dashboardMonths
import app.tandemforactual.data.store.lastDayOfMonth
import app.tandemforactual.data.store.lastMonthsTimeFrame

/**
 * The months a Sankey card covers, as Actual's card works them out: [startMonth] to [endMonth] for its subtitle, and the
 * whole months [firstMonth] to [lastMonth] its figures come from, kept within the months that have transactions.
 */
internal class SankeyRange(
    val startMonth: String,
    val endMonth: String,
    val firstMonth: String,
    val lastMonth: String,
) {
    val firstDay get() = "$firstMonth-01"

    val lastDay get() = lastDayOfMonth(lastMonth)
}

internal fun sankeyRange(
    meta: SankeyCardMeta,
    budget: FormulaBudget,
): SankeyRange {
    val months = budget.transactions.map { it.date.take(CivilCalendar.MONTH_TEXT_LENGTH) }.filter(String::isNotEmpty)
    val today = budget.today.take(CivilCalendar.MONTH_TEXT_LENGTH)
    val earliest = months.minOrNull() ?: today
    val latest = months.maxOrNull() ?: today
    val (start, end) = dashboardMonths(meta.timeFrame, budget, lastMonthsTimeFrame(budget))
    val first = start.coerceIn(earliest, latest)
    return SankeyRange(start, end, first, maxOf(end.coerceIn(earliest, latest), first))
}
