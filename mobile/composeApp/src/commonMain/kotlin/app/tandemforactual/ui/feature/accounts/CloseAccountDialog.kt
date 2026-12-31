@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import app.tandemforactual.data.store.readAccountClosingBalance
import app.tandemforactual.ui.core.HIDDEN_FIELD
import app.tandemforactual.ui.core.format.maskedAccountMoney
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.closeBudgetAccount
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.ui.AccountActionDropdown
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.usage.UsageState
import app.tandemforactual.ui.core.usage.UsageSubject
import app.tandemforactual.ui.core.usage.UsageSummary
import app.tandemforactual.ui.core.usage.isChecking
import app.tandemforactual.ui.core.usage.rememberRecordUsage
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_cancel
import app.tandemforactual.ui.generated.resources.accounts_choose_account
import app.tandemforactual.ui.generated.resources.accounts_close_account
import app.tandemforactual.ui.generated.resources.accounts_close_category_info
import app.tandemforactual.ui.generated.resources.accounts_close_category_required
import app.tandemforactual.ui.generated.resources.accounts_close_future_dated
import app.tandemforactual.ui.generated.resources.accounts_close_message
import app.tandemforactual.ui.generated.resources.accounts_close_message_delete
import app.tandemforactual.ui.generated.resources.accounts_close_message_keep
import app.tandemforactual.ui.generated.resources.accounts_close_title
import app.tandemforactual.ui.generated.resources.accounts_close_transfer_info
import app.tandemforactual.ui.generated.resources.accounts_close_transfer_to
import app.tandemforactual.ui.generated.resources.accounts_closing
import app.tandemforactual.ui.generated.resources.route_choose_category
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Confirmation dialog for closing an account, with a transfer destination when it still holds a balance. */
@Composable
internal fun CloseAccountDialog(
    liveAccount: LiveAccountSummary,
    liveAccounts: List<LiveAccountSummary>,
    transferAccountId: String,
    onTransferAccountIdChange: (String) -> Unit,
    transferCategoryId: String,
    onTransferCategoryIdChange: (String) -> Unit,
    onClose: () -> Unit,
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    scope: CoroutineScope,
) {
    val balances = rememberClosingBalances(state.selectedBudgetId, liveAccount.id, mobileSession)
    val usage = rememberRecordUsage(mobileSession, state.selectedBudgetId, UsageSubject.ACCOUNT, liveAccount.id)
    val currency = mobileSession.planning.accountCurrencies[liveAccount.id]
    val nonZeroBalance = holdsBalance(balances, liveAccount)
    val futureMinor = futureDatedMinor(balances)
    val transferAccounts =
        remember(liveAccounts, liveAccount.id) {
            liveAccounts.filter { it.id != liveAccount.id && !it.closed }
        }
    val transferCategories = rememberTransferCategories(mobileSession)
    val needsCategory = nonZeroBalance && closingNeedsCategory(liveAccount, transferAccounts.firstOrNull { it.id == transferAccountId })
    val categoryMissing = needsCategory && transferCategories.none { it.id == transferCategoryId }
    val bankLinked = mobileSession.banking.linkedAccountsForBudget(state.selectedBudgetId).any { it.id == liveAccount.id }
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.accounts_close_title, maskedName(liveAccount.name)),
        message = stringResource(closeAccountMessage((usage as? UsageState.Ready)?.usage?.transactions, bankLinked)),
        confirmLabel =
            stringResource(if (mobileSession.isPerformingBudgetAction) Res.string.accounts_closing else Res.string.accounts_close_account),
        dismissLabel = stringResource(Res.string.accounts_cancel),
        enabled =
            !mobileSession.isPerformingBudgetAction &&
                !usage.isChecking &&
                (!nonZeroBalance || transferAccountId.isNotBlank()) &&
                !categoryMissing,
        dismissEnabled = !mobileSession.isPerformingBudgetAction,
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                UsageSummary(usage, UsageSubject.ACCOUNT) { state.maskedAccountMoney(it, currency) }
                if (nonZeroBalance) {
                    CloseAccountTransferFields(
                        futureMinor.takeIf { it != 0L }?.let {
                            state.maskedAccountMoney(it, currency)
                        },
                        transferAccounts,
                        transferAccountId,
                        onTransferAccountIdChange,
                    )
                }
                if (needsCategory) {
                    CloseAccountCategoryField(transferCategories, transferCategoryId, onTransferCategoryIdChange)
                }
                budgetActionFeedbackMessage(mobileSession)
            }
        },
        onDismissRequest = { if (!mobileSession.isPerformingBudgetAction) onClose() },
        onConfirm = {
            scope.launch {
                if (closeAccount(state, mobileSession, liveAccount, transferAccountId, transferCategoryId.takeIf { needsCategory })) {
                    onClose()
                    navigation.selectTab(AppRoute.ACCOUNTS)
                }
            }
        },
    )
}

