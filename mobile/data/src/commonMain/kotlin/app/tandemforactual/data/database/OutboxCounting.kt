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

    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM sync_outbox
            WHERE budgetId = :budgetId AND recordType = 'budget-mutation' AND action IN (:actions) AND status IN (:statuses)
        )
        """,
    )
    suspend fun hasBudgetMutation(
        budgetId: String,
        actions: List<String>,
        statuses: List<String>,
    ): Boolean

    @Query(
        """
        SELECT recordId FROM sync_outbox
        WHERE budgetId = :budgetId AND recordType = 'budget-mutation' AND action IN (:actions) AND status IN (:statuses)
        """,
    )
    suspend fun budgetMutationRecordIds(
        budgetId: String,
        actions: List<String>,
        statuses: List<String>,
    ): List<String>

    /** Whether a queued transaction write names [quotedId], the id with its JSON quotes, so no id matches part of another. */
    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM sync_outbox
            WHERE budgetId = :budgetId AND recordType = 'transaction' AND status = 'queued' AND instr(patchJson, :quotedId) > 0
        )
        """,
    )
    suspend fun hasQueuedTransactionNaming(
        budgetId: String,
        quotedId: String,
    ): Boolean
}
