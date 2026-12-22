package app.tandemforactual.data.database

import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

private const val BODY = "COALESCE(localJson, remoteJson)"

private const val NOT_A_SPLIT_PART =
    "(CASE WHEN json_valid($BODY) = 1 THEN COALESCE(json_extract($BODY, '$.parentId'), json_extract($BODY, '$.parent_id')) END) IS NULL"

interface BudgetRecordReports {
    @Query(
        """
    SELECT accountId, recordDate AS date, SUM(amountMinor) AS amountMinor
    FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction'
      AND accountId IS NOT NULL AND recordDate IS NOT NULL AND length(recordDate) >= 10
      AND amountMinor IS NOT NULL
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND isParent = 0
      AND recordDate <= :throughDate
    GROUP BY accountId, recordDate
    ORDER BY recordDate DESC, accountId ASC
    """,
    )
    fun observeAccountDailyActivity(
        budgetId: String,
        throughDate: String,
    ): Flow<List<AccountDayAggregate>>

    @Query(
        """
    SELECT accountId, SUM(amountMinor) AS amountMinor
    FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction'
      AND accountId IS NOT NULL AND recordDate IS NOT NULL AND length(recordDate) >= 10
      AND amountMinor IS NOT NULL
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND isParent = 0
      AND recordDate <= :throughDate
    GROUP BY accountId
    """,
    )
    suspend fun findAccountBalancesThrough(
        budgetId: String,
        throughDate: String,
    ): List<AccountBalanceAggregate>

    @Query(
        """
    SELECT COALESCE(SUM(amountMinor), 0)
    FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction'
      AND accountId IS NOT NULL AND recordDate IS NOT NULL AND length(recordDate) >= 10
      AND amountMinor IS NOT NULL
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND isParent = 0
      AND recordDate <= :throughDate
      AND accountId = :accountId
    """,
    )
    suspend fun findAccountBalanceThrough(
        budgetId: String,
        accountId: String,
        throughDate: String,
    ): Long

    /** The cleared balance a statement is checked against, as Actual counts it: each split by its own total, not by its parts. */
    @Query(
        """
    SELECT COALESCE(SUM(amountMinor), 0)
    FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND accountId = :accountId
      AND amountMinor IS NOT NULL AND cleared = 1 AND $NOT_A_SPLIT_PART
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    """,
    )
    fun observeClearedAccountBalance(
        budgetId: String,
        accountId: String,
    ): Flow<Long>
}
