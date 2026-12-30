@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.maskedAccountMoney
import app.tandemforactual.ui.core.navigation.openAccountActivity
import app.tandemforactual.ui.core.navigation.openRulesUsing
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.usage.UsageLinks
import app.tandemforactual.ui.core.usage.UsageSubject
import app.tandemforactual.ui.core.usage.UsageTarget
import app.tandemforactual.ui.core.usage.WhereUsedRow
import app.tandemforactual.ui.core.usage.WhereUsedSheet
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_choose_a_budget
import app.tandemforactual.ui.generated.resources.accounts_choose_budget
import app.tandemforactual.ui.generated.resources.accounts_not_on_device
import app.tandemforactual.ui.generated.resources.accounts_open_budget_to_manage
import app.tandemforactual.ui.generated.resources.accounts_unavailable
import app.tandemforactual.ui.generated.resources.common_back
import app.tandemforactual.ui.generated.resources.sync_value_unavailable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AccountOptionsScreen(
    state: AppState,
    liveAccounts: List<LiveAccountSummary>,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    month: LiveBudgetMonthSummary?,
) {
    val scope = rememberCoroutineScope()
    val isLiveBudget = state.selectedBudgetId.isNotBlank()
    if (!isLiveBudget) {
        AccountOptionsChooseBudget(navigation)
        return
    }
    val liveAccount = liveAccounts.firstOrNull { it.id == state.selectedAccountId }
    var confirmClose by rememberSaveable(state.selectedAccountId) { mutableStateOf(false) }
    var renameDialog by rememberSaveable(state.selectedAccountId) { mutableStateOf(false) }
    var renameValue by rememberSaveable(state.selectedAccountId) { mutableStateOf(liveAccount?.name.orEmpty()) }
    var transferAccountId by rememberSaveable(state.selectedAccountId) { mutableStateOf("") }
    var transferCategoryId by rememberSaveable(state.selectedAccountId) { mutableStateOf("") }
    var showUsage by rememberSaveable(state.selectedAccountId) { mutableStateOf(false) }
    PageColumn {
        if (liveAccount == null) {
            EmptyStateCard(
                stringResource(Res.string.accounts_unavailable),
                stringResource(Res.string.accounts_not_on_device),
                actionLabel = stringResource(Res.string.common_back),
                onAction = navigation.backToList,
            )
        } else {
            AccountOptionsHeader(liveAccount.name, liveAccount, state, mobileSession) {
                renameValue = liveAccount.name
                mobileSession.feedback.clearBudgetActionMessage()
                renameDialog = true
            }
            AccountOptionsSettings(liveAccount, state, mobileSession, navigation, month, scope)
            SurfaceCard { WhereUsedRow { showUsage = true } }
            AccountOpenCloseActions(liveAccount, state, mobileSession, navigation, scope) {
                transferAccountId = ""
                transferCategoryId = ""
                mobileSession.feedback.clearBudgetActionMessage()
                confirmClose = true
            }
        }
    }
    val renaming = renameDialog && liveAccount != null
    RenameAccountSheet(renaming, liveAccount, renameValue, { renameValue = it }, { renameDialog = false }, state, mobileSession)
    if (liveAccount != null) AccountUsageSheet(showUsage, liveAccount, state, mobileSession, navigation) { showUsage = false }
    if (confirmClose && liveAccount != null) {
        CloseAccountDialog(
            liveAccount = liveAccount,
            liveAccounts = liveAccounts,
            transferAccountId = transferAccountId,
            onTransferAccountIdChange = { transferAccountId = it },
            transferCategoryId = transferCategoryId,
            onTransferCategoryIdChange = { transferCategoryId = it },
            onClose = { confirmClose = false },
            state = state,
            mobileSession = mobileSession,
            navigation = navigation,
            scope = scope,
        )
    }
}

@Composable
private fun AccountOptionsChooseBudget(navigation: AppNavigation) {
    PageColumn {
        EmptyStateCard(
            stringResource(Res.string.accounts_choose_a_budget),
            stringResource(Res.string.accounts_open_budget_to_manage),
            actionLabel = stringResource(Res.string.accounts_choose_budget),
            onAction = { navigation.open(AppRoute.SWITCH_BUDGET) },
        )
    }
}

@Composable
private fun AccountOptionsSettings(
    liveAccount: LiveAccountSummary,
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    month: LiveBudgetMonthSummary?,
    scope: CoroutineScope,
) {
    val currency = mobileSession.planning.accountCurrencies[liveAccount.id]
    AccountOptionsDetails(
        liveAccount,
        liveAccount.balanceMinor?.let { state.maskedAccountMoney(it, currency) }
            ?: stringResource(Res.string.sync_value_unavailable),
        currency ?: state.budgetCurrencyCode,
        onKindChange = {
            scope.launch {
                mobileSession.finishing(state.selectedBudgetId, failed = {
                    false
                }) { budget -> mobileSession.planning.saveAccountKind(budget, liveAccount.id, it) }
            }
        },
        onNetworkChange = {
            scope.launch {
                mobileSession.finishing(state.selectedBudgetId, failed = {
                    false
                }) { budget -> mobileSession.planning.saveCardNetwork(budget, liveAccount.id, it) }
            }
        },
        editable = !state.readOnlyMode,
    ) { navigation.open(AppRoute.EXCHANGE_RATES) }
    if (liveAccount.kind.owesMoney) AccountDebtTermsRow(liveAccount, state, mobileSession, month)
    AccountForeignFeeSection(liveAccount, currency, month, state, mobileSession)
}

@Composable
private fun AccountUsageSheet(
    visible: Boolean,
    account: LiveAccountSummary,
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    onDismiss: () -> Unit,
) {
    val currency = mobileSession.planning.accountCurrencies[account.id]
    WhereUsedSheet(
        visible = visible,
        mobileSession = mobileSession,
        target =
            UsageTarget(state.selectedBudgetId, UsageSubject.ACCOUNT, account.id, account.name) {
                state.maskedAccountMoney(it, currency)
            },
        links =
            UsageLinks(
                transactions = {
                    onDismiss()
                    openAccountActivity(state, navigation, account.id, account.name)
                },
                rules = {
                    onDismiss()
                    openRulesUsing(state, navigation, listOf(account.id), account.name)
                },
            ),
        onDismiss = onDismiss,
    )
}
