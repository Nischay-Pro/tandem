package app.tandemforactual.data.store

import androidx.room3.useWriterConnection
import androidx.room3.withWriteTransaction
import app.tandemforactual.data.database.AppPreferenceEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.PHOTO_TYPES
import app.tandemforactual.data.planning.deleteAll
import app.tandemforactual.data.planning.deleteBudgetHoldingLock
import app.tandemforactual.data.planning.withPlanningLock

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
                // Judged as not applied, so the next send has nothing to check.
                val judged = write.isTriedEdit() && write.lastErrorCode == SEND_INTERRUPTED
                write.copy(lastErrorCode = write.lastErrorCode.takeUnless { judged }, updatedAtEpochMs = now())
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
internal const val SEND_INTERRUPTED = "process-restarted-during-send"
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

/** Why this database still needs a budget: it is the chosen one, or holds something found nowhere else. */
enum class BudgetNeed {
    OPEN,
    UNSENT,
    MAY_BE_UNSENT,
    PHOTO,
    PLAN,
}

suspend fun LocalBudgetRepository.budgetNeed(budgetId: String): BudgetNeed? =
    database.withWriteTransaction {
        val planning = database.planningRecordDao().allMessages(budgetId)
        when {
            AppPreferencesStore(database).read()[SELECTED_BUDGET_PREFERENCE] == budgetId -> BudgetNeed.OPEN
            budgetId in budgetsWithUnresolvedWrites() -> BudgetNeed.UNSENT
            database.draftPhotoDao().count(budgetId) > 0 -> BudgetNeed.PHOTO
            planning.isEmpty() -> null
            planning.all { it.recordType in PHOTO_TYPES } -> BudgetNeed.PHOTO
            else -> BudgetNeed.PLAN
        }
    }

/** [removeBudget] unless there's a [budgetNeed], checked in the same transaction, so nothing written meanwhile is lost. */
suspend fun LocalBudgetRepository.removeUnneededBudget(budgetId: String): Boolean =
    withPlanningLock {
        database.withWriteTransaction {
            val unneeded = budgetNeed(budgetId) == null
            if (unneeded) {
                removeBudget(budgetId)
                database.planningRecordDao().deleteBudgetHoldingLock(budgetId)
            }
            unneeded
        }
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

/**
 * Empties the database's log, which can hold rows from before they were deleted. False when a reader kept it from
 * being emptied.
 */
suspend fun TandemDatabase.emptyLog(): Boolean =
    useWriterConnection { connection ->
        connection.usePrepared("PRAGMA wal_checkpoint(TRUNCATE)") { it.step() && it.getLong(0) == 0L }
    }

private suspend fun TandemDatabase.execute(statement: String) =
    useWriterConnection { connection ->
        connection.usePrepared(statement) { result ->
            var more = true
            while (more) more = result.step()
        }
    }
