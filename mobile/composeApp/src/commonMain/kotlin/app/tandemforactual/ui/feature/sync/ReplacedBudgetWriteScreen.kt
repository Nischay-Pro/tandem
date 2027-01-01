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
import app.tandemforactual.ui.core.BUDGET_MUTATION_RECORD
import app.tandemforactual.ui.core.SCHEDULE_ACTION_RECORD
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.mayBeInActual
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.UNSYNCED_TRANSACTION_WRITE_STATUSES
import app.tandemforactual.ui.core.state.maskedSignedCurrency
import app.tandemforactual.ui.core.state.writeStatusLabel
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_change_delete_transaction
import app.tandemforactual.ui.generated.resources.sync_done
import app.tandemforactual.ui.generated.resources.sync_keep_edit
import app.tandemforactual.ui.generated.resources.sync_mutation_discard_uncertain
import app.tandemforactual.ui.generated.resources.sync_rejected_remove_title
import app.tandemforactual.ui.generated.resources.sync_remove_edit
import app.tandemforactual.ui.generated.resources.sync_replaced_message
import app.tandemforactual.ui.generated.resources.sync_replaced_remove_message
import app.tandemforactual.ui.generated.resources.sync_transaction_fallback
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_discarded
import app.tandemforactual.ui.generated.resources.sync_uncertain_message_discarded
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PencilLine
import org.jetbrains.compose.resources.stringResource

/** The chosen transaction or schedule change when its budget is no longer on the server; budget changes have their own review. */
internal fun selectedReplacedBudgetWrite(
    state: AppState,
    mobileSession: TandemMobileSession,
): OutboxOperationEntity? =
    mobileSession.pendingWrites.firstOrNull {
        it.operationId == state.selectedConflictOperationId &&
            it.recordType != BUDGET_MUTATION_RECORD &&
            it.budgetId in mobileSession.replacedBudgets
    }

/** A change that can never sync, because its budget is no longer on the server: what it is, and a way to remove it. */
@Composable
internal fun ReplacedBudgetWriteScreen(
    operation: OutboxOperationEntity,
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    liveTransactions: List<TransactionItem>,
    liveSchedules: List<LiveScheduleSummary>,
    onDiscard: (String) -> Unit,
) {
    val waiting = operation.status in UNSYNCED_TRANSACTION_WRITE_STATUSES
    val title = strandedChangeTitle(operation, liveTransactions, liveSchedules)
    val canRemove = !state.readOnlyMode && operation.status != SENDING_STATUS
    var confirming by rememberSaveable(operation.operationId) { mutableStateOf(false) }
    PageColumn {
        ReviewOutcomeCard(
            title = stringResource(if (waiting) writeStatusLabel(operation.status) else Res.string.sync_uncertain_heading_discarded),
            explanation = stringResource(if (waiting) Res.string.sync_replaced_message else Res.string.sync_uncertain_message_discarded),
            isRejected = false,
        )
        SurfaceCard { ListRow(title, strandedChangeDetail(operation, state), leading = RowLeading.Icon(Lucide.PencilLine)) }
        mobileSession.transactionWriteMessage?.let { InlineMessage(it.resolve(), InlineMessageKind.INFO) }
        if (waiting) {
            TandemActionButton(
                stringResource(Res.string.sync_remove_edit),
                TandemActionButtonTone.DESTRUCTIVE,
                Modifier.fillMaxWidth(),
                enabled = canRemove,
            ) { confirming = true }
        } else {
            TandemActionButton(
                stringResource(Res.string.sync_done),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                onClick = navigation.back,
            )
        }
    }
    if (confirming && waiting) {
        RemoveStrandedChangeDialog(
            title = title,
            mayBeInActual = mobileSession.budgetQueue.mayBeInActual(operation),
            enabled = canRemove,
            onDismiss = { confirming = false },
        ) {
            confirming = false
            onDiscard(operation.operationId)
        }
    }
}

@Composable
private fun RemoveStrandedChangeDialog(
    title: String,
    mayBeInActual: Boolean,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val message = if (mayBeInActual) Res.string.sync_mutation_discard_uncertain else Res.string.sync_replaced_remove_message
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.sync_rejected_remove_title),
        message = stringResource(message, title),
        confirmLabel = stringResource(Res.string.sync_remove_edit),
        dismissLabel = stringResource(Res.string.sync_keep_edit),
        enabled = enabled,
        onDismissRequest = onDismiss,
        onConfirm = onConfirm,
    )
}

@Composable
private fun strandedChangeTitle(
    operation: OutboxOperationEntity,
    liveTransactions: List<TransactionItem>,
    liveSchedules: List<LiveScheduleSummary>,
): String =
    if (operation.recordType == SCHEDULE_ACTION_RECORD) {
        scheduleActionTitle(
            operation.action,
            liveSchedules.firstOrNull { it.id == operation.recordId }?.name ?: savedScheduleName(operation),
        )
    } else {
        liveTransactions.firstOrNull { it.recordId == operation.recordId }?.let { removalSubject(it.payee, it.dateLabel) }
            ?: stringResource(Res.string.sync_transaction_fallback)
    }

@Composable
private fun strandedChangeDetail(
    operation: OutboxOperationEntity,
    state: AppState,
): String? {
    val deletes = operation.recordType != SCHEDULE_ACTION_RECORD && operation.action == LocalWriteAction.DELETE.name
    return listOfNotNull(
        if (deletes) stringResource(Res.string.sync_change_delete_transaction) else null,
        operation.optimisticAmountMinor?.let(state::maskedSignedCurrency),
    ).joinToString(" · ").ifEmpty { null }
}
