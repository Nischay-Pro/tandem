package app.tandemforactual.data.store

import androidx.room3.withWriteTransaction
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.queued.BUDGET_MONTH_RECORD
import app.tandemforactual.data.queued.HELD_STATUSES
import app.tandemforactual.data.queued.QueuedBudgetEdit
import app.tandemforactual.data.queued.SENDING_STATUSES
import app.tandemforactual.data.queued.budgetMutationOperationOrder
import app.tandemforactual.data.queued.countedWhileWaiting
import app.tandemforactual.data.queued.monthBody
import app.tandemforactual.data.queued.monthWalkStart
import app.tandemforactual.data.queued.orderBudgetMutations
import app.tandemforactual.data.queued.queuedBudgetEdit
import app.tandemforactual.data.queued.withQueuedEdits
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.put

suspend fun LocalBudgetRepository.readBudgetMutationQueue(): LocalBudgetMutationQueueSnapshot {
    pruneTerminalWrites()
    val outbox = database.outboxDao()
    val statuses = HELD_STATUSES + LocalWriteStatus.QUEUED.name.lowercase()
    return LocalBudgetMutationQueueSnapshot(
        items = outbox.findByRecordType(BUDGET_MUTATION_RECORD_TYPE).filter { it.status in statuses },
        metadataJson = outbox.find(BUDGET_MUTATION_METADATA_OPERATION_ID)?.patchJson,
    )
}

/** The budget edits refused with [errorCode], oldest first. */
suspend fun LocalBudgetRepository.budgetMutationsRejectedWith(errorCode: String): List<OutboxOperationEntity> =
    database
        .outboxDao()
        .findByRecordType(BUDGET_MUTATION_RECORD_TYPE)
        .filter { it.status == LocalWriteStatus.REJECTED.name.lowercase() && it.lastErrorCode == errorCode }
        .sortedBy { it.updatedAtEpochMs }

/**
 * [budgetId]'s budget edits still waiting to sync, in the order Actual will apply them, keeping those [countedWhileWaiting].
 * Reads only the queue, never changing it.
 */
suspend fun LocalBudgetRepository.queuedBudgetEdits(budgetId: String): List<QueuedBudgetEdit> {
    val outbox = database.outboxDao()
    val rows =
        outbox.findByRecordType(BUDGET_MUTATION_RECORD_TYPE).filter { it.budgetId == budgetId && countedWhileWaiting(it.status, it.action) }
    if (rows.isEmpty()) return emptyList()
    val order = budgetMutationOperationOrder(outbox.find(BUDGET_MUTATION_METADATA_OPERATION_ID)?.patchJson)
    return orderBudgetMutations(rows, order, OutboxOperationEntity::operationId, OutboxOperationEntity::createdAtEpochMs)
        .mapNotNull { queuedBudgetEdit(it.operationId, it.patchJson) }
}

/**
 * [monthId] of [budgetId] as the app shows it, with the budget edits and transaction changes still waiting to sync
 * applied as Actual will apply them, or null when the device doesn't have the month. Earlier months are read only when
 * a queued edit or waiting transaction reaches [monthId] from one of them.
 */
suspend fun LocalBudgetRepository.queuedBudgetMonth(
    budgetId: String,
    monthId: String,
): JsonObject? {
    val month = findRecord(budgetId, BUDGET_MONTH_RECORD, monthId)?.monthBody() ?: return null
    val edits = queuedBudgetEdits(budgetId)
    val activity = waitingActivityTotal(budgetId)
    if (edits.isEmpty() && !activity.reaches(monthId)) return month
    val history = if (monthWalkStart(edits, monthId, activity) != null) findRecords(budgetId, BUDGET_MONTH_RECORD) else emptyList()
    return month.withQueuedEdits(monthId, edits, history, activity)
}

/**
 * Whether a payee, category or account this budget's transactions may use is still waiting to be created. Their
 * writes must wait for it, or Actual rejects them for pointing at a record it doesn't have yet. A create waiting on
 * the user's review holds them back only while a queued transaction write uses it.
 */
suspend fun LocalBudgetRepository.hasPendingRecordCreate(budgetId: String): Boolean {
    val creates =
        database.outboxDao().findByRecordType(BUDGET_MUTATION_RECORD_TYPE).filter {
            it.budgetId == budgetId && it.action in RECORD_CREATE_ACTIONS
        }
    if (creates.any { it.status in SENDING_STATUSES }) return true
    val reviewed = creates.filter { it.status in HELD_STATUSES }.map { it.recordId }
    if (reviewed.isEmpty()) return false
    return readPendingWrites(budgetId).any { write ->
        write.recordType == "transaction" &&
            write.status == LocalWriteStatus.QUEUED.name.lowercase() &&
            reviewed.any { it in write.patchJson }
    }
}

