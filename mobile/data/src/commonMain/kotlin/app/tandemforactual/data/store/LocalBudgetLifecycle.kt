package app.tandemforactual.data.store

import androidx.room3.withWriteTransaction
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.planning.deleteAll

suspend fun LocalBudgetRepository.importBudgetWrites(writes: List<OutboxOperationEntity>) {
    database.withWriteTransaction {
        val outbox = database.outboxDao()
        writes.forEach { write -> if (outbox.find(write.operationId) == null) outbox.insert(write) }
    }
}

/** Edits that never reached Actual, queued again so they replay against a fresh download of the budget. */
suspend fun LocalBudgetRepository.unsentWrites(budgetId: String): List<OutboxOperationEntity> =
    budgetWrites(budgetId).filter { it.status in UNSENT_STATUSES }.map {
        it.copy(status = "queued", attemptCount = 0, serverOperationId = null, lastErrorCode = null, updatedAtEpochMs = now())
    }

private val UNSENT_STATUSES = setOf("queued", "sending", "uncertain", "conflict", "rejected")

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
        keeping.forEach { database.outboxDao().insert(it) }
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
        database.appPreferenceDao().delete(AppPreferencesStore.PENDING_BUDGET_REORDERS_KEY)
    }
}
