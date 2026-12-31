@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.isRetryableRejectedCreate
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.loadReceiptPhoto
import app.tandemforactual.ui.core.session.transactions.dropDueNotice
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.applyRejectedWrite
import app.tandemforactual.ui.core.state.ensureSubmissionId
import app.tandemforactual.ui.core.state.maskedSignedCurrency
import app.tandemforactual.ui.core.state.newEntryFormHolds
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.sheets.rememberDiscardChangesGuard
import app.tandemforactual.ui.design.templates.Heading
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_choose_budget_action
import app.tandemforactual.ui.generated.resources.sync_choose_budget_title
import app.tandemforactual.ui.generated.resources.sync_conflict_your_edit
import app.tandemforactual.ui.generated.resources.sync_deleted_transaction
import app.tandemforactual.ui.generated.resources.sync_keep_edit
import app.tandemforactual.ui.generated.resources.sync_rejected_choose_budget_detail
import app.tandemforactual.ui.generated.resources.sync_rejected_edit
import app.tandemforactual.ui.generated.resources.sync_rejected_keep_new
import app.tandemforactual.ui.generated.resources.sync_rejected_kept_previous
import app.tandemforactual.ui.generated.resources.sync_rejected_new_transaction
import app.tandemforactual.ui.generated.resources.sync_rejected_none
import app.tandemforactual.ui.generated.resources.sync_rejected_not_added
import app.tandemforactual.ui.generated.resources.sync_rejected_remove_message
import app.tandemforactual.ui.generated.resources.sync_rejected_remove_new
import app.tandemforactual.ui.generated.resources.sync_rejected_remove_new_message
import app.tandemforactual.ui.generated.resources.sync_rejected_remove_new_title
import app.tandemforactual.ui.generated.resources.sync_rejected_remove_title
import app.tandemforactual.ui.generated.resources.sync_rejected_this_transaction
import app.tandemforactual.ui.generated.resources.sync_rejected_title
import app.tandemforactual.ui.generated.resources.sync_rejected_why
import app.tandemforactual.ui.generated.resources.sync_remove_edit
import app.tandemforactual.ui.generated.resources.sync_try_again
import app.tandemforactual.ui.generated.resources.sync_value_unavailable
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PencilLine
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun RejectedWriteScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    onRetry: (String) -> Unit,
    onDiscard: (String) -> Unit,
    liveTransactions: List<TransactionItem>,
) {
    if (state.selectedBudgetId.isNotBlank()) {
        val operation =
            mobileSession.pendingWrites.firstOrNull {
                it.operationId == state.selectedConflictOperationId && it.status == REJECTED_STATUS
            } ?: mobileSession.pendingWrites.firstOrNull { it.status == REJECTED_STATUS }
        val transaction = operation?.let { write -> liveTransactions.firstOrNull { it.recordId == write.recordId } }
        val operationPayee =
            transaction?.let { removalSubject(it.payee, it.dateLabel) } ?: stringResource(Res.string.sync_rejected_this_transaction)
        val operationAmount = operation?.optimisticAmountMinor ?: transaction?.amountMinorUnits
        val operationAmountText = operationAmount?.let(state::maskedSignedCurrency) ?: stringResource(Res.string.sync_value_unavailable)
        var confirmDismiss by rememberSaveable(operation?.operationId) { mutableStateOf(false) }
        SeenEntry(mobileSession, operation?.operationId)
        val scope = rememberCoroutineScope()
        val editInForm =
            rememberDiscardChangesGuard(navigation.hasUnsavedDraft()) {
                operation?.let { write ->
                    scope.launch {
                        val photo = mobileSession.loadReceiptPhoto(state.selectedBudgetId, listOf(write.recordId))
                        // Opening resets the form at once, so the entry goes in after it, with no wait between.
                        navigation.newTransaction(null)
                        state.applyRejectedWrite(write, mobileSession)
                        state.transactionReceiptPhoto = photo
                        // The draft's photo is kept under its id, so it is still there after the app is killed.
                        if (photo != null) state.ensureSubmissionId()
                    }
                }
            }
        PageColumn {
            if (operation == null) {
                Heading(stringResource(Res.string.sync_rejected_title))
                BodyText(stringResource(Res.string.sync_rejected_none))
            } else {
                RejectedEditDetails(
                    operation,
                    transaction,
                    operationAmountText,
                    !state.readOnlyMode,
                    onRetry = { onRetry(operation.operationId) },
                    editableInForm = operation.newEntryFormHolds(mobileSession.payeeRecords),
                    onEdit = editInForm,
                    onRemove = { confirmDismiss = true },
                )
            }
        }
        if (confirmDismiss && operation != null) {
            RemoveRejectedDialog(operation, operationPayee, operationAmountText, !state.readOnlyMode, { confirmDismiss = false }) {
                confirmDismiss = false
                onDiscard(operation.operationId)
            }
        }
        return
    }
    PageColumn {
        EmptyStateCard(
            stringResource(Res.string.sync_choose_budget_title),
            stringResource(Res.string.sync_rejected_choose_budget_detail),
            actionLabel = stringResource(Res.string.sync_choose_budget_action),
            onAction = { navigation.open(AppRoute.BUDGET_CHOOSER) },
        )
    }
}

