package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualMonths
import app.tandemforactual.data.calendar.CivilCalendar
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.formula.ReportConditions
import app.tandemforactual.data.formula.ReportMatch
import app.tandemforactual.data.formula.ReportTransaction
import app.tandemforactual.data.formula.UnsupportedFilterException

/** One day on a calendar card: money in and out, and each as its share of the month's total, from 0 to 1. */
data class CalendarDay(
    val date: String,
    val income: Long,
    val expenses: Long,
    val incomeShare: Double,
    val expenseShare: Double,
)

/** One month (`yyyy-MM`) on a calendar card: every day in it, and its money in and out. */
data class CalendarMonth(
    val month: String,
    val days: List<CalendarDay>,
    val income: Long,
    val expenses: Long,
)

/**
 * A calendar card worked out. [months] is null when the card uses a filter Tandem can't apply. [missingRates] are the
 * currencies whose amounts are left out for want of a rate.
 */
data class CalendarCard(
    val startMonth: String,
    val endMonth: String,
    val months: List<CalendarMonth>?,
    val missingRates: Set<String>,
)

/** A calendar card over this budget: each day's money in and out over the card's months and filters, as Actual adds them. */
fun calendarCard(
    meta: DashboardReportMeta,
    budget: FormulaBudget,
    currencies: SummaryCurrencies,
): CalendarCard {
    val (start, end) = dashboardMonths(meta.timeFrame, budget, thisMonthTimeFrame(budget))
    val match: ReportMatch =
        try {
            ReportConditions.matcher(meta.conditions, meta.conditionsOp, budget.release)
        } catch (_: UnsupportedFilterException) {
            return CalendarCard(start, end, null, emptySet())
        }
    val first = "$start-01"
    val last = lastDayOfMonth(end)
    val missingRates = LinkedHashSet<String>()
    val days =
        budget.transactions
            .filter { it.date in first..last && match(it) }
            .groupBy { it.date }
            .mapValues { (date, rows) -> dayTotals(date, rows, currencies, missingRates) }
    val months = ActualMonths.rangeInclusive(start, end).map { calendarMonth(it, days) }
    return CalendarCard(start, end, months, missingRates)
}

/** A day's money in and out: positive and negative amounts added up apart, each converted by the counting module. */
private fun dayTotals(
    date: String,
    rows: List<ReportTransaction>,
    currencies: SummaryCurrencies,
    missingRates: MutableSet<String>,
): Pair<Long, Long> {
    fun total(part: List<ReportTransaction>): Long {
        val money = currencies.currency.total(part.map { it.amount to it.account?.let(currencies.accountCurrencies::get) }, date)
        missingRates += money.unconverted.keys
        return money.totalMinor
    }
    return total(rows.filter { it.amount > 0L }) to -total(rows.filter { it.amount < 0L })
}

private fun calendarMonth(
    month: String,
    totals: Map<String, Pair<Long, Long>>,
): CalendarMonth {
    val (year, number) = month.split('-').map(String::toInt)
    val dates = (1..CivilCalendar.daysInMonth(year, number)).map { "$month-${it.toString().padStart(2, '0')}" }
    val income = dates.sumOf { totals[it]?.first ?: 0L }
    val expenses = dates.sumOf { totals[it]?.second ?: 0L }
    val days =
        dates.map { date ->
            val (dayIncome, dayExpenses) = totals[date] ?: (0L to 0L)
            CalendarDay(date, dayIncome, dayExpenses, share(dayIncome, income), share(dayExpenses, expenses))
        }
    return CalendarMonth(month, days, income, expenses)
}

private fun share(
    part: Long,
    whole: Long,
): Double = if (whole > 0L) part.toDouble() / whole else 0.0
