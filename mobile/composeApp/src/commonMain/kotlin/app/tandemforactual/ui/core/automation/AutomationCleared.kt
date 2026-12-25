package app.tandemforactual.ui.core.automation

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.PreferenceWriteLock
import app.tandemforactual.data.store.WriteLock
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.hasWaitingPart
import app.tandemforactual.data.store.readPendingWritesFor
import app.tandemforactual.data.store.syncedPartIds
import app.tandemforactual.ui.core.CLEARED_FIELD
import app.tandemforactual.ui.core.IS_CHILD_COLUMN
import app.tandemforactual.ui.core.IS_CHILD_FIELD
import app.tandemforactual.ui.core.PARENT_ID_COLUMN
import app.tandemforactual.ui.core.PARENT_ID_FIELD
import app.tandemforactual.ui.core.RECONCILED_FIELD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.toProjection
import app.tandemforactual.ui.core.session.transactions.waitingDeleteIds
import app.tandemforactual.ui.core.state.UNSYNCED_TRANSACTION_WRITE_STATUSES
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_clear_reconciled
import app.tandemforactual.ui.generated.resources.automation_clear_split
import app.tandemforactual.ui.generated.resources.automation_clear_unsynced
import app.tandemforactual.ui.generated.resources.automation_error_not_on_device
import kotlin.uuid.Uuid
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.compose.resources.StringResource

/**
 * Marks a synced transaction cleared through the outbox, the way ticking it in Tandem does; false when it already was.
 * One with edits still waiting, a reconciled one or a split line is left for Tandem, where its context shows.
 */
suspend fun markAutomatedTransactionCleared(
    database: TandemDatabase,
    budgetId: String,
    transactionId: String,
    nowEpochMs: Long,
    writeLock: WriteLock = PreferenceWriteLock(database),
): Boolean {
    writeLock.requireAutomationWritable(budgetId)
    val repository = LocalBudgetRepository(database, writeLock = writeLock) { nowEpochMs }
    val record = repository.findRecord(budgetId, TRANSACTION_RECORD, transactionId)
    val body =
        record?.takeUnless { it.remoteDeleted }?.recordBody()
            ?: throw AutomationException(AutomationErrorCode.NOT_ON_DEVICE, uiText(Res.string.automation_error_not_on_device))
    val partWrites = repository.readPendingWritesFor(budgetId, TRANSACTION_RECORD, record.syncedPartIds() + transactionId)
    val waiting =
        record.hasWaitingPart(partWrites.waitingDeleteIds()) ||
            partWrites.any { it.recordId == transactionId && it.status in UNSYNCED_TRANSACTION_WRITE_STATUSES }
    val base = record.remoteJson
    val revision = record.remoteRevision
    clearRefusal(body, unsynced = waiting || base == null || revision.isNullOrBlank())?.let { throw refused(it) }
    if (body.booleanValue(CLEARED_FIELD) == true) return false
    val patch = JsonObject(mapOf(CLEARED_FIELD to JsonPrimitive(true)))
    val optimistic = JsonObject(body + patch)
    val operationId = Uuid.random().toString()
    repository.enqueueWrite(
        LocalWriteRequest(
            operationId = operationId,
            idempotencyKey = operationId,
            budgetId = budgetId,
            recordType = TRANSACTION_RECORD,
            recordId = transactionId,
            action = LocalWriteAction.UPDATE,
            baseRevision = revision,
            baseSnapshotJson = base,
            patchJson = patch.toString(),
            optimisticJson = optimistic.toString(),
            createdAtEpochMs = nowEpochMs,
            optimisticProjection = optimistic.toProjection(),
        ),
    )
    return true
}

private fun clearRefusal(
    body: JsonObject,
    unsynced: Boolean,
): StringResource? =
    when {
        unsynced -> {
            Res.string.automation_clear_unsynced
        }

        body.booleanValue(RECONCILED_FIELD) == true -> {
            Res.string.automation_clear_reconciled
        }

        listOf(IS_CHILD_FIELD, IS_CHILD_COLUMN).any { body.booleanValue(it) == true } ||
            listOf(PARENT_ID_FIELD, PARENT_ID_COLUMN).any { body.stringValue(it) != null } -> {
            Res.string.automation_clear_split
        }

        else -> {
            null
        }
    }

private fun refused(message: StringResource) = AutomationException(AutomationErrorCode.CLEARED, uiText(message))