private val RECORD_CREATE_ACTIONS = setOf("CREATE_CATEGORY", "CREATE_PAYEE", "CREATE_ACCOUNT")

/** While the budget is read-only the queue can still be rewritten or shortened, but never gain a new mutation. */
suspend fun LocalBudgetRepository.replaceBudgetMutationQueue(
    items: List<LocalBudgetMutationOutboxItem>,
    metadataJson: String,
    supersededOperationIds: Set<String> = emptySet(),
) {
    require(items.map { it.operationId }.distinct().size == items.size) { "budget mutation operation IDs must be unique" }
    items.forEach { item ->
        requireIdentifier(item.operationId, "operationId")
        requireIdentifier(item.budgetId, "budgetId")
        requireIdentifier(item.action, "action")
        requireIdentifier(item.recordId, "recordId")
    }
    val reasons = items.map { it.budgetId }.distinct().associateWith { writeLock.reasonFor(it) }
    database.withWriteTransaction {
        val outbox = database.outboxDao()
        val existing = outbox.findByRecordType(BUDGET_MUTATION_RECORD_TYPE)
        val requestedIds = items.mapTo(mutableSetOf()) { it.operationId }
        items
            .firstNotNullOfOrNull { item -> reasons[item.budgetId]?.takeIf { outbox.find(item.operationId) == null } }
            ?.let { throw BudgetReadOnlyException(it) }
        items.forEach { item ->
            val previous = outbox.find(item.operationId)
            val operation = queuedBudgetMutationOperation(item)
            if (previous == null) {
                outbox.put(operation)
            } else if (previous.status == LocalWriteStatus.QUEUED.name.lowercase()) {
                outbox.put(operation.sentBeforeAs(previous))
            }
        }

        existing.filterNot { it.operationId in requestedIds }.forEach { previous ->
            if (previous.operationId in supersededOperationIds) {
                require(previous.status in setOf("conflict", "rejected", "uncertain")) {
                    "Only a reviewed budget mutation can be superseded"
                }
                outbox.put(
                    previous.copy(
                        status = LocalWriteStatus.SUPERSEDED.name.lowercase(),
                        lastErrorCode = null,
                        updatedAtEpochMs = now(),
                    ),
                )
            } else {
                outbox.deleteQueuedOperation(previous.operationId)
            }
        }

        val metadata = budgetMutationMetadataOperation(metadataJson)
        outbox.put(metadata)
    }
}

/** Keeps what earlier sends left on a queued change, so one Tandem sent before is never taken for one Actual never saw. */
private fun OutboxOperationEntity.sentBeforeAs(previous: OutboxOperationEntity): OutboxOperationEntity =
    copy(
        attemptCount = previous.attemptCount,
        serverOperationId = previous.serverOperationId,
        lastErrorCode = previous.lastErrorCode,
    )

private fun LocalBudgetRepository.queuedBudgetMutationOperation(item: LocalBudgetMutationOutboxItem): OutboxOperationEntity =
    OutboxOperationEntity(
        operationId = item.operationId,
        idempotencyKey = "budget-mutation:${item.operationId}",
        budgetId = item.budgetId,
        recordType = BUDGET_MUTATION_RECORD_TYPE,
        recordId = item.recordId,
        action = item.action,
        baseRevision = null,
        baseSnapshotJson = null,
        patchJson = item.patchJson,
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

private fun LocalBudgetRepository.budgetMutationMetadataOperation(metadataJson: String): OutboxOperationEntity =
    OutboxOperationEntity(
        operationId = BUDGET_MUTATION_METADATA_OPERATION_ID,
        idempotencyKey = BUDGET_MUTATION_METADATA_IDEMPOTENCY_KEY,
        budgetId = BUDGET_MUTATION_METADATA_BUDGET_ID,
        recordType = BUDGET_MUTATION_METADATA_RECORD_TYPE,
        recordId = BUDGET_MUTATION_METADATA_RECORD_ID,
        action = "METADATA",
        baseRevision = null,
        baseSnapshotJson = null,
        patchJson = metadataJson,
        optimisticJson = null,
        optimisticRecordDate = null,
        optimisticAccountId = null,
        optimisticCategoryId = null,
        optimisticPayeeId = null,
        optimisticAmountMinor = null,
        optimisticBudgetMonth = null,
        status = LocalWriteStatus.COMMITTED.name.lowercase(),
        attemptCount = 0,
        serverOperationId = null,
        lastErrorCode = null,
        createdAtEpochMs = now(),
        updatedAtEpochMs = now(),
    )
