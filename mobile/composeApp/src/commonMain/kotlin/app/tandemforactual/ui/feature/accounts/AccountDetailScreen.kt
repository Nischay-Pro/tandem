@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.format.approximateInBudgetCurrency
import app.tandemforactual.ui.core.format.hundredthsText
import app.tandemforactual.ui.core.format.maskedAccountMoney
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.navigation.openAccountActivity
import app.tandemforactual.ui.core.navigation.openTransaction
import app.tandemforactual.ui.core.platform.rememberStatementFilePicker
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LocalRouteScrollState
import app.tandemforactual.ui.core.state.MerchantIconMatcherPack
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.rememberAcrossPanes
import app.tandemforactual.ui.core.state.startsDateGroup
import app.tandemforactual.ui.core.ui.ScheduledOccurrencesCard
import app.tandemforactual.ui.core.ui.TransactionRow
import app.tandemforactual.ui.core.ui.rememberRegisterOccurrences
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.LoadState
import app.tandemforactual.ui.design.feedback.LoadingContent
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.templates.Heading
import app.tandemforactual.ui.design.templates.NumberKeypadPage
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.SettingRow
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_close_account
import app.tandemforactual.ui.generated.resources.accounts_details
import app.tandemforactual.ui.generated.resources.accounts_not_on_device
import app.tandemforactual.ui.generated.resources.accounts_see_all
import app.tandemforactual.ui.generated.resources.module_recent_activity
import app.tandemforactual.ui.generated.resources.route_account_options
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_reopen_account
import app.tandemforactual.ui.generated.resources.sync_value_unavailable
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.SlidersHorizontal
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AccountDetailScreen(
    state: AppState,
    navigation: AppNavigation,
    liveAccounts: List<LiveAccountSummary>,
    mobileSession: TandemMobileSession,
    merchantIconMatcher: MerchantIconMatcherPack?,
    isForegroundRoute: Boolean,
    month: LiveBudgetMonthSummary?,
) {
    val scope = rememberCoroutineScope()
    val isLiveBudget = state.selectedBudgetId.isNotBlank()
    if (!isLiveBudget) {
        AccountDetailChooseBudget(navigation)
        return
    }
    val liveAccount = liveAccounts.firstOrNull { it.id == state.selectedAccountId }
    val accountName = liveAccount?.name
    val routeScrollState = LocalRouteScrollState.current
    val scrollRestore = rememberAccountDetailScrollRestore(state)
    val activity = rememberAccountActivityState(state, mobileSession, liveAccount)
    val reconcile = rememberAccountReconcileState(state, liveAccount)
    val balanceUpdate = state.paneMemory.rememberAcrossPanes("balance-open", liveAccount?.id) { mutableStateOf(false) }
    val statementImport = rememberStatementImportState(state, liveAccount)
    val pickStatementFile = rememberStatementFilePicker { file -> statementImport.onFilePicked(file, state, liveAccount) }
    StatementImportEffects(statementImport, state, mobileSession, liveAccount, pickStatementFile)
    AccountActivityEffects(activity, state, mobileSession, liveAccount, merchantIconMatcher)
    AccountDetailScrollRestoreEffect(scrollRestore, isForegroundRoute, accountName, activity.activity.size, routeScrollState)
    val review = rememberToApprove(state, mobileSession, liveAccount?.id)
    val shownAccountActivity = activity.activity.filter { it.recordId !in review.waiting }
    val reconciliationCandidates =
        activity.reconcilable.filter { it.recordId !in review.waiting && it.reconciled != true && it.recordId != null }
    NumberKeypadPage(state.budgetDisplaySettings.numberSeparators()) {
        PageColumn {
            if (liveAccount == null) {
                Heading(stringResource(Res.string.accounts_details), stringResource(Res.string.accounts_not_on_device))
            } else {
                AccountDetailSummary(state, mobileSession, navigation, liveAccount)
                val entry = accountEntryActions(state, mobileSession, navigation, liveAccount, pickStatementFile)
                AccountQuickActions(
                    accountOpen = !liveAccount.closed,
                    addEnabled = entry.addEnabled,
                    reconcileEnabled = canReconcile(state, liveAccount, activity),
                    importEnabled = entry.importEnabled,
                    onAdd = entry.addTransaction,
                    onReconcile = { reconcile.open(mobileSession, activity.clearedBalanceMinor?.hundredthsText().orEmpty()) },
                    onImport = entry.importStatement,
                    onUpdateBalance = { balanceUpdate.value = true },
                )
                if (!statementImport.showDialog) budgetActionFeedbackMessage(mobileSession)
                if (!liveAccount.closed) SignCheckNotice(state, mobileSession, liveAccount)
                ScheduledOccurrencesCard(state, mobileSession, navigation, rememberRegisterOccurrences(mobileSession, liveAccount.id))
                ImportApprovalCard(review, activity.activity.filter { it.recordId in review.waiting }, state, navigation, mobileSession)
                val activityLoadState = accountActivityLoadState(activity.loaded, shownAccountActivity)
                AccountRecentActivity(activityLoadState, state, navigation, liveAccount, entry) {
                    scrollRestore.pending = routeScrollState?.value ?: -1
                }
                AccountDetailFooter(state, mobileSession, navigation, liveAccount, liveAccounts, month)
            }
        }
    }
    if (liveAccount != null) {
        if (reconcile.showDialog) {
            AccountReconcileFlow(reconcile, activity, state, mobileSession, liveAccount, reconciliationCandidates, scope)
        }
        StatementImportFlow(statementImport, state, mobileSession, liveAccount, scope)
        AccountBalanceUpdate(balanceUpdate, state, mobileSession, liveAccount)
    }
}

