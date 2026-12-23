package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

internal suspend fun LocalBudgetRepository.validateWriteBase(
    request: LocalWriteRequest,
    current: BudgetRecordEntity?,
) {
    refuseWaitingRecord(request, current)
    val problem =
        when {
            request.action == LocalWriteAction.CREATE -> {
                "A record with this ID already exists".takeIf { current != null && !current.remoteDeleted && current.remoteJson != null }
            }

            current != null && !current.remoteDeleted && current.remoteJson == null && current.localJson != null -> {
                throw WaitingPostedBillException()
            }

            current == null || current.remoteDeleted || current.remoteJson == null -> {
                "A remote base record is required for this write"
            }

            current.remoteRevision != request.baseRevision -> {
                "The cached transaction has changed"
            }

            else -> {
                null
            }
        }
    if (problem != null) throw InvalidLocalWriteException(problem)
}

/** Refuses a change to a transaction that only exists as part of a waiting change: a posted bill's, or a transfer's other side. */
private suspend fun LocalBudgetRepository.refuseWaitingRecord(
    request: LocalWriteRequest,
    current: BudgetRecordEntity?,
) {
    if (request.action == LocalWriteAction.CREATE || current == null) return
    waitingTransferSideOf(current)?.let { throw it }
    if (!current.remoteDeleted && current.remoteJson == null && current.localJson != null) throw WaitingPostedBillException()
}

internal fun LocalBudgetRepository.validateWriteRequest(request: LocalWriteRequest) {
    requireIdentifier(request.operationId, "operationId")
    requireIdentifier(request.idempotencyKey, "idempotencyKey")
    requireIdentifier(request.budgetId, "budgetId")
    requireIdentifier(request.recordType, "recordType")
    requireIdentifier(request.recordId, "recordId")
    validateJsonObject(request.patchJson, "patchJson")
    when (request.action) {
        LocalWriteAction.CREATE -> validateCreate(request)
        LocalWriteAction.UPDATE -> validateUpdate(request)
        LocalWriteAction.DELETE -> validateDelete(request)
    }
}

private fun LocalBudgetRepository.validateCreate(request: LocalWriteRequest) {
    if (request.baseRevision != null || request.baseSnapshotJson != null) {
        throw InvalidLocalWriteException("Creates cannot include a remote base")
    }
    validateJsonObject(request.optimisticJson, "optimisticJson")
    requireOptimisticProjection(request)
}

private fun LocalBudgetRepository.validateUpdate(request: LocalWriteRequest) {
    requireIdentifier(request.baseRevision, "baseRevision")
    validateJsonObject(request.baseSnapshotJson, "baseSnapshotJson")
    validateJsonObject(request.optimisticJson, "optimisticJson")
    requireOptimisticProjection(request)
}

private fun LocalBudgetRepository.validateDelete(request: LocalWriteRequest) {
    requireIdentifier(request.baseRevision, "baseRevision")
    validateJsonObject(request.baseSnapshotJson, "baseSnapshotJson")
    if (request.optimisticJson != null) {
        throw InvalidLocalWriteException("Deletes cannot include an optimistic record")
    }
    if (request.optimisticProjection != null) {
        throw InvalidLocalWriteException("Deletes cannot include an optimistic projection")
    }
}

private fun LocalBudgetRepository.requireOptimisticProjection(request: LocalWriteRequest) {
    if (request.optimisticProjection == null) {
        throw InvalidLocalWriteException("Creates and updates require an optimistic index projection")
    }
}

internal fun LocalBudgetRepository.validateJsonObject(
    value: String?,
    name: String,
): JsonObject {
    if (value == null) {
        throw InvalidLocalWriteException("$name is required")
    }
    return try {
        Json.parseToJsonElement(value).jsonObject
    } catch (error: IllegalArgumentException) {
        throw InvalidLocalWriteException("$name must contain a JSON object", error)
    }
}

internal fun LocalBudgetRepository.requireIdentifier(
    value: String?,
    name: String,
) {
    if (value.isNullOrBlank() || value != value.trim()) {
        throw InvalidLocalWriteException("$name must be a non-empty, trimmed value")
    }
}

internal fun LocalBudgetRepository.matchesRequest(
    operation: OutboxOperationEntity,
    request: LocalWriteRequest,
): Boolean {
    val projection = request.optimisticProjection
    return listOf(
        operation.operationId to request.operationId,
        operation.budgetId to request.budgetId,
        operation.recordType to request.recordType,
        operation.recordId to request.recordId,
        operation.action to request.action.name,
        operation.baseRevision to request.baseRevision,
        operation.baseSnapshotJson to request.baseSnapshotJson,
        operation.patchJson to request.patchJson,
        operation.optimisticJson to request.optimisticJson,
        operation.optimisticRecordDate to projection?.recordDate,
        operation.optimisticAccountId to projection?.accountId,
        operation.optimisticCategoryId to projection?.categoryId,
        operation.optimisticPayeeId to projection?.payeeId,
        operation.optimisticAmountMinor to projection?.amountMinor,
        operation.optimisticBudgetMonth to projection?.budgetMonth,
    ).all { (stored, requested) -> stored == requested }
}

internal fun LocalWriteRequest.toEntity(): OutboxOperationEntity =
    OutboxOperationEntity(
        operationId = operationId,
        idempotencyKey = idempotencyKey,
        budgetId = budgetId,
        recordType = recordType,
        recordId = recordId,
        action = action.name,
        baseRevision = baseRevision,
        baseSnapshotJson = baseSnapshotJson,
        patchJson = patchJson,
        optimisticJson = optimisticJson,
        optimisticRecordDate = optimisticProjection?.recordDate,
        optimisticAccountId = optimisticProjection?.accountId,
        optimisticCategoryId = optimisticProjection?.categoryId,
        optimisticPayeeId = optimisticProjection?.payeeId,
        optimisticAmountMinor = optimisticProjection?.amountMinor,
        optimisticBudgetMonth = optimisticProjection?.budgetMonth,
        status = LocalWriteStatus.QUEUED.name.lowercase(),
        attemptCount = 0,
        serverOperationId = null,
        lastErrorCode = null,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = createdAtEpochMs,
    )
