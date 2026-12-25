package app.tandemforactual.data.database

import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

internal const val ACCOUNT_BALANCE_SQL = """
    SELECT COALESCE(SUM(amountMinor), 0)
    FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction'
      AND accountId IS NOT NULL AND recordDate IS NOT NULL AND length(recordDate) >= 10
      AND +amountMinor IS NOT NULL
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND parentId IS NULL
      AND recordDate <= :throughDate
      AND accountId = :accountId
    """

internal const val ACCOUNT_DAILY_SQL = """
    SELECT accountId, recordDate AS date, SUM(amountMinor) AS amountMinor
    FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction'
      AND accountId IS NOT NULL AND recordDate IS NOT NULL AND length(recordDate) >= 10
      AND +amountMinor IS NOT NULL
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND parentId IS NULL
      AND recordDate <= :throughDate
    GROUP BY accountId, recordDate
    ORDER BY recordDate DESC, accountId ASC
    """

internal const val CLEARED_BALANCE_SQL = """
    SELECT COALESCE(SUM(amountMinor), 0)
    FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND accountId = :accountId
      AND +amountMinor IS NOT NULL AND cleared = 1 AND parentId IS NULL
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    """

/** Each split counts by its own total, as Actual's account balances do, not by its parts; its parts leave out. */
interface BudgetRecordReports {
    @Query(ACCOUNT_DAILY_SQL)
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
      AND +amountMinor IS NOT NULL
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND parentId IS NULL
      AND recordDate <= :throughDate
    GROUP BY accountId
    """,
    )
    suspend fun findAccountBalancesThrough(
        budgetId: String,
        throughDate: String,
    ): List<AccountBalanceAggregate>

    @Query(ACCOUNT_BALANCE_SQL)
    suspend fun findAccountBalanceThrough(
        budgetId: String,
        accountId: String,
        throughDate: String,
    ): Long

    /** The cleared balance a statement is checked against, as Actual counts it: each split by its own total, not by its parts. */
    @Query(CLEARED_BALANCE_SQL)
    fun observeClearedAccountBalance(
        budgetId: String,
        accountId: String,
    ): Flow<Long>

    /** The account's balance as Actual's close-account check reads it: a split by its parts, not by its own total. */
    @Query(
        """
    SELECT COALESCE(SUM(amountMinor), 0)
    FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction'
      AND accountId = :accountId AND recordDate IS NOT NULL AND length(recordDate) >= 10
      AND +amountMinor IS NOT NULL
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND isParent = 0
      AND recordDate <= :throughDate
    """,
    )
    suspend fun findAccountPartsBalanceThrough(
        budgetId: String,
        accountId: String,
        throughDate: String,
    ): Long
}
