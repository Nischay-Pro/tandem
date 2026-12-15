package app.tandemforactual.ui.feature.insights

import app.tandemforactual.data.planning.CashFlow
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.bringsMoneyIn

/** A scheduled amount on [date]; [overdueSince] is the missed due date when it is an overdue payment counted today, and [incoming] whether it is income. */
internal data class FlowEvent(
    val date: String,
    val scheduleId: String,
    val name: String,
    val amountMinor: Long,
    val overdueSince: String? = null,
    val incoming: Boolean = amountMinor > 0,
)

/**
 * The scheduled transactions that move money in or out of [accounts] from [today] to [end]. Transfers between two of
 * [accounts] leave the total unchanged, so they are left out; a transfer into one of them from another account counts as
 * money in. Amounts are turned into the budget's currency with [inBudgetCurrency]; schedules it has no rate for are left out.
 */
internal fun cashFlowEvents(
    schedules: List<LiveScheduleSummary>,
    accounts: List<LiveAccountSummary>,
    today: String,
    end: String,
    inBudgetCurrency: (accountId: String?, amountMinor: Long) -> Long? = { _, amount -> amount },
): List<FlowEvent> {
    val accountIds = accounts.mapTo(mutableSetOf(), LiveAccountSummary::id)
    return schedules
        .mapNotNull { schedule -> flowSign(schedule, accountIds)?.let { schedule to it } }
        .mapNotNull { (schedule, sign) ->
            val amount = schedule.amountMinor ?: schedule.amountRangeMinor?.let { (low, high) -> (low + high) / 2 } ?: 0
            inBudgetCurrency(schedule.accountId, amount)?.let { Triple(schedule, sign, it) }
        }.flatMap { (schedule, sign, amount) ->
            val overdueSince = schedule.nextDate.takeIf { CashFlow.isOverdue(it, today) }
            CashFlow
                .upcomingDates(schedule.dateValueJson, schedule.nextDate, today, end)
                .mapIndexed { index, date ->
                    FlowEvent(
                        date,
                        schedule.id,
                        schedule.name,
                        amount * sign,
                        overdueSince.takeIf { index == 0 },
                        schedule.bringsMoneyIn(sign),
                    )
                }
        }.sortedBy { it.date }
}

/** Tapping an overdue payment opens its schedule's actions so it can be posted or skipped; other rows do nothing. */
internal fun FlowEvent.onTap(openSchedule: (String) -> Unit): (() -> Unit)? =
    if (overdueSince != null) {
        { openSchedule(scheduleId) }
    } else {
        null
    }

/** The sign that turns [schedule]'s amount into money in or out of [accountIds]; null when it only moves money among them or outside them. */
internal fun flowSign(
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
