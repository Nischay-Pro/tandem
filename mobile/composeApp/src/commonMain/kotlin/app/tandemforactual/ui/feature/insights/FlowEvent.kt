package app.tandemforactual.ui.feature.insights

import app.tandemforactual.data.planning.CashFlow
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary

internal data class FlowEvent(
    val date: String,
    val name: String,
    val amountMinor: Long,
)

/**
 * The scheduled transactions that move money in or out of [accounts] from [today] to [end]. Transfers between two of
 * [accounts] leave the total unchanged, so they are left out.
 */
internal fun cashFlowEvents(
    schedules: List<LiveScheduleSummary>,
    accounts: List<LiveAccountSummary>,
    today: String,
    end: String,
): List<FlowEvent> {
    val accountIds = accounts.mapTo(mutableSetOf(), LiveAccountSummary::id)
    return schedules
        .filter { schedule -> schedule.accountId == null || schedule.accountId in accountIds }
        .filterNot { schedule -> schedule.transferAccountId in accountIds }
        .flatMap { schedule ->
            val amount = schedule.amountMinor ?: schedule.amountRangeMinor?.let { (low, high) -> (low + high) / 2 } ?: 0
            CashFlow
                .upcomingDates(schedule.dateValueJson, schedule.nextDate, today, end)
                .map { FlowEvent(it, schedule.name, amount) }
        }.sortedBy { it.date }
}
