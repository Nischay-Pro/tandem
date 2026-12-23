package app.tandemforactual.ui.core.session.transactions

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalOperationConflictException
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.WaitingPostedBillException
import app.tandemforactual.data.store.WaitingTransferSideException
import app.tandemforactual.data.store.bulkIdempotencyKey
import app.tandemforactual.data.store.discardWrite
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.restoreDiscardedCreate
import app.tandemforactual.data.store.waitingPostedBillIds
import app.tandemforactual.ui.core.EMPTY_JSON_OBJECT
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.UndoNotice
import app.tandemforactual.ui.core.session.conflictMessage
import app.tandemforactual.ui.core.session.localStorageFailureMessage
import app.tandemforactual.ui.core.session.postedBillWaitingMessage
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.session.staleOrPostedBillMessage
import app.tandemforactual.ui.core.session.transferSideWaitingMessage
import app.tandemforactual.ui.core.session.waitingSelection
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.UNSYNCED_TRANSACTION_WRITE_STATUSES
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_budget_data_unavailable
import app.tandemforactual.ui.generated.resources.session_bulk_message_left_out
import app.tandemforactual.ui.generated.resources.session_bulk_transaction_count
import app.tandemforactual.ui.generated.resources.session_delete_failed
import app.tandemforactual.ui.generated.resources.session_delete_remove_failed
import app.tandemforactual.ui.generated.resources.session_delete_review_first
import app.tandemforactual.ui.generated.resources.session_delete_stale
import app.tandemforactual.ui.generated.resources.session_delete_transaction_wrong_account
import app.tandemforactual.ui.generated.resources.session_transactions_deleted
import app.tandemforactual.ui.generated.resources.session_undo_already_synced
import kotlin.uuid.Uuid

/** Deletes right away and offers an undo while the deletions are still waiting to sync. */
internal suspend fun TransactionController.deleteTransactionsWithUndo(
    budgetId: String,
    selected: Set<String>,
): Boolean = deleteSelectionWithUndo(budgetId, selected).done

/** Whether everything went, and the ids still to act on: the ones left out or not deleted. */
internal class DeleteOutcome(
    val done: Boolean,
    val remaining: Set<String>,
)

internal suspend fun TransactionController.deleteSelectionWithUndo(
    budgetId: String,
    selected: Set<String>,
): DeleteOutcome {
    val waiting = if (selected.size > 1) host.repository?.waitingSelection(budgetId, selected) else null
    val waitingBills = waiting?.leftOut.orEmpty()
    val transactionIds = selected - waitingBills - waiting?.together.orEmpty()
    if (transactionIds.isEmpty()) {
        host.reportTransactionWriteMessage(
            if (waiting?.bills.isNullOrEmpty()) transferSideWaitingMessage(null) else postedBillWaitingMessage(),
        )
        return DeleteOutcome(false, selected)
    }
    val deletes = deletesFor(budgetId, transactionIds)
    val group = Uuid.random().toString().takeIf { deletes.size > 1 }
    val deleted = deletes.keys.takeWhile { deleteTransaction(budgetId, it, group) }.toSet()
    val covered = deleted.flatMapTo(HashSet()) { deletes.getValue(it) }
    if (deleted.isNotEmpty()) {
        val repository = host.repository
        val count = covered.size
        val deletedMessage = pluralUiText(Res.plurals.session_transactions_deleted, count, formatInteger(count))
        val message =
            if (waitingBills.isEmpty()) {
                deletedMessage
            } else {
                val left = pluralUiText(Res.plurals.session_bulk_transaction_count, waitingBills.size, formatInteger(waitingBills.size))
                uiText(Res.string.session_bulk_message_left_out, deletedMessage, left)
            }
        val undoable = deleted.filterTo(mutableSetOf()) { repository != null && restorableDelete(repository, budgetId, it) != null }
        pushUndoNotice { id ->
            UndoNotice(
                id = id,
                message = message,
                budgetId = budgetId,
                transactionIds = undoable,
            )
        }
    }
    val done = deleted.size == deletes.size && waitingBills.isEmpty()
    return DeleteOutcome(done, if (done) emptySet() else selected - covered)
}

internal suspend fun TransactionController.undoTransactionDeletes(notice: UndoNotice) {
    val localRepository = host.repository ?: return
    var restoredAll = true
    for (transactionId in notice.transactionIds) {
        if (!restoreDeletedTransaction(localRepository, notice.budgetId, transactionId)) restoredAll = false
    }
    host.loadLocalRecords(notice.budgetId)
    dismissUndoNotice(notice.id)
    if (!restoredAll) {
        pushUndoNotice { id ->
            UndoNotice(id, uiText(Res.string.session_undo_already_synced), notice.budgetId, emptySet(), openRoute = AppRoute.CHANGE_HISTORY)
        }
    }
}

