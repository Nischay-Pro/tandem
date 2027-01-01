package app.tandemforactual.data.store

import androidx.room3.withWriteTransaction
import app.tandemforactual.data.database.OutboxOperationEntity

internal fun LocalBudgetRepository.heldForReview(write: OutboxOperationEntity): OutboxOperationEntity {
    val code =
        if (write.recordType == TRANSACTION_RECORD_TYPE) write.lastErrorCode ?: SEND_INTERRUPTED else OPERATION_UNCERTAIN
    return write.copy(
        status = LocalWriteStatus.UNCERTAIN.name.lowercase(),
        lastErrorCode = code,
        serverOperationId = null,
        appliedAtEpochMs = null,
        updatedAtEpochMs = now(),
    )
}

/** Stores the ones held for review over their rows, before the only copy holding what they did is replaced. */
suspend fun LocalBudgetRepository.storeHeldForReview(writes: List<OutboxOperationEntity>) {
    database.withWriteTransaction {
        writes.filter { it.status == LocalWriteStatus.UNCERTAIN.name.lowercase() }.forEach { database.outboxDao().put(it) }
    }
}

/** Drops the queued refresh of a change now held for review, tried or not: it holds no change, so no history is kept. */
suspend fun LocalBudgetRepository.dropHeldRefresh(operationId: String) {
    database.outboxDao().deleteQueuedRow(operationId)
}

/** Holds for review each change marked done since [since] that [missing] says the copy in use has never seen. */
suspend fun LocalBudgetRepository.holdDoneWrites(
    budgetId: String,
    since: Long,
    missing: suspend (OutboxOperationEntity) -> Boolean,
): Int {
    val lost = budgetWrites(budgetId).filter { it.status == DONE && it.updatedAtEpochMs > since && missing(it) }
    storeHeldForReview(lost.map(::heldForReview))
    return lost.size
}

private const val OPERATION_UNCERTAIN = "operation_uncertain"
