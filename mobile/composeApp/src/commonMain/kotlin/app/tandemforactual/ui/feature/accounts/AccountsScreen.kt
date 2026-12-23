@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.data.actual.LinkedAccount
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.formatAccountMoney
import app.tandemforactual.ui.core.format.formatCounted
import app.tandemforactual.ui.core.format.groupNameResource
import app.tandemforactual.ui.core.format.missingRateCurrencies
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.SignCheckState
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.session.hasLoadedBudget
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.MerchantIconMatcherPack
import app.tandemforactual.ui.core.state.liveAccountGroup
import app.tandemforactual.ui.core.state.maskAmount
import app.tandemforactual.ui.core.state.rememberBuiltCounting
import app.tandemforactual.ui.core.ui.SignCheckFlagsEffect
import app.tandemforactual.ui.core.ui.SignCheckResultMessage
import app.tandemforactual.ui.core.ui.bankLinkBadge
import app.tandemforactual.ui.core.ui.signCheckBadge
import app.tandemforactual.ui.core.ui.signCheckState
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.templates.PageLazyColumn
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_closed_label
import app.tandemforactual.ui.generated.resources.accounts_net_worth_approximate
import app.tandemforactual.ui.generated.resources.accounts_net_worth_missing_rates
import app.tandemforactual.ui.generated.resources.module_net_worth
import app.tandemforactual.ui.generated.resources.sync_value_unavailable
import com.composables.icons.lucide.Coins
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.CoroutineScope
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AccountsScreen(
    state: AppState,
    navigation: AppNavigation,
    liveAccounts: List<LiveAccountSummary>,
    merchantIconMatcher: MerchantIconMatcherPack?,
    mobileSession: TandemMobileSession,
    detailInPane: Boolean = false,
    closedOnly: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val addAccountSheet = rememberAddAccountSheetState()
    var accountSearchQuery by rememberSaveable(state.selectedBudgetId) { mutableStateOf("") }
    val accountSearchIsVisible = state.accountsSearchExpanded && !closedOnly
    LaunchedEffect(state.accountsSearchExpanded) {
        if (!state.accountsSearchExpanded) accountSearchQuery = ""
    }
    var selectedAccountFilter by rememberSaveable(state.selectedBudgetId) { mutableStateOf("All") }
    AccountsScreenEffects(state, navigation, mobileSession, addAccountSheet)
    val isRefreshing = mobileSession.isSyncing || mobileSession.isPerformingBudgetAction
    val reorder = rememberAccountReorder(state, mobileSession, liveAccounts)
    val accountOrderIds = reorder.drag.displayOrder ?: reorder.drag.currentOrder(reorder.queuedOrder)
    val orderedLiveAccounts = remember(liveAccounts, accountOrderIds) { orderAccountsForList(liveAccounts, accountOrderIds) }
    val savedOrder = remember(liveAccounts, accountOrderIds) { savedAccountOrder(liveAccounts, accountOrderIds) }
    AccountSortEffect(state, reorder, savedOrder)
    val runBankSync = bankSyncAction(state, mobileSession, scope, isRefreshing)
    val isLiveBudget = state.selectedBudgetId.isNotBlank()
    val model = rememberAccountListModel(state, mobileSession, isLiveBudget, orderedLiveAccounts)
    val closedAccountCount = model.groups.filter { it.kind == null }.sumOf { it.accounts.size }
    val visibleGroups = visibleAccountGroups(state, mobileSession, model, closedOnly, selectedAccountFilter, accountSearchQuery)
    val hasFilter = accountFilterIsActive(accountSearchQuery, selectedAccountFilter)
    val showFilterEmptyState = shouldShowAccountFilterEmptyState(visibleGroups.size, closedAccountCount, hasFilter)
    SignCheckFlagsEffect(state, mobileSession, liveAccounts)
    val signChecks = signCheckState(mobileSession)

    PageLazyColumn(
        verticalSpacing = TandemSpacing.small,
        isRefreshing = isRefreshing,
        onRefresh = runBankSync.takeIf { canPullToSync(state, mobileSession) },
    ) {
        mobileSession.budgetActionMessage?.let {
            item(key = "account-action-message") { budgetActionFeedbackMessage(mobileSession) }
        }
        if (!closedOnly) signCheckResultItem(state, mobileSession, signChecks, navigation, detailInPane)
        if (!closedOnly) pendingStatementItem(state)
        accountSearchFieldItem(accountSearchIsVisible, accountSearchQuery) { accountSearchQuery = it }
        if (!closedOnly) {
            netWorthItem(state, navigation, mobileSession, orderedLiveAccounts)
            item(key = "account-type-filters") {
                AccountTypeFilters(selectedAccountFilter) { selectedAccountFilter = it }
            }
        }
        if (closedOnly && visibleGroups.isEmpty()) {
            closedAccountsEmptyItem()
        } else if (model.groups.isEmpty()) {
            noAccountsItem(state, mobileSession, navigation, scope, addAccountSheet)
        } else if (showFilterEmptyState) {
            accountsFilterEmptyItem()
        } else {
            accountGroupItems(visibleGroups, closedOnly, reorder, state, navigation, mobileSession, merchantIconMatcher, detailInPane)
        }
        if (!closedOnly) {
            val closedToShow = closedAccountsToShow(state, closedAccountCount, accountSearchQuery)
            accountsFooterItems(state, navigation, closedToShow, isRefreshing, model.groups.isNotEmpty()) {
                addAccountSheet.open(mobileSession)
            }
        }
    }
    AddAccountSheet(addAccountSheet, state, mobileSession)
}

