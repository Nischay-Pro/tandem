package app.tandemforactual.ui.feature.insights

import app.tandemforactual.data.planning.CashFlow
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary

/** A scheduled amount on [date]; [overdueSince] is the missed due date when it is an overdue payment counted today. */
internal data class FlowEvent(
    val date: String,
    val scheduleId: String,
    val name: String,
    val amountMinor: Long,
    val overdueSince: String? = null,
)

/**
 * The scheduled transactions that move money in or out of [accounts] from [today] to [end]. Transfers between two of
 * [accounts] leave the total unchanged, so they are left out; a transfer into one of them from another account counts as
 * money in.
 */
internal fun cashFlowEvents(
    schedules: List<LiveScheduleSummary>,
    accounts: List<LiveAccountSummary>,
    today: String,
    end: String,
): List<FlowEvent> {
    val accountIds = accounts.mapTo(mutableSetOf(), LiveAccountSummary::id)
    return schedules
        .mapNotNull { schedule -> flowSign(schedule, accountIds)?.let { schedule to it } }
        .flatMap { (schedule, sign) ->
            val amount = schedule.amountMinor ?: schedule.amountRangeMinor?.let { (low, high) -> (low + high) / 2 } ?: 0
            val overdueSince = schedule.nextDate.takeIf { CashFlow.isOverdue(it, today) }
            CashFlow
                .upcomingDates(schedule.dateValueJson, schedule.nextDate, today, end)
                .mapIndexed { index, date ->
                    FlowEvent(date, schedule.id, schedule.name, amount * sign, overdueSince.takeIf { index == 0 })
                }
        }.sortedBy { it.date }
}

/** Tapping an overdue payment opens its schedule's actions so it can be posted or skipped; other rows do nothing. */
internal fun FlowEvent.onTap(openSchedule: (String) -> Boolean): (() -> Unit)? =
    if (overdueSince != null) {
        { openSchedule(scheduleId) }
    } else {
        null
    }

private fun flowSign(
    schedule: LiveScheduleSummary,
    accountIds: Set<String>,
): Long? {
    val fromCounted = schedule.accountId == null || schedule.accountId in accountIds
    val intoCounted = schedule.transferAccountId in accountIds
    return when {
        fromCounted && !intoCounted -> 1
        !fromCounted && intoCounted -> -1
        else -> null
    }
}