private suspend fun restoreDeletedTransaction(
    localRepository: LocalBudgetRepository,
    budgetId: String,
    transactionId: String,
): Boolean {
    val write = restorableDelete(localRepository, budgetId, transactionId) ?: return false
    return recoverExpected(
        {
            if (write.action == LocalWriteAction.CREATE.name) {
                localRepository.restoreDiscardedCreate(write.operationId)
            } else {
                localRepository.discardWrite(write.operationId)
            }
            true
        },
        { false },
    )
}

private suspend fun restorableDelete(
    localRepository: LocalBudgetRepository,
    budgetId: String,
    transactionId: String,
): OutboxOperationEntity? = restorableDelete(localRepository.readPendingWrites(budgetId), budgetId, transactionId)

internal suspend fun TransactionController.deleteTransaction(
    budgetId: String,
    transactionId: String,
    group: String? = null,
): Boolean {
    if (refuseTransactionWrite(uiText(Res.string.session_delete_transaction_wrong_account))) return false
    val localRepository = host.repository
    if (localRepository == null) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_budget_data_unavailable))
        return false
    }
    val pendingForRecord =
        localRepository
            .readPendingWrites(budgetId)
            .filter {
                it.recordType == TRANSACTION_RECORD && it.recordId == transactionId && it.status in UNSYNCED_TRANSACTION_WRITE_STATUSES
            }.maxByOrNull { it.updatedAtEpochMs }
    if (pendingForRecord?.action == LocalWriteAction.CREATE.name && pendingForRecord.status == QUEUED_STATUS) {
        return discardQueuedTransactionCreate(localRepository, budgetId, pendingForRecord)
    }
    if (pendingForRecord != null && pendingForRecord.status != QUEUED_STATUS) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_delete_review_first))
        return false
    }
    val current = localRepository.findRecord(budgetId, TRANSACTION_RECORD, transactionId)?.takeUnless { it.remoteDeleted }
    val baseJson = current?.remoteJson
    val revision = current?.remoteRevision?.takeUnless { it.isBlank() }
    if (baseJson == null || revision == null) {
        host.reportTransactionWriteMessage(
            localRepository.staleOrPostedBillMessage(budgetId, transactionId, uiText(Res.string.session_delete_stale)),
        )
        return false
    }
    return enqueueTransactionDelete(localRepository, budgetId, transactionId, revision, baseJson, group)
}

private suspend fun TransactionController.discardQueuedTransactionCreate(
    localRepository: LocalBudgetRepository,
    budgetId: String,
    pendingForRecord: OutboxOperationEntity,
): Boolean =
    savingTransaction(
        {
            localRepository.discardWrite(pendingForRecord.operationId)
            host.reportTransactionWriteMessage(null)
            host.loadLocalRecords(budgetId)
            true
        },
        { error ->
            host.reportTransactionWriteMessage(localStorageFailureMessage(error, uiText(Res.string.session_delete_remove_failed)))
            host.loadLocalRecords(budgetId)
            false
        },
    )

private suspend fun TransactionController.enqueueTransactionDelete(
    localRepository: LocalBudgetRepository,
    budgetId: String,
    transactionId: String,
    revision: String,
    baseJson: String,
    group: String?,
): Boolean =
    savingTransaction(
        {
            val operationId = Uuid.random().toString()
            localRepository.enqueueWrite(
                LocalWriteRequest(
                    operationId = operationId,
                    idempotencyKey = group?.let { bulkIdempotencyKey(it, operationId) } ?: operationId,
                    budgetId = budgetId,
                    recordType = TRANSACTION_RECORD,
                    recordId = transactionId,
                    action = LocalWriteAction.DELETE,
                    baseRevision = revision,
                    baseSnapshotJson = baseJson,
                    patchJson = EMPTY_JSON_OBJECT,
                    optimisticJson = null,
                    createdAtEpochMs = host.nowEpochMillis(),
                    optimisticProjection = null,
                ),
            )
            host.reportTransactionWriteMessage(null)
            host.loadLocalRecords(budgetId)
            true
        },
        { error ->
            val waiting = error is LocalOperationConflictException
            val refused = if (waiting) Res.string.session_delete_review_first else Res.string.session_delete_failed
            host.reportTransactionWriteMessage(
                if (error is WaitingPostedBillException || error is WaitingTransferSideException) {
                    conflictMessage(error)
                } else {
                    localStorageFailureMessage(error, uiText(refused))
                },
            )
            host.loadLocalRecords(budgetId)
            false
        },
    )

internal suspend fun deleteTransactionSelection(
    mobileSession: TandemMobileSession,
    budgetId: String,
    transactionIds: Set<String>,
): DeleteOutcome = mobileSession.transactions.deleteSelectionWithUndo(budgetId, transactionIds)
