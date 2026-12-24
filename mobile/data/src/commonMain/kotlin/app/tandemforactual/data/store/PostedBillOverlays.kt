package app.tandemforactual.data.store

import app.tandemforactual.data.actual.Day
import app.tandemforactual.data.database.BudgetRecordDao
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.formula.field
import app.tandemforactual.data.queued.parseObject
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal const val POSTED_BILL_FIELD = "postedBillOperation"
private const val SCHEDULE_RECORD_TYPE = "schedule"

/**
 * Keeps what this device shows for bills waiting to be posted in step with the posts: each one that counts
 * ([postedBillPlans]) has the transaction it creates and its transfer's other side shown like any waiting transaction,
 * marked with the post's operation, and a schedule that waiting skips, posts or undos move shows its moved date
 * ([scheduleMoves]). Overlays that stopped counting go away, and so do those the synced months replace.
 */
internal suspend fun LocalBudgetRepository.reconcilePostedBills(budgetId: String) {
    val dao = database.budgetRecordDao()
    val marked = dao.findLocalOverlays(budgetId).filter { it.localJson?.contains(POSTED_BILL_FIELD) == true }
    val syncedAt = database.budgetSyncStateDao().find(budgetId)?.lastSyncedAtEpochMs
    val plans = postedBillPlans(budgetId, syncedAt)
    val moves = scheduleMoves(budgetId, syncedAt, Day.parse(today()), plans.keys)
    val wanted =
        plans.flatMap { (operationId, plan) -> plan.transactions.map { WantedOverlay(TRANSACTION_RECORD_TYPE, operationId, it) } } +
            moves.map { (id, move) -> WantedOverlay(SCHEDULE_RECORD_TYPE, move.operationId, move.body, id) }
    val byKey = wanted.associateBy(WantedOverlay::key)
    val (live, stale) = marked.partition { row -> byKey[overlayKey(row.recordType, row.recordId, row.postedBy())]?.isShownBy(row) == true }
    stale.forEach { dropOverlay(dao, it) }
    val kept = live.mapTo(HashSet()) { overlayKey(it.recordType, it.recordId, it.postedBy()) }
    wanted.filter { it.key !in kept }.forEach { showOverlay(dao, budgetId, it.operationId, it.type, it.body) }
}

/** An overlay [body] this device should show for [type] and [id], on behalf of the operation [operationId]. */
private class WantedOverlay(
    val type: String,
    val operationId: String,
    val body: JsonObject,
    val id: String? = body.field("id"),
) {
    val key = overlayKey(type, id, operationId)

    /** Whether [row] holds every value wanted, so a change made elsewhere to the record is shown again. */
    fun isShownBy(row: BudgetRecordEntity): Boolean {
        val shown = row.localJson?.let(::parseObject) ?: return false
        return body.all { (name, value) -> shown[name] == value }
    }
}

private fun overlayKey(
    type: String,
    id: String?,
    operationId: String?,
) = "$type/$id/$operationId"

private fun BudgetRecordEntity.postedBy(): String? = localJson?.let(::parseObject)?.field(POSTED_BILL_FIELD)

private suspend fun LocalBudgetRepository.showOverlay(
    dao: BudgetRecordDao,
    budgetId: String,
    operationId: String,
    type: String,
    body: JsonObject,
) {
    val id = body.getValue("id").let { (it as JsonPrimitive).content }
    val current = dao.find(budgetId, type, id)
    if (current?.postedBy().let { it != null && it != operationId }) return
    val json = JsonObject(body + (POSTED_BILL_FIELD to JsonPrimitive(operationId))).toString()
    val action = if (type == TRANSACTION_RECORD_TYPE) LocalWriteAction.CREATE else LocalWriteAction.UPDATE
    val request =
        LocalWriteRequest(
            operationId = operationId,
            idempotencyKey = "posted-bill:$operationId",
            budgetId = budgetId,
            recordType = type,
            recordId = id,
            action = action,
            baseRevision = null,
            baseSnapshotJson = null,
            patchJson = json,
            optimisticJson = json,
            createdAtEpochMs = now(),
            optimisticProjection = body.toProjection(),
        )
    applyLocalOverlay(dao, current, request)
}

private suspend fun dropOverlay(
    dao: BudgetRecordDao,
    row: BudgetRecordEntity,
) {
    clearSyntheticSplitChildren(dao, row.budgetId, row.recordType, row.recordId)
    if (row.remoteJson == null && !row.remoteDeleted) {
        dao.deleteLocalOverlay(row.budgetId, row.recordType, row.recordId)
    } else {
        dao.clearLocalOverlay(row.budgetId, row.recordType, row.recordId)
    }
}

/** Which of [ids] are transactions a waiting bill's post will create: the transaction, its transfer's other side and its lines. */
suspend fun LocalBudgetRepository.waitingPostedBillIds(
    budgetId: String,
    ids: Collection<String>,
): Set<String> {
    val rows = findRecordsByIds(budgetId, TRANSACTION_RECORD_TYPE, ids)
    val waiting = rows.filter { it.remoteJson == null && it.localJson != null }
    val marked = waiting.filter { it.postedBy() != null }.mapTo(HashSet()) { it.recordId }
    val parents = waiting.mapNotNull { row -> row.localJson?.let(::parseObject)?.field("parentId") }.filter { it !in marked }.distinct()
    val parentMarked =
        marked +
            findRecordsByIds(budgetId, TRANSACTION_RECORD_TYPE, parents)
                .filter { it.postedBy() != null }
                .map { it.recordId }
    return waiting
        .filter { it.recordId in marked || it.localJson?.let(::parseObject)?.field("parentId") in parentMarked }
        .mapTo(HashSet()) { it.recordId }
}

/** Whether [id] is a transaction a waiting bill's post will create. */
suspend fun LocalBudgetRepository.isWaitingPostedBill(
    budgetId: String,
    id: String,
): Boolean = id in waitingPostedBillIds(budgetId, listOf(id))
