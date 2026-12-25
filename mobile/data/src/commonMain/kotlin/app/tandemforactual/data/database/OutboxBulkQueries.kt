package app.tandemforactual.data.database

import androidx.room3.Query

interface OutboxBulkQueries {
    @Query(
        "SELECT * FROM sync_outbox WHERE budgetId = :budgetId AND recordType = :recordType AND recordId IN (:recordIds) AND status IN ('queued', 'sending', 'uncertain', 'conflict', 'rejected', 'superseded', 'discarded') ORDER BY createdAtEpochMs ASC, operationId ASC",
    )
    suspend fun findPendingForRecords(
        budgetId: String,
        recordType: String,
        recordIds: List<String>,
    ): List<OutboxOperationEntity>

    @Query(
        "SELECT * FROM sync_outbox WHERE idempotencyKey >= :prefix AND idempotencyKey < :prefixEnd AND operationId > :after ORDER BY operationId ASC LIMIT :limit",
    )
    suspend fun findByKeyPrefix(
        prefix: String,
        prefixEnd: String,
        after: String,
        limit: Int,
    ): List<OutboxOperationEntity>
}
