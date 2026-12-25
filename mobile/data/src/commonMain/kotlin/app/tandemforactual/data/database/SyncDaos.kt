package app.tandemforactual.data.database

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface OutboxDao :
    OutboxQueries,
    OutboxBulkQueries,
    OutboxWrites,
    OutboxRecovery,
    OutboxTransactionRenames,
    OutboxCounting

@Dao
interface BudgetSyncStateDao {
    @Query("DELETE FROM budget_sync_state WHERE budgetId = :budgetId")
    suspend fun deleteBudget(budgetId: String): Int

    @Query("DELETE FROM budget_sync_state")
    suspend fun deleteAll(): Int

    @Query(
        """
        SELECT EXISTS(SELECT 1 FROM budget_records)
            OR EXISTS(SELECT 1 FROM budget_snapshot_records)
            OR EXISTS(SELECT 1 FROM budget_snapshot_progress)
            OR EXISTS(SELECT 1 FROM budget_sync_state)
            OR EXISTS(SELECT 1 FROM sync_outbox)
        """,
    )
    suspend fun hasAnyBudgetData(): Boolean

    @Query(
        """
        SELECT budgetId FROM budget_sync_state
        UNION SELECT budgetId FROM budget_records
        UNION SELECT budgetId FROM sync_outbox
        UNION SELECT budgetId FROM planning_records
        """,
    )
    suspend fun localBudgetIds(): List<String>

    @Query(
        "SELECT DISTINCT budgetId FROM sync_outbox WHERE status IN ('queued', 'sending', 'uncertain', 'conflict', 'rejected')",
    )
    suspend fun budgetsWithUnresolvedWrites(): List<String>

    @Query("SELECT * FROM budget_sync_state WHERE budgetId = :budgetId")
    suspend fun find(budgetId: String): BudgetSyncStateEntity?

    @Query(
        "SELECT * FROM budget_sync_state WHERE generation != '' AND lastSyncedAtEpochMs IS NOT NULL ORDER BY lastSyncedAtEpochMs DESC, budgetId ASC",
    )
    suspend fun findCachedBudgets(): List<BudgetSyncStateEntity>

    @Query("SELECT * FROM budget_sync_state WHERE budgetId = :budgetId")
    fun observe(budgetId: String): Flow<BudgetSyncStateEntity?>

    @Upsert
    suspend fun put(state: BudgetSyncStateEntity)
}

@Dao
interface AppPreferenceDao {
    @Query("SELECT * FROM app_preferences")
    suspend fun readAll(): List<AppPreferenceEntity>

    @Query("SELECT * FROM app_preferences WHERE name IN (:names)")
    fun observe(names: List<String>): Flow<List<AppPreferenceEntity>>

    @Query("DELETE FROM app_preferences")
    suspend fun clearAll()

    @Query("DELETE FROM app_preferences WHERE name = :name")
    suspend fun delete(name: String)

    @Upsert
    suspend fun putAll(preferences: List<AppPreferenceEntity>)
}
