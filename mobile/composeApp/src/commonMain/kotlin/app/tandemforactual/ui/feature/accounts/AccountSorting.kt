package app.tandemforactual.ui.feature.accounts

import app.tandemforactual.ui.core.state.AccountSort
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.liveAccountGroup

/** Applies [sort] within each account group, keeping the groups and, for ties, the current order. */
internal fun sortAccountsWithinGroups(
    accounts: List<LiveAccountSummary>,
    sort: AccountSort,
): List<LiveAccountSummary> =
    accounts.sortedWith(
        compareBy<LiveAccountSummary>(
            { accountGroupOrder(liveAccountGroup(it)) },
            ::actualSection,
        ).then(sort.comparator()),
    )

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

/** The sort [accounts] are already in, so the menu can tick it; null once they were arranged by hand. */
internal fun activeAccountSort(accounts: List<LiveAccountSummary>): AccountSort? {
    if (accounts.size < 2) return null
    val ids = accounts.map { it.id }
    return AccountSort.entries.firstOrNull { sort -> sortAccountsWithinGroups(accounts, sort).map { it.id } == ids }
}