/** The closed accounts link's count, left out while searching or while picking an account to import into. */
private fun closedAccountsToShow(
    state: AppState,
    closedAccountCount: Int,
    query: String,
): Int? = closedAccountCount.takeIf { query.isBlank() && !state.choosingStatementAccount }

private fun LazyListScope.noAccountsItem(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    scope: CoroutineScope,
    addAccountSheet: AddAccountSheetState,
) {
    accountsEmptyItem(
        state.selectedBudgetId.isNotBlank(),
        accountsAreKnown(
            mobileSession.hasLoadedBudget(state.selectedBudgetId),
            mobileSession.isSyncing,
            mobileSession.localSyncState != null,
        ),
        navigation,
        onSyncNow = { syncBudget(state, mobileSession, scope) },
        onAddAccount = { addAccountSheet.open(mobileSession) }.takeIf { !state.readOnlyMode },
    )
}

private fun LazyListScope.accountsFooterItems(
    state: AppState,
    navigation: AppNavigation,
    closedAccountsToShow: Int?,
    isRefreshing: Boolean,
    showAddAccount: Boolean,
    onAddAccount: () -> Unit,
) {
    if (closedAccountsToShow != null && closedAccountsToShow > 0) closedAccountsEntryItem(closedAccountsToShow, navigation)
    if (state.selectedBudgetId.isNotBlank()) {
        accountBottomActionsItem(isRefreshing, state.readOnlyMode, navigation, showAddAccount, onAddAccount)
    }
}

private fun LazyListScope.signCheckResultItem(
    state: AppState,
    mobileSession: TandemMobileSession,
    signChecks: SignCheckState,
    navigation: AppNavigation,
    detailInPane: Boolean,
) {
    if (signChecks.reported(state.selectedBudgetId).isEmpty()) return
    item(key = "sign-check-result") {
        SignCheckResultMessage(state, mobileSession) { accountId ->
            state.statementAccountTapped(accountId)
            state.selectedAccountId = accountId
            if (!detailInPane) navigation.open(AppRoute.ACCOUNT_DETAIL)
        }
    }
}

private fun LazyListScope.accountSearchFieldItem(
    visible: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
) {
    if (!visible) return
    item(key = "account-search-field") {
        AccountSearchField(
            value = query,
            onValueChange = onQueryChange,
            onClear = { onQueryChange("") },
        )
    }
}

@Composable
private fun rememberAccountListModel(
    state: AppState,
    mobileSession: TandemMobileSession,
    isLiveBudget: Boolean,
    orderedLiveAccounts: List<LiveAccountSummary>,
): AccountListUi {
    val unavailable = stringResource(Res.string.sync_value_unavailable)
    val bankLinks = mobileSession.banking.linkedAccountsForBudget(state.selectedBudgetId).associateBy(LinkedAccount::id)
    val subtitles = orderedLiveAccounts.associate { it.id to accountListSubtitle(it, bankLinks[it.id])?.resolve().orEmpty() }
    val groupNames = AccountKind.entries.associateWith { stringResource(it.groupNameResource) }
    val closedGroupName = stringResource(Res.string.accounts_closed_label)
    return remember(
        isLiveBudget,
        orderedLiveAccounts,
        state.budgetDisplaySettings,
        subtitles,
        groupNames,
        closedGroupName,
        mobileSession.planning.accountCurrencies,
        mobileSession.planning.exchangeRates,
        unavailable,
    ) {
        if (isLiveBudget) {
            val groupedAccounts =
                orderedLiveAccounts
                    .groupBy(::liveAccountGroup)
                    .entries
                    .map { (kind, accounts) ->
                        AccountListGroupUi(
                            kind,
                            kind?.let(groupNames::getValue) ?: closedGroupName,
                            "",
                            accounts.map { account ->
                                AccountListItemUi(
                                    account.id,
                                    account.name,
                                    account.kind,
                                    subtitles.getValue(account.id),
                                    account.balanceMinor?.let {
                                        state.formatAccountMoney(
                                            it,
                                            mobileSession.planning.accountCurrencies[account.id],
                                        )
                                    }
                                        ?: unavailable,
                                    account.offBudget,
                                    account.closed,
                                    account.balanceMinor,
                                )
                            },
                        )
                    }
            AccountListUi(
                groupedAccounts,
            )
        } else {
            AccountListUi(
                groups = emptyList(),
            )
        }
    }
}

