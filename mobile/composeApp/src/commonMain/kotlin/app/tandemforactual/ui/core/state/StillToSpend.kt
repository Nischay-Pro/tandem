package app.tandemforactual.ui.core.state

import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.store.dailyAllowance

internal data class StillToSpend(
    val totalMinor: Long,
    val perDayMinor: Long,
    val daysLeft: Int,
)

/**
 * What's left this month: Actual's total balance for the month, the sum of every category's balance, which goes negative
 * when overspending is bigger than what's left. It's spread over the days left in the month-start period, today included.
 */
internal fun stillToSpend(
    totalBalanceMinor: Long,
    todayIso: String,
    monthStart: MonthStart,
): StillToSpend {
    val allowance = dailyAllowance(totalBalanceMinor, todayIso, monthStart)
    return StillToSpend(totalBalanceMinor, allowance.perDayMinor, allowance.daysLeft)
}
