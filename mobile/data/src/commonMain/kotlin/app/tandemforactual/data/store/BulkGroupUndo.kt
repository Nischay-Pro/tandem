package app.tandemforactual.data.store

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.WaitingBulkGroup
import kotlin.uuid.Uuid

/**
 * How a bulk action's undo went: writes taken back, writes that had already reached Actual or were on their way, and
 * writes edited since that stay as they are, and replaced edits that could not come back because their record changed.
 */
data class BulkGroupUndo(
    val undone: Int,
    val sent: Int,
    val kept: Int = 0,
    val notRestored: Int = 0,
)

/** The next [limit] writes of the bulk action [group] after [after] (an operation id), in operation id order. */
suspend fun LocalBudgetRepository.bulkGroupWrites(
    group: String,
    after: String,
    limit: Int,
): List<OutboxOperationEntity> = keyRangeWrites(bulkIdempotencyKey(group, ""), after, limit)

/** The next [limit] waiting edits bulk action [group] replaced, after [after] (an operation id). */
suspend fun LocalBudgetRepository.replacedGroupWrites(
    group: String,
    after: String,
    limit: Int,
): List<OutboxOperationEntity> = keyRangeWrites(replacedKeyPrefix(group), after, limit)

private suspend fun LocalBudgetRepository.keyRangeWrites(
    prefix: String,
    after: String,
    limit: Int,
): List<OutboxOperationEntity> {
    val prefixEnd = prefix.dropLast(1) + (prefix.last() + 1)
    return database.outboxDao().findByKeyPrefix(prefix, prefixEnd, after, limit)
}

/** The bulk actions of [budgetId] with writes still waiting on this device, newest first. */
suspend fun LocalBudgetRepository.waitingBulkGroups(
    budgetId: String,
    limit: Int,
): List<WaitingBulkGroup> {
    requireIdentifier(budgetId, "budgetId")
    return database.outboxDao().findWaitingBulkGroups(budgetId, limit)
}

/**
 * Takes back the writes of bulk action [group] in [budgetId] that are still on this device, a page at a time, and puts
 * back the waiting edits the action replaced. A write already discarded counts for nothing; one that was sent or is
 * being sent counts as sent, and [onSent] gets each page's; one a later edit built on stays and counts as kept.
 */
suspend fun LocalBudgetRepository.discardBulkGroup(
    budgetId: String,
    group: String,
    pageSize: Int,
    discard: suspend (String) -> Unit = { discardWrite(it, onlyUnsent = true) },
    onSent: suspend (List<OutboxOperationEntity>) -> Unit = {},
): BulkGroupUndo {
    var undone = 0
    var sent = 0
    var kept = 0
    var after = ""
    while (true) {
        val raw = bulkGroupWrites(group, after, pageSize)
        val last = raw.lastOrNull() ?: break
        val page = raw.filter { it.budgetId == budgetId }
        kept += page.count { it.status == SUPERSEDED && supersededBy(it.lastErrorCode) != null }
        val waiting = page.filter { it.status !in GONE_STATUSES }
        val reached = waiting.filterNot { it.isStillLocal() && discardIfLocal(it, discard) }
        undone += waiting.size - reached.size
        sent += reached.size
        if (reached.isNotEmpty()) onSent(reached)
        after = last.operationId
    }
    val notRestored = restoreReplaced(budgetId, group, pageSize)
    return BulkGroupUndo(undone, sent, kept, notRestored)
}

/** Puts back each edit the action replaced once its replacement is gone; how many could not come back. */
private suspend fun LocalBudgetRepository.restoreReplaced(
    budgetId: String,
    group: String,
    pageSize: Int,
): Int {
    var notRestored = 0
    var after = ""
    while (true) {
        val page = replacedGroupWrites(group, after, pageSize)
        val last = page.lastOrNull() ?: return notRestored
        page.filter { it.budgetId == budgetId && it.status == SUPERSEDED }.forEach { old ->
            val replacement = supersededBy(old.lastErrorCode)?.let { findWrite(it) }
            if (replacement?.status == DISCARDED && !restore(old)) notRestored++
        }
        after = last.operationId
    }
}

private suspend fun LocalBudgetRepository.restore(old: OutboxOperationEntity): Boolean =
    try {
        enqueueWrite(old.restoredRequest())
        database.outboxDao().put(old.copy(status = DISCARDED, lastErrorCode = "restored-by-undo", updatedAtEpochMs = now()))
        true
    } catch (_: LocalOperationConflictException) {
        false
    } catch (_: InvalidLocalWriteException) {
        false
    }

/** A new request that queues this write again, for undo to put back what a bulk action replaced. */
fun OutboxOperationEntity.restoredRequest(): LocalWriteRequest {
    val operationId = Uuid.random().toString()
    return LocalWriteRequest(
        operationId = operationId,
        idempotencyKey = operationId,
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
                optimisticRecordDate,
                optimisticAccountId,
                optimisticCategoryId,
                optimisticPayeeId,
                optimisticAmountMinor,
                optimisticBudgetMonth,
            ),
    )
}

private suspend fun discardIfLocal(
    write: OutboxOperationEntity,
    discard: suspend (String) -> Unit,
): Boolean =
    try {
        discard(write.operationId)
        true
    } catch (_: NoSuchElementException) {
        false
    } catch (_: InvalidLocalWriteException) {
        false
    }

private fun OutboxOperationEntity.isStillLocal() = status == "queued" && serverOperationId == null

private const val SUPERSEDED = "superseded"
private const val DISCARDED = "discarded"
private val GONE_STATUSES = setOf(DISCARDED, SUPERSEDED)
