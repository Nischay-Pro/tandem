package app.tandemforactual.data.store

import androidx.room3.withWriteTransaction
import app.tandemforactual.data.database.OutboxOperationEntity

suspend fun LocalBudgetRepository.enqueueWrite(request: LocalWriteRequest): EnqueuedLocalWrite {
    writeLock.requireWritable(request.budgetId)
    validateWriteRequest(request)
    return database.withWriteTransaction { enqueueWriteInTransaction(request, createdIdsFor(listOf(request))) }
}

suspend fun LocalBudgetRepository.enqueueWrites(requests: List<LocalWriteRequest>): List<EnqueuedLocalWrite> {
    requests.forEach { writeLock.requireWritable(it.budgetId) }
    requests.forEach(::validateWriteRequest)
    require(requests.map { it.operationId }.distinct().size == requests.size) { "operation IDs must be unique" }
    require(requests.map { Triple(it.budgetId, it.recordType, it.recordId) }.distinct().size == requests.size) {
        "a batch can contain only one write per record"
    }
    return database.withWriteTransaction {
        val created = createdIdsFor(requests)
        requests.map { request -> enqueueWriteInTransaction(request, created) }
    }
}

private suspend fun LocalBudgetRepository.enqueueWriteInTransaction(
    original: LocalWriteRequest,
    created: Map<String, String>,
): EnqueuedLocalWrite {
    val request = original.withCreatedIds(created)
    val replayed = replayedWrite(request)
    if (replayed != null) return replayed
    request.replacesRejectedOperationId?.let { discardReplacedCreate(it, request.budgetId) }
    val records = database.budgetRecordDao()
    val current = records.find(request.budgetId, request.recordType, request.recordId)
    validateWriteBase(request, current)
    settlePartDeletes(request)
    val mergeableQueued = database.outboxDao().findMergeableQueuedForRecord(request.budgetId, request.recordType, request.recordId)
    val resolvedConflict = resolvedConflictFor(request, mergeableQueued)
    val enqueued = if (mergeableQueued != null) consolidateWrite(request, mergeableQueued) else insertWrite(request, resolvedConflict)
    applyLocalOverlay(records, current, request)
    return enqueued
}

private suspend fun LocalBudgetRepository.replayedWrite(request: LocalWriteRequest): EnqueuedLocalWrite? {
    val outbox = database.outboxDao()
    val existing = outbox.findByIdempotencyKey(request.idempotencyKey)
    val conflicting = if (existing != null) !matchesRequest(existing, request) else outbox.find(request.operationId) != null
    if (conflicting) throw LocalIdempotencyConflictException()
    return existing?.let { EnqueuedLocalWrite(it, replayed = true, replacedUnsent = false) }
}

private suspend fun LocalBudgetRepository.resolvedConflictFor(
    request: LocalWriteRequest,
    mergeableQueued: OutboxOperationEntity?,
): OutboxOperationEntity? {
    val blocker = database.outboxDao().findBlockingForRecord(request.budgetId, request.recordType, request.recordId)
    val resolvedConflict = blocker?.takeIf { it.isResolvedBy(request) }
    val blocked = request.supersedesConflictOperationId != null || blocker?.blocksBeside(mergeableQueued) == true
    if (resolvedConflict == null && blocked) throw LocalOperationConflictException()
    return resolvedConflict
}

private fun OutboxOperationEntity.isResolvedBy(request: LocalWriteRequest): Boolean =
    status == LocalWriteStatus.CONFLICT.name.lowercase() &&
        operationId == request.supersedesConflictOperationId &&
        request.action != LocalWriteAction.CREATE

private fun OutboxOperationEntity.blocksBeside(mergeableQueued: OutboxOperationEntity?): Boolean {
    val onlyUploading = status == LocalWriteStatus.QUEUED.name.lowercase() && serverOperationId != null
    return operationId != mergeableQueued?.operationId && !onlyUploading
}

private suspend fun LocalBudgetRepository.consolidateWrite(
    request: LocalWriteRequest,
    queued: OutboxOperationEntity,
): EnqueuedLocalWrite {
    if (!queued.consolidates(request.action)) throw LocalOperationConflictException()
    val supersededKey = supersededKeyFor(request, queued)
    if (supersededKey != null) return supersedeQueued(request, queued, supersededKey)
    val operation =
        request.toEntity().copy(
            operationId = queued.operationId,
            idempotencyKey = queued.idempotencyKey,
            attemptCount = queued.attemptCount,
            createdAtEpochMs = queued.createdAtEpochMs,
        )
    database.outboxDao().put(operation)
    return EnqueuedLocalWrite(operation, replayed = false, replacedUnsent = true)
}

private fun OutboxOperationEntity.consolidates(next: LocalWriteAction): Boolean =
    when (action) {
        LocalWriteAction.CREATE.name -> next == LocalWriteAction.CREATE
        LocalWriteAction.UPDATE.name -> next in setOf(LocalWriteAction.UPDATE, LocalWriteAction.DELETE)
        LocalWriteAction.DELETE.name -> next == LocalWriteAction.DELETE
        else -> false
    }

private suspend fun LocalBudgetRepository.insertWrite(
    request: LocalWriteRequest,
    resolvedConflict: OutboxOperationEntity?,
): EnqueuedLocalWrite {
    val outbox = database.outboxDao()
    val operation = request.toEntity()
    resolvedConflict?.let {
        outbox.put(
            it.copy(
                status = LocalWriteStatus.SUPERSEDED.name.lowercase(),
                lastErrorCode = "superseded-by-resolution",
                updatedAtEpochMs = now(),
            ),
        )
    }
    outbox.insert(operation)
    return EnqueuedLocalWrite(operation, replayed = false, replacedUnsent = false)
}
