package app.tandemforactual.data.database

import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

private const val REPORT_LIVE = """localDeleted = 0 AND remoteDeleted = 0
          AND (localJson IS NOT NULL OR remoteJson IS NOT NULL)"""

private const val REPORT_INCOME_CATEGORIES = """SELECT recordId FROM budget_records
        WHERE budgetId = :budgetId AND recordType = 'category' AND $REPORT_LIVE
          AND COALESCE(
            CASE WHEN json_valid(COALESCE(localJson, remoteJson)) = 1
              THEN COALESCE(json_extract(COALESCE(localJson, remoteJson), '$.is_income'), json_extract(COALESCE(localJson, remoteJson), '$.isIncome'))
              ELSE 0
            END,
            0
          ) != 0"""

private const val REPORT_OFF_BUDGET_ACCOUNTS = """SELECT recordId FROM budget_records
        WHERE budgetId = :budgetId AND recordType = 'account' AND $REPORT_LIVE
          AND COALESCE(
            CASE WHEN json_valid(COALESCE(localJson, remoteJson)) = 1
              THEN COALESCE(json_extract(COALESCE(localJson, remoteJson), '$.offbudget'), json_extract(COALESCE(localJson, remoteJson), '$.offBudget'))
              ELSE 0
            END,
            0
          ) != 0"""

private const val REPORT_CATEGORY_IS_INCOME = "(tx.categoryId IN ($REPORT_INCOME_CATEGORIES))"

private const val REPORT_TRANSACTIONS = """FROM budget_records AS tx
    WHERE tx.budgetId = :budgetId AND tx.recordType = 'transaction'
      AND tx.recordDate IS NOT NULL AND length(tx.recordDate) >= 10
      AND tx.amountMinor IS NOT NULL
      AND tx.localDeleted = 0 AND tx.remoteDeleted = 0
      AND (tx.localJson IS NOT NULL OR tx.remoteJson IS NOT NULL)
      AND tx.isParent = 0
      AND (tx.accountId IS NULL OR tx.accountId NOT IN ($REPORT_OFF_BUDGET_ACCOUNTS))
      AND (:fromDate IS NULL OR tx.recordDate >= :fromDate)
      AND (:throughDate IS NULL OR tx.recordDate <= :throughDate)"""

/** Report totals over a budget's transactions: category months, income and spending, and account balances. */
interface BudgetRecordReports {
    @Query(
        """
    SELECT substr(tx.recordDate, 1, 7) AS monthId, tx.categoryId, SUM(-tx.amountMinor) AS spendingMinor
    $REPORT_TRANSACTIONS
      AND tx.categoryId IS NOT NULL AND $REPORT_CATEGORY_IS_INCOME = 0
    GROUP BY substr(tx.recordDate, 1, 7), tx.categoryId
    ORDER BY monthId ASC, tx.categoryId ASC
    """,
    )
    fun observeCategoryMonthAggregates(
        budgetId: String,
        fromDate: String?,
        throughDate: String?,
    ): Flow<List<CategoryMonthAggregate>>

    @Query(
        """
    SELECT substr(tx.recordDate, 1, 7) AS monthId,
           SUM(CASE
             WHEN tx.categoryId IS NOT NULL AND $REPORT_CATEGORY_IS_INCOME = 1 THEN tx.amountMinor
             WHEN tx.categoryId IS NULL AND COALESCE(tx.transfer, 0) = 0 AND tx.amountMinor > 0 THEN tx.amountMinor
             ELSE 0
           END) AS incomeMinor,
           SUM(CASE
             WHEN tx.categoryId IS NOT NULL AND $REPORT_CATEGORY_IS_INCOME = 0 THEN -tx.amountMinor
             ELSE 0
           END) AS spendingMinor
    $REPORT_TRANSACTIONS
    GROUP BY substr(tx.recordDate, 1, 7)
    ORDER BY monthId ASC
    """,
    )
    fun observeMonthlyIncomeAndSpending(
        budgetId: String,
        fromDate: String?,
        throughDate: String?,
    ): Flow<List<MonthlyIncomeSpendingAggregate>>

    @Query(
        """
    SELECT accountId, recordDate AS date, SUM(amountMinor) AS amountMinor
    FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction'
      AND accountId IS NOT NULL AND recordDate IS NOT NULL AND length(recordDate) >= 10
      AND amountMinor IS NOT NULL
      AND localDeleted = 0 AND remoteDeleted = 0
      AND (localJson IS NOT NULL OR remoteJson IS NOT NULL)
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
      AND localDeleted = 0 AND remoteDeleted = 0
      AND (localJson IS NOT NULL OR remoteJson IS NOT NULL)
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
      AND localDeleted = 0 AND remoteDeleted = 0
      AND (localJson IS NOT NULL OR remoteJson IS NOT NULL)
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

    @Query(
        """
    SELECT COALESCE(SUM(amountMinor), 0)
    FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND accountId = :accountId
      AND amountMinor IS NOT NULL AND cleared = 1 AND isParent = 0
      AND localDeleted = 0 AND remoteDeleted = 0
      AND (localJson IS NOT NULL OR remoteJson IS NOT NULL)
    """,
    )
    fun observeClearedAccountBalance(
        budgetId: String,
        accountId: String,
    ): Flow<Long>
}
