package app.tandemforactual.data.database

import androidx.room3.Query

/** A bulk action whose writes still wait on this device: its group, how many, and when it began. */
data class WaitingBulkGroup(
    val groupId: String,
    val writes: Int,
    val startedAtEpochMs: Long,
)

interface OutboxBulkQueries {
    @Query(
        "SELECT * FROM sync_outbox WHERE budgetId = :budgetId AND recordType = :recordType AND action = 'UPDATE' AND baseSnapshotJson IS NOT NULL AND operationId IN (:operationIds)",
    )
    suspend fun findUpdatesWithBase(
        budgetId: String,
        recordType: String,
        operationIds: List<String>,
    ): List<OutboxOperationEntity>

    @Query(
        "SELECT * FROM sync_outbox WHERE budgetId = :budgetId AND recordType = :recordType AND recordId IN (:recordIds) AND status IN ('queued', 'sending', 'uncertain', 'conflict', 'rejected', 'superseded', 'discarded') ORDER BY createdAtEpochMs ASC, rowid ASC",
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

    @Query(
        "SELECT COUNT(*) FROM sync_outbox WHERE budgetId = :budgetId AND status = :status",
    )
    suspend fun countByStatus(
        budgetId: String,
        status: String,
    ): Int

    @Query(
        "SELECT * FROM sync_outbox WHERE budgetId = :budgetId AND recordType IN (:recordTypes) AND status IN (:statuses) AND (patchJson LIKE '%' || :text || '%' OR optimisticJson LIKE '%' || :text || '%') ORDER BY createdAtEpochMs ASC, rowid ASC",
    )
    suspend fun findMentioning(
        budgetId: String,
        recordTypes: List<String>,
        statuses: List<String>,
        text: String,
    ): List<OutboxOperationEntity>

    @Query(
        "SELECT * FROM sync_outbox WHERE budgetId = :budgetId AND recordType = :recordType AND status = :status ORDER BY createdAtEpochMs ASC, rowid ASC",
    )
    suspend fun findByTypeAndStatus(
        budgetId: String,
        recordType: String,
        status: String,
    ): List<OutboxOperationEntity>

    @Query(
        "SELECT * FROM sync_outbox WHERE budgetId = :budgetId AND recordType = :recordType AND status IN ('queued', 'sending', 'uncertain', 'conflict', 'rejected', 'superseded', 'discarded') AND operationId > :after ORDER BY operationId ASC LIMIT :limit",
    )
    suspend fun findPendingPage(
        budgetId: String,
        recordType: String,
        after: String,
        limit: Int,
    ): List<OutboxOperationEntity>

    @Query(
        "SELECT EXISTS(SELECT 1 FROM sync_outbox WHERE budgetId = :budgetId AND status IN ('queued', 'sending', 'uncertain', 'conflict', 'rejected'))",
    )
    suspend fun hasUnsent(budgetId: String): Boolean

    @Query(
        "SELECT COUNT(*) FROM sync_outbox WHERE budgetId = :budgetId AND recordType IN (:recordTypes) AND status = :status",
    )
    suspend fun countByTypesAndStatus(
        budgetId: String,
        recordTypes: List<String>,
        status: String,
    ): Int

    @Query(
        "SELECT * FROM sync_outbox WHERE budgetId = :budgetId AND recordType = :recordType ORDER BY updatedAtEpochMs DESC, rowid DESC LIMIT :limit",
    )
    suspend fun findNewest(
        budgetId: String,
        recordType: String,
        limit: Int,
    ): List<OutboxOperationEntity>

    @Query(
        """
    SELECT substr(idempotencyKey, 6, instr(substr(idempotencyKey, 6), ':') - 1) AS groupId,
           COUNT(*) AS writes,
           MIN(createdAtEpochMs) AS startedAtEpochMs
    FROM sync_outbox
    WHERE budgetId = :budgetId AND idempotencyKey LIKE 'bulk:%' AND status = 'queued' AND serverOperationId IS NULL
    GROUP BY groupId
    ORDER BY startedAtEpochMs DESC
    LIMIT :limit
    """,
    )
    suspend fun findWaitingBulkGroups(
        budgetId: String,
        limit: Int,
    ): List<WaitingBulkGroup>
}