/** The groups left after the filter and search, each with its total as the counting module adds it up. */
@Composable
private fun visibleAccountGroups(
    state: AppState,
    mobileSession: TandemMobileSession,
    model: AccountListUi,
    closedOnly: Boolean,
    selectedAccountFilter: String,
    accountSearchQuery: String,
): List<AccountListGroupUi> {
    val counting = rememberBuiltCounting(state, mobileSession)
    return model.groups.filter { (it.kind == null) == closedOnly }.mapNotNull { group ->
        val accounts =
            group.accounts.filter { account ->
                accountMatchesFilter(account, group.name, selectedAccountFilter, accountSearchQuery)
            }
        if (accounts.isEmpty()) {
            null
        } else {
            group.copy(
                total =
                    counting
                        ?.let {
                            state.formatCounted(
                                it.groupTotal(
                                    accounts.associate { account ->
                                        account.id to
                                            (account.balanceMinor ?: 0L)
                                    },
                                ),
                            )
                        }.orEmpty(),
                accounts = accounts,
            )
        }
    }
}

/** Net worth across currencies, as the counting module counts it, shown when any open account is in a foreign currency. */
private fun LazyListScope.netWorthItem(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    orderedLiveAccounts: List<LiveAccountSummary>,
) {
    val hasForeignAccounts =
        orderedLiveAccounts.any {
            !it.closed &&
                mobileSession.planning.accountCurrencies[it.id]?.let { code -> code != state.budgetCurrencyCode } == true
        }
    if (!hasForeignAccounts) return
    item(key = "account-net-worth") {
        val total = rememberBuiltCounting(state, mobileSession)?.todayBalances?.netWorth
        if (total == null) {
            SurfaceCard { SkeletonRows(count = 1) }
            return@item
        }
        val missing = total.missingRateCurrencies
        SurfaceCard {
            ListRow(
                stringResource(Res.string.module_net_worth),
                if (missing.isEmpty()) {
                    stringResource(Res.string.accounts_net_worth_approximate, state.budgetCurrencyCode)
                } else {
                    stringResource(Res.string.accounts_net_worth_missing_rates, missing.joinToString())
                },
                state.maskAmount(state.formatCounted(total)),
                leading = RowLeading.Icon(Lucide.Coins),
                onClick = { navigation.open(AppRoute.EXCHANGE_RATES) },
            )
        }
    }
}

/** Group headers and account cards for each visible account group. */
private fun LazyListScope.accountGroupItems(
    visibleGroups: List<AccountListGroupUi>,
    closedOnly: Boolean,
    reorder: AccountReorder,
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    merchantIconMatcher: MerchantIconMatcherPack?,
    detailInPane: Boolean,
) {
    visibleGroups.forEach { group ->
        if (!closedOnly) {
            item(key = "account-group:${group.name}") { AccountGroupHeader(group, state) }
        }
        val movableAccountIds = group.accounts.map(AccountListItemUi::id)
        group.accounts.forEach { account ->
            item(key = "account:${account.id}") {
                val link = mobileSession.banking.linkedAccountsForBudget(state.selectedBudgetId).firstOrNull { it.id == account.id }
                AccountListCard(
                    account = account,
                    movableAccountIds = movableAccountIds,
                    reorder = reorder,
                    bankBadge =
                        signCheckBadge(mobileSession, state.selectedBudgetId, account.id)
                            ?.takeIf { link?.failure == null }
                            ?: bankLinkBadge(link, mobileSession.nowEpochMillis()),
                    bankId = link?.bankId,
                    state = state,
                    navigation = navigation,
                    merchantIconMatcher = merchantIconMatcher,
                    detailInPane = detailInPane,
                )
            }
        }
    }
}
