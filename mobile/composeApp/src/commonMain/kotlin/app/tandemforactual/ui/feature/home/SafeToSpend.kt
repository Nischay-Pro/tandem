package app.tandemforactual.ui.feature.home

import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.ui.core.MONTH_LENGTH
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.feature.budget.stillToSpend

/** Actual's total balance for the month and its even split over the days left. */
internal data class SafeToSpend(
    val leftMinor: Long,
    val perDayMinor: Long,
    val daysLeft: Int,
)

/**
 * Today's figure for [month], the same as the budget's "You can still spend" and the watch, or null unless it is the
 * current month; a tracking budget needs something budgeted, since without a plan everything spent would read as
 * overspent.
 */
internal fun safeToSpend(
    month: LiveBudgetMonthSummary?,
    monthId: String,
    todayIso: String,
    tracking: Boolean,
    monthStart: MonthStart,
): SafeToSpend? {
    if (month == null || monthId != todayIso.take(MONTH_LENGTH)) return null
    val total = month.totalBalanceMinor ?: return null
    if (tracking && (month.totalBudgetedMinor ?: 0L) == 0L) return null
    val left = stillToSpend(total, todayIso, monthStart)
    return SafeToSpend(left.totalMinor, left.perDayMinor, left.daysLeft)
}
