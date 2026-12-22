@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.isRetryableRejectedCreate
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.maskedSignedCurrency
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.templates.Heading
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_choose_budget_action
import app.tandemforactual.ui.generated.resources.sync_choose_budget_title
import app.tandemforactual.ui.generated.resources.sync_conflict_your_edit
import app.tandemforactual.ui.generated.resources.sync_deleted_transaction
import app.tandemforactual.ui.generated.resources.sync_keep_edit
import app.tandemforactual.ui.generated.resources.sync_rejected_choose_budget_detail
import app.tandemforactual.ui.generated.resources.sync_rejected_kept_previous
import app.tandemforactual.ui.generated.resources.sync_rejected_new_transaction
import app.tandemforactual.ui.generated.resources.sync_rejected_none
import app.tandemforactual.ui.generated.resources.sync_rejected_not_added
import app.tandemforactual.ui.generated.resources.sync_rejected_remove_message
import app.tandemforactual.ui.generated.resources.sync_rejected_remove_title
import app.tandemforactual.ui.generated.resources.sync_rejected_this_transaction
import app.tandemforactual.ui.generated.resources.sync_rejected_title
import app.tandemforactual.ui.generated.resources.sync_rejected_why
import app.tandemforactual.ui.generated.resources.sync_remove_edit
import app.tandemforactual.ui.generated.resources.sync_try_again
import app.tandemforactual.ui.generated.resources.sync_value_unavailable
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PencilLine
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
        val operationPayee = transaction?.payee ?: stringResource(Res.string.sync_rejected_this_transaction)
        val operationAmount = operation?.optimisticAmountMinor ?: transaction?.amountMinorUnits
        val operationAmountText = operationAmount?.let(state::maskedSignedCurrency) ?: stringResource(Res.string.sync_value_unavailable)
        var confirmDismiss by rememberSaveable(operation?.operationId) { mutableStateOf(false) }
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
                    onRemove = { confirmDismiss = true },
                )
            }
        }
        if (confirmDismiss && operation != null) {
            DestructiveConfirmationDialog(
                title = stringResource(Res.string.sync_rejected_remove_title),
                message = stringResource(Res.string.sync_rejected_remove_message, operationPayee, operationAmountText),
                confirmLabel = stringResource(Res.string.sync_remove_edit),
                dismissLabel = stringResource(Res.string.sync_keep_edit),
                enabled = !state.readOnlyMode,
                onDismissRequest = { confirmDismiss = false },
                onConfirm = {
                    confirmDismiss = false
                    onDiscard(operation.operationId)
                },
            )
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

@Composable
private fun RejectedEditDetails(
    operation: OutboxOperationEntity,
    transaction: TransactionItem?,
    operationAmountText: String,
    editable: Boolean,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
) {
    val neverAdded = operation.action == LocalWriteAction.CREATE.name
    ReviewOutcomeCard(
        title = stringResource(Res.string.sync_rejected_title),
        explanation = stringResource(if (neverAdded) Res.string.sync_rejected_not_added else Res.string.sync_rejected_kept_previous),
        isRejected = true,
    )
    SectionCard(
        transaction?.payee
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
        explanation = rejectedTransactionReferenceMessage(operation.lastErrorCode),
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
    TandemActionButton(
        stringResource(Res.string.sync_remove_edit),
        TandemActionButtonTone.DESTRUCTIVE,
        Modifier.fillMaxWidth(),
        enabled = editable,
        onClick = onRemove,
    )
}
