package app.tandemforactual.data.store

import androidx.room3.withWriteTransaction
import app.tandemforactual.data.actual.CHANGED_ON_ANOTHER_DEVICE
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.json.longOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val CHOSEN_AT_FIELD = "chosenAtEpochMs"

/** When the person last decided on this schedule action: when they made it, or chose it over a newer change. */
val OutboxOperationEntity.scheduleActionMadeAt: Long
    get() = (payload()[CHOSEN_AT_FIELD] as? JsonPrimitive)?.longOrNull ?: createdAtEpochMs

/** Whether this schedule action stopped because another device changed the schedule later. */
internal fun OutboxOperationEntity.stoppedByNewerChange(): Boolean =
    status == LocalWriteStatus.REJECTED.name.lowercase() && lastErrorCode == CHANGED_ON_ANOTHER_DEVICE

/**
 * Takes a schedule action another device's newer change stopped out of the queue. It waits for the person's choice, unless
 * a later action already undoes it or leaves nothing of it. A delete, complete or restart whose undo is queued goes together with that undo.
 */
suspend fun LocalBudgetRepository.stopScheduleActionForNewerChange(operationId: String) =
    database.withWriteTransaction {
        val outbox = database.outboxDao()
        val stopped = markScheduleActionRejected(operationId, CHANGED_ON_ANOTHER_DEVICE)
        val later =
            outbox.findByRecordType(SCHEDULE_ACTION_RECORD_TYPE).filter {
                it.budgetId == stopped.budgetId && it.recordId == stopped.recordId && it.status == QUEUED && it.isAfter(stopped)
            }
        val undo = later.firstOrNull { UNDO_ACTIONS[stopped.action] == it.action }
        undo?.let { outbox.deleteQueuedOperation(it.operationId) }
        if (undo != null || later.any { it.leavesNothingOf(stopped) }) supersedeScheduleAction(stopped)
    }

/** Queues a schedule action the person chose over a newer change, in its old place but as decided now. */
suspend fun LocalBudgetRepository.sendChosenScheduleAction(operationId: String): OutboxOperationEntity {
    requireWritableOperation(operationId)
    val payload =
        database
            .outboxDao()
            .find(operationId)
            ?.payload()
            .orEmpty()
    val chosen = JsonObject(payload + (CHOSEN_AT_FIELD to JsonPrimitive(now()))).toString()
    return updateScheduleActionStatus(operationId, setOf("rejected"), LocalWriteStatus.QUEUED, patchJson = chosen)
}

/** Supersedes the actions in [active] waiting for a choice that the new [item] answers, returning the others. */
internal suspend fun LocalBudgetRepository.withoutAnsweredChoices(
    active: List<OutboxOperationEntity>,
    item: LocalScheduleActionOutboxItem,
): List<OutboxOperationEntity> {
    val answered = active.filter { it.stoppedByNewerChange() && leavesNothing(item.action, item.payloadJson, it) }
    answered.forEach { supersedeScheduleAction(it) }
    return active - answered.toSet()
}

private suspend fun LocalBudgetRepository.supersedeScheduleAction(operation: OutboxOperationEntity) {
    database.outboxDao().put(
        operation.copy(status = LocalWriteStatus.SUPERSEDED.name.lowercase(), lastErrorCode = null, updatedAtEpochMs = now()),
    )
    reconcilePostedBills(operation.budgetId)
}

private fun OutboxOperationEntity.isAfter(other: OutboxOperationEntity): Boolean =
    createdAtEpochMs > other.createdAtEpochMs || (createdAtEpochMs == other.createdAtEpochMs && operationId > other.operationId)

private fun OutboxOperationEntity.leavesNothingOf(earlier: OutboxOperationEntity) = leavesNothing(action, patchJson, earlier)

/** Whether an action after [earlier] sets everything it set: a delete, or an edit with at least the same details. */
private fun leavesNothing(
    action: String,
    patchJson: String,
    earlier: OutboxOperationEntity,
): Boolean =
    when (action) {
        "delete" -> earlier.action in setOf("edit", "delete")
        "edit" -> earlier.action == "edit" && editedDetails(patchJson).containsAll(editedDetails(earlier.patchJson))
        else -> false
    }

/** The details an edit sets; a fixed amount and a range are the same detail. */
private fun editedDetails(patchJson: String): Set<String> =
    (parsed(patchJson)["fields"] as? JsonObject)?.keys.orEmpty().mapTo(mutableSetOf()) {
        if (it == "amountRangeMinor") "amountMinor" else it
    }

private fun OutboxOperationEntity.payload(): JsonObject = parsed(patchJson)

private fun parsed(patchJson: String): JsonObject = Json.parseToJsonElement(patchJson) as JsonObject

private val UNDO_ACTIONS = mapOf("delete" to "restore", "complete" to "restart", "restart" to "complete")

private val QUEUED = LocalWriteStatus.QUEUED.name.lowercase()
