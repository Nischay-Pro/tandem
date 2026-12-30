package app.tandemforactual.ui.feature.reports

import app.tandemforactual.data.counting.CountedFlows
import app.tandemforactual.data.counting.CountingSources
import app.tandemforactual.data.counting.CountingWindow
import app.tandemforactual.data.counting.countingRange
import app.tandemforactual.data.counting.periodEnd
import app.tandemforactual.data.flow.CashFlowSource
import app.tandemforactual.data.flow.MoneyFlow
import app.tandemforactual.data.flow.cashFlowSankey
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.queued.WaitingEdits
import app.tandemforactual.ui.core.state.AppCounting

/** The days [window] covers under [monthStart]: its first month's period through its last, or its exact days, cut at [today]. */
internal fun reportCountingWindow(
    window: ReportWindow,
    monthStart: MonthStart,
    today: String,
): CountingWindow {
    if (window.exactDays) return countingRange(window.startDate, window.throughDate, today)
    val from = if (window.allDates) window.startDate else monthStart.startOf(window.startMonthId)
    return countingRange(from, periodEnd(window.endMonthId, monthStart), today)
}

/** Net spending in each category over the report's window, as the counting module counts it; [unnamed] labels a nameless one. */
internal fun countedCategoryPoints(
    flows: CountedFlows,
    categoryNames: Map<String, String>,
    unnamed: String,
): List<CategorySpendingPoint> =
    flows.spendingByCategory
        .filterValues { it != 0L }
        .map { (id, spent) -> CategorySpendingPoint(id, categoryNames[id] ?: unnamed, spent) }
        .sortedWith(compareByDescending<CategorySpendingPoint> { it.spendingMinor }.thenBy { it.category.lowercase() })

/** Money in and out for each month of [window], each month counted over its own period. */
internal fun countedMonthlyPoints(
    counting: AppCounting,
    window: ReportWindow,
    today: String,
): List<MonthlyMoneyPoint> {
    val first =
        if (window.allDates) {
            counting
                .rows(reportCountingWindow(window, counting.monthStart, today))
                .rows
                .minOfOrNull { it.transaction.date }
                ?.let(counting.monthStart::monthOf)
        } else {
            window.startMonthId
        }
    val monthIds = first?.let { reportMonthsBetween(it, window.endMonthId) }.orEmpty()
    val totals =
        monthIds.map { monthId ->
            val flows = counting.flows(counting.window(monthId, today))
            MonthlyIncomeSpendingAggregate(monthId, flows.incomeMinor, flows.spendingMinor)
        }
    return monthlyMoneyPoints(totals, window)
}

internal data class CashFlowQuery(
    val window: ReportWindow,
    val today: String,
    val source: CashFlowSource,
    val maxNodes: Int,
)

/** A money flow and the amounts, by currency, it leaves out for want of a rate. */
internal data class CountedCashFlow(
    val flow: MoneyFlow,
    val unconverted: Map<String, Long>,
)

/** [query]'s money flow from the rows the shared [counting] counts in its window; [sources] name the categories and payees. */
internal fun countedCashFlow(
    counting: AppCounting,
    sources: CountingSources,
    query: CashFlowQuery,
): CountedCashFlow {
    val window = reportCountingWindow(query.window, counting.monthStart, query.today)
    val rows = counting.rows(window)
    return CountedCashFlow(cashFlowSankey(sources, rows.rows, query.source, query.maxNodes), rows.unconverted)
}

/** These sources without the categories and groups whose deletes are waiting to sync. */
internal fun CountingSources.withoutWaitingDeletes(waiting: WaitingEdits): CountingSources =
    copy(categories = waiting.categoryBodies(categories), groups = waiting.groupBodies(groups))
