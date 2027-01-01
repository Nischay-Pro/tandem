package app.tandemforactual.data.database

import androidx.room3.Query
import app.tandemforactual.data.store.SEND_INTERRUPTED

interface OutboxRecovery {
    @Query(
        "UPDATE sync_outbox SET status = 'uncertain', lastErrorCode = '$SEND_INTERRUPTED', updatedAtEpochMs = :updatedAtEpochMs WHERE status = 'sending'",
    )
    suspend fun markInterruptedSendsUncertain(updatedAtEpochMs: Long): Int

    /** Keeps when each was sent, which tells whether a copy downloaded since could know of it. */
    @Query(
        "UPDATE sync_outbox SET status = 'uncertain', lastErrorCode = '$SEND_INTERRUPTED' WHERE status = 'sending' AND recordType IN (:recordTypes)",
    )
    suspend fun markInterruptedSendsUncertainForRecordTypes(recordTypes: List<String>): Int

    @Query(
        "UPDATE sync_outbox SET status = 'uncertain', lastErrorCode = '$SEND_INTERRUPTED', updatedAtEpochMs = :updatedAtEpochMs WHERE status = 'sending' AND recordType NOT IN (:recordTypes)",
    )
    suspend fun markInterruptedSendsUncertainExceptRecordTypes(
        recordTypes: List<String>,
        updatedAtEpochMs: Long,
    ): Int

    /** An edit under an id matching [earlierIds] waits for its transaction's own id instead of counting as deleted. */
    @Query(
        "UPDATE sync_outbox SET status = 'conflict', lastErrorCode = 'remote-deleted', updatedAtEpochMs = :updatedAtEpochMs WHERE budgetId = :budgetId AND recordType = 'transaction' AND recordId = :recordId AND action = 'UPDATE' AND status = 'queued' AND attemptCount = 0 AND recordId NOT GLOB :earlierIds",
    )
    suspend fun markEditsForDeletedRecord(
        budgetId: String,
        recordId: String,
        updatedAtEpochMs: Long,
        earlierIds: String,
    ): Int

    /** An edit under an id matching [earlierIds] waits for its transaction's own id instead of counting as deleted. */
    @Query(
        "UPDATE sync_outbox SET status = 'conflict', lastErrorCode = 'remote-deleted', updatedAtEpochMs = :updatedAtEpochMs WHERE budgetId = :budgetId AND recordType = 'transaction' AND action = 'UPDATE' AND status = 'queued' AND attemptCount = 0 AND recordId NOT GLOB :earlierIds AND EXISTS (SELECT 1 FROM budget_records WHERE budget_records.budgetId = sync_outbox.budgetId AND budget_records.recordType = sync_outbox.recordType AND budget_records.recordId = sync_outbox.recordId AND budget_records.remoteDeleted = 1)",
    )
    suspend fun markEditsForDeletedRecords(
        budgetId: String,
        updatedAtEpochMs: Long,
        earlierIds: String,
    ): Int

    @Query(
        """
        SELECT recordId, action, COALESCE(optimisticPayeeId, optimisticCategoryId, optimisticAccountId) AS createdId FROM sync_outbox
        WHERE recordType = 'budget-mutation'
          AND (optimisticPayeeId IS NOT NULL OR optimisticCategoryId IS NOT NULL OR optimisticAccountId IS NOT NULL)
        """,
    )
    suspend fun findCreatedRecordIds(): List<CreatedRecordIdRow>
}
