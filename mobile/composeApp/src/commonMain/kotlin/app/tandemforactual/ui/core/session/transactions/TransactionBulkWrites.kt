package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.actual.createInput
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.BulkEditContext
import app.tandemforactual.data.store.BulkTarget
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.bulkIdempotencyKey
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.data.store.findRecordsByIds
import app.tandemforactual.data.store.hasWaitingPart
import app.tandemforactual.data.store.readPendingWritesFor
import app.tandemforactual.data.store.syncedPartIds
import app.tandemforactual.data.store.waitingPostedBillIds
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.CLEARED_FIELD
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.IS_CHILD_FIELD
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.PARENT_ID_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.RECONCILED_FIELD
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.SUBTRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.TRANSFER_ACCT_COLUMN
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.editedCreatePatch
import app.tandemforactual.ui.core.session.queuedTransactionCreateToEdit
import app.tandemforactual.ui.core.session.stringValue
import app.tandemforactual.ui.core.session.toProjection
import app.tandemforactual.ui.core.session.waitingSelection
import app.tandemforactual.ui.core.state.UNSYNCED_TRANSACTION_WRITE_STATUSES
import app.tandemforactual.ui.core.state.isOffBudgetAccount
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_budget_data_unavailable
import app.tandemforactual.ui.generated.resources.session_edit_transactions_wrong_account
import kotlin.uuid.Uuid
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** The selected transactions with the records behind them and the writes still waiting for each. */
internal class BulkSelection(
    val targets: List<BulkTarget>,
    val records: Map<String, BudgetRecordEntity>,
    val pending: Map<String, List<OutboxOperationEntity>>,
    val group: String = Uuid.random().toString(),
    /** What the selection leaves out because it waits to sync with another change: posted bills and other sides of transfers. */
    val postedBills: Set<String> = emptySet(),
    val transferSides: Set<String> = emptySet(),
    /** The ids this selection was asked for, before any were left out or not found. */
    val requested: Collection<String> = emptyList(),
) {
    private val waitingIds by lazy { pending.values.flatten().waitingTransactionIds() }
    private val waitingDeletes by lazy { pending.values.flatten().waitingDeleteIds() }

    /** Whether a part of the split [id] has a change waiting, so a copy of the split would hold what the part was before. */
    fun hasWaitingPart(id: String): Boolean = records[id]?.hasWaitingPart(waitingIds) == true

    /** Whether a part of the split [id] is waiting to be deleted, which has to reach Actual before the split changes. */
    fun hasWaitingPartDelete(id: String): Boolean = records[id]?.hasWaitingPart(waitingDeletes) == true
}

/** One write of a bulk action, and the waiting write it replaces, which undo puts back. */
internal class BulkWrite(
    val request: LocalWriteRequest,
    val previous: OutboxOperationEntity? = null,
)

private val BLOCKING_STATUSES = setOf(SENDING_STATUS, UNCERTAIN_STATUS, CONFLICT_STATUS)
private val CREATE_FIELDS =
    setOf(ACCOUNT_FIELD, AMOUNT_FIELD, DATE_FIELD, PAYEE_FIELD, CATEGORY_FIELD, NOTES_FIELD, CLEARED_FIELD, SUBTRANSACTIONS_FIELD)

/** Refuses a bulk action in read-only mode or for a budget this sign-in doesn't own. */
internal suspend fun TransactionController.canWriteBulk(): Boolean =
    !refuseTransactionWrite(uiText(Res.string.session_edit_transactions_wrong_account))

/** Reads the selection in the order given, with each split line's split, as the device shows them now. */
internal suspend fun TransactionController.readBulkSelection(
    budgetId: String,
    ids: Collection<String>,
    group: String = Uuid.random().toString(),
): BulkSelection? {
    val repository = host.repository
    if (repository == null) {
        host.reportTransactionWriteMessage(uiText(Res.string.session_budget_data_unavailable))
        return null
    }
    val order = ids.withIndex().associate { it.value to it.index }
    val selected = repository.findRecordsByIds(budgetId, TRANSACTION_RECORD, ids).sortedBy { order[it.recordId] }
    val records = selected.associateByTo(LinkedHashMap<String, BudgetRecordEntity>()) { it.recordId }
    val targets =
        selected.mapNotNull { record ->
            val body = record.currentBody() ?: return@mapNotNull null
            val parent =
                repository.splitParentOf(budgetId, record, body)?.let { parent ->
                    records[parent.recordId] = parent
                    parent.currentBody()?.let { BulkTarget(parent.recordId, it) }
                }
            BulkTarget(record.recordId, body, parent)
        }
    val pending =
        repository
            .readPendingWritesFor(budgetId, TRANSACTION_RECORD, records.keys + records.values.flatMap { it.syncedPartIds() })
            .filter { it.recordType == TRANSACTION_RECORD && it.status in UNSYNCED_TRANSACTION_WRITE_STATUSES }
            .groupBy { it.recordId }
    val waiting = repository.waitingSelection(budgetId, records.keys)
    val skipped = waiting.leftOut + waiting.together
    return BulkSelection(
        targets.filterNot { it.id in skipped },
        records,
        pending,
        group,
        postedBills = waiting.leftOut,
        transferSides = waiting.sides,
        requested = ids,
    )
}

