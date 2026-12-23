package app.tandemforactual.data.database

import androidx.room3.Query

interface OutboxCounting {
    @Query(
        "SELECT * FROM sync_outbox WHERE budgetId = :budgetId AND recordType = :recordType AND status IN ('queued', 'sending', 'uncertain', 'committed') ORDER BY createdAtEpochMs ASC, operationId ASC",
    )
    suspend fun findCountableForBudget(
        budgetId: String,
        recordType: String,
    ): List<OutboxOperationEntity>
}
