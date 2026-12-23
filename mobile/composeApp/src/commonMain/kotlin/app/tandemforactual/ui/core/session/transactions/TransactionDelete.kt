package app.tandemforactual.ui.core.session.transactions

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.BudgetChangeHistory
import app.tandemforactual.data.actual.UndoResult
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalOperationConflictException
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.bulkIdempotencyKey
import app.tandemforactual.data.store.discardWrite
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.restoreDiscardedCreate
import app.tandemforactual.ui.core.EMPTY_JSON_OBJECT
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.TRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.UndoNotice
import app.tandemforactual.ui.core.session.localStorageFailureMessage
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.state.UNSYNCED_TRANSACTION_WRITE_STATUSES
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_budget_data_unavailable
import app.tandemforactual.ui.generated.resources.session_delete_failed
import app.tandemforactual.ui.generated.resources.session_delete_remove_failed
import app.tandemforactual.ui.generated.resources.session_delete_review_first
import app.tandemforactual.ui.generated.resources.session_delete_stale
import app.tandemforactual.ui.generated.resources.session_delete_transaction_wrong_account
import app.tandemforactual.ui.generated.resources.session_transactions_deleted
import app.tandemforactual.ui.generated.resources.session_undo_change_failed
import app.tandemforactual.ui.generated.resources.sync_history_undo_done
import app.tandemforactual.ui.generated.resources.sync_history_undo_nothing
import kotlin.uuid.Uuid

/** Deletes right away and offers an undo while the deletions are still waiting to sync. */
internal suspend fun TransactionController.deleteTransactionsWithUndo(
    budgetId: String,
    transactionIds: Set<String>,
): Boolean {
    val deletes = deletesFor(budgetId, transactionIds)
    val group = Uuid.random().toString().takeIf { deletes.size > 1 }
    val deleted = deletes.keys.takeWhile { deleteTransaction(budgetId, it, group) }.toSet()
    if (deleted.isNotEmpty()) {
        val count = deleted.sumOf(deletes::getValue)
        pushUndoNotice { id ->
            UndoNotice(
                id = id,
                message = pluralUiText(Res.plurals.session_transactions_deleted, count, formatInteger(count)),
                budgetId = budgetId,
                transactionIds = deleted,
            )
        }
    }
    return deleted.size == deletes.size
}

internal suspend fun TransactionController.undoTransactionDeletes(notice: UndoNotice) {
    val localRepository = host.repository ?: return
    val restored = notice.transactionIds.filterTo(mutableSetOf()) { restoreDeletedTransaction(localRepository, notice.budgetId, it) }
    host.loadLocalRecords(notice.budgetId)
    dismissUndoNotice(notice.id)
    val sent = notice.transactionIds - restored
    if (sent.isNotEmpty()) undoSentDeletes(notice.budgetId, sent)
}

/** Undoes deletes that already reached Actual by reverting the change sets that deleted them, as Change history does. */
private suspend fun TransactionController.undoSentDeletes(
    budgetId: String,
    transactionIds: Set<String>,
) {
    val password = host.scheduleActionEncryptionPasswords[budgetId]
    val history = host.insights.loadChangeHistory(budgetId, password)
    val (message, kind) = revertDeleteSets(history, transactionIds) { host.insights.undoChange(budgetId, it, password) }
    showNotice(message, budgetId, kind)
}

/** Reverts each change set in [history] that deleted one of [transactionIds] through [undo], and says how it went. */
internal suspend fun revertDeleteSets(
    history: BudgetChangeHistory?,
    transactionIds: Set<String>,
    undo: suspend (changeId: String) -> UndoResult?,
): Pair<UiText, InlineMessageKind> {
    val sets =
        history
            ?.changes
            .orEmpty()
            .filter { set -> set.rows.any { it.dataset == TRANSACTIONS_FIELD && it.deleted && it.row in transactionIds } }
    val results = sets.mapNotNull { undo(it.id) }
    return when {
        sets.isEmpty() || results.size < sets.size -> uiText(Res.string.session_undo_change_failed) to InlineMessageKind.ERROR
        results.sumOf { it.reverted } == 0 -> uiText(Res.string.sync_history_undo_nothing) to InlineMessageKind.WARNING
        else -> uiText(Res.string.sync_history_undo_done) to InlineMessageKind.SUCCESS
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
            val waiting = error is LocalOperationConflictException
            val refused = if (waiting) Res.string.session_delete_review_first else Res.string.session_delete_failed
            host.reportTransactionWriteMessage(localStorageFailureMessage(error, uiText(refused)))
            host.loadLocalRecords(budgetId)
            false
        },
    )

internal suspend fun deleteTransactionSelection(
    mobileSession: TandemMobileSession,
    budgetId: String,
    transactionIds: Set<String>,
): Boolean = mobileSession.transactions.deleteTransactionsWithUndo(budgetId, transactionIds)
