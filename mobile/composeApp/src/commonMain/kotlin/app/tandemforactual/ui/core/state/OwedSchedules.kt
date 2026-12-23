package app.tandemforactual.ui.core.state

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.actual.EARLY_PAYMENT_DAYS
import app.tandemforactual.data.actual.owedScheduleDate
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.scheduleLinkedDates

/**
 * The schedules with each next date moved past an occurrence a linked transaction already paid, as Actual treats it
 * as paid. A paid schedule with no later date is complete and left out.
 */
internal suspend fun List<LiveScheduleSummary>.owedOnly(
    repository: LocalBudgetRepository?,
    budgetId: String,
    today: String,
): List<LiveScheduleSummary> {
    val earliest = minOfOrNull(LiveScheduleSummary::nextDate)
    if (repository == null || budgetId.isEmpty() || earliest == null) return this
    val linked = repository.scheduleLinkedDates(budgetId, ActualDates.addDays(earliest, -EARLY_PAYMENT_DAYS))
    return owedBy(linked, today)
}

/** [owedOnly] with the linked transaction dates already known, by schedule id. */
internal fun List<LiveScheduleSummary>.owedBy(
    linked: Map<String, List<String>>,
    today: String,
): List<LiveScheduleSummary> =
    mapNotNull { schedule ->
        val dates = linked[schedule.id] ?: return@mapNotNull schedule
        owedScheduleDate(schedule.nextDate, schedule.dateValueJson, schedule.dateOp, schedule.postsTransaction, dates, today)
            ?.let { schedule.copy(nextDate = it, paidNextDate = schedule.nextDate.takeIf { paid -> paid != it }) }
    }.sortedBy(LiveScheduleSummary::nextDate)

/**
 * The schedules [owedOnly] leaves out that Actual still lists: completed ones, and one-time ones paid on or before their
 * date until it has passed.
 */
internal suspend fun List<LiveScheduleSummary>.settledOnly(
    repository: LocalBudgetRepository?,
    budgetId: String,
    today: String,
): List<LiveScheduleSummary> {
    val (completed, active) = partition(LiveScheduleSummary::completed)
    val owed = active.owedOnly(repository, budgetId, today).mapTo(mutableSetOf(), LiveScheduleSummary::id)
    val paid = active.filter { it.id !in owed && it.nextDate >= today }.map { it.copy(paidNextDate = it.nextDate) }
    return paid + completed
}
