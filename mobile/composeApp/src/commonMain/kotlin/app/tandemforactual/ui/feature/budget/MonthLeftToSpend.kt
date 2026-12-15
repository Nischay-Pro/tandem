package app.tandemforactual.ui.feature.budget

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.tandemforactual.data.counting.FlowKind
import app.tandemforactual.data.counting.countingRange
import app.tandemforactual.data.planning.CashFlow
import app.tandemforactual.data.planning.SpendingInsights
import app.tandemforactual.data.store.dailyAllowance
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.MONTH_LENGTH
import app.tandemforactual.ui.core.format.daysInMonth
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppCounting
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.rememberAppCounting

internal data class StillToSpend(
    val totalMinor: Long,
    val perDayMinor: Long,
    val daysLeft: Int,
)

/**
 * What's left this month in the categories that spend, ignoring overspent ones, spread over the days left including
 * today. A category that hasn't spent anything in the past year, such as an emergency fund, is savings and left out.
 */
internal fun stillToSpend(
    groups: List<LiveCategoryGroupSummary>,
    spendingCategoryIds: Set<String>,
    todayIso: String,
): StillToSpend {
    val total =
        groups
            .filterNot { it.isIncome }
            .flatMap { it.categories }
            .filter { it.id in spendingCategoryIds }
            .sumOf { it.balanceMinor.coerceAtLeast(0) }
    val allowance = dailyAllowance(total, todayIso)
    return StillToSpend(total, allowance.perDayMinor, allowance.daysLeft)
}

/** Categories with counted spending in the year up to [today]: the ones whose money is there to be spent. */
internal fun spendingCategoryIds(
    counting: AppCounting,
    today: String,
): Set<String> {
    val from = SpendingInsights.shiftMonth(today.take(MONTH_LENGTH), -MONTHS_PER_YEAR) + today.drop(MONTH_LENGTH)
    return counting
        .rows(countingRange(from, today, today))
        .rows
        .filter { it.kind == FlowKind.SPENDING && it.amountMinor < 0 }
        .mapNotNullTo(HashSet()) { it.transaction.categoryId }
}

/** [spendingCategoryIds] for the open budget, or null until its transactions have loaded. */
@Composable
internal fun rememberSpendingCategoryIds(
    state: AppState,
    mobileSession: TandemMobileSession,
): Set<String>? {
    val counting = rememberAppCounting(state, mobileSession)
    val today = rememberTodayIsoDate()
    return remember(counting, today) { counting?.let { spendingCategoryIds(it, today) } }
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
