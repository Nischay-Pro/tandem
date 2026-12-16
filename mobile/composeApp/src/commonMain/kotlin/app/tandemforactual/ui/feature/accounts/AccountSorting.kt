package app.tandemforactual.ui.feature.accounts

import app.tandemforactual.ui.core.state.AccountSort
import app.tandemforactual.ui.core.state.LiveAccountSummary

/**
 * Actual's sidebar section: on budget, off budget, then closed. Actual numbers accounts across all sections, so lists
 * split by section first or on- and off-budget accounts interleave.
 */
internal fun actualSection(account: LiveAccountSummary): Int =
    when {
        account.closed -> 2
        account.offBudget -> 1
        else -> 0
    }

/** The accounts in the order Actual keeps them, by `sort_order` then name, which a sort is applied on top of. */
internal fun actualAccountOrder(accounts: List<LiveAccountSummary>): List<String> =
    accounts.sortedWith(compareBy({ it.sortOrder ?: Double.MAX_VALUE }, { it.name })).map { it.id }

/**
 * The order to save for [sort]: sorted within Actual's own sections, on budget, off budget and closed, so Actual's
 * sidebar reads sorted too. Tandem's type groups follow the saved order, so they stay sorted as well.
 */
internal fun sortAccountsForBudget(
    accounts: List<LiveAccountSummary>,
    sort: AccountSort,
): List<LiveAccountSummary> =
    accounts.sortedWith(
        compareBy(::actualSection).then(sort.comparator()),
    )

private fun AccountSort.comparator(): Comparator<LiveAccountSummary> =
    when (this) {
        AccountSort.NAME_ASCENDING -> compareBy { it.name.lowercase() }
        AccountSort.NAME_DESCENDING -> compareByDescending { it.name.lowercase() }
        AccountSort.BALANCE_ASCENDING -> compareBy { it.balanceMinor ?: Long.MAX_VALUE }
        AccountSort.BALANCE_DESCENDING -> compareByDescending { it.balanceMinor ?: Long.MIN_VALUE }
    }

/** The sort the [saved] order is in, so the menu can tick it; null once the accounts were arranged by hand. */
internal fun activeAccountSort(saved: List<LiveAccountSummary>): AccountSort? {
    if (saved.size < 2) return null
    val ids = saved.map { it.id }
    return AccountSort.entries.firstOrNull { sort -> sortAccountsForBudget(saved, sort).map { it.id } == ids }
}
