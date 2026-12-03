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
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.UndoNotice
import app.tandemforactual.ui.core.session.localStorageFailureMessage
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.UNSYNCED_TRANSACTION_WRITE_STATUSES
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException

private const val DISCARDED_BY_USER = "discarded-by-user"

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
                message = if (deleted.size == 1) "Transaction deleted" else "${formatInteger(deleted.size)} transactions deleted",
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
                "Already synced, so it can’t be undone here. Change history can still undo it.",
                notice.budgetId,
                emptySet(),
                openRoute = AppRoute.CHANGE_HISTORY,
            )
        }
}

/** "Undo" while the notice can undo its change, or the screen to go to when it can't. */
internal fun undoNoticeActionLabel(notice: UndoNotice): String? =
    when {
        notice.transactionIds.isNotEmpty() || notice.undo != null -> "Undo"
        else -> notice.openRoute?.title
    }

private suspend fun restoreDeletedTransaction(
    localRepository: LocalBudgetRepository,
    budgetId: String,
    transactionId: String,
): Boolean {
    val write = restorableDelete(localRepository, budgetId, transactionId) ?: return false
    return try {
        if (write.action == LocalWriteAction.CREATE.name) {
            localRepository.restoreDiscardedCreate(write.operationId)
        } else {
            localRepository.discardWrite(write.operationId)
        }
        true
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        false
    }
}

/** The write that undoing a delete reverses: the queued delete, or the unsent new transaction the delete discarded. */
private suspend fun restorableDelete(
    localRepository: LocalBudgetRepository,
    budgetId: String,
    transactionId: String,
): OutboxOperationEntity? {
    val writes = localRepository.readPendingWrites(budgetId).filter { it.recordType == "transaction" && it.recordId == transactionId }
    return writes.lastOrNull { it.action == LocalWriteAction.DELETE.name && it.status == "queued" }
        ?: writes.lastOrNull {
            it.action == LocalWriteAction.CREATE.name && it.status == "discarded" && it.lastErrorCode == DISCARDED_BY_USER
        }
}

internal suspend fun TransactionController.deleteTransaction(
    budgetId: String,
    transactionId: String,
    group: String? = null,
): Boolean {
    host.reportTransactionWriteMessage(null)
    if (host.refuseWriteInReadOnlyMode()) return false
    if (!host.isCurrentIdentityCacheOwner()) {
        host.reportTransactionWriteMessage("Sign in to the server and account that own this budget before deleting a transaction.")
        return false
    }
    val localRepository = host.repository
    if (localRepository == null) {
        host.reportTransactionWriteMessage("Budget data isn’t available on this device. Reopen the budget and try again.")
        return false
    }
    val pendingForRecord =
        localRepository
            .readPendingWrites(budgetId)
            .filter {
                it.recordType == "transaction" && it.recordId == transactionId && it.status in UNSYNCED_TRANSACTION_WRITE_STATUSES
            }.maxByOrNull { it.updatedAtEpochMs }
    if (pendingForRecord?.action == LocalWriteAction.CREATE.name && pendingForRecord.status == "queued") {
        return discardQueuedTransactionCreate(localRepository, budgetId, pendingForRecord)
    }
    if (pendingForRecord != null && pendingForRecord.status != "queued") {
        host.reportTransactionWriteMessage("Open Pending Changes to review this transaction before deleting it.")
        return false
    }
    val current = localRepository.findRecord(budgetId, "transaction", transactionId)
    val baseJson = current?.remoteJson
    val revision = current?.remoteRevision
    if (current == null || current.remoteDeleted || baseJson == null || revision.isNullOrBlank()) {
        host.reportTransactionWriteMessage("This transaction isn’t up to date. Sync the budget before deleting it.")
        return false
    }
    return enqueueTransactionDelete(localRepository, budgetId, transactionId, revision, baseJson, group)
}

private suspend fun TransactionController.discardQueuedTransactionCreate(
    localRepository: LocalBudgetRepository,
    budgetId: String,
    pendingForRecord: OutboxOperationEntity,
): Boolean {
    host.markSavingTransaction(true)
    try {
        localRepository.discardWrite(pendingForRecord.operationId)
        host.reportTransactionWriteMessage(null)
        host.loadLocalRecords(budgetId)
        return true
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        host.reportTransactionWriteMessage(
            localStorageFailureMessage(
                error,
                "Tandem couldn’t remove this transaction. Open Pending Changes to check it.",
            ),
        )
        host.loadLocalRecords(budgetId)
        return false
    } finally {
        host.markSavingTransaction(false)
    }
}

private suspend fun TransactionController.enqueueTransactionDelete(
    localRepository: LocalBudgetRepository,
    budgetId: String,
    transactionId: String,
    revision: String,
    baseJson: String,
    group: String?,
): Boolean {
    host.markSavingTransaction(true)
    try {
        val operationId = Uuid.random().toString()
        localRepository.enqueueWrite(
            LocalWriteRequest(
                operationId = operationId,
                idempotencyKey = group?.let { bulkIdempotencyKey(it, operationId) } ?: operationId,
                budgetId = budgetId,
                recordType = "transaction",
                recordId = transactionId,
                action = LocalWriteAction.DELETE,
                baseRevision = revision,
                baseSnapshotJson = baseJson,
                patchJson = "{}",
                optimisticJson = null,
                createdAtEpochMs = host.nowEpochMillis(),
                optimisticProjection = null,
            ),
        )
        host.reportTransactionWriteMessage(null)
        host.loadLocalRecords(budgetId)
        return true
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        host.reportTransactionWriteMessage(
            localStorageFailureMessage(
                error,
                "Tandem couldn’t delete this transaction. Open Pending Changes to check it.",
            ),
        )
        host.loadLocalRecords(budgetId)
        return false
    } finally {
        host.markSavingTransaction(false)
    }
}

internal suspend fun deleteTransactionSelection(
    mobileSession: TandemMobileSession,
    budgetId: String,
    transactionIds: Set<String>,
): Boolean = mobileSession.transactions.deleteTransactionsWithUndo(budgetId, transactionIds)
