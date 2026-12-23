package app.tandemforactual.data.database

import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

interface BudgetRecordLookups {
    @Query("SELECT recordType, recordId FROM budget_records WHERE budgetId = :budgetId AND remoteJson IS NOT NULL")
    suspend fun findRemoteRecordKeys(budgetId: String): List<RemoteBudgetRecordKey>

    @Query(
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = :recordType AND accountId = :accountId
      AND (:categoryId IS NULL OR categoryId = :categoryId)
      AND (:payeeId IS NULL OR payeeId = :payeeId)
      AND (:fromDate IS NULL OR recordDate >= :fromDate)
      AND (:throughDate IS NULL OR recordDate <= :throughDate)
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    ORDER BY recordDate DESC, sortOrder DESC, recordId ASC
    """,
    )
    suspend fun findVisibleForAccount(
        budgetId: String,
        recordType: String,
        accountId: String,
        categoryId: String?,
        payeeId: String?,
        fromDate: String?,
        throughDate: String?,
    ): List<BudgetRecordEntity>

    @Query(
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = :recordType AND categoryId = :categoryId
      AND (:payeeId IS NULL OR payeeId = :payeeId)
      AND (:fromDate IS NULL OR recordDate >= :fromDate)
      AND (:throughDate IS NULL OR recordDate <= :throughDate)
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    ORDER BY recordDate DESC, sortOrder DESC, recordId ASC
    """,
    )
    suspend fun findVisibleForCategory(
        budgetId: String,
        recordType: String,
        categoryId: String,
        payeeId: String?,
        fromDate: String?,
        throughDate: String?,
    ): List<BudgetRecordEntity>

    @Query(
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = :recordType AND payeeId = :payeeId
      AND (:fromDate IS NULL OR recordDate >= :fromDate)
      AND (:throughDate IS NULL OR recordDate <= :throughDate)
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    ORDER BY recordDate DESC, sortOrder DESC, recordId ASC
    """,
    )
    suspend fun findVisibleForPayee(
        budgetId: String,
        recordType: String,
        payeeId: String,
        fromDate: String?,
        throughDate: String?,
    ): List<BudgetRecordEntity>

    @Query(
        """
    SELECT categoryId FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND payeeId = :payeeId
      AND categoryId IS NOT NULL AND isParent = 0
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    ORDER BY recordDate DESC, sortOrder DESC, recordId ASC
    LIMIT 1
    """,
    )
    suspend fun findLatestCategoryForPayee(
        budgetId: String,
        payeeId: String,
    ): String?

    @Query(
        """
    SELECT payeeId FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND payeeId IS NOT NULL
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    GROUP BY payeeId
    ORDER BY MAX(recordDate) DESC, payeeId ASC
    LIMIT :limit
    """,
    )
    suspend fun findRecentPayeeIds(
        budgetId: String,
        limit: Int,
    ): List<String>

    @Query(
        "SELECT * FROM budget_records WHERE budgetId = :budgetId AND recordType = :recordType AND recordId = :recordId",
    )
    suspend fun find(
        budgetId: String,
        recordType: String,
        recordId: String,
    ): BudgetRecordEntity?

    @Query("SELECT * FROM budget_records WHERE budgetId = :budgetId AND recordType = :recordType AND recordId IN (:recordIds)")
    suspend fun findByIds(
        budgetId: String,
        recordType: String,
        recordIds: List<String>,
    ): List<BudgetRecordEntity>

    @Query(
        "SELECT * FROM budget_records WHERE budgetId = :budgetId AND recordType = :recordType AND recordId = :recordId",
    )
    fun observeStored(
        budgetId: String,
        recordType: String,
        recordId: String,
    ): Flow<BudgetRecordEntity?>

    @Query(
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction'
      AND (
        (localJson IS NOT NULL AND json_valid(localJson) = 1
          AND COALESCE(json_extract(localJson, '$.parentId'), json_extract(localJson, '$.parent_id')) = :parentId)
        OR (remoteJson IS NOT NULL AND json_valid(remoteJson) = 1
          AND COALESCE(json_extract(remoteJson, '$.parentId'), json_extract(remoteJson, '$.parent_id')) = :parentId)
      )
    """,
    )
    suspend fun findSplitChildren(
        budgetId: String,
        parentId: String,
    ): List<BudgetRecordEntity>

    @Query(
        """
    SELECT recordId FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'payee' AND localDeleted = 0 AND remoteDeleted = 0
      AND COALESCE(json_extract(localJson, '$.transfer_acct'), json_extract(remoteJson, '$.transfer_acct')) = :accountId
    ORDER BY recordId
    LIMIT 1
    """,
    )
    suspend fun findTransferPayeeId(
        budgetId: String,
        accountId: String,
    ): String?
}
