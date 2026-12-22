package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.queued.SENDING_STATUSES
import app.tandemforactual.data.queued.parseObject
import app.tandemforactual.data.queued.splitId
import app.tandemforactual.data.queued.withChange
import app.tandemforactual.data.queued.withPartChange
import kotlinx.serialization.json.JsonObject

/**
 * Each transaction [counted] changes, a split with its parts, as the months last read it and once its changes among
 * [budgetId]'s [writes], oldest first, apply in the order they were made, keyed by the first change's operation id.
 * The two are compared once, so changes to a split and its parts count once in any order.
 */
internal suspend fun LocalBudgetRepository.transactionSides(
    budgetId: String,
    writes: List<OutboxOperationEntity>,
    counted: List<OutboxOperationEntity>,
): Map<String, Pair<JsonObject?, JsonObject?>> {
    val history = WriteHistory(writes)
    val ids = counted.flatMapTo(HashSet()) { listOfNotNull(it.recordId, history.splitOf(it)) }
    val synced =
        ids
            .chunked(QUERY_ID_CHUNK)
            .flatMap { database.budgetRecordDao().findByIds(budgetId, TRANSACTION_RECORD_TYPE, it) }
            .associateBy { it.recordId }
    val groups = counted.groupBy { write -> history.splitOf(write)?.takeIf { it in synced || history.changes(it) } ?: write.recordId }
    return groups.entries.associate { (id, changes) -> changes.first().operationId to history.applied(id, changes, synced[id]) }
}

private class WriteHistory(
    writes: List<OutboxOperationEntity>,
) {
    private val byRecord = writes.groupBy { it.recordId }
    private val positions = writes.withIndex().associate { (index, write) -> write.operationId to index }

    /** Whether any write changes [recordId] itself. */
    fun changes(recordId: String): Boolean = recordId in byRecord

    fun splitOf(write: OutboxOperationEntity): String? = own(write).let { (before, after) -> (after ?: before)?.splitId() }

    /**
     * [id] as the months last read it, then once each of [changes] applies on it in turn. The months hold the newest
     * earlier change still on its way, else the synced copy, except that a change Actual or this device's copy already
     * applied counts from its own before, as the synced copy may already hold it.
     */
    fun applied(
        id: String,
        changes: List<OutboxOperationEntity>,
        synced: BudgetRecordEntity?,
    ): Pair<JsonObject?, JsonObject?> {
        val first = changes.first()
        val earlier = latestBefore(id, first)
        val start =
            when {
                earlier != null -> earlier.after()
                first.recordId == id && (synced == null || first.isApplied()) -> own(first).first
                else -> synced?.takeUnless { it.remoteDeleted }?.remoteJson?.let(::parseObject)
            }
        return start to changes.fold(start) { state, write -> applyChange(id, state, write) }
    }

    /** [state] once [write] applies on it: a part's change on its line, a change to [id] as the fields it moved. */
    private fun applyChange(
        id: String,
        state: JsonObject?,
        write: OutboxOperationEntity,
    ): JsonObject? {
        val (before, after) = own(write)
        return when {
            write.recordId != id -> state?.withPartChange(write.recordId, before, after)
            after == null -> null
            before == null -> after
            else -> state?.withChange(before, after)
        }
    }

    /** [write]'s transaction before and after it: before is what the newest earlier change still on its way leaves. */
    private fun own(write: OutboxOperationEntity): Pair<JsonObject?, JsonObject?> {
        val earlier = latestBefore(write.recordId, write)
        return (if (earlier != null) earlier.after() else write.base()) to write.after()
    }

    private fun latestBefore(
        recordId: String,
        write: OutboxOperationEntity,
    ): OutboxOperationEntity? {
        val position = positions.getValue(write.operationId)
        return byRecord[recordId].orEmpty().lastOrNull { positions.getValue(it.operationId) < position && it.wasPendingAt(write) }
    }
}

private fun OutboxOperationEntity.isApplied(): Boolean = appliedAtEpochMs != null || status == LocalWriteStatus.COMMITTED.name.lowercase()

private fun OutboxOperationEntity.after(): JsonObject? =
    optimisticJson
        .takeIf {
            action != LocalWriteAction.DELETE.name
        }?.let(::parseObject)

private fun OutboxOperationEntity.base(): JsonObject? =
    baseSnapshotJson
        .takeIf {
            action != LocalWriteAction.CREATE.name
        }?.let(::parseObject)

private fun OutboxOperationEntity.wasPendingAt(later: OutboxOperationEntity): Boolean =
    status in SENDING_STATUSES ||
        (isUncertain() && appliedAtEpochMs != null) ||
        (status == LocalWriteStatus.COMMITTED.name.lowercase() && updatedAtEpochMs >= later.createdAtEpochMs)
