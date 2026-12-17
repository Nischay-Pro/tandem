package app.tandemforactual.ui.feature.reports

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.tandemforactual.data.counting.CountedFlows
import app.tandemforactual.data.counting.Counting
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.counting.CountingWindow
import app.tandemforactual.data.counting.countingRange
import app.tandemforactual.data.counting.periodEnd
import app.tandemforactual.data.flow.CashFlowSource
import app.tandemforactual.data.flow.MoneyFlow
import app.tandemforactual.data.flow.cashFlowSankey
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppCounting
import app.tandemforactual.ui.core.state.AppState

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

/** How money flow counts: the budget's currency and rates, each account's currency, the month start, today and the budget's choices. */
internal data class FlowCounting(
    val currency: CountingCurrency,
    val accountCurrencies: Map<String, String>,
    val monthStart: MonthStart,
    val today: String,
    val options: CountingOptions = CountingOptions(),
)

internal data class CashFlowQuery(
    val window: ReportWindow,
    val counting: FlowCounting,
    val source: CashFlowSource,
    val maxNodes: Int,
)

/** A money flow and the amounts, by currency, it leaves out for want of a rate. */
internal data class CountedCashFlow(
    val flow: MoneyFlow,
    val unconverted: Map<String, Long>,
)

/** [query]'s money flow over [budget], from the rows the counting module counts in its window. */
internal fun countedCashFlow(
    budget: FormulaBudget,
    query: CashFlowQuery,
): CountedCashFlow {
    val counting = query.counting
    val window = reportCountingWindow(query.window, counting.monthStart, counting.today)
    val rows = Counting.rows(budget.forCounting(counting.accountCurrencies), window, counting.currency, counting.options)
    return CountedCashFlow(cashFlowSankey(budget, rows.rows, query.source, query.maxNodes), rows.unconverted)
}

@Composable
internal fun rememberFlowCounting(
    state: AppState,
    mobileSession: TandemMobileSession,
): FlowCounting {
    val budgetCurrency = state.budgetCurrencyCode
    val currencies = mobileSession.planning.accountCurrencies
    val rates = mobileSession.planning.exchangeRates
    val monthStart = state.monthStart
    val today = rememberTodayIsoDate()
    val options = mobileSession.planning.countingOptions
    return remember(budgetCurrency, currencies, rates, monthStart, today, options) {
        FlowCounting(CountingCurrency(budgetCurrency, rates), currencies.filterValues { it != budgetCurrency }, monthStart, today, options)
    }
}
