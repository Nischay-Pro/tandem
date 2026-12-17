package app.tandemforactual.ui.feature.insights

import app.tandemforactual.data.counting.CountedFlows
import app.tandemforactual.data.counting.CountingWindow
import app.tandemforactual.data.counting.FlowKind
import app.tandemforactual.ui.core.state.AppCounting
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary

/**
 * A month's review as counting counts it: money in and out, how many rows made each, how many rows counted at all, and
 * where the spending went.
 */
internal data class MonthReviewFigures(
    val flows: CountedFlows,
    val deposits: Int,
    val purchases: Int,
    val countedRows: Int,
    val topCategories: List<LiveCategorySummary>,
) {
    val incomeMinor: Long get() = flows.incomeMinor

    val spentMinor: Long get() = flows.spendingMinor
}

/** The review of [window], naming categories from [month]; each category's activity is its counted spending. */
internal fun AppCounting.monthReviewFigures(
    window: CountingWindow,
    month: LiveBudgetMonthSummary?,
): MonthReviewFigures {
    val flows = flows(window)
    val rows = rows(window).rows
    val categories =
        month
            ?.groups
            .orEmpty()
            .filterNot { it.isIncome }
            .flatMap { it.categories }
    val top =
        categories
            .mapNotNull { category -> flows.spendingByCategory[category.id]?.takeIf { it > 0 }?.let { category.copy(activityMinor = -it) } }
            .sortedBy { it.activityMinor }
            .take(TOP_CATEGORIES)
    return MonthReviewFigures(
        flows,
        rows.count { it.kind != FlowKind.SPENDING && it.kind != FlowKind.UNCATEGORIZED_OUT && it.amountMinor > 0 },
        rows.count { it.kind == FlowKind.SPENDING && it.amountMinor < 0 },
        rows.size,
        top,
    )
}

private const val TOP_CATEGORIES = 6
