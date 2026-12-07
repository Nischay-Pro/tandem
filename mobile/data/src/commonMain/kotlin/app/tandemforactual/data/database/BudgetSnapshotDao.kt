package app.tandemforactual.data.database

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert

@Dao
interface BudgetSnapshotDao {
    @Query("SELECT * FROM budget_snapshot_progress WHERE budgetId = :budgetId LIMIT 1")
    suspend fun findProgress(budgetId: String): BudgetSnapshotProgressEntity?

    @Upsert
    suspend fun putProgress(progress: BudgetSnapshotProgressEntity)

    @Query("DELETE FROM budget_snapshot_progress WHERE budgetId = :budgetId")
    suspend fun deleteProgress(budgetId: String): Int

    @Upsert
    suspend fun putAll(records: List<BudgetSnapshotRecordEntity>)

    @Query(
        "SELECT * FROM budget_snapshot_records WHERE budgetId = :budgetId AND snapshotKey = :snapshotKey AND (:afterType IS NULL OR recordType > :afterType OR (recordType = :afterType AND recordId > :afterId)) ORDER BY recordType ASC, recordId ASC LIMIT :limit",
    )
    suspend fun findPage(
        budgetId: String,
        snapshotKey: String,
        afterType: String?,
        afterId: String?,
        limit: Int,
    ): List<BudgetSnapshotRecordEntity>

    @Query("DELETE FROM budget_snapshot_records WHERE budgetId = :budgetId")
    suspend fun deleteRecords(budgetId: String): Int

    @Query("DELETE FROM budget_snapshot_records")
    suspend fun deleteAllRecords(): Int

    @Query("DELETE FROM budget_snapshot_progress")
    suspend fun deleteAllProgress(): Int
}
