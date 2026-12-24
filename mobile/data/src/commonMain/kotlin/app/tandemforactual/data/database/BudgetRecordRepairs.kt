package app.tandemforactual.data.database

import androidx.room3.Query

interface BudgetRecordRepairs {
    @Query(
        "UPDATE budget_records SET localJson = NULL, displayName = json_extract(remoteJson, '$.name') WHERE budgetId = :budgetId AND recordType = 'payee' AND localJson IS NOT NULL AND remoteJson IS NOT NULL",
    )
    suspend fun releasePayeeOverlays(budgetId: String): Int

    @Query(
        """
        SELECT * FROM budget_records c
        WHERE c.budgetId = :budgetId AND c.recordType = 'transaction' AND c.parentId IS NOT NULL
          AND c.localJson IS NOT NULL AND c.remoteJson IS NOT NULL AND c.localDeleted = 0
          AND NOT EXISTS (
            SELECT 1 FROM sync_outbox o
            WHERE o.budgetId = c.budgetId AND o.recordType = 'transaction' AND o.recordId IN (c.recordId, c.parentId)
              AND o.status IN ('queued', 'sending', 'uncertain', 'conflict')
          )
        """,
    )
    suspend fun findStrandedPartOverlays(budgetId: String): List<BudgetRecordEntity>

    @Query(
        """
        SELECT * FROM budget_records c
        WHERE c.budgetId = :budgetId AND c.recordType = 'transaction' AND c.parentId IS NOT NULL
          AND c.remoteJson IS NULL AND c.recordId LIKE '%:split:%'
          AND EXISTS (
            SELECT 1 FROM budget_records p
            WHERE p.budgetId = c.budgetId AND p.recordType = 'transaction' AND p.recordId = c.parentId AND (p.remoteJson IS NOT NULL OR p.remoteDeleted = 1)
          )
          AND NOT EXISTS (
            SELECT 1 FROM sync_outbox o
            WHERE o.budgetId = c.budgetId AND o.recordType = 'transaction' AND o.recordId = c.parentId
              AND o.status IN ('queued', 'sending', 'uncertain', 'conflict')
          )
        """,
    )
    suspend fun findStrandedSyntheticParts(budgetId: String): List<BudgetRecordEntity>
}
