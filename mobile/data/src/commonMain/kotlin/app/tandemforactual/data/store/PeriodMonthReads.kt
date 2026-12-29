package app.tandemforactual.data.store

import app.tandemforactual.data.calendar.CivilCalendar
import app.tandemforactual.data.queued.BUDGET_MONTH_RECORD
import app.tandemforactual.data.queued.WaitingEdits

/**
 * The months of [months] this device has, oldest first, with spending counted by [counting] up to [todayIso] and budgeted
 * figures read from [budgetMonths], matched from the newest back. When one list is longer, its oldest extra months
 * count only their spending or only their budget. Budget months not synced yet are left out, and the budget edits
 * waiting to sync read as the budget screen's month walk reads them.
 */
suspend fun readPeriodMonths(
    repository: LocalBudgetRepository,
    budgetId: String,
    months: List<String>,
    budgetMonths: List<String>,
    counting: StoredCounting,
    todayIso: String,
): List<PeriodMonth> {
    val paired = minOf(months.size, budgetMonths.size)
    val stored = repository.findRecords(budgetId, BUDGET_MONTH_RECORD).mapNotNull { record -> record.body()?.let { record.recordId to it } }
    val bodies = counting.waiting.months(stored).toMap()
    val layout = budgetMonths.firstNotNullOfOrNull { bodies[it] }

    val unbudgeted =
        months.dropLast(paired).mapNotNull { month ->
            layout?.let { periodMonth(month, it) }?.unbudgeted()?.countedBy(counting.flows(month, todayIso))
        }
    val unspent = budgetMonths.dropLast(paired).mapNotNull { month -> bodies[month]?.let { periodMonth(month, it) }?.unspent() }
    val matched =
        months.takeLast(paired).zip(budgetMonths.takeLast(paired)).mapNotNull { (month, budgetMonth) ->
            bodies[budgetMonth]?.let { periodMonth(month, it) }?.countedBy(counting.flows(month, todayIso))
        }
    return unbudgeted + unspent + matched
}

/** What each month of [year] has budgeted, keyed 1 to 12, waiting changes included. Reads only the budget months. */
suspend fun LocalBudgetRepository.budgetedByMonth(
    budgetId: String,
    year: Int,
): Map<Int, Long> {
    val ids = (1..CivilCalendar.MONTHS_PER_YEAR).map { "$year-${it.toString().padStart(2, '0')}" }
    val stored = findRecordsByIds(budgetId, BUDGET_MONTH_RECORD, ids).mapNotNull { record -> record.body()?.let { record.recordId to it } }
    return WaitingEdits(queuedBudgetEdits(budgetId))
        .months(stored)
        .associate { (month, body) -> month.substringAfter('-').toInt() to periodMonth(month, body).budgetedMinor }
}

private fun PeriodMonth.unbudgeted(): PeriodMonth =
    copy(budgetedMinor = 0L, categories = categories.map { it.copy(budgetedMinor = 0L, balanceMinor = 0L) })

private fun PeriodMonth.unspent(): PeriodMonth = copy(spentMinor = 0L, categories = categories.map { it.copy(spentMinor = 0L) })
