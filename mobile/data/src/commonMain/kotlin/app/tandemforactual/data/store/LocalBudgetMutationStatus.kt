package app.tandemforactual.data.store

import androidx.room3.withWriteTransaction
import app.tandemforactual.data.database.OutboxOperationEntity
import kotlinx.serialization.json.put

/** False while the budget is read-only, so the mutation waits on this device until it's unlocked. */
suspend fun LocalBudgetRepository.beginBudgetMutation(operationId: String): Boolean {
    requireIdentifier(operationId, "operationId")
    if (!canSendOperation(operationId)) return false
    return database.withWriteTransaction {
        val outbox = database.outboxDao()
        val operation = outbox.find(operationId) ?: return@withWriteTransaction false
        if (operation.recordType != BUDGET_MUTATION_RECORD_TYPE || operation.status != "queued") {
            return@withWriteTransaction false
        }
        outbox.markSending(operationId, now()) == 1
    }
}

/** Drops a budget mutation that hasn't been sent yet; false once it has, or when there's no such mutation. */
suspend fun LocalBudgetRepository.cancelQueuedBudgetMutation(operationId: String): Boolean =
    database.withWriteTransaction {
        val outbox = database.outboxDao()
        val operation = outbox.find(operationId) ?: return@withWriteTransaction false
        operation.recordType == BUDGET_MUTATION_RECORD_TYPE && outbox.deleteQueuedOperation(operationId) == 1
    }

suspend fun LocalBudgetRepository.completeBudgetMutation(operationId: String): OutboxOperationEntity =
    updateBudgetMutationStatus(
        operationId = operationId,
        fromStatuses = setOf("sending"),
        status = LocalWriteStatus.COMMITTED,
    )

suspend fun LocalBudgetRepository.completeBudgetMutationAfterConfirmation(operationId: String): OutboxOperationEntity =
    updateBudgetMutationStatus(
        operationId = operationId,
        fromStatuses = setOf("sending", "uncertain", "conflict", "rejected"),
        status = LocalWriteStatus.COMMITTED,
    )

suspend fun LocalBudgetRepository.markBudgetMutationUncertain(
    operationId: String,
    errorCode: String,
): OutboxOperationEntity =
    updateBudgetMutationStatus(
        operationId = operationId,
        fromStatuses = setOf("sending"),
        status = LocalWriteStatus.UNCERTAIN,
        errorCode = errorCode,
    )

suspend fun LocalBudgetRepository.markBudgetMutationConflict(
    operationId: String,
    errorCode: String,
): OutboxOperationEntity =
    updateBudgetMutationStatus(
        operationId = operationId,
        fromStatuses = setOf("sending"),
        status = LocalWriteStatus.CONFLICT,
        errorCode = errorCode,
    )

suspend fun LocalBudgetRepository.markBudgetMutationRejected(
    operationId: String,
    errorCode: String,
): OutboxOperationEntity =
    updateBudgetMutationStatus(
        operationId = operationId,
        fromStatuses = setOf("sending"),
        status = LocalWriteStatus.REJECTED,
        errorCode = errorCode,
    )

/** With [keepsCutOffMark], a send cut off earlier stays marked: failing again doesn't show it never left. */
suspend fun LocalBudgetRepository.returnBudgetMutationToQueue(
    operationId: String,
    errorCode: String,
    keepsCutOffMark: Boolean = false,
): OutboxOperationEntity =
    updateBudgetMutationStatus(
        operationId = operationId,
        fromStatuses = setOf("sending"),
        status = LocalWriteStatus.QUEUED,
        errorCode = errorCode,
        keepsCutOffMark = keepsCutOffMark,
    )

/** Marks an edit queued again although no copy can say whether Actual has it, so a refusal of it can say that. */
suspend fun LocalBudgetRepository.markSentAgainUnsure(operationId: String) {
    database.withWriteTransaction {
        val outbox = database.outboxDao()
        outbox.find(operationId)?.takeIf { it.status == "queued" }?.let {
            outbox.put(it.copy(lastErrorCode = SENT_AGAIN_UNSURE))
        }
    }
}

/** With [savedOnDevice], the device's copy has the edit, so it stays marked as one Actual may have. */
suspend fun LocalBudgetRepository.retryBudgetMutationAfterReview(
    operationId: String,
    savedOnDevice: Boolean = false,
): OutboxOperationEntity {
    requireWritableOperation(operationId)
    return updateBudgetMutationStatus(
        operationId = operationId,
        fromStatuses = setOf("uncertain", "conflict"),
        status = LocalWriteStatus.QUEUED,
        errorCode = SEND_INTERRUPTED.takeIf { savedOnDevice },
    )
}

private suspend fun LocalBudgetRepository.updateBudgetMutationStatus(
    operationId: String,
    fromStatuses: Set<String>,
    status: LocalWriteStatus,
    errorCode: String? = null,
    keepsCutOffMark: Boolean = false,
): OutboxOperationEntity =
    database.withWriteTransaction {
        requireIdentifier(operationId, "operationId")
        errorCode?.let { requireIdentifier(it, "errorCode") }
        val outbox = database.outboxDao()
        val operation = outbox.find(operationId) ?: throw NoSuchElementException("Budget mutation not found")
        if (operation.recordType != BUDGET_MUTATION_RECORD_TYPE || operation.status !in fromStatuses) {
            throw InvalidLocalWriteException("This budget mutation cannot move to the requested state")
        }
        val code = operation.lastErrorCode.takeIf { keepsCutOffMark && it in KEPT_MARKS } ?: errorCode
        // Refused after it was sent again unsure: a server operation on a refused edit says Actual may already have it.
        val refusedUnsure = status in REFUSED && operation.lastErrorCode == SENT_AGAIN_UNSURE
        val inActual = status == LocalWriteStatus.COMMITTED || refusedUnsure
        val updated =
            operation.copy(
                status = status.name.lowercase(),
                serverOperationId = if (inActual) operation.operationId else operation.serverOperationId,
                lastErrorCode = code,
                updatedAtEpochMs = if (code == SEND_INTERRUPTED) operation.updatedAtEpochMs else now(),
            )
        outbox.put(updated)
        updated
    }

private const val SENT_AGAIN_UNSURE = "sent-again-unsure"

private val KEPT_MARKS = setOf(SEND_INTERRUPTED, SENT_AGAIN_UNSURE)

private val REFUSED = setOf(LocalWriteStatus.REJECTED, LocalWriteStatus.CONFLICT)
