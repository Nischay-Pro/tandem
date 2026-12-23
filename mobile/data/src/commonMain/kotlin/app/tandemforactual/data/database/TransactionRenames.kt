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
}
