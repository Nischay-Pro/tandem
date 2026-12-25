package app.tandemforactual.data.store

import androidx.room3.withWriteTransaction
import app.tandemforactual.data.database.OutboxOperationEntity

suspend fun LocalBudgetRepository.enqueueScheduleAction(original: LocalScheduleActionOutboxItem): OutboxOperationEntity {
    writeLock.requireWritable(original.budgetId)
    return database.withWriteTransaction {
        val item = original.copy(payloadJson = withCreatedIds(original.payloadJson))
        requireIdentifier(item.operationId, "operationId")
        requireIdentifier(item.budgetId, "budgetId")
        requireIdentifier(item.scheduleId, "scheduleId")
        requireIdentifier(item.action, "action")
        val active = withoutAnsweredChoices(activeScheduleActions(item), item)
        val existing = active.firstOrNull { it.action == item.action && it.patchJson == item.payloadJson }
        if (existing != null && existing.status in setOf("queued", "sending")) {
            existing
        } else {
            if (existing != null && !existing.changedSchedule()) throw LocalOperationConflictException()
            discardStaleDateConflict(active, item)
            insertScheduleAction(item)
        }.also { reconcilePostedBills(item.budgetId) }
    }
}

private suspend fun LocalBudgetRepository.activeScheduleActions(item: LocalScheduleActionOutboxItem): List<OutboxOperationEntity> =
    database
        .outboxDao()
        .findByRecordType(SCHEDULE_ACTION_RECORD_TYPE)
        .filter {
            it.budgetId == item.budgetId &&
                it.recordId == item.scheduleId &&
                it.status in setOf("queued", "sending", "uncertain", "conflict", "rejected")
        }

private fun OutboxOperationEntity.changedSchedule(): Boolean = status == "conflict" && lastErrorCode == "schedule_changed"

/** Discards a post or skip that conflicted because its schedule moved, once the new request is for the moved date. */
private suspend fun LocalBudgetRepository.discardStaleDateConflict(
    active: List<OutboxOperationEntity>,
    item: LocalScheduleActionOutboxItem,
) {
    val stale = active.firstOrNull { it.changedSchedule() && it.action == item.action && item.action in setOf("post", "skip") } ?: return
    val oldDate = scheduleActionExpectedDate(stale.patchJson)
    val refreshedDate = scheduleActionExpectedDate(item.payloadJson)
    if (oldDate.isNullOrBlank() || refreshedDate.isNullOrBlank() || oldDate == refreshedDate) {
        throw LocalOperationConflictException()
    }
    database.outboxDao().put(stale.copy(status = "discarded", updatedAtEpochMs = now()))
}

private suspend fun LocalBudgetRepository.insertScheduleAction(item: LocalScheduleActionOutboxItem): OutboxOperationEntity {
    val operation =
        OutboxOperationEntity(
            operationId = item.operationId,
            idempotencyKey = "schedule-action:${item.operationId}",
            budgetId = item.budgetId,
            recordType = SCHEDULE_ACTION_RECORD_TYPE,
            recordId = item.scheduleId,
            action = item.action,
            baseRevision = null,
            baseSnapshotJson = null,
            patchJson = item.payloadJson,
            optimisticJson = null,
            optimisticRecordDate = null,
            optimisticAccountId = null,
            optimisticCategoryId = null,
            optimisticPayeeId = null,
            optimisticAmountMinor = null,
            optimisticBudgetMonth = null,
            status = LocalWriteStatus.QUEUED.name.lowercase(),
            attemptCount = 0,
            serverOperationId = null,
            lastErrorCode = null,
            createdAtEpochMs = item.createdAtEpochMs,
            updatedAtEpochMs = now(),
        )
    database.outboxDao().insert(operation)
    return operation
}
