package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalOperationConflictException
import app.tandemforactual.data.store.LocalRecordProjection
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.discardWrite
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.enqueueWrites
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.localStorageFailureMessage
import app.tandemforactual.ui.core.session.pendingTransactionEditMessage
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_bulk_change_failed
import app.tandemforactual.ui.generated.resources.session_bulk_nothing_to_change
import app.tandemforactual.ui.generated.resources.session_bulk_undo_partial
import app.tandemforactual.ui.generated.resources.session_bulk_undo_partial_title
import kotlin.uuid.Uuid

private class BulkUndoStep(
    val operationId: String,
    val previous: OutboxOperationEntity?,
)

/** Queues every write of a bulk action at once and offers one undo for all of them. */
internal suspend fun TransactionController.enqueueBulk(
    budgetId: String,
    writes: List<BulkWrite>,
    message: UiText,
): Boolean {
    val repository = host.repository ?: return false
    if (writes.isEmpty()) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_bulk_nothing_to_change))
        return false
    }
    val enqueued =
        savingTransaction(
            {
                run {
                    val queued = repository.enqueueWrites(writes.map(BulkWrite::request))
                    val steps = queued.zip(writes) { write, bulk -> BulkUndoStep(write.operation.operationId, bulk.previous) }
                    host.loadLocalRecords(budgetId)
                    showUndoNotice(message, budgetId) { undoBulk(budgetId, steps) }
                    true
                }
            },
            { error ->
                if (error is LocalOperationConflictException) {
                    host.reportTransactionWriteMessage(pendingTransactionEditMessage())
                } else {
                    host.reportTransactionWriteMessage(localStorageFailureMessage(error, uiText(Res.string.session_bulk_change_failed)))
                }
                false
            },
        )
    if (!enqueued) host.loadLocalRecords(budgetId)
    return enqueued
}

/** Takes back every write of a bulk action that is still on this device; the rest are undone from Change History. */
private suspend fun TransactionController.undoBulk(
    budgetId: String,
    steps: List<BulkUndoStep>,
) {
    val repository = host.repository ?: return
    var synced = 0
    for (step in steps) {
        val write = repository.findWrite(step.operationId)
        val undone =
            write != null &&
                write.status == QUEUED_STATUS &&
                write.serverOperationId == null &&
                recoverExpected(
                    {
                        val previous = step.previous
                        if (previous == null) repository.discardWrite(write.operationId) else repository.enqueueWrite(previous.restored())
                        true
                    },
                    { false },
                )
        if (!undone) synced++
    }
    host.loadLocalRecords(budgetId)
    if (synced > 0) {
        showSaveNotice(
            budgetId,
            uiText(Res.string.session_bulk_undo_partial_title),
            uiText(Res.string.session_bulk_undo_partial),
            InlineMessageKind.WARNING,
            null,
        )
    }
}

private fun OutboxOperationEntity.restored(): LocalWriteRequest {
    val operationId = Uuid.random().toString()
    return LocalWriteRequest(
        operationId = operationId,
        idempotencyKey = operationId,
        budgetId = budgetId,
        recordType = recordType,
        recordId = recordId,
        action = LocalWriteAction.valueOf(action),
        baseRevision = baseRevision,
        baseSnapshotJson = baseSnapshotJson,
        patchJson = patchJson,
        optimisticJson = optimisticJson,
        createdAtEpochMs = createdAtEpochMs,
        optimisticProjection =
            LocalRecordProjection(
                optimisticRecordDate,
                optimisticAccountId,
                optimisticCategoryId,
                optimisticPayeeId,
                optimisticAmountMinor,
                optimisticBudgetMonth,
            ),
    )
}
