package app.tandemforactual.data.store

import app.tandemforactual.data.database.OutboxOperationEntity

suspend fun LocalBudgetRepository.readPendingWrites(budgetId: String): List<OutboxOperationEntity> {
    pruneTerminalWrites()
    return database.outboxDao().findPending(budgetId)
}

/** The waiting writes of [recordIds] only, so a bulk action reads just the part of the queue it touches. */
suspend fun LocalBudgetRepository.readPendingWritesFor(
    budgetId: String,
    recordType: String,
    recordIds: Collection<String>,
): List<OutboxOperationEntity> {
    pruneTerminalWrites()
    return recordIds
        .distinct()
        .chunked(QUERY_ID_CHUNK)
        .flatMap { database.outboxDao().findPendingForRecords(budgetId, recordType, it) }
        .sortedBy { it.createdAtEpochMs }
}

/** Removes old terminal history while preserving writes that still need a user or server decision. */
suspend fun LocalBudgetRepository.pruneTerminalWrites(nowEpochMs: Long = now()): Int =
    database.outboxDao().deleteExpiredTerminalWrites(nowEpochMs - TERMINAL_OUTBOX_RETENTION_MILLIS)

suspend fun LocalBudgetRepository.hasUnresolvedWrites(): Boolean = database.outboxDao().hasUnresolvedWrites()

/** Budgets with edits on this device that Actual doesn't have yet. */
suspend fun LocalBudgetRepository.budgetsWithUnresolvedWrites(): Set<String> =
    database.budgetSyncStateDao().budgetsWithUnresolvedWrites().toSet()

/** Every budget with anything on this device: synced records, edits or planning records. The queue's own entry isn't one. */
suspend fun LocalBudgetRepository.localBudgetIds(): Set<String> =
    database.budgetSyncStateDao().localBudgetIds().toSet() - BUDGET_MUTATION_METADATA_BUDGET_ID

suspend fun LocalBudgetRepository.budgetWrites(budgetId: String): List<OutboxOperationEntity> {
    requireIdentifier(budgetId, "budgetId")
    return database.outboxDao().findAllForBudget(budgetId)
}

suspend fun LocalBudgetRepository.findWrite(operationId: String): OutboxOperationEntity? {
    requireIdentifier(operationId, "operationId")
    return database.outboxDao().find(operationId)
}

/** The write that now stands for [operationId]: itself, or the write that replaced it, however many times it was replaced. */
suspend fun LocalBudgetRepository.findCurrentWrite(operationId: String): OutboxOperationEntity? {
    var write = findWrite(operationId)
    var hops = 0
    while (write != null && hops < MAX_REPLACEMENT_HOPS) {
        val next = supersededBy(write.lastErrorCode)?.let { findWrite(it) } ?: break
        write = next
        hops++
    }
    return write
}

private const val MAX_REPLACEMENT_HOPS = 32
