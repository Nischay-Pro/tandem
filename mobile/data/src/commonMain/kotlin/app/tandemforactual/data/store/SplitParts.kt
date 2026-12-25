package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordDao
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.queued.PARENT_ID_FIELD
import kotlinx.serialization.json.JsonObject

/**
 * Counts a split whose parts are all deleted as one transaction, as Actual makes it, and as a split again when [part]
 * is back. A split with a change of its own waiting keeps what that change made it.
 */
internal suspend fun settleSplitOf(
    dao: BudgetRecordDao,
    part: BudgetRecordEntity,
) {
    val parentId = part.body()?.displayString(PARENT_ID_FIELD) ?: return
    val parent = dao.find(part.budgetId, part.recordType, parentId)?.takeIf { it.localJson == null } ?: return
    val hasParts = dao.findSplitChildren(part.budgetId, parentId).any { !it.localDeleted && !it.remoteDeleted }
    if (parent.isParent != hasParts) dao.put(parent.copy(isParent = hasParts))
}

/** Actual's id for a split's line, or the one its row has on this device until Actual gives it one. */
internal fun splitPartId(
    parentId: String,
    index: Int,
    line: JsonObject,
): String = line.displayString("id")?.takeIf(String::isNotBlank) ?: "$parentId:split:$index"

/** The record ids of a split's parts, or null when this isn't a split. */
fun SearchableBudgetTransaction.splitPartIds(): List<String>? {
    val lines = splitJson?.let(::parseSubtransactions).orEmpty()
    return if (isParent) lines.mapIndexed { index, line -> splitPartId(recordId, index, line) } else null
}

/**
 * Whether a part this split had when it last synced is among [waitingIds], the transactions whose own changes have to
 * reach Actual before the split's.
 */
fun BudgetRecordEntity.hasWaitingPart(waitingIds: Set<String>): Boolean =
    waitingIds.isNotEmpty() && syncedPartIds(remoteJson).any(waitingIds::contains)

/** The ids of the parts this split had when it last synced. */
fun BudgetRecordEntity.syncedPartIds(): List<String> = syncedPartIds(remoteJson)

private fun syncedPartIds(json: String?): List<String> = json?.let(::parseSubtransactions).orEmpty().mapNotNull { it.displayString("id") }

/**
 * Makes room for [request] beside the deletes still queued for parts of the split it changes. Deleting the split takes
 * its parts with it, so their own deletes are dropped. Anything else has to wait for them, and so does a delete once one
 * of them is on its way.
 */
internal suspend fun LocalBudgetRepository.settlePartDeletes(request: LocalWriteRequest) {
    if (request.recordType != TRANSACTION_RECORD_TYPE) return
    val outbox = database.outboxDao()
    val partDeletes =
        syncedPartIds(request.baseSnapshotJson)
            .mapNotNull { outbox.findNewestUnresolvedForRecord(request.budgetId, TRANSACTION_RECORD_TYPE, it) }
            .filter { it.action == LocalWriteAction.DELETE.name }
    val unsent = partDeletes.all { it.status == LocalWriteStatus.QUEUED.name.lowercase() && it.serverOperationId == null }
    if (partDeletes.isNotEmpty() && (request.action != LocalWriteAction.DELETE || !unsent)) throw LocalOperationConflictException()
    for (delete in partDeletes) {
        outbox.put(
            delete.copy(
                status = LocalWriteStatus.SUPERSEDED.name.lowercase(),
                lastErrorCode = "superseded-by-split-delete",
                updatedAtEpochMs = now(),
            ),
        )
        restoreTransferPartner(delete)
    }
}
