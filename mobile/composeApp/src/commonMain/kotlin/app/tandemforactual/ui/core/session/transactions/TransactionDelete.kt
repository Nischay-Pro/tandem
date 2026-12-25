package app.tandemforactual.ui.core.session.transactions

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalOperationConflictException
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.WaitingPostedBillException
import app.tandemforactual.data.store.WaitingTransferSideException
import app.tandemforactual.data.store.discardBulkGroup
import app.tandemforactual.data.store.discardWrite
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.findRecordsByIds
import app.tandemforactual.data.store.readPendingWritesFor
import app.tandemforactual.data.store.restoreDiscardedCreate
import app.tandemforactual.data.store.waitingPostedBillIds
import app.tandemforactual.ui.core.BULK_BATCH_SIZE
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
import app.tandemforactual.ui.generated.resources.session_bulk_deleting
import app.tandemforactual.ui.generated.resources.session_bulk_message_left_out
import app.tandemforactual.ui.generated.resources.session_bulk_transaction_count
import app.tandemforactual.ui.generated.resources.session_delete_failed
import app.tandemforactual.ui.generated.resources.session_delete_remove_failed
import app.tandemforactual.ui.generated.resources.session_delete_review_first
import app.tandemforactual.ui.generated.resources.session_delete_stale
import app.tandemforactual.ui.generated.resources.session_delete_transaction_wrong_account
import app.tandemforactual.ui.generated.resources.session_transactions_deleted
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
    val progress = BulkProgress(this, budgetId, uiText(Res.string.session_bulk_deleting), deletes.size)
    val discardedCreates = HashMap<String, String>()
    val deleted = deleteInBatches(budgetId, deletes.keys.toList(), group, progress, discardedCreates)
    progress.finish()
    if (group != null) host.loadLocalRecords(budgetId)
    val covered = deleted.flatMapTo(HashSet()) { deletes.getValue(it) }
    if (deleted.isNotEmpty()) {
        val count = covered.size
        val deletedMessage =
            progress.stopped(
                pluralUiText(Res.plurals.session_transactions_deleted, count, formatInteger(count)),
                deleted.size,
            )
        val message =
            if (waitingBills.isEmpty()) {
                deletedMessage
            } else {
                val left = pluralUiText(Res.plurals.session_bulk_transaction_count, waitingBills.size, formatInteger(waitingBills.size))
                uiText(Res.string.session_bulk_message_left_out, deletedMessage, left)
            }
        pushUndoNotice { id ->
            UndoNotice(
                id = id,
                message = message,
                budgetId = budgetId,
                transactionIds = if (group == null) deleted else discardedCreates.keys,
                discardedWrites = discardedCreates,
                deleteGroup = group,
                applying = { id in undoing },
            )
        }
    }
    val done = deleted.size == deletes.size && waitingBills.isEmpty()
    return DeleteOutcome(done, if (done) emptySet() else selected - covered)
}

internal suspend fun TransactionController.undoTransactionDeletes(notice: UndoNotice) {
    val localRepository = host.repository ?: return
    if (undoNotices.none { it.id == notice.id } || !undoing.begin(notice.id)) return
    try {
        val restored =
            notice.transactionIds.filterTo(mutableSetOf()) {
                restoreDeletedTransaction(localRepository, notice.budgetId, it, notice.discardedWrites[it])
            }
        val sent = notice.transactionIds - restored
        val left = if (sent.isEmpty()) HashSet() else undoSentDeletes(localRepository, notice.budgetId, sent).toHashSet()
        notice.deleteGroup?.let { group ->
            val result =
                localRepository.discardBulkGroup(notice.budgetId, group, BULK_BATCH_SIZE, onSent = { page ->
                    val stillDeleted = localRepository.stillDeleted(notice.budgetId, page.mapTo(HashSet()) { it.recordId })
                    if (stillDeleted.isNotEmpty()) left += undoSentDeletes(localRepository, notice.budgetId, stillDeleted)
                })
            if (result.kept > 0 || result.notRestored > 0) showBulkUndoResult(notice.budgetId, result)
        }
        host.loadLocalRecords(notice.budgetId)
        if (left.isEmpty()) dismissUndoNotice(notice.id) else keepUndoNotice(notice.id, left)
    } finally {
        undoing.end(notice.id)
    }
}

/** Of [ids], the transactions whose delete still stands, so an undo repeated after the app closed doesn't revert them twice. */
private suspend fun LocalBudgetRepository.stillDeleted(
    budgetId: String,
    ids: Set<String>,
): Set<String> {
    val live = findRecordsByIds(budgetId, TRANSACTION_RECORD, ids).mapTo(HashSet()) { it.recordId }
    return ids - live
}

private suspend fun restoreDeletedTransaction(
    localRepository: LocalBudgetRepository,
    budgetId: String,
    transactionId: String,
    discardedWrite: String?,
): Boolean {
    val deleteWrite = if (discardedWrite == null) restorableDelete(localRepository, budgetId, transactionId) ?: return false else null
    return recoverExpected(
        {
            if (discardedWrite != null) {
                localRepository.restoreDiscardedCreate(discardedWrite)
            } else {
                localRepository.discardWrite(checkNotNull(deleteWrite).operationId)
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
): OutboxOperationEntity? =
    restorableDelete(localRepository.readPendingWritesFor(budgetId, TRANSACTION_RECORD, listOf(transactionId)), budgetId, transactionId)

internal suspend fun TransactionController.deleteTransaction(
    budgetId: String,
    transactionId: String,
    group: String? = null,
    onDiscardedCreate: (String) -> Unit = {},
): Boolean {
    if (refuseTransactionWrite(uiText(Res.string.session_delete_transaction_wrong_account))) return false
    val localRepository = host.repository
    if (localRepository == null) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_budget_data_unavailable))
        return false
    }
    val pendingForRecord =
        localRepository
            .readPendingWritesFor(budgetId, TRANSACTION_RECORD, listOf(transactionId))
            .filter { it.status in UNSYNCED_TRANSACTION_WRITE_STATUSES }
            .sortedBy { it.updatedAtEpochMs }
            .lastOrNull()
    if (pendingForRecord?.action == LocalWriteAction.CREATE.name && pendingForRecord.status == QUEUED_STATUS) {
        val discarded = discardQueuedTransactionCreate(localRepository, budgetId, pendingForRecord)
        if (discarded) onDiscardedCreate(pendingForRecord.operationId)
        return discarded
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
            localRepository.enqueueWrite(deleteRequest(budgetId, transactionId, revision, baseJson, group))
            host.reportTransactionWriteMessage(null)
            if (group == null) host.loadLocalRecords(budgetId)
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
            if (group == null) host.loadLocalRecords(budgetId)
            false
        },
    )

internal suspend fun deleteTransactionSelection(
    mobileSession: TandemMobileSession,
    budgetId: String,
    transactionIds: Set<String>,
): DeleteOutcome = mobileSession.transactions.deleteSelectionWithUndo(budgetId, transactionIds)
