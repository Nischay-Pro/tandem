package app.tandemforactual.data.database

import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

/** Finding queued writes: by budget, id, record or what is next to send. */
interface OutboxQueries {
    @Query("SELECT * FROM sync_outbox WHERE budgetId = :budgetId ORDER BY createdAtEpochMs ASC, operationId ASC")
    suspend fun findAllForBudget(budgetId: String): List<OutboxOperationEntity>

    @Query("SELECT * FROM sync_outbox WHERE operationId = :operationId")
    suspend fun find(operationId: String): OutboxOperationEntity?

    @Query(
        "SELECT EXISTS(SELECT 1 FROM sync_outbox WHERE status IN ('queued', 'sending', 'uncertain', 'conflict', 'rejected'))",
    )
    suspend fun hasUnresolvedWrites(): Boolean

    @Query("SELECT * FROM sync_outbox WHERE idempotencyKey = :idempotencyKey")
    suspend fun findByIdempotencyKey(idempotencyKey: String): OutboxOperationEntity?

    @Query("SELECT * FROM sync_outbox WHERE recordType = :recordType ORDER BY createdAtEpochMs ASC, operationId ASC")
    suspend fun findByRecordType(recordType: String): List<OutboxOperationEntity>

    @Query(
        "SELECT * FROM sync_outbox WHERE budgetId = :budgetId AND recordType = :recordType AND recordId = :recordId AND status = 'queued' AND serverOperationId IS NULL ORDER BY createdAtEpochMs DESC LIMIT 1",
    )
    suspend fun findMergeableQueuedForRecord(
        budgetId: String,
        recordType: String,
        recordId: String,
    ): OutboxOperationEntity?

    @Query(
        "SELECT * FROM sync_outbox WHERE budgetId = :budgetId AND recordType = :recordType AND recordId = :recordId AND status IN ('queued', 'sending', 'uncertain', 'conflict') ORDER BY createdAtEpochMs ASC LIMIT 1",
    )
    suspend fun findBlockingForRecord(
        budgetId: String,
        recordType: String,
        recordId: String,
    ): OutboxOperationEntity?

    @Query(
        "SELECT * FROM sync_outbox WHERE budgetId = :budgetId AND recordType = :recordType AND recordId = :recordId AND status IN ('queued', 'sending', 'uncertain', 'conflict') ORDER BY createdAtEpochMs DESC, operationId DESC LIMIT 1",
    )
    suspend fun findNewestUnresolvedForRecord(
        budgetId: String,
        recordType: String,
        recordId: String,
    ): OutboxOperationEntity?

    @Query(
        """
    SELECT queued.* FROM sync_outbox AS queued
    WHERE queued.budgetId = :budgetId
      AND queued.recordType = 'transaction'
      AND queued.status = 'queued'
      AND NOT EXISTS (
        SELECT 1 FROM sync_outbox AS blocking
        WHERE blocking.budgetId = queued.budgetId
          AND blocking.recordType = queued.recordType
          AND blocking.recordId = queued.recordId
          AND blocking.operationId != queued.operationId
          AND blocking.status IN ('sending', 'uncertain', 'conflict')
          AND (
            blocking.createdAtEpochMs < queued.createdAtEpochMs
            OR (blocking.createdAtEpochMs = queued.createdAtEpochMs AND blocking.operationId < queued.operationId)
          )
      )
    ORDER BY queued.createdAtEpochMs ASC, queued.operationId ASC
    LIMIT 1
    """,
    )
    suspend fun findNextQueued(budgetId: String): OutboxOperationEntity?

    @Query(
        "SELECT * FROM sync_outbox WHERE budgetId = :budgetId AND status IN ('queued', 'sending', 'uncertain', 'conflict', 'rejected', 'superseded', 'discarded') ORDER BY createdAtEpochMs ASC, operationId ASC",
    )
    suspend fun findPending(budgetId: String): List<OutboxOperationEntity>

    @Query(
        "SELECT * FROM sync_outbox WHERE budgetId = :budgetId AND status IN ('queued', 'sending', 'uncertain', 'conflict', 'rejected', 'superseded', 'discarded') ORDER BY createdAtEpochMs ASC, operationId ASC",
    )
    fun observePending(budgetId: String): Flow<List<OutboxOperationEntity>>
}
