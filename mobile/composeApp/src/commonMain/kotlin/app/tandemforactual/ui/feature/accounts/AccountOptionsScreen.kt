@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.formatAccountMoney
import app.tandemforactual.ui.core.navigation.openAccountActivity
import app.tandemforactual.ui.core.navigation.openRulesUsing
import app.tandemforactual.ui.core.session.TandemMobileSession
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
import app.tandemforactual.ui.generated.resources.sync_value_unavailable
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
        EmptyStateCard(
            stringResource(Res.string.accounts_choose_a_budget),
            stringResource(Res.string.accounts_open_budget_to_manage),
            actionLabel = stringResource(Res.string.accounts_choose_budget),
            onAction = { navigation.open(AppRoute.BUDGET_CHOOSER) },
        )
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
            EmptyStateCard(stringResource(Res.string.accounts_unavailable), stringResource(Res.string.accounts_not_on_device))
        } else {
            AccountOptionsHeader(liveAccount.name, liveAccount, state, mobileSession) {
                renameValue = liveAccount.name
                mobileSession.feedback.clearBudgetActionMessage()
                renameDialog = true
            }
            val currency = mobileSession.planning.accountCurrencies[liveAccount.id]
            AccountOptionsDetails(
                liveAccount,
                liveAccount.balanceMinor?.let { state.formatAccountMoney(it, currency) }
                    ?: stringResource(Res.string.sync_value_unavailable),
                currency ?: state.budgetCurrencyCode,
                onKindChange = { scope.launch { mobileSession.planning.saveAccountKind(state.selectedBudgetId, liveAccount.id, it) } },
                onNetworkChange = { scope.launch { mobileSession.planning.saveCardNetwork(state.selectedBudgetId, liveAccount.id, it) } },
            ) { navigation.open(AppRoute.EXCHANGE_RATES) }
            if (liveAccount.kind.owesMoney) AccountDebtTermsRow(liveAccount, state, mobileSession, month)
            ImportReviewToggle(state, mobileSession, liveAccount.id)
            SurfaceCard { WhereUsedRow { showUsage = true } }
            AccountOpenCloseActions(liveAccount, state, mobileSession, navigation, scope) {
                transferAccountId = ""
                transferCategoryId = ""
                mobileSession.feedback.clearBudgetActionMessage()
                confirmClose = true
            }
        }
    }
    RenameAccountSheet(
        visible = renameDialog && liveAccount != null,
        account = liveAccount,
        value = renameValue,
        onValueChange = { renameValue = it },
        onClose = { renameDialog = false },
        state = state,
        mobileSession = mobileSession,
    )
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
                state.formatAccountMoney(it, currency)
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
