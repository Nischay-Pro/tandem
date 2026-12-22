package app.tandemforactual.data.store

import androidx.room3.withWriteTransaction
import app.tandemforactual.data.database.OutboxOperationEntity
import kotlinx.serialization.json.put

suspend fun LocalBudgetRepository.readScheduleActionQueue(): List<OutboxOperationEntity> {
    pruneTerminalWrites()
    return database
        .outboxDao()
        .findByRecordType(SCHEDULE_ACTION_RECORD_TYPE)
        .filter { it.status in setOf("queued", "sending", "uncertain", "conflict", "rejected") }
}

suspend fun LocalBudgetRepository.cancelQueuedScheduleAction(operationId: String): Boolean =
    database.withWriteTransaction {
        val outbox = database.outboxDao()
        val operation = outbox.find(operationId) ?: return@withWriteTransaction false
        if (operation.recordType != SCHEDULE_ACTION_RECORD_TYPE) return@withWriteTransaction false
        outbox.deleteQueuedOperation(operationId) == 1
    }

/** False while the budget is read-only, so the action waits on this device until it's unlocked. */
suspend fun LocalBudgetRepository.beginScheduleAction(operationId: String): Boolean {
    if (!canSendOperation(operationId)) return false
    return database.withWriteTransaction {
        val outbox = database.outboxDao()
        val operation = outbox.find(operationId) ?: return@withWriteTransaction false
        if (operation.recordType != SCHEDULE_ACTION_RECORD_TYPE || operation.status != "queued") {
            return@withWriteTransaction false
        }
        outbox.markSending(operationId, now()) == 1
    }
}

suspend fun LocalBudgetRepository.completeScheduleAction(operationId: String): OutboxOperationEntity =
    updateScheduleActionStatus(operationId, setOf("sending", "uncertain"), LocalWriteStatus.COMMITTED)

suspend fun LocalBudgetRepository.returnScheduleActionToQueue(
    operationId: String,
    errorCode: String,
): OutboxOperationEntity = updateScheduleActionStatus(operationId, setOf("sending"), LocalWriteStatus.QUEUED, errorCode)

suspend fun LocalBudgetRepository.markScheduleActionUncertain(
    operationId: String,
    errorCode: String,
): OutboxOperationEntity = updateScheduleActionStatus(operationId, setOf("sending"), LocalWriteStatus.UNCERTAIN, errorCode)

suspend fun LocalBudgetRepository.markScheduleActionConflict(
    operationId: String,
    errorCode: String,
): OutboxOperationEntity = updateScheduleActionStatus(operationId, setOf("sending"), LocalWriteStatus.CONFLICT, errorCode)

suspend fun LocalBudgetRepository.markScheduleActionRejected(
    operationId: String,
    errorCode: String,
): OutboxOperationEntity = updateScheduleActionStatus(operationId, setOf("queued", "sending"), LocalWriteStatus.REJECTED, errorCode)

suspend fun LocalBudgetRepository.retryScheduleActionCheck(operationId: String): OutboxOperationEntity {
    requireWritableOperation(operationId)
    return updateScheduleActionStatus(operationId, setOf("uncertain"), LocalWriteStatus.QUEUED)
}

/** Queues a refused schedule action again as made now, once the person chose it over what Actual has. */
suspend fun LocalBudgetRepository.sendRejectedScheduleActionAgain(operationId: String): OutboxOperationEntity {
    requireWritableOperation(operationId)
    return updateScheduleActionStatus(operationId, setOf("rejected"), LocalWriteStatus.QUEUED, madeAtEpochMs = now())
}

private suspend fun LocalBudgetRepository.updateScheduleActionStatus(
    operationId: String,
    fromStatuses: Set<String>,
    status: LocalWriteStatus,
    errorCode: String? = null,
    madeAtEpochMs: Long? = null,
): OutboxOperationEntity =
    database.withWriteTransaction {
        val outbox = database.outboxDao()
        val operation = outbox.find(operationId) ?: throw NoSuchElementException("Schedule action not found")
        if (operation.recordType != SCHEDULE_ACTION_RECORD_TYPE || operation.status !in fromStatuses) {
            throw InvalidLocalWriteException("This schedule action cannot move to the requested state")
        }
        val updated =
            operation.copy(
                status = status.name.lowercase(),
                serverOperationId = if (status == LocalWriteStatus.COMMITTED) operation.operationId else operation.serverOperationId,
                lastErrorCode = errorCode,
                createdAtEpochMs = madeAtEpochMs ?: operation.createdAtEpochMs,
                updatedAtEpochMs = now(),
            )
        outbox.put(updated)
        updated
    }
