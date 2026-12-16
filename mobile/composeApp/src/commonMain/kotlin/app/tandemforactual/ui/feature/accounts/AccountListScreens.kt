@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.layout.size
import app.tandemforactual.data.actual.LinkedAccount
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatDateAtEpochMilliseconds
import app.tandemforactual.ui.core.format.keepTogether
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.liveAccountGroup
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_balance_a11y
import app.tandemforactual.ui.generated.resources.accounts_balance_negative_a11y
import app.tandemforactual.ui.generated.resources.accounts_balance_unavailable_a11y
import app.tandemforactual.ui.generated.resources.accounts_closed_label
import app.tandemforactual.ui.generated.resources.accounts_subtitle_off_budget
import app.tandemforactual.ui.generated.resources.bank_not_synced_yet
import app.tandemforactual.ui.generated.resources.bank_off_budget
import app.tandemforactual.ui.generated.resources.sync_last_synced_at

internal data class AccountListItemUi(
    val id: String,
    val name: String,
    val kind: AccountKind,
    val status: String,
    val balance: String,
    val offBudget: Boolean,
    val closed: Boolean = false,
    val balanceMinor: Long? = null,
)

/** One heading of the account list; a null [kind] holds the closed accounts. */
internal data class AccountListGroupUi(
    val kind: AccountKind?,
    val name: String,
    val total: String,
    val accounts: List<AccountListItemUi>,
)

internal data class AccountListUi(
    val groups: List<AccountListGroupUi>,
)

/** Closed, off budget and bank sync status for linked accounts; Actual has no sync time for an account without a bank link. */
internal fun accountListSubtitle(
    account: LiveAccountSummary,
    bankLink: LinkedAccount?,
): UiText? {
    if (account.closed) return uiText(Res.string.accounts_closed_label)
    val syncState =
        bankLink?.let { link ->
            link.lastSyncMillis?.let { uiText(Res.string.sync_last_synced_at, keepTogether(formatDateAtEpochMilliseconds(it))) }
                ?: uiText(Res.string.bank_not_synced_yet)
        }
    return when {
        !account.offBudget -> syncState
        syncState == null -> uiText(Res.string.bank_off_budget)
        else -> uiText(Res.string.accounts_subtitle_off_budget, syncState)
    }
}

internal fun accountBalanceAccessibilityDescription(
    balanceMinor: Long?,
    formattedBalance: String,
): UiText =
    when {
        balanceMinor == null -> uiText(Res.string.accounts_balance_unavailable_a11y)
        balanceMinor < 0L -> uiText(Res.string.accounts_balance_negative_a11y, formattedBalance)
        else -> uiText(Res.string.accounts_balance_a11y, formattedBalance)
    }

/** Groups follow the order of [AccountKind], with closed accounts last. */
internal fun accountGroupOrder(group: AccountKind?): Int = group?.ordinal ?: Int.MAX_VALUE

internal fun sortAccountsForList(accounts: List<LiveAccountSummary>): List<LiveAccountSummary> =
    accounts.sortedWith(
        compareBy(
            { accountGroupOrder(liveAccountGroup(it)) },
            ::actualSection,
            { it.sortOrder ?: Double.MAX_VALUE },
            { it.name.lowercase() },
        ),
    )

/**
 * The list order: type groups, each in the saved order. Once the saved order is a sort, the groups follow it too, so
 * sorting by balance or name visibly reorders the list even when each group holds a single account.
 */
internal fun orderAccountsForList(
    accounts: List<LiveAccountSummary>,
    orderedIds: List<String>,
): List<LiveAccountSummary> {
    val positions = orderedIds.withIndex().associate { it.value to it.index }
    val listed =
        sortAccountsForList(accounts).sortedWith(
            compareBy(
                { accountGroupOrder(liveAccountGroup(it)) },
                ::actualSection,
                { positions[it.id] ?: Int.MAX_VALUE },
                { it.name.lowercase() },
            ),
        )
    val saved = savedAccountOrder(accounts, orderedIds)
    if (activeAccountSort(saved) == null) return listed
    val groupRanks = saved.withIndex().reversed().associate { liveAccountGroup(it.value) to it.index }
    return listed.sortedBy { account -> liveAccountGroup(account)?.let(groupRanks::getValue) ?: Int.MAX_VALUE }
}

/** The accounts in their saved order within Actual's sections, as a sort is saved and checked. */
internal fun savedAccountOrder(
    accounts: List<LiveAccountSummary>,
    orderedIds: List<String>,
): List<LiveAccountSummary> {
    val positions = orderedIds.withIndex().associate { it.value to it.index }
    return accounts.sortedWith(compareBy(::actualSection, { positions[it.id] ?: Int.MAX_VALUE }, { it.name.lowercase() }))
}

internal fun reorderAccountsWithinSlots(
    accountIds: List<String>,
    movableIds: List<String>,
    reorderedMovableIds: List<String>,
): List<String> {
    val movableSet = movableIds.toSet()
    val movablePositions = accountIds.indices.filter { accountIds[it] in movableSet }
    if (movablePositions.size != reorderedMovableIds.size) return accountIds
    val reordered = accountIds.toMutableList()
    movablePositions.zip(reorderedMovableIds).forEach { (position, accountId) -> reordered[position] = accountId }
    return reordered
}
