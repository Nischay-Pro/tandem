package app.tandemforactual.ui.core.session.transactions

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.bulkIdempotencyKey
import app.tandemforactual.data.store.discardWrite
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.restoreDiscardedCreate
import app.tandemforactual.ui.core.DISCARDED_BY_USER_ERROR_CODE
import app.tandemforactual.ui.core.DISCARDED_STATUS
import app.tandemforactual.ui.core.EMPTY_JSON_OBJECT
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.UndoNotice
import app.tandemforactual.ui.core.session.localStorageFailureMessage
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.UNSYNCED_TRANSACTION_WRITE_STATUSES
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_budget_data_unavailable
import app.tandemforactual.ui.generated.resources.session_delete_failed
import app.tandemforactual.ui.generated.resources.session_delete_remove_failed
import app.tandemforactual.ui.generated.resources.session_delete_review_first
import app.tandemforactual.ui.generated.resources.session_delete_stale
import app.tandemforactual.ui.generated.resources.session_delete_transaction_wrong_account
import app.tandemforactual.ui.generated.resources.session_transactions_deleted
import app.tandemforactual.ui.generated.resources.session_undo
import app.tandemforactual.ui.generated.resources.session_undo_already_synced
import kotlin.uuid.Uuid

/** Deletes right away and offers an undo while the deletions are still waiting to sync. */
internal suspend fun TransactionController.deleteTransactionsWithUndo(
    budgetId: String,
    transactionIds: Set<String>,
): Boolean {
    val group = Uuid.random().toString().takeIf { transactionIds.size > 1 }
    val deleted = transactionIds.takeWhile { deleteTransaction(budgetId, it, group) }.toSet()
    if (deleted.isNotEmpty()) {
        val repository = host.repository
        val undoable = deleted.filterTo(mutableSetOf()) { repository != null && restorableDelete(repository, budgetId, it) != null }
        undoNoticeCount += 1
        undoNotice =
            UndoNotice(
                id = undoNoticeCount,
                message = pluralUiText(Res.plurals.session_transactions_deleted, deleted.size, formatInteger(deleted.size)),
                budgetId = budgetId,
                transactionIds = undoable,
            )
    }
    return deleted.size == transactionIds.size
}

internal suspend fun TransactionController.undoTransactionDeletes(notice: UndoNotice) {
    val localRepository = host.repository ?: return
    var restoredAll = true
    for (transactionId in notice.transactionIds) {
        if (!restoreDeletedTransaction(localRepository, notice.budgetId, transactionId)) restoredAll = false
    }
    host.loadLocalRecords(notice.budgetId)
    undoNoticeCount += 1
    undoNotice =
        if (restoredAll) {
            null
        } else {
            UndoNotice(
                undoNoticeCount,
                uiText(Res.string.session_undo_already_synced),
                notice.budgetId,
                emptySet(),
                openRoute = AppRoute.CHANGE_HISTORY,
            )
        }
}

/** "Undo" while the notice can undo its change, or the screen to go to when it can't. */
internal fun undoNoticeActionLabel(notice: UndoNotice): UiText? =
    when {
        notice.transactionIds.isNotEmpty() || notice.undo != null -> notice.actionLabel ?: uiText(Res.string.session_undo)
        else -> notice.actionLabel ?: notice.openRoute?.title?.let { uiText(it) }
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

/** The write that undoing a delete reverses: the queued delete, or the unsent new transaction the delete discarded. */
private suspend fun restorableDelete(
    localRepository: LocalBudgetRepository,
    budgetId: String,
    transactionId: String,
): OutboxOperationEntity? {
    val writes = localRepository.readPendingWrites(budgetId).filter { it.recordType == TRANSACTION_RECORD && it.recordId == transactionId }
    return writes.lastOrNull { it.action == LocalWriteAction.DELETE.name && it.status == QUEUED_STATUS }
        ?: writes.lastOrNull {
            it.action == LocalWriteAction.CREATE.name && it.status == DISCARDED_STATUS && it.lastErrorCode == DISCARDED_BY_USER_ERROR_CODE
        }
}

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
        host.reportTransactionWriteMessage(uiText(Res.string.session_delete_stale))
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
            host.reportTransactionWriteMessage(localStorageFailureMessage(error, uiText(Res.string.session_delete_failed)))
            host.loadLocalRecords(budgetId)
            false
        },
    )

internal suspend fun deleteTransactionSelection(
    mobileSession: TandemMobileSession,
    budgetId: String,
    transactionIds: Set<String>,
): Boolean = mobileSession.transactions.deleteTransactionsWithUndo(budgetId, transactionIds)
