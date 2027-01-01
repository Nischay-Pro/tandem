package app.tandemforactual.data.database

import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Upsert
import app.tandemforactual.data.store.SEND_INTERRUPTED

interface OutboxWrites {
    @Query("DELETE FROM sync_outbox WHERE budgetId = :budgetId")
    suspend fun deleteBudget(budgetId: String): Int

    @Query("DELETE FROM sync_outbox")
    suspend fun deleteAll(): Int

    @Query("DELETE FROM sync_outbox WHERE operationId = :operationId AND status = 'queued' AND attemptCount = 0")
    suspend fun deleteQueuedOperation(operationId: String): Int

    @Query("DELETE FROM sync_outbox WHERE operationId = :operationId AND status = 'queued'")
    suspend fun deleteQueuedRow(operationId: String): Int

    @Query(
        "DELETE FROM sync_outbox WHERE recordType != 'budget-mutation-metadata' AND status IN ('committed', 'discarded', 'superseded') " +
            "AND updatedAtEpochMs < :cutoffEpochMs AND (status != 'committed' OR updatedAtEpochMs < " +
            "(SELECT lastSyncedAtEpochMs FROM budget_sync_state WHERE budget_sync_state.budgetId = sync_outbox.budgetId))",
    )
    suspend fun deleteExpiredTerminalWrites(cutoffEpochMs: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(operation: OutboxOperationEntity)

    @Upsert
    suspend fun put(operation: OutboxOperationEntity)

    @Query(
        "UPDATE sync_outbox SET status = 'sending', attemptCount = attemptCount + 1, updatedAtEpochMs = CASE WHEN lastErrorCode = '$SEND_INTERRUPTED' THEN updatedAtEpochMs ELSE :updatedAtEpochMs END WHERE operationId = :operationId AND status = 'queued'",
    )
    suspend fun markSending(
        operationId: String,
        updatedAtEpochMs: Long,
    ): Int
}
