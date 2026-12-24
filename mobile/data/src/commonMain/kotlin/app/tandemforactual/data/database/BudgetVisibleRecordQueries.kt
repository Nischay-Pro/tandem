package app.tandemforactual.data.database

import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

interface BudgetVisibleRecordQueries {
    @Query(
        """
    SELECT recordId FROM budget_records
    WHERE budgetId = :budgetId AND recordType = :recordType
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    ORDER BY recordDate DESC, sortOrder DESC, recordId ASC
    """,
    )
    fun observeVisibleRecordIds(
        budgetId: String,
        recordType: String,
    ): Flow<List<String>>

    @Query(
        """
    SELECT recordId FROM budget_records
    WHERE budgetId = :budgetId AND recordType = :recordType
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    ORDER BY recordDate DESC, sortOrder DESC, recordId ASC
    """,
    )
    suspend fun findVisibleRecordIds(
        budgetId: String,
        recordType: String,
    ): List<String>

    @Query(
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = :recordType AND recordId = :recordId
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    LIMIT 1
    """,
    )
    fun observeVisibleRecord(
        budgetId: String,
        recordType: String,
        recordId: String,
    ): Flow<BudgetRecordEntity?>

    @Query(
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = :recordType
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    ORDER BY recordDate DESC, sortOrder DESC, recordId ASC
    """,
    )
    fun observeVisible(
        budgetId: String,
        recordType: String,
    ): Flow<List<BudgetRecordEntity>>

    @Query(
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = :recordType
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    ORDER BY recordDate DESC, sortOrder DESC, recordId ASC
    LIMIT :limit
    """,
    )
    fun observeRecentVisible(
        budgetId: String,
        recordType: String,
        limit: Int,
    ): Flow<List<BudgetRecordEntity>>

    @Query(
        """
    SELECT COUNT(*) FROM budget_records
    WHERE budgetId = :budgetId AND recordType = :recordType
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    """,
    )
    fun observeVisibleCount(
        budgetId: String,
        recordType: String,
    ): Flow<Long>

    @Query(
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = :recordType
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    ORDER BY recordDate DESC, sortOrder DESC, recordId ASC
    """,
    )
    suspend fun findAllVisible(
        budgetId: String,
        recordType: String,
    ): List<BudgetRecordEntity>

    @Query(
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = :recordType
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    ORDER BY recordDate DESC, sortOrder DESC, recordId ASC
    LIMIT :limit OFFSET :offset
    """,
    )
    suspend fun findVisiblePage(
        budgetId: String,
        recordType: String,
        limit: Int,
        offset: Int,
    ): List<BudgetRecordEntity>

    @Query(
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = :recordType
      AND recordDate >= :fromDate
      AND (:throughDate IS NULL OR recordDate <= :throughDate)
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    ORDER BY recordDate DESC, sortOrder DESC, recordId ASC
    """,
    )
    suspend fun findVisibleFrom(
        budgetId: String,
        recordType: String,
        fromDate: String,
        throughDate: String?,
    ): List<BudgetRecordEntity>

    @Query(
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = :recordType
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    ORDER BY recordDate DESC, sortOrder DESC, recordId ASC
    LIMIT :limit
    """,
    )
    suspend fun findRecentVisible(
        budgetId: String,
        recordType: String,
        limit: Int,
    ): List<BudgetRecordEntity>

    @Query(
        """
    SELECT COUNT(*) FROM budget_records
    WHERE budgetId = :budgetId AND recordType = :recordType
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    """,
    )
    suspend fun countVisible(
        budgetId: String,
        recordType: String,
    ): Long

    @Query(
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = :recordType AND recordId IN (:recordIds)
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    """,
    )
    suspend fun findVisibleByIds(
        budgetId: String,
        recordType: String,
        recordIds: List<String>,
    ): List<BudgetRecordEntity>
}