/** The split a line belongs to. A split Tandem added keeps Tandem's id while its lines name Actual's, so it is found by its lines. */
internal suspend fun LocalBudgetRepository.splitParentOf(
    budgetId: String,
    record: BudgetRecordEntity,
    body: JsonObject,
): BudgetRecordEntity? {
    if ((body[IS_CHILD_FIELD] as? JsonPrimitive)?.content?.toBooleanStrictOrNull() != true) return null
    val parentId = body.stringValue(PARENT_ID_FIELD) ?: return null
    findRecord(budgetId, TRANSACTION_RECORD, parentId)?.takeUnless { it.remoteDeleted || it.localDeleted }?.let { return it }
    return findRecords(
        budgetId,
        TRANSACTION_RECORD,
        accountId = record.accountId,
        fromDate = record.recordDate,
        throughDate = record.recordDate,
    ).firstOrNull { candidate ->
        candidate.isParent &&
            (candidate.recordBody()?.get(SUBTRANSACTIONS_FIELD) as? JsonArray)
                ?.any { (it as? JsonObject)?.stringValue(ID_FIELD) == record.recordId } == true
    }
}

internal fun BudgetRecordEntity.currentBody(): JsonObject? =
    (localJson ?: remoteJson)?.let { json -> runCatching { Json.parseToJsonElement(json).jsonObject }.getOrNull() }

/** The off-budget accounts and transfer payees, for the rules Actual applies to transfers. */
internal fun TransactionController.bulkEditContext(): BulkEditContext =
    BulkEditContext(
        offBudgetAccounts = host.accountRecords.filter { it.recordBody().isOffBudgetAccount() }.mapTo(mutableSetOf()) { it.recordId },
        transferAccountByPayee =
            host.payeeRecords
                .mapNotNull { payee -> payee.recordBody()?.stringValue(TRANSFER_ACCT_COLUMN)?.let { payee.recordId to it } }
                .toMap(),
    )

/** An edit of [id] carrying [fields] on top of any edit still waiting for it, or null when it can't change now. */
internal fun BulkSelection.updateWrite(
    budgetId: String,
    id: String,
    fields: JsonObject,
    now: Long,
): BulkWrite? {
    val record = records[id] ?: return null
    val waiting = pending[id].orEmpty()
    if (waiting.any { it.status in BLOCKING_STATUSES } || hasWaitingPartDelete(id)) return null
    val current = record.currentBody() ?: return null
    val create = queuedTransactionCreateToEdit(waiting)
    return if (create == null) {
        syncedUpdateWrite(budgetId, record, waiting, current, fields, now)
    } else {
        queuedCreateWrite(budgetId, id, create, current, fields, now)
    }
}

private fun BulkSelection.queuedCreateWrite(
    budgetId: String,
    id: String,
    create: OutboxOperationEntity,
    current: JsonObject,
    fields: JsonObject,
    now: Long,
): BulkWrite? {
    val created = createInput(Json.parseToJsonElement(create.patchJson).jsonObject)
    val createFields = if (RECONCILED_FIELD in created) fields else JsonObject(fields - RECONCILED_FIELD)
    if (!CREATE_FIELDS.containsAll(createFields.keys - RECONCILED_FIELD)) return null
    val patch = create.editedCreatePatch(createFields)
    val optimistic = JsonObject(current + createFields)
    return BulkWrite(bulkRequest(budgetId, id, LocalWriteAction.CREATE, null, null, patch, optimistic, now), create)
}

private fun BulkSelection.syncedUpdateWrite(
    budgetId: String,
    record: BudgetRecordEntity,
    waiting: List<OutboxOperationEntity>,
    current: JsonObject,
    fields: JsonObject,
    now: Long,
): BulkWrite? {
    val baseJson = record.remoteJson
    val revision = record.remoteRevision
    if (record.remoteDeleted || baseJson == null || revision.isNullOrBlank()) return null
    val queued =
        waiting.firstOrNull { it.status == QUEUED_STATUS && it.serverOperationId == null && it.action == LocalWriteAction.UPDATE.name }
    val patch = JsonObject(queued?.let { Json.parseToJsonElement(it.patchJson).jsonObject }.orEmpty() + fields)
    val optimistic = JsonObject(current + fields)
    return BulkWrite(bulkRequest(budgetId, record.recordId, LocalWriteAction.UPDATE, revision, baseJson, patch, optimistic, now), queued)
}

/** A delete of [id], or null when it has edits waiting that need to sync first. */
internal fun BulkSelection.deleteWrite(
    budgetId: String,
    id: String,
    now: Long,
): BulkWrite? {
    val record = records[id] ?: return null
    if (pending[id].orEmpty().isNotEmpty() || hasWaitingPartDelete(id)) return null
    val baseJson = record.remoteJson ?: return null
    val revision = record.remoteRevision?.takeIf { it.isNotBlank() } ?: return null
    return BulkWrite(bulkRequest(budgetId, id, LocalWriteAction.DELETE, revision, baseJson, JsonObject(emptyMap()), null, now))
}

internal fun BulkSelection.bulkRequest(
    budgetId: String,
    id: String,
    action: LocalWriteAction,
    revision: String?,
    baseJson: String?,
    patch: JsonObject,
    optimistic: JsonObject?,
    now: Long,
): LocalWriteRequest {
    val operationId = Uuid.random().toString()
    return LocalWriteRequest(
        operationId = operationId,
        idempotencyKey = bulkIdempotencyKey(group, operationId),
        budgetId = budgetId,
        recordType = TRANSACTION_RECORD,
        recordId = id,
        action = action,
        baseRevision = revision,
        baseSnapshotJson = baseJson,
        patchJson = patch.toString(),
        optimisticJson = optimistic?.toString(),
        createdAtEpochMs = now,
        optimisticProjection = optimistic?.toProjection(),
    )
}
