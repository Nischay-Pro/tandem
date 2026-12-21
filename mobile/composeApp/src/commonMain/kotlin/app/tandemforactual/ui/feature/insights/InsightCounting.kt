package app.tandemforactual.ui.feature.insights

import app.tandemforactual.data.counting.CountedRow
import app.tandemforactual.data.counting.CountingWindow
import app.tandemforactual.data.counting.FlowKind
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.SpendingForecast
import app.tandemforactual.data.planning.SpendingInsights
import app.tandemforactual.data.planning.TrendBaseline
import app.tandemforactual.data.planning.TrendReport
import app.tandemforactual.ui.core.format.TransactionDateLabels
import app.tandemforactual.ui.core.state.AppCounting
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.RecordNames
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.transactionListItems

/** Spending in [monthId]'s period against [baseline], as counting counts it. */
internal fun AppCounting.spendingTrends(
    monthId: String,
    baseline: TrendBaseline,
    today: String,
): TrendReport = SpendingInsights.countedTrends(book, currency, options, monthStart, monthId, baseline, today)

/**
 * Where the period holding [today] is heading, as counting counts spending. Each category's limit is what it had to spend,
 * carryover included; the total budget is what [month] assigned.
 */
internal fun AppCounting.spendingForecast(
    month: LiveBudgetMonthSummary?,
    today: String,
): SpendingForecast {
    val categories =
        month
            ?.groups
            .orEmpty()
            .filterNot { it.isIncome }
            .flatMap { it.categories }
    return SpendingInsights.forecast(
        SpendingInsights.entries(book, currency, options, monthStart),
        monthStart.monthOf(today),
        monthStart.periodDate(today),
        categories.associate { it.id to it.balanceMinor - it.activityMinor }.filterValues { it > 0 },
        categories.associate { it.id to it.assignedMinor },
    )
}

/** What a category was given in Actual’s budget month: [budgetedMinor] assigned and [startMinor] to spend, carryover included. */
internal class ForecastBudget(
    val budgetedMinor: Long,
    val startMinor: Long,
)

/** Each spending category’s [ForecastBudget] in [month], by category id. */
internal fun forecastBudgets(month: LiveBudgetMonthSummary?): Map<String, ForecastBudget> =
    month
        ?.groups
        .orEmpty()
        .filterNot { it.isIncome }
        .flatMap { it.categories }
        .associate { it.id to ForecastBudget(it.assignedMinor, it.balanceMinor - it.activityMinor) }

/** The biggest purchases in [window]: spending rows only, so transfers between on-budget accounts never show. */
internal fun AppCounting.biggestPurchases(window: CountingWindow): List<CountedRow> =
    rows(window)
        .rows
        .filter { it.kind == FlowKind.SPENDING && it.amountMinor < 0 }
        .sortedBy { it.amountMinor }
        .take(BIGGEST_PURCHASES)

/** [biggestPurchases] as list rows, read from [records]. */
internal fun AppCounting.biggestPurchaseItems(
    window: CountingWindow,
    records: List<SearchableBudgetTransaction>,
    names: RecordNames,
    todayIso: String,
    dateLabels: TransactionDateLabels,
): List<TransactionItem> {
    val rows = biggestPurchases(window)
    val ids = rows.mapTo(HashSet()) { it.transaction.id }
    val items =
        transactionListItems(records.filter { it.recordId in ids }, names, todayIso, dateLabels).associateBy { it.recordId }
    return rows.mapNotNull { items[it.transaction.id] }
}

private const val BIGGEST_PURCHASES = 5
