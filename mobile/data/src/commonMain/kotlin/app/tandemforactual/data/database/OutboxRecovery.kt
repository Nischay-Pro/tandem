package app.tandemforactual.data.database

import androidx.room3.Query

/** Marking writes whose send was cut short as uncertain, and edits to a record deleted on the server as conflicts. */
interface OutboxRecovery {
    @Query(
        "UPDATE sync_outbox SET status = 'uncertain', lastErrorCode = 'process-restarted-during-send', updatedAtEpochMs = :updatedAtEpochMs WHERE status = 'sending'",
    )
    suspend fun markInterruptedSendsUncertain(updatedAtEpochMs: Long): Int

    @Query(
        "UPDATE sync_outbox SET status = 'uncertain', lastErrorCode = 'process-restarted-during-send', updatedAtEpochMs = :updatedAtEpochMs WHERE status = 'sending' AND recordType IN (:recordTypes)",
    )
    suspend fun markInterruptedSendsUncertainForRecordTypes(
        recordTypes: List<String>,
        updatedAtEpochMs: Long,
    ): Int

    @Query(
        "UPDATE sync_outbox SET status = 'uncertain', lastErrorCode = 'process-restarted-during-send', updatedAtEpochMs = :updatedAtEpochMs WHERE status = 'sending' AND recordType NOT IN (:recordTypes)",
    )
    suspend fun markInterruptedSendsUncertainExceptRecordTypes(
        recordTypes: List<String>,
        updatedAtEpochMs: Long,
    ): Int

    @Query(
        "UPDATE sync_outbox SET status = 'conflict', lastErrorCode = 'remote-deleted', updatedAtEpochMs = :updatedAtEpochMs WHERE budgetId = :budgetId AND recordType = 'transaction' AND recordId = :recordId AND action = 'UPDATE' AND status = 'queued' AND attemptCount = 0",
    )
    suspend fun markEditsForDeletedRecord(
        budgetId: String,
        recordId: String,
        updatedAtEpochMs: Long,
    ): Int

    @Query(
        "UPDATE sync_outbox SET status = 'conflict', lastErrorCode = 'remote-deleted', updatedAtEpochMs = :updatedAtEpochMs WHERE budgetId = :budgetId AND recordType = 'transaction' AND action = 'UPDATE' AND status = 'queued' AND attemptCount = 0 AND EXISTS (SELECT 1 FROM budget_records WHERE budget_records.budgetId = sync_outbox.budgetId AND budget_records.recordType = sync_outbox.recordType AND budget_records.recordId = sync_outbox.recordId AND budget_records.remoteDeleted = 1)",
    )
    suspend fun markEditsForDeletedRecords(
        budgetId: String,
        updatedAtEpochMs: Long,
    ): Int
}
