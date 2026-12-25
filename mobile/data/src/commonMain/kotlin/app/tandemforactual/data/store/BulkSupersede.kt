package app.tandemforactual.data.store

import app.tandemforactual.data.database.OutboxOperationEntity

/** The key a waiting write keeps when [request] replaces it across bulk actions, or null when it is merged in place. */
internal fun supersededKeyFor(
    request: LocalWriteRequest,
    queued: OutboxOperationEntity,
): String? {
    val group = bulkGroupOf(request.idempotencyKey)
    val queuedGroup = bulkGroupOf(queued.idempotencyKey)
    return when {
        group != null && group != queuedGroup -> replacedIdempotencyKey(group, queued.operationId)
        group == null && queuedGroup != null -> queued.idempotencyKey
        else -> null
    }
}

/**
 * Keeps [queued] as a superseded row under [key] and queues [request] in its place, so undoing the bulk action that
 * took the record's waiting edit, or that the new edit built on, can tell what to give back.
 */
internal suspend fun LocalBudgetRepository.supersedeQueued(
    request: LocalWriteRequest,
    queued: OutboxOperationEntity,
    key: String,
): EnqueuedLocalWrite {
    val outbox = database.outboxDao()
    val operation = request.toEntity().copy(attemptCount = queued.attemptCount, createdAtEpochMs = queued.createdAtEpochMs)
    outbox.put(
        queued.copy(
            idempotencyKey = key,
            status = LocalWriteStatus.SUPERSEDED.name.lowercase(),
            lastErrorCode = supersededByCode(operation.operationId),
            updatedAtEpochMs = now(),
        ),
    )
    outbox.insert(operation)
    return EnqueuedLocalWrite(operation, replayed = false, replacedUnsent = true)
}
