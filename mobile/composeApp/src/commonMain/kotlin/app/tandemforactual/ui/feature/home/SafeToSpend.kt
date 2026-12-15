package app.tandemforactual.ui.feature.home

import app.tandemforactual.ui.core.MONTH_LENGTH
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.feature.budget.stillToSpend

/** What's left this month in the categories that spend, and its even split over the days left. */
internal data class SafeToSpend(
    val leftMinor: Long,
    val perDayMinor: Long,
    val daysLeft: Int,
)

/**
 * Today's figure for [month], the same as the budget's "You can still spend", or null unless it is the current month and
 * [spendingCategoryIds] have loaded; a tracking budget needs something budgeted, since without a plan everything spent
 * would read as overspent.
 */
internal fun safeToSpend(
    month: LiveBudgetMonthSummary?,
    monthId: String,
    todayIso: String,
    tracking: Boolean,
    spendingCategoryIds: Set<String>?,
): SafeToSpend? {
    if (month == null || spendingCategoryIds == null || monthId != todayIso.take(MONTH_LENGTH)) return null
    if (tracking && (month.totalBudgetedMinor ?: 0L) == 0L) return null
    val left = stillToSpend(month.groups, spendingCategoryIds, todayIso)
    return SafeToSpend(left.totalMinor, left.perDayMinor, left.daysLeft)
}
