package app.tandemforactual.data.store

import androidx.room3.withWriteTransaction
import app.tandemforactual.data.actual.createInput
import app.tandemforactual.data.database.OutboxDao
import app.tandemforactual.data.database.OutboxOperationEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/**
 * Null while the budget is read-only, so queued writes wait on this device until it's unlocked, and while something a
 * write may use is still waiting to be created, however late that create was queued.
 */
suspend fun LocalBudgetRepository.claimNextWrite(budgetId: String): OutboxOperationEntity? {
    requireIdentifier(budgetId, "budgetId")
    if (writeLock.reasonFor(budgetId) != null) return null
    return database.withWriteTransaction {
        val outbox = database.outboxDao()
        if (hasPendingRecordCreate(budgetId)) return@withWriteTransaction null
        val next = outbox.findNextQueued(budgetId) ?: return@withWriteTransaction null
        val claimTime = now()
        if (outbox.markSending(next.operationId, claimTime) != 1) {
            return@withWriteTransaction null
        }
        outbox.find(next.operationId)
    }
}

/**
 * Puts a sending write back in the queue. [appliedLocally] means the budget already holds it and only the upload is
 * left, so later edits must not merge into it and it can no longer be discarded.
 */
suspend fun LocalBudgetRepository.returnWriteToQueue(
    operationId: String,
    errorCode: String,
    appliedLocally: Boolean = false,
): OutboxOperationEntity =
    database.withWriteTransaction {
        requireIdentifier(errorCode, "errorCode")
        val outbox = database.outboxDao()
        val operation = outbox.find(operationId) ?: throw NoSuchElementException("Local write not found")
        if (operation.status != LocalWriteStatus.SENDING.name.lowercase()) {
            throw InvalidLocalWriteException("Only a sending write can be returned to the queue")
        }
        val queued =
            operation.copy(
                status = LocalWriteStatus.QUEUED.name.lowercase(),
                serverOperationId = operation.serverOperationId ?: operation.operationId.takeIf { appliedLocally },
                lastErrorCode = errorCode,
                updatedAtEpochMs = now(),
                appliedAtEpochMs = operation.appliedAtEpochMs ?: now().takeIf { appliedLocally },
            )
        outbox.put(queued)
        remapFinishedCreates(queued)
        outbox.find(operationId) ?: queued
    }

suspend fun LocalBudgetRepository.retryUncertainWrite(operationId: String): OutboxOperationEntity {
    requireWritableOperation(operationId)
    return database.withWriteTransaction {
        val outbox = database.outboxDao()
        val operation = outbox.find(operationId) ?: throw NoSuchElementException("Local write not found")
        if (operation.status != LocalWriteStatus.UNCERTAIN.name.lowercase()) {
            throw InvalidLocalWriteException("Only an uncertain write can be explicitly retried")
        }
        val queued =
            operation.copy(
                status = LocalWriteStatus.QUEUED.name.lowercase(),
                serverOperationId = operation.serverOperationId ?: operation.operationId,
                lastErrorCode = null,
                updatedAtEpochMs = now(),
            )
        outbox.put(queued)
        queued
    }
}

/**
 * Discards a write. [evenIfApplied] also drops one this device's copy already holds, for a copy that can never upload it;
 * [onlyUnsent] refuses a write that has been tried or may have reached Actual, checked as it is discarded.
 */
suspend fun LocalBudgetRepository.discardWrite(
    operationId: String,
    evenIfApplied: Boolean = false,
    onlyUnsent: Boolean = false,
): OutboxOperationEntity =
    database.withWriteTransaction {
        val outbox = database.outboxDao()
        val operation = outbox.find(operationId) ?: throw NoSuchElementException("Local write not found")
        if (operation.status !in WAITING_WRITE_STATUSES) {
            throw InvalidLocalWriteException("This write is not in a discardable state")
        }
        if (onlyUnsent && (operation.status != "queued" || operation.serverOperationId != null)) {
            throw InvalidLocalWriteException("This write was tried and can no longer be taken back")
        }
        if (!evenIfApplied && operation.status == "queued" && operation.serverOperationId != null) {
            throw InvalidLocalWriteException("This write is already in the budget and only waiting to upload")
        }
        val discarded =
            operation.copy(
                status = LocalWriteStatus.DISCARDED.name.lowercase(),
                lastErrorCode = "discarded-by-user",
                updatedAtEpochMs = now(),
            )
        outbox.put(discarded)
        if (operation.status != "uncertain") discardUndoBehind(operation)
        if (operation.recordType == SCHEDULE_ACTION_RECORD_TYPE) reconcilePostedBills(operation.budgetId)
        restoreRemoteOverlay(operation)
        reapplyNewestUnresolvedWrite(operation)
        discarded
    }

/** The undo each schedule action can have queued behind it, such as an unskip waiting on a skip. */
private val SCHEDULE_UNDO_ACTIONS = mapOf("skip" to "unskip", "post" to "unpost")

