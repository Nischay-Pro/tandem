package app.tandemforactual.data.database

import androidx.room3.Query

interface BudgetRecordRepairs {
    @Query(
        "UPDATE budget_records SET localJson = NULL, displayName = CASE WHEN TRIM(json_extract(remoteJson, '$.name'), ' ' || char(9) || char(10) || char(13)) = '' THEN NULL ELSE json_extract(remoteJson, '$.name') END WHERE budgetId = :budgetId AND recordType = 'payee' AND localJson IS NOT NULL AND (remoteJson IS NOT NULL OR remoteDeleted = 1)",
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

    /**
     * Records still hidden as deleted here with nothing waiting to delete them: neither their own write, their split's nor
     * that of the other side of their transfer.
     */
    @Query(
        """
        SELECT * FROM budget_records r
        WHERE r.budgetId = :budgetId AND r.localDeleted = 1 AND (r.remoteJson IS NOT NULL OR r.remoteDeleted = 1)
          AND NOT EXISTS (
            SELECT 1 FROM sync_outbox o
            WHERE o.budgetId = r.budgetId AND o.status IN ('queued', 'sending', 'uncertain', 'conflict')
              AND o.recordType = r.recordType
              AND (
                o.recordId = r.recordId
                OR (r.recordType = 'transaction'
                  AND o.recordId IN (IFNULL(r.parentId, ''), IFNULL(json_extract(r.remoteJson, '$.transferId'), '')))
              )
          )
        """,
    )
    suspend fun findSettledDeletes(budgetId: String): List<BudgetRecordEntity>
}