/** Once its page has been opened, the notice for a turned-down entry has nothing left to say. */
@Composable
private fun SeenEntry(
    mobileSession: TandemMobileSession,
    operationId: String?,
) {
    LaunchedEffect(operationId) { operationId?.let(mobileSession.transactions::dropDueNotice) }
}

private fun OutboxOperationEntity.isNewTransaction() = action == LocalWriteAction.CREATE.name

/** Asks before a rejected change goes; for a new transaction that is the only copy, since Actual never had it. */
@Composable
private fun RemoveRejectedDialog(
    operation: OutboxOperationEntity,
    payee: String,
    amount: String,
    enabled: Boolean,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
) {
    val neverAdded = operation.isNewTransaction()
    DestructiveConfirmationDialog(
        title = stringResource(if (neverAdded) Res.string.sync_rejected_remove_new_title else Res.string.sync_rejected_remove_title),
        message =
            if (neverAdded) {
                stringResource(Res.string.sync_rejected_remove_new_message, amount)
            } else {
                stringResource(Res.string.sync_rejected_remove_message, payee, amount)
            },
        confirmLabel = stringResource(if (neverAdded) Res.string.sync_rejected_remove_new else Res.string.sync_remove_edit),
        dismissLabel = stringResource(if (neverAdded) Res.string.sync_rejected_keep_new else Res.string.sync_keep_edit),
        enabled = enabled,
        onDismissRequest = onDismissRequest,
        onConfirm = onConfirm,
    )
}

@Composable
private fun RejectedEditDetails(
    operation: OutboxOperationEntity,
    transaction: TransactionItem?,
    operationAmountText: String,
    editable: Boolean,
    onRetry: () -> Unit,
    editableInForm: Boolean,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    val neverAdded = operation.isNewTransaction()
    ReviewOutcomeCard(
        title = stringResource(Res.string.sync_rejected_title),
        explanation = stringResource(if (neverAdded) Res.string.sync_rejected_not_added else Res.string.sync_rejected_kept_previous),
        isRejected = true,
    )
    SectionCard(
        transaction?.payee?.let { maskedName(it) }
            ?: stringResource(if (neverAdded) Res.string.sync_rejected_new_transaction else Res.string.sync_deleted_transaction),
        transaction?.dateLabel ?: operationAmountText,
    ) {
        ListRow(
            stringResource(Res.string.sync_conflict_your_edit),
            trailing = operationAmountText,
            leading = RowLeading.Icon(Lucide.PencilLine),
        )
    }
    BudgetMutationReasonCard(
        title = stringResource(Res.string.sync_rejected_why),
        explanation = rejectedTransactionReferenceMessage(operation.lastErrorCode, neverAdded),
    )
    if (operation.isRetryableRejectedCreate()) {
        TandemActionButton(
            stringResource(Res.string.sync_try_again),
            TandemActionButtonTone.PRIMARY,
            Modifier.fillMaxWidth(),
            enabled = editable,
            onClick = onRetry,
        )
    }
    if (editableInForm) {
        TandemActionButton(
            stringResource(Res.string.sync_rejected_edit),
            if (operation.isRetryableRejectedCreate()) TandemActionButtonTone.NEUTRAL else TandemActionButtonTone.PRIMARY,
            Modifier.fillMaxWidth(),
            enabled = editable,
            onClick = onEdit,
        )
    }
    TandemActionButton(
        stringResource(if (neverAdded) Res.string.sync_rejected_remove_new else Res.string.sync_remove_edit),
        TandemActionButtonTone.DESTRUCTIVE,
        Modifier.fillMaxWidth(),
        enabled = editable,
        onClick = onRemove,
    )
}
