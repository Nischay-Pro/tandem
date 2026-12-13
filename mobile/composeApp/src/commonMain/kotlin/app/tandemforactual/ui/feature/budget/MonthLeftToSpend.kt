package app.tandemforactual.ui.feature.budget

import app.tandemforactual.data.planning.CashFlow
import app.tandemforactual.ui.core.format.daysInMonth
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary

internal data class StillToSpend(
    val totalMinor: Long,
    val perDayMinor: Long,
)

/** What's left in expense categories this month, ignoring overspent ones, spread over the remaining days including today. */
internal fun stillToSpend(
    groups: List<LiveCategoryGroupSummary>,
    dayOfMonth: Int,
    daysInMonth: Int,
): StillToSpend? {
    if (daysInMonth <= 0 || dayOfMonth !in 1..daysInMonth) return null
    val total = groups.filterNot { it.isIncome }.flatMap { it.categories }.sumOf { it.balanceMinor.coerceAtLeast(0) }
    return StillToSpend(total, total / (daysInMonth - dayOfMonth + 1))
}

internal data class BillsStillDue(
    val totalMinor: Long,
    val overdueMinor: Long,
)

/**
 * Scheduled payments still due from [today] to the end of its month, which what's left to spend has to cover, counted
 * the way cash flow counts them: an overdue schedule's missed payment once today, then each occurrence after. A schedule
 * with an amount range counts its larger payment. [BillsStillDue.overdueMinor] is the part already overdue.
 */
internal fun billsStillDue(
    schedules: List<LiveScheduleSummary>,
    today: String,
): BillsStillDue {
    val monthEnd = "${today.take(7)}-${daysInMonth(today.take(4).toInt(), today.substring(5, 7).toInt())}"
    val bills =
        schedules.map { schedule ->
            val amount = schedule.amountMinor ?: schedule.amountRangeMinor?.let { (low, high) -> minOf(low, high) } ?: 0
            val payment = -amount.coerceAtMost(0)
            val dates = CashFlow.upcomingDates(schedule.dateValueJson, schedule.nextDate, today, monthEnd)
            payment * dates.size to if (CashFlow.isOverdue(schedule.nextDate, today)) payment else 0L
        }
    return BillsStillDue(bills.sumOf { it.first }, bills.sumOf { it.second })
}
