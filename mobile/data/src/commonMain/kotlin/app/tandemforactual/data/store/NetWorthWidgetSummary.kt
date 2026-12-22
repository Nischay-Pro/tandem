package app.tandemforactual.data.store

import app.tandemforactual.data.planning.CountingPlan

/**
 * What the net worth widget shows for the open budget: what its counted accounts hold and owe; amounts are null while hidden.
 * [missingRates] are the currencies left out of the total for want of an exchange rate, as Home notes them.
 */
data class NetWorthWidgetSummary(
    val budgetName: String?,
    val netWorthMinor: Long?,
    val assetsMinor: Long?,
    val debtsMinor: Long?,
    val amountsHidden: Boolean,
    val displaySettings: BudgetDisplaySettings?,
    val locked: Boolean = false,
    val missingRates: List<String> = emptyList(),
)

/**
 * Null when no budget is open. Net worth is counted as the app counts it, every row whatever its date, with edits not yet synced:
 * open accounts the "What counts in totals" choices in [plan] include, in the budget's currency; debts are the accounts
 * below zero, as a positive amount. Amounts stay hidden while app lock, privacy mode or encryption protects it.
 */
suspend fun netWorthWidgetSummary(
    repository: LocalBudgetRepository,
    preferences: Map<String, String>,
    todayIso: String,
    plan: CountingPlan,
): NetWorthWidgetSummary? {
    val budget = widgetBudget(preferences) ?: return null
    if (budget.amountsHidden) {
        return NetWorthWidgetSummary(budget.name, null, null, null, amountsHidden = true, displaySettings = null, locked = budget.locked)
    }
    val worth = storedCounting(repository, budget.id, plan).netWorth(todayIso)
    return NetWorthWidgetSummary(
        budget.name,
        worth.netMinor,
        worth.assets.totalMinor,
        worth.debts.totalMinor,
        amountsHidden = false,
        displaySettings = repository.readBudgetDisplaySettings(budget.id),
        missingRates = worth.missingRates.filter { it.isNotEmpty() }.sorted(),
    )
}
