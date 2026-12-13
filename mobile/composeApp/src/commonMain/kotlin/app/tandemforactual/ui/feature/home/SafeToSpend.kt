package app.tandemforactual.ui.feature.home

import app.tandemforactual.data.store.dailyAllowance
import app.tandemforactual.ui.core.MONTH_LENGTH
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary

/** What's left in this month's categories and its even split over the days left, as the watch shows it. */
internal data class SafeToSpend(
    val leftMinor: Long,
    val perDayMinor: Long,
    val daysLeft: Int,
)

/**
 * Today's figure for [month], or null unless it is the current month; a tracking budget needs something budgeted,
 * since without a plan everything spent would read as overspent.
 */
internal fun safeToSpend(
    month: LiveBudgetMonthSummary?,
    monthId: String,
    todayIso: String,
    tracking: Boolean,
): SafeToSpend? {
    if (month == null || monthId != todayIso.take(MONTH_LENGTH)) return null
    val left = month.totalBalanceMinor ?: return null
    if (tracking && (month.totalBudgetedMinor ?: 0L) == 0L) return null
    val allowance = dailyAllowance(left, todayIso)
    return SafeToSpend(left, allowance.perDayMinor, allowance.daysLeft)
}