@Composable
internal fun rememberTransferCategories(mobileSession: TandemMobileSession): List<SelectorItem> =
    remember(mobileSession.categoryRecords) {
        mobileSession.categoryRecords
            .filterNot { it.recordBody()?.booleanValue(HIDDEN_FIELD) == true }
            .mapNotNull { record -> record.recordName()?.let { SelectorItem(record.recordId, it) } }
            .distinctBy(SelectorItem::id)
    }

private suspend fun closeAccount(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccount: LiveAccountSummary,
    transferAccountId: String,
    transferCategoryId: String?,
): Boolean {
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    return mobileSession.finishing(state.selectedBudgetId) { budget ->
        mobileSession.budgetEdits.closeBudgetAccount(
            budget,
            liveAccount.id,
            transferAccountId.takeIf(String::isNotBlank),
            transferCategoryId,
            password,
        )
    }
}

/** Today's balance and the whole balance across every date, read from this device when the dialog opens. */
@Composable
private fun rememberClosingBalances(
    budgetId: String,
    accountId: String,
    mobileSession: TandemMobileSession,
): Pair<Long, Long>? {
    val balances by produceState<Pair<Long, Long>?>(null, budgetId, accountId) {
        value =
            mobileSession.repository?.let { repository ->
                repository.readAccountClosingBalance(budgetId, accountId, platformTodayIsoDate()) to
                    repository.readAccountClosingBalance(budgetId, accountId)
            }
    }
    return balances
}

@Composable
private fun CloseAccountTransferFields(
    future: String?,
    transferAccounts: List<LiveAccountSummary>,
    transferAccountId: String,
    onTransferAccountIdChange: (String) -> Unit,
) {
    if (future != null) {
        InlineMessage(
            stringResource(Res.string.accounts_close_future_dated, future),
            InlineMessageKind.INFO,
        )
    }
    InlineMessage(
        stringResource(Res.string.accounts_close_transfer_info),
        InlineMessageKind.INFO,
    )
    AccountActionDropdown(
        title = stringResource(Res.string.accounts_close_transfer_to),
        selectedLabel =
            transferAccounts.firstOrNull { it.id == transferAccountId }?.name ?: stringResource(Res.string.accounts_choose_account),
        options = transferAccounts.map { it.name to it.id },
        onSelect = { onTransferAccountIdChange(it.orEmpty()) },
    )
}

@Composable
private fun CloseAccountCategoryField(
    transferCategories: List<SelectorItem>,
    transferCategoryId: String,
    onTransferCategoryIdChange: (String) -> Unit,
) {
    InlineMessage(stringResource(Res.string.accounts_close_category_info), InlineMessageKind.INFO)
    AccountActionDropdown(
        title = stringResource(Res.string.accounts_close_category_required),
        selectedLabel =
            transferCategories.firstOrNull { it.id == transferCategoryId }?.label ?: stringResource(Res.string.route_choose_category),
        options = transferCategories.map { it.label to it.id },
        onSelect = { onTransferCategoryIdChange(it.orEmpty()) },
    )
}

/** Whether closing [account] into [target] moves money out of the budget, which Actual asks a category for. */
internal fun closingNeedsCategory(
    account: LiveAccountSummary,
    target: LiveAccountSummary?,
): Boolean = !account.offBudget && target?.offBudget == true

private fun holdsBalance(
    balances: Pair<Long, Long>?,
    liveAccount: LiveAccountSummary,
): Boolean = (balances?.second ?: liveAccount.balanceMinor)?.let { it != 0L } ?: false

private fun futureDatedMinor(balances: Pair<Long, Long>?): Long = balances?.let { (today, whole) -> whole - today } ?: 0L

/** Actual deletes an account with no transactions instead of closing it, and unlinks a bank only when there is one. */
internal fun closeAccountMessage(
    transactionCount: Long?,
    bankLinked: Boolean,
): StringResource =
    when {
        transactionCount == 0L -> Res.string.accounts_close_message_delete
        bankLinked -> Res.string.accounts_close_message
        else -> Res.string.accounts_close_message_keep
    }
