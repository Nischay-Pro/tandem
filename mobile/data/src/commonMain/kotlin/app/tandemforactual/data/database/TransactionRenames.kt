package app.tandemforactual.data.database

import androidx.room3.Query

/** Moves queued transaction changes from an id an earlier version of Tandem made to the transaction's own. */
interface OutboxTransactionRenames {
    @Query("SELECT DISTINCT recordId FROM sync_outbox WHERE budgetId = :budgetId AND recordType = 'transaction' AND recordId GLOB :pattern")
    suspend fun findTransactionIdsMatching(
        budgetId: String,
        pattern: String,
    ): List<String>

    @Query(
        "UPDATE sync_outbox SET recordId = :actualId, optimisticJson = json_set(optimisticJson, '$.id', :actualId) WHERE budgetId = :budgetId AND recordType = 'transaction' AND recordId = :tandemId",
    )
    suspend fun renameTransaction(
        budgetId: String,
        tandemId: String,
        actualId: String,
    ): Int
}

/** Moves what this device shows for a transaction from an id an earlier version of Tandem made to its own. */
interface RecordTransactionRenames {
    @Query(
        "UPDATE budget_records SET recordId = :actualId, localJson = json_set(localJson, '$.id', :actualId) WHERE budgetId = :budgetId AND recordType = 'transaction' AND recordId = :tandemId",
    )
    suspend fun renameTransaction(
        budgetId: String,
        tandemId: String,
        actualId: String,
    ): Int

    /** Moves a split's local parts to its new id; a part that hasn't synced is named after its split. */
    @Query(
        "UPDATE OR REPLACE budget_records SET recordId = replace(recordId, :tandemId, :actualId), parentId = :actualId, localJson = json_set(localJson, '$.id', replace(recordId, :tandemId, :actualId), '$.parentId', :actualId) WHERE budgetId = :budgetId AND recordType = 'transaction' AND json_extract(CASE WHEN json_valid(localJson) THEN localJson END, '$.parentId') = :tandemId",
    )
    suspend fun renameSplitParent(
        budgetId: String,
        tandemId: String,
        actualId: String,
    ): Int

    /** Drops the other sides shown for waiting transfers once Actual's own has arrived, or their transaction is gone or no longer a transfer. */
    @Query(
        """
    DELETE FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND remoteJson IS NULL AND localJson IS NOT NULL
      AND recordId LIKE '%-transfer'
      AND NOT EXISTS (
        SELECT 1 FROM budget_records AS own
        WHERE own.budgetId = budget_records.budgetId AND own.recordType = 'transaction'
          AND own.recordId = substr(budget_records.recordId, 1, length(budget_records.recordId) - 9)
          AND own.localDeleted = 0
          AND own.remoteDeleted = 0
          AND (
            (
              COALESCE(json_extract(own.remoteJson, '$.transferId'), json_extract(own.remoteJson, '$.transfer_id')) IS NOT NULL
              AND NOT EXISTS (
                SELECT 1 FROM budget_records AS real
                WHERE real.budgetId = own.budgetId AND real.recordType = 'transaction'
                  AND real.remoteJson IS NOT NULL AND real.remoteDeleted = 0
                  AND real.recordId = COALESCE(json_extract(own.remoteJson, '$.transferId'), json_extract(own.remoteJson, '$.transfer_id'))
              )
            )
            OR (
              own.localJson IS NOT NULL
              AND COALESCE(json_extract(own.remoteJson, '$.transferId'), json_extract(own.remoteJson, '$.transfer_id')) IS NULL
            )
          )
      )
    """,
    )
    suspend fun deleteSupersededTransferSides(budgetId: String): Int
}