@Composable
private fun AccountDetailSummary(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    liveAccount: LiveAccountSummary,
) {
    val description = stringResource(accountStatusLabel(liveAccount.closed, liveAccount.offBudget))
    val accountCurrency = mobileSession.planning.accountCurrencies[liveAccount.id]
    val shownMinor = liveAccount.balanceMinor?.let { owedAsPositive(liveAccount.kind, it) }
    val balance = shownMinor?.let { state.maskedAccountMoney(it, accountCurrency) } ?: stringResource(Res.string.sync_value_unavailable)
    val converted = mobileSession.approximateInBudgetCurrency(state, liveAccount.id, shownMinor)
    AccountDetailHeader(liveAccount.name, description, balance, converted, liveAccount, !state.readOnlyMode) {
        navigation.open(AppRoute.ACCOUNT_OPTIONS)
    }
}

private fun canReconcile(
    state: AppState,
    liveAccount: LiveAccountSummary,
    activity: AccountActivityState,
): Boolean =
    !liveAccount.closed &&
        activity.clearedBalanceMinor != null &&
        activity.loaded &&
        !state.readOnlyMode

/** A card's payment readiness and statements, a loan's payoff, holdings, the account's note and the way to its options. */
@Composable
private fun AccountDetailFooter(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    liveAccount: LiveAccountSummary,
    liveAccounts: List<LiveAccountSummary>,
    month: LiveBudgetMonthSummary?,
) {
    CardReadinessCard(state, mobileSession, liveAccount, liveAccounts, month)
    CardStatementsCard(state, mobileSession, navigation, liveAccount)
    LoanCard(state, mobileSession, liveAccount)
    AccountNoteSection(state, mobileSession, liveAccount)
    DepositCard(state, mobileSession, liveAccount)
    HoldingsCard(state, mobileSession, navigation, liveAccount)
    AccountOptionsRow(liveAccount.closed) { navigation.open(AppRoute.ACCOUNT_OPTIONS) }
}

/** The way to an account's options, naming the one thing they offer for an open or a closed account. */
@Composable
internal fun AccountOptionsRow(
    closed: Boolean,
    onClick: () -> Unit,
) {
    SettingRow(
        stringResource(Res.string.route_account_options),
        stringResource(if (closed) Res.string.sync_mutation_summary_reopen_account else Res.string.accounts_close_account),
        icon = Lucide.SlidersHorizontal,
        onClick = onClick,
    )
}

/** Adding a transaction and importing a statement, offered both as quick actions and on an empty account. */
private class AccountEntryActions(
    val addEnabled: Boolean,
    val importEnabled: Boolean,
    val addTransaction: () -> Unit,
    val importStatement: () -> Unit,
)

private fun accountEntryActions(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    liveAccount: LiveAccountSummary,
    pickStatementFile: () -> Unit,
) = AccountEntryActions(
    addEnabled = !liveAccount.closed && !state.readOnlyMode,
    importEnabled = !liveAccount.closed && !state.readOnlyMode && !mobileSession.isPerformingBudgetAction,
    addTransaction = { navigation.newTransaction(liveAccount.id) },
    importStatement = {
        mobileSession.feedback.clearBudgetActionMessage()
        pickStatementFile()
    },
)

/** The account's six most recent transactions, skeleton rows until they load, or an empty state. */
@Composable
private fun AccountRecentActivity(
    loadState: LoadState<List<TransactionItem>>,
    state: AppState,
    navigation: AppNavigation,
    liveAccount: LiveAccountSummary,
    entry: AccountEntryActions,
    onOpenTransaction: () -> Unit,
) {
    LoadingContent(
        loadState,
        Modifier.fillMaxWidth(),
        loading = { SurfaceCard { SkeletonRows(count = 3) } },
        empty = {
            AccountActivityEmptyState(
                entry.addTransaction.takeIf { entry.addEnabled },
                entry.importStatement.takeIf { entry.importEnabled },
            )
        },
    ) { shownAccountActivity ->
        SectionCard(
            stringResource(Res.string.module_recent_activity),
            action = stringResource(Res.string.accounts_see_all),
            onClick = { openAccountActivity(state, navigation, liveAccount.id, liveAccount.name) },
        ) {
            val shown = shownAccountActivity.take(ACTIVITY_PREVIEW_ROWS)
            shown.forEachIndexed { index, item ->
                if (index > 0) DividerLine()
                TransactionRow(item, state.privacyModeEnabled, showDateHeader = shown.startsDateGroup(index)) {
                    onOpenTransaction()
                    openTransaction(state, navigation, item, isLive = true)
                }
            }
        }
    }
}

private const val ACTIVITY_PREVIEW_ROWS = 6
