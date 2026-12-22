package app.tandemforactual.data.store

/** An account and its balance, with edits not yet synced; below zero is owed. */
data class WidgetAccountBalance(
    val id: String,
    val name: String,
    val balanceMinor: Long,
)

/** What the account balances widget shows: the chosen open accounts in the order chosen; none while hidden. */
data class AccountBalancesWidgetSummary(
    val budgetName: String?,
    val accounts: List<WidgetAccountBalance>,
    val amountsHidden: Boolean,
    val displaySettings: BudgetDisplaySettings?,
    val locked: Boolean = false,
)

/**
 * Null when no budget is open. Balances count every transaction whatever its date, as the account list does. Accounts that were closed or removed since they were
 * chosen are left out. Names and balances stay hidden while app lock, privacy mode or encryption protects the budget.
 */
suspend fun accountBalancesWidgetSummary(
    repository: LocalBudgetRepository,
    preferences: Map<String, String>,
    accountIds: List<String>,
): AccountBalancesWidgetSummary? {
    val budget = widgetBudget(preferences) ?: return null
    if (budget.amountsHidden) {
        return AccountBalancesWidgetSummary(budget.name, emptyList(), amountsHidden = true, displaySettings = null, locked = budget.locked)
    }
    val open = widgetAccountChoices(repository, preferences).orEmpty().associateBy(WidgetAccount::id)
    val totals = repository.readAccountBalances(budget.id)
    val accounts =
        accountIds.distinct().mapNotNull { id ->
            open[id]?.let { WidgetAccountBalance(id, it.name, totals[id] ?: 0L) }
        }
    return AccountBalancesWidgetSummary(
        budget.name,
        accounts,
        amountsHidden = false,
        displaySettings = repository.readBudgetDisplaySettings(budget.id),
    )
}
