package app.tandemforactual.ui.feature.budget

import app.tandemforactual.data.counting.spendingDaysIn
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.planning.SpendingInsights
import app.tandemforactual.ui.core.DATE_LENGTH
import app.tandemforactual.ui.core.DAY_START

/**
 * [categoryPace] for Actual's budget month [monthId], or null unless it is the current one. The status compares Actual's
 * calendar-month activity with the calendar month; what's left a day is split over the same days as the budget's.
 */
internal fun budgetMonthPace(
    fundsMinor: Long,
    activityMinor: Long,
    monthId: String,
    today: String,
    monthStart: MonthStart,
): CategoryPace? {
    val days = spendingDaysIn(monthId, today, monthStart) ?: return null
    val dayOfMonth = today.substring(DAY_START, DATE_LENGTH).toInt()
    return categoryPace(fundsMinor, activityMinor, dayOfMonth, SpendingInsights.daysInMonth(monthId))?.copy(daysLeft = days.left - 1)
}
