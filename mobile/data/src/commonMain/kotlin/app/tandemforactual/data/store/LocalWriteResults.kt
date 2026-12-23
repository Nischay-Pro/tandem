package app.tandemforactual.data.store

import androidx.room3.withWriteTransaction
import app.tandemforactual.data.database.OutboxOperationEntity

suspend fun LocalBudgetRepository.markWriteUncertain(
    operationId: String,
    errorCode: String,
): OutboxOperationEntity = updateOperationStatus(operationId, LocalWriteStatus.UNCERTAIN, errorCode)

suspend fun LocalBudgetRepository.markWriteRejected(
    operationId: String,
    errorCode: String,
): OutboxOperationEntity =
    database.withWriteTransaction {
        requireIdentifier(errorCode, "errorCode")
        val outbox = database.outboxDao()
        val operation = outbox.find(operationId) ?: throw NoSuchElementException("Local write not found")
        requireInFlight(operation)
        val rejected =
            operation.copy(
                status = LocalWriteStatus.REJECTED.name.lowercase(),
                lastErrorCode = errorCode,
                updatedAtEpochMs = now(),
            )
        outbox.put(rejected)
        restoreRemoteOverlay(operation)
        reapplyNewestUnresolvedWrite(operation)
        rejected
    }

suspend fun LocalBudgetRepository.markWriteConflict(
    operationId: String,
    errorCode: String,
    remoteRecord: RemoteBudgetRecord?,
): OutboxOperationEntity =
    database.withWriteTransaction {
        requireIdentifier(errorCode, "errorCode")
        val outbox = database.outboxDao()
        val operation = outbox.find(operationId) ?: throw NoSuchElementException("Local write not found")
        requireInFlight(operation)
        if (remoteRecord != null) {
            validateRemoteRecord(remoteRecord, operation.budgetId)
            if (remoteRecord.recordType != operation.recordType || remoteRecord.recordId != operation.recordId) {
                throw InvalidLocalWriteException("A conflict returned a different record")
            }
            applyRemoteUpsert(remoteRecord)
        } else {
            val generation =
                database
                    .budgetSyncStateDao()
                    .find(operation.budgetId)
                    ?.generation
                    .orEmpty()
            applyRemoteDelete(
                BudgetChange.Delete(operation.budgetId, operation.recordType, operation.recordId, revision = null),
                generation,
            )
            settleTransferPartner(operation, generation)
        }
        val updated =
            operation.copy(
                status = LocalWriteStatus.CONFLICT.name.lowercase(),
                lastErrorCode = errorCode,
                updatedAtEpochMs = now(),
            )
        outbox.put(updated)
        updated
    }

suspend fun LocalBudgetRepository.markWriteCommitted(
    operationId: String,
    remoteRecord: RemoteBudgetRecord?,
): OutboxOperationEntity =
    database.withWriteTransaction {
        val outbox = database.outboxDao()
        val operation = outbox.find(operationId) ?: throw NoSuchElementException("Local write not found")
        requireInFlight(operation)
        if (operation.action == LocalWriteAction.DELETE.name) {
            if (remoteRecord != null) {
                throw InvalidLocalWriteException("A committed delete cannot return a live record")
            }
            val generation =
                database
                    .budgetSyncStateDao()
                    .find(operation.budgetId)
                    ?.generation
                    .orEmpty()
            applyRemoteDelete(
                BudgetChange.Delete(operation.budgetId, operation.recordType, operation.recordId, revision = null),
                generation,
            )
            settleTransferPartner(operation, generation)
        } else {
            if (remoteRecord == null) {
                throw InvalidLocalWriteException("A committed create or update must return a live record")
            }
            validateRemoteRecord(remoteRecord, operation.budgetId)
            if (remoteRecord.recordType != operation.recordType || remoteRecord.recordId != operation.recordId) {
                throw InvalidLocalWriteException("A committed write returned a different record")
            }
            database.budgetRecordDao().put(remoteRecord.toEntity(localJson = null, localDeleted = false))
        }
        database.budgetRecordDao().clearLocalOverlay(
            operation.budgetId,
            operation.recordType,
            operation.recordId,
        )
        clearSyntheticSplitChildren(
            database.budgetRecordDao(),
            operation.budgetId,
            operation.recordType,
            operation.recordId,
            remoteRecord?.bodyJson,
        )
        if (operation.recordType == TRANSACTION_RECORD_TYPE) settleTransferSides(operation.budgetId, operation.recordId)
        val updated =
            operation.copy(
                status = LocalWriteStatus.COMMITTED.name.lowercase(),
                serverOperationId = operation.serverOperationId ?: operation.operationId,
                lastErrorCode = null,
                updatedAtEpochMs = now(),
                appliedAtEpochMs =
                    operation.appliedAtEpochMs ?: now().takeIf {
                        operation.status == LocalWriteStatus.SENDING.name.lowercase() && operation.serverOperationId == null
                    },
            )
        outbox.put(updated)
        reapplyNewestUnresolvedWrite(operation)
        updated
    }

internal suspend fun LocalBudgetRepository.reapplyNewestUnresolvedWrite(operation: OutboxOperationEntity) {
    val newer =
        database.outboxDao().findNewestUnresolvedForRecord(operation.budgetId, operation.recordType, operation.recordId)
            ?: return
    val records = database.budgetRecordDao()
    val current = records.find(operation.budgetId, operation.recordType, operation.recordId) ?: return
    applyLocalOverlay(records, current, newer.toWriteRequest())
}

private suspend fun LocalBudgetRepository.updateOperationStatus(
    operationId: String,
    status: LocalWriteStatus,
    errorCode: String,
): OutboxOperationEntity =
    database.withWriteTransaction {
        requireIdentifier(errorCode, "errorCode")
        val outbox = database.outboxDao()
        val operation = outbox.find(operationId) ?: throw NoSuchElementException("Local write not found")
        requireInFlight(operation)
        val updated =
            operation.copy(
                status = status.name.lowercase(),
                lastErrorCode = errorCode,
                updatedAtEpochMs = now(),
            )
        outbox.put(updated)
        updated
    }

internal suspend fun LocalBudgetRepository.restoreRemoteOverlay(operation: OutboxOperationEntity) {
    val records = database.budgetRecordDao()
    val current = records.find(operation.budgetId, operation.recordType, operation.recordId)
    if (current != null) {
        records.put(current.restoredFromRemote())
    }
    restoreSplitChildOverlays(records, operation.budgetId, operation.recordType, operation.recordId)
    restoreTransferPartner(operation)
    restoreTransferSides(operation)
}

private fun LocalBudgetRepository.requireInFlight(operation: OutboxOperationEntity) {
    if (operation.status != "sending" && operation.status != "uncertain") {
        throw InvalidLocalWriteException("Only sending or uncertain writes can be finalized")
    }
}
