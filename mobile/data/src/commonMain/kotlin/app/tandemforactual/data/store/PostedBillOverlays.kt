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
 * ([postedBillPlans]) has the transaction it creates, its transfer's other side and the schedule as posting leaves it
 * shown like any waiting transaction, marked with the post's operation. Overlays of posts that stopped counting go away,
 * and so do those the synced months replace.
 */
internal suspend fun LocalBudgetRepository.reconcilePostedBills(budgetId: String) {
    val dao = database.budgetRecordDao()
    val marked = dao.findLocalOverlays(budgetId).filter { it.localJson?.contains(POSTED_BILL_FIELD) == true }
    val syncedAt = database.budgetSyncStateDao().find(budgetId)?.lastSyncedAtEpochMs
    val plans = postedBillPlans(budgetId, syncedAt, Day.parse(today()))
    marked.filter { it.postedBy() !in plans }.forEach { dropOverlay(dao, it) }
    val kept = marked.filter { it.postedBy() in plans }.mapTo(HashSet()) { "${it.recordType}/${it.recordId}/${it.postedBy()}" }
    plans.forEach { (operationId, plan) ->
        val records =
            plan.transactions.map { TRANSACTION_RECORD_TYPE to it } + listOfNotNull(plan.schedule?.let { SCHEDULE_RECORD_TYPE to it })
        records.filter { (type, body) -> "$type/${body.field("id")}/$operationId" !in kept }.forEach { (type, body) ->
            showOverlay(dao, budgetId, operationId, type, body)
        }
    }
}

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
