@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.ACCOUNT_RECONCILIATION_PAGE_SIZE
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.toHundredths
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.ReconcileAdjustment
import app.tandemforactual.ui.core.session.budget.canReconcileTicked
import app.tandemforactual.ui.core.session.budget.markTransactionsReconciled
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_reconcile_adjustment_note
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

/** Reconcile dialog for the account, marking the selected cleared transactions as reconciled; the outcome shows as a notice. */
@Composable
internal fun AccountReconcileFlow(
    reconcile: AccountReconcileState,
    activity: AccountActivityState,
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccount: LiveAccountSummary,
    reconciliationCandidates: List<TransactionItem>,
    scope: CoroutineScope,
) {
    val clearedMinor = activity.clearedBalanceMinor
    val statementMinor = reconcile.statementBalance.toHundredths()
    val didReconcile: (Long, () -> Unit) -> Unit = { differenceMinor, closeAfterSuccess ->
        scope.launch {
            val adjustment =
                differenceMinor
                    .takeIf { it != 0L }
                    ?.let { ReconcileAdjustment(it, getString(Res.string.accounts_reconcile_adjustment_note), clearedMinor) }
            if (
                mobileSession.budgetEdits.markTransactionsReconciled(
                    state.selectedBudgetId,
                    liveAccount.id,
                    reconciliationCandidates.mapNotNull { it.recordId }.toSet(),
                    reconcile.clearedChoices,
                    adjustment,
                )
            ) {
                // The stored balance arrives a moment later; until then a reopened sheet would offer the same difference.
                activity.clearedBalanceMinor = statementMinor
                mobileSession.transactionWriteMessage?.let {
                    mobileSession.transactions.showNotice(it, state.selectedBudgetId, InlineMessageKind.INFO)
                }
                mobileSession.reportTransactionWriteMessage(null)
                closeAfterSuccess()
            }
        }
    }
    AccountReconcileDialog(
        state = state,
        accountName = liveAccount.name,
        accountCurrency = mobileSession.planning.accountCurrencies[liveAccount.id],
        clearedBalanceMinor = clearedMinor,
        transactions = reconciliationCandidates,
        hasMoreTransactions = activity.hasMore,
        loadingMoreTransactions = activity.loadingOlder,
        onLoadMoreTransactions = {
            activity.loadingOlder = true
            activity.offset += ACCOUNT_RECONCILIATION_PAGE_SIZE
        },
        selectedIds = reconcileTickedIds(reconciliationCandidates, reconcile.clearedChoices),
        statementBalance = reconcile.statementBalance,
        busy = mobileSession.isSavingTransaction,
        message = mobileSession.transactionWriteMessage?.resolve(),
        onStatementBalanceChange = { reconcile.statementBalance = it },
        onSelectedChange = { id, selected ->
            reconcile.clearedChoices += id to selected
        },
        onDismiss = { if (!mobileSession.isSavingTransaction) reconcile.showDialog = false },
        onConfirm = didReconcile,
        onAsk = { open ->
            scope.launch {
                val ids = reconciliationCandidates.mapNotNull { it.recordId }.toSet()
                val edits = mobileSession.budgetEdits
                if (edits.canReconcileTicked(state.selectedBudgetId, liveAccount.id, ids, reconcile.clearedChoices)) open()
            }
        },
    )
}
