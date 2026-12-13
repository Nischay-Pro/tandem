package app.tandemforactual.data.database

import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Upsert

/** Writes to the device's copy of a budget's records: remote state, local overlays and tombstones. */
interface BudgetRecordWrites {
    @Query("DELETE FROM budget_records WHERE budgetId = :budgetId")
    suspend fun deleteBudget(budgetId: String): Int

    @Query("DELETE FROM budget_records")
    suspend fun deleteAll(): Int

    @Query(
        "SELECT * FROM budget_records WHERE budgetId = :budgetId AND (localJson IS NOT NULL OR localDeleted = 1)",
    )
    suspend fun findLocalOverlays(budgetId: String): List<BudgetRecordEntity>

    @Upsert
    suspend fun put(record: BudgetRecordEntity)

    @Query(
        "DELETE FROM budget_records WHERE budgetId = :budgetId AND recordType = :recordType AND recordId = :recordId AND localJson IS NOT NULL",
    )
    suspend fun deleteLocalOverlay(
        budgetId: String,
        recordType: String,
        recordId: String,
    ): Int

    @Upsert
    suspend fun putAll(records: List<BudgetRecordEntity>)

    @Query(
        "UPDATE budget_records SET remoteDeleted = 1, remoteJson = NULL, remoteRevision = :revision, syncGeneration = :generation WHERE budgetId = :budgetId AND recordType = :recordType AND recordId = :recordId",
    )
    suspend fun applyTombstone(
        budgetId: String,
        recordType: String,
        recordId: String,
        revision: String?,
        generation: String,
    ): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTombstone(record: BudgetRecordEntity)

    @Query(
        "UPDATE budget_records SET localJson = NULL, localDeleted = 0 WHERE budgetId = :budgetId AND recordType = :recordType AND recordId = :recordId",
    )
    suspend fun clearLocalOverlay(
        budgetId: String,
        recordType: String,
        recordId: String,
    ): Int

    @Query(
        "UPDATE budget_records SET remoteDeleted = 1, remoteJson = NULL, remoteRevision = NULL WHERE budgetId = :budgetId AND recordType = :recordType AND recordId IN (:recordIds) AND remoteJson IS NOT NULL",
    )
    suspend fun tombstoneRemoteRecords(
        budgetId: String,
        recordType: String,
        recordIds: List<String>,
    ): Int

    @Query(
        "UPDATE budget_records SET remoteDeleted = 1, remoteJson = NULL, remoteRevision = NULL WHERE budgetId = :budgetId AND remoteJson IS NOT NULL AND recordType != 'budget-settings' AND NOT EXISTS (SELECT 1 FROM budget_snapshot_records AS staged WHERE staged.budgetId = :budgetId AND staged.snapshotKey = :snapshotKey AND staged.recordType = budget_records.recordType AND staged.recordId = budget_records.recordId)",
    )
    suspend fun tombstoneRemoteRecordsMissingFromSnapshot(
        budgetId: String,
        snapshotKey: String,
    ): Int
}
