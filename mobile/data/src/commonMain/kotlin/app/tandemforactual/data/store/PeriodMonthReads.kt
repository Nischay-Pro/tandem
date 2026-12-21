package app.tandemforactual.data.store

/**
 * The months of [months] this device has, oldest first, with spending counted by [counting] up to [todayIso] and budgeted
 * figures read from [budgetMonths], matched from the newest back. When one list is longer, its oldest extra months
 * count only their spending or only their budget. Budget months not synced yet are left out.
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
    val bodies =
        budgetMonths.associateWith { month ->
            repository.findRecord(budgetId, "budget-month", month)?.let {
                it.localJson
                    ?: it.remoteJson
            }
        }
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

private fun PeriodMonth.unbudgeted(): PeriodMonth =
    copy(budgetedMinor = 0L, categories = categories.map { it.copy(budgetedMinor = 0L, balanceMinor = 0L) })

private fun PeriodMonth.unspent(): PeriodMonth = copy(spentMinor = 0L, categories = categories.map { it.copy(spentMinor = 0L) })
