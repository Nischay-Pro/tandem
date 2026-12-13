package app.tandemforactual.ui.core.automation

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.PreferenceWriteLock
import app.tandemforactual.data.store.ReadingOnly
import app.tandemforactual.data.store.WriteLock
import app.tandemforactual.data.store.discardWrite
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.ACCOUNT_RECORD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.CATEGORY_RECORD
import app.tandemforactual.ui.core.CLOSED_FIELD
import app.tandemforactual.ui.core.EMPTY_JSON_OBJECT
import app.tandemforactual.ui.core.HIDDEN_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.PAYEE_RECORD
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.TRANSFER_ACCT_COLUMN
import app.tandemforactual.ui.core.state.UNSYNCED_TRANSACTION_WRITE_STATUSES
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import kotlin.uuid.Uuid

enum class AutomationUndo {
    /** The transaction hadn't synced yet, so it's gone. */
    REMOVED,

    /** The transaction had synced; its deletion syncs next. */
    DELETING,

    /** It changed since, or is still sending; only Tandem can sort it out. */
    OPEN_TANDEM,
}

/** Takes back an automated transaction through the outbox, the way deleting it in Tandem does. */
suspend fun undoAutomatedTransaction(
    database: TandemDatabase,
    budgetId: String,
    transactionId: String,
    nowEpochMs: Long,
    writeLock: WriteLock = PreferenceWriteLock(database),
): AutomationUndo {
    writeLock.requireAutomationWritable(budgetId)
    val repository = LocalBudgetRepository(database, writeLock = writeLock) { nowEpochMs }
    val pending =
        repository.readPendingWrites(budgetId).filter {
            it.recordType == TRANSACTION_RECORD && it.recordId == transactionId && it.status in UNSYNCED_TRANSACTION_WRITE_STATUSES
        }
    val unsentCreate =
        pending.singleOrNull()?.takeIf {
            it.action == LocalWriteAction.CREATE.name && it.status == QUEUED_STATUS && it.serverOperationId == null
        }
    if (unsentCreate != null) {
        repository.discardWrite(unsentCreate.operationId)
        return AutomationUndo.REMOVED
    }
    return deleteSyncedTransaction(repository, budgetId, transactionId, pending.isNotEmpty(), nowEpochMs)
}

private suspend fun deleteSyncedTransaction(
    repository: LocalBudgetRepository,
    budgetId: String,
    transactionId: String,
    hasPending: Boolean,
    nowEpochMs: Long,
): AutomationUndo {
    val synced = repository.findRecord(budgetId, TRANSACTION_RECORD, transactionId)?.takeUnless { it.remoteDeleted }
    val base = synced?.remoteJson
    val revision = synced?.remoteRevision
    if (hasPending || base == null || revision == null) {
        return AutomationUndo.OPEN_TANDEM
    }
    val operationId = Uuid.random().toString()
    repository.enqueueWrite(
        LocalWriteRequest(
            operationId = operationId,
            idempotencyKey = operationId,
            budgetId = budgetId,
            recordType = TRANSACTION_RECORD,
            recordId = transactionId,
            action = LocalWriteAction.DELETE,
            baseRevision = revision,
            baseSnapshotJson = base,
            patchJson = EMPTY_JSON_OBJECT,
            optimisticJson = null,
            createdAtEpochMs = nowEpochMs,
        ),
    )
    return AutomationUndo.DELETING
}

/** Names an automation app's settings screen can offer, from this device's copy of the budget. */
data class AutomationChoices(
    val accounts: List<String>,
    val categories: List<String>,
    val payees: List<String>,
)

/** An account, category or payee an assistant offers by name and sends back by id. */
data class AutomationRecord(
    val id: String,
    val name: String,
)

data class AutomationRecords(
    val accounts: List<AutomationRecord>,
    val categories: List<AutomationRecord>,
    val payees: List<AutomationRecord>,
)

suspend fun automationChoices(
    database: TandemDatabase,
    budgetId: String,
): AutomationChoices {
    val repository = LocalBudgetRepository(database, writeLock = ReadingOnly) { 0L }
    return AutomationChoices(
        accounts = repository.offered(budgetId, ACCOUNT_RECORD).map { it.name }.distinct(),
        categories = repository.offered(budgetId, CATEGORY_RECORD).map { it.name }.distinct(),
        payees = repository.offered(budgetId, PAYEE_RECORD).map { it.name }.distinct(),
    )
}

/** Open accounts, visible categories and payees other than transfers, for Shortcuts and Siri to offer. */
suspend fun automationRecords(
    database: TandemDatabase,
    budgetId: String,
): AutomationRecords {
    val repository = LocalBudgetRepository(database, writeLock = ReadingOnly) { 0L }
    return AutomationRecords(
        repository.offered(budgetId, ACCOUNT_RECORD),
        repository.offered(budgetId, CATEGORY_RECORD),
        repository.offered(budgetId, PAYEE_RECORD),
    )
}

private suspend fun LocalBudgetRepository.offered(
    budgetId: String,
    recordType: String,
): List<AutomationRecord> =
    findRecords(budgetId, recordType)
        .filter { record ->
            val body = record.recordBody()
            when (recordType) {
                PAYEE_FIELD -> body?.stringValue(TRANSFER_ACCT_COLUMN) == null
                CATEGORY_FIELD -> body?.booleanValue(HIDDEN_FIELD) != true
                else -> body?.booleanValue(CLOSED_FIELD) != true
            }
        }.mapNotNull { record -> record.recordName()?.let { AutomationRecord(record.recordId, it) } }
        .sortedBy { it.name.lowercase() }
