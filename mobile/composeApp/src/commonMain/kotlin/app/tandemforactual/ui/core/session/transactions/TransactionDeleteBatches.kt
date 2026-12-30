package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.bulkIdempotencyKey
import app.tandemforactual.data.store.enqueueWrites
import app.tandemforactual.data.store.findRecordsByIds
import app.tandemforactual.data.store.readPendingWritesFor
import app.tandemforactual.ui.core.BULK_BATCH_SIZE
import app.tandemforactual.ui.core.EMPTY_JSON_OBJECT
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.state.UNSYNCED_TRANSACTION_WRITE_STATUSES
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_bulk_delete_rest_left
import app.tandemforactual.ui.generated.resources.session_bulk_message_left_out
import app.tandemforactual.ui.generated.resources.session_bulk_transaction_count
import app.tandemforactual.ui.generated.resources.session_delete_transaction_wrong_account
import app.tandemforactual.ui.generated.resources.session_transactions_deleted
import kotlin.uuid.Uuid

/** Deletes [ids] a batch at a time, in order, and returns the ones deleted; it stops at the first that can't be. */
internal suspend fun TransactionController.deleteInBatches(
    budgetId: String,
    ids: List<String>,
    group: String?,
    progress: BulkProgress,
    discardedCreates: MutableMap<String, String>,
): Set<String> {
    val deleted = LinkedHashSet<String>()
    val chunks = ids.chunked(BULK_BATCH_SIZE)
    var next = 0
    var ok = true
    while (ok && next < chunks.size && !stopped(progress, deleted.isNotEmpty())) {
        progress.step(deleted.size)
        val chunk = chunks[next++]
        val done = deleteChunk(budgetId, chunk, group, discardedCreates)
        deleted += done
        ok = done.size == chunk.size
    }
    return deleted
}

/** Whether the run was cancelled, or, once something was deleted, read-only mode came on. */
private fun TransactionController.stopped(
    progress: BulkProgress,
    started: Boolean,
): Boolean = progress.cancelled || (started && host.refuseWriteInReadOnlyMode())

private suspend fun TransactionController.deleteChunk(
    budgetId: String,
    chunk: List<String>,
    group: String?,
    discardedCreates: MutableMap<String, String>,
): List<String> {
    // A batch that can't be read goes one at a time, which says why.
    val together = group != null && chunk.size > 1 && recoverExpected({ enqueueCleanDeletes(budgetId, chunk, group) }, { false })
    if (together) return chunk
    val done = ArrayList<String>()
    for (id in chunk) {
        if (!deleteTransaction(budgetId, id, group) { discardedCreates[id] = it }) break
        done += id
    }
    return done
}

/** Queues the deletes of [chunk] in one transaction when every one is plainly a synced transaction with nothing waiting. */
private suspend fun TransactionController.enqueueCleanDeletes(
    budgetId: String,
    chunk: List<String>,
    group: String,
): Boolean {
    val repository = host.repository ?: return false
    if (refuseTransactionWrite(uiText(Res.string.session_delete_transaction_wrong_account))) return false
    val waiting =
        repository.readPendingWritesFor(budgetId, TRANSACTION_RECORD, chunk).any {
            it.status in
                UNSYNCED_TRANSACTION_WRITE_STATUSES
        }
    if (waiting) return false
    val records = repository.findRecordsByIds(budgetId, TRANSACTION_RECORD, chunk).associateBy { it.recordId }
    val requests =
        chunk.map { id ->
            val current = records[id]?.takeUnless { it.remoteDeleted }
            val baseJson = current?.remoteJson
            val revision = current?.remoteRevision?.takeUnless { it.isBlank() }
            if (baseJson == null || revision == null) return false
            deleteRequest(budgetId, id, revision, baseJson, group)
        }
    return savingTransaction({ repository.enqueueWrites(requests).isNotEmpty() }, { false })
}

internal fun TransactionController.deleteRequest(
    budgetId: String,
    transactionId: String,
    revision: String,
    baseJson: String,
    group: String?,
): LocalWriteRequest {
    val operationId = Uuid.random().toString()
    return LocalWriteRequest(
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
    )
}

/** What the notice says about [count] deleted transactions, and about the rest when [done] of [total] deletes ran. */
internal fun deletedMessage(
    count: Int,
    done: Int,
    total: Int,
    progress: BulkProgress,
    waiting: Int,
): UiText {
    val stopped = progress.stopped(pluralUiText(Res.plurals.session_transactions_deleted, count, formatInteger(count)), done)
    val deleted = if (progress.cancelled || done == total) stopped else uiText(Res.string.session_bulk_delete_rest_left, stopped)
    if (waiting == 0) return deleted
    val left = pluralUiText(Res.plurals.session_bulk_transaction_count, waiting, formatInteger(waiting))
    return uiText(Res.string.session_bulk_message_left_out, deleted, left)
}
