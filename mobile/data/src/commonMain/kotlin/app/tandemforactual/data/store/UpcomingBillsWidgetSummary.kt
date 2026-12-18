package app.tandemforactual.data.store

/** What the upcoming bills widget shows: the open budget's schedules due soon, soonest first; none while hidden. */
data class UpcomingBillsWidgetSummary(
    val budgetName: String?,
    val bills: List<DueSchedule>,
    val amountsHidden: Boolean,
    val displaySettings: BudgetDisplaySettings?,
    val locked: Boolean = false,
)

/**
 * Null when no budget is open. Bills are the [upcomingBills] from [todayIso]; names and amounts both stay hidden while
 * app lock, privacy mode or encryption protects the budget.
 */
suspend fun upcomingBillsWidgetSummary(
    repository: LocalBudgetRepository,
    preferences: Map<String, String>,
    todayIso: String,
): UpcomingBillsWidgetSummary? {
    val budget = widgetBudget(preferences) ?: return null
    if (budget.amountsHidden) {
        return UpcomingBillsWidgetSummary(budget.name, emptyList(), amountsHidden = true, displaySettings = null, locked = budget.locked)
    }
    val bills = upcomingBills(repository, budget.id, todayIso)
    return UpcomingBillsWidgetSummary(
        budget.name,
        bills,
        amountsHidden = false,
        displaySettings = repository.readBudgetDisplaySettings(budget.id),
    )
}