/**
 * Discards the waiting undo of a discarded schedule [action]: with the action gone there is nothing to take back, and
 * sending the undo would move the schedule back. An action whose result is unknown keeps its undo, since it may be applied.
 */
private suspend fun LocalBudgetRepository.discardUndoBehind(action: OutboxOperationEntity) {
    val undo = SCHEDULE_UNDO_ACTIONS[action.action]
    if (action.recordType != SCHEDULE_ACTION_RECORD_TYPE || undo == null) return
    val outbox = database.outboxDao()
    outbox
        .findByRecordType(SCHEDULE_ACTION_RECORD_TYPE)
        .filter { it.budgetId == action.budgetId && it.recordId == action.recordId && it.action == undo && it.status == "queued" }
        .forEach {
            outbox.put(
                it.copy(
                    status = LocalWriteStatus.DISCARDED.name.lowercase(),
                    lastErrorCode = "discarded-by-user",
                    updatedAtEpochMs = now(),
                ),
            )
        }
}

/** Puts a new record the user just discarded back in the queue, so deleting an unsent transaction can be undone. */
suspend fun LocalBudgetRepository.restoreDiscardedCreate(operationId: String): OutboxOperationEntity {
    requireWritableOperation(operationId)
    return database.withWriteTransaction {
        val outbox = database.outboxDao()
        val operation = outbox.findDiscardedCreate(operationId)
        if (outbox.findBlockingForRecord(operation.budgetId, operation.recordType, operation.recordId) != null) {
            throw LocalOperationConflictException()
        }
        val records = database.budgetRecordDao()
        val current = records.find(operation.budgetId, operation.recordType, operation.recordId)
        val request = operation.toWriteRequest()
        validateWriteBase(request, current)
        val restored =
            operation.copy(
                status = LocalWriteStatus.QUEUED.name.lowercase(),
                lastErrorCode = null,
                updatedAtEpochMs = now(),
            )
        outbox.put(restored)
        applyLocalOverlay(records, current, request)
        restored
    }
}

/**
 * Queues a rejected new transaction again, as a create Actual takes, and shows it again. The refusal wrote nothing, so
 * it can be changed or removed like any unsent one.
 */
suspend fun LocalBudgetRepository.retryRejectedCreate(operationId: String): OutboxOperationEntity {
    requireWritableOperation(operationId)
    return database.withWriteTransaction {
        val outbox = database.outboxDao()
        val operation = outbox.find(operationId) ?: throw NoSuchElementException("Local write not found")
        if (!operation.isRetryableRejectedCreate()) {
            throw InvalidLocalWriteException("Only a new transaction refused for its extra fields can be sent again")
        }
        val sent = createInput(Json.parseToJsonElement(operation.patchJson).jsonObject)
        val queued =
            operation.copy(
                patchJson = sent.retainingTeachMarkOf(operation.patchJson).toString(),
                status = LocalWriteStatus.QUEUED.name.lowercase(),
                serverOperationId = null,
                lastErrorCode = null,
                updatedAtEpochMs = now(),
            )
        outbox.put(queued)
        val records = database.budgetRecordDao()
        val current = records.find(operation.budgetId, operation.recordType, operation.recordId)
        applyLocalOverlay(records, current, queued.toWriteRequest())
        queued
    }
}

private suspend fun OutboxDao.findDiscardedCreate(operationId: String): OutboxOperationEntity {
    val operation = find(operationId) ?: throw NoSuchElementException("Local write not found")
    if (operation.status != LocalWriteStatus.DISCARDED.name.lowercase() || operation.action != LocalWriteAction.CREATE.name) {
        throw InvalidLocalWriteException("Only a discarded new record can be restored")
    }
    return operation
}

internal fun OutboxOperationEntity.toWriteRequest(): LocalWriteRequest =
    LocalWriteRequest(
        operationId = operationId,
        idempotencyKey = idempotencyKey,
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
                recordDate = optimisticRecordDate,
                accountId = optimisticAccountId,
                categoryId = optimisticCategoryId,
                payeeId = optimisticPayeeId,
                amountMinor = optimisticAmountMinor,
                budgetMonth = optimisticBudgetMonth,
            ).takeUnless { it == LocalRecordProjection(null, null, null, null, null, null) },
    )

/** Throws while the budget [operationId] belongs to is read-only, or while every budget is when it isn't found. */
internal suspend fun LocalBudgetRepository.requireWritableOperation(operationId: String) {
    val budgetId = database.outboxDao().find(operationId)?.budgetId
    if (budgetId == null) writeLock.requireWritable() else writeLock.requireWritable(budgetId)
}

/** False while the budget [operationId] belongs to is read-only, so the operation waits on this device. */
internal suspend fun LocalBudgetRepository.canSendOperation(operationId: String): Boolean {
    val budgetId = database.outboxDao().find(operationId)?.budgetId
    return if (budgetId == null) !writeLock.isLocked() else writeLock.reasonFor(budgetId) == null
}
