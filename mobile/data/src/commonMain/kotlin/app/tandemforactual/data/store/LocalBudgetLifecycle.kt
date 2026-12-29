package app.tandemforactual.data.store

import androidx.room3.useWriterConnection
import androidx.room3.withWriteTransaction
import app.tandemforactual.data.database.AppPreferenceEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.deleteAll
import app.tandemforactual.data.planning.deleteBudget

suspend fun LocalBudgetRepository.importBudgetWrites(writes: List<OutboxOperationEntity>) {
    database.withWriteTransaction {
        val outbox = database.outboxDao()
        writes.forEach { write -> if (outbox.find(write.operationId) == null) outbox.insert(write) }
    }
}

/**
 * Edits Actual doesn't have yet, kept for a fresh download of the budget. Only queued edits send again by themselves:
 * rejected and conflicting ones wait for review as before, and one that may have reached Actual is left for the user to
 * check, since the fresh copy can't tell whether it was applied. [mayBeApplied] says so of a budget or schedule change
 * that was tried and went back to the queue.
 */
suspend fun LocalBudgetRepository.unsentWrites(
    budgetId: String,
    mayBeApplied: suspend (OutboxOperationEntity) -> Boolean = { false },
): List<OutboxOperationEntity> =
    budgetWrites(budgetId).filter { it.status in UNSETTLED_WRITE_STATUSES }.map { write ->
        when {
            write.status !in INTERRUPTED_STATUSES && !(write.isTriedEdit() && mayBeApplied(write)) -> {
                write.copy(updatedAtEpochMs = now())
            }

            write.recordType == TRANSACTION_RECORD_TYPE -> {
                write.copy(status = "uncertain", lastErrorCode = write.lastErrorCode ?: SEND_INTERRUPTED, updatedAtEpochMs = now())
            }

            else -> {
                write.copy(status = "uncertain", lastErrorCode = OPERATION_UNCERTAIN, updatedAtEpochMs = now())
            }
        }
    }

private fun OutboxOperationEntity.isTriedEdit(): Boolean = status == "queued" && attemptCount > 0 && recordType != TRANSACTION_RECORD_TYPE

private val INTERRUPTED_STATUSES = setOf("sending", "uncertain")
private const val SEND_INTERRUPTED = "process-restarted-during-send"
private const val OPERATION_UNCERTAIN = "operation_uncertain"

/** Removes everything cached for [budgetId], then queues [keeping] again in the same transaction so they're never lost. */
suspend fun LocalBudgetRepository.removeBudget(
    budgetId: String,
    keeping: List<OutboxOperationEntity> = emptyList(),
) {
    requireIdentifier(budgetId, "budgetId")
    database.withWriteTransaction {
        database.budgetRecordDao().deleteBudget(budgetId)
        database.budgetSnapshotDao().deleteRecords(budgetId)
        database.budgetSnapshotDao().deleteProgress(budgetId)
        database.budgetSyncStateDao().deleteBudget(budgetId)
        database.outboxDao().deleteBudget(budgetId)
        database.draftPhotoDao().deleteBudget(budgetId)
        keeping.forEach { database.outboxDao().insert(it) }
    }
}

/**
 * Whether anything in this database still needs [budgetId]: it is the chosen budget, or has edits Actual doesn't have,
 * an unsaved transaction's photo or planning.
 */
suspend fun LocalBudgetRepository.stillNeedsBudget(budgetId: String): Boolean =
    database.withWriteTransaction {
        AppPreferencesStore(database).read()[SELECTED_BUDGET_PREFERENCE] == budgetId ||
            budgetId in budgetsWithUnresolvedWrites() ||
            database.draftPhotoDao().count(budgetId) > 0 ||
            database.planningRecordDao().allMessages(budgetId).isNotEmpty() ||
            database.planningRecordDao().all(budgetId).isNotEmpty()
    }

/** [removeBudget] unless [stillNeedsBudget], checked in the same transaction, so nothing written meanwhile is lost. */
suspend fun LocalBudgetRepository.removeUnneededBudget(budgetId: String): Boolean =
    database.withWriteTransaction {
        val needed = stillNeedsBudget(budgetId)
        if (!needed) {
            removeBudget(budgetId)
            database.planningRecordDao().deleteBudget(budgetId)
        }
        !needed
    }

suspend fun LocalBudgetRepository.clearAllLocalData() {
    database.withWriteTransaction {
        database.budgetRecordDao().deleteAll()
        database.budgetSnapshotDao().deleteAllRecords()
        database.budgetSnapshotDao().deleteAllProgress()
        database.budgetSyncStateDao().deleteAll()
        database.outboxDao().deleteAll()
        database.planningRecordDao().deleteAll()
        database.draftPhotoDao().deleteAll()
        database.appPreferenceDao().delete(AppPreferencesStore.PENDING_BUDGET_REORDERS_KEY)
    }
}

/**
 * Empties the database, keeping only [settings], then rewrites its file: deleted rows otherwise stay in it, and in the
 * log beside it, until something overwrites them.
 */
suspend fun TandemDatabase.eraseEverything(settings: Map<String, String>) {
    withWriteTransaction {
        budgetRecordDao().deleteAll()
        budgetSnapshotDao().deleteAllRecords()
        budgetSnapshotDao().deleteAllProgress()
        budgetSyncStateDao().deleteAll()
        outboxDao().deleteAll()
        planningRecordDao().deleteAll()
        draftPhotoDao().deleteAll()
        appPreferenceDao().clearAll()
        appPreferenceDao().putAll(settings.map { (name, value) -> AppPreferenceEntity(name, value) })
    }
    execute("VACUUM")
    emptyLog()
}

/** Empties the database's log, which can hold rows from before they were deleted. */
suspend fun TandemDatabase.emptyLog() = execute("PRAGMA wal_checkpoint(TRUNCATE)")

private suspend fun TandemDatabase.execute(statement: String) =
    useWriterConnection { connection ->
        connection.usePrepared(statement) { result ->
            var more = true
            while (more) more = result.step()
        }
    }
