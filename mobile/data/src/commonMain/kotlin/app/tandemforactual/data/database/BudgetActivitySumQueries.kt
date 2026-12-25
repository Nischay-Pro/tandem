package app.tandemforactual.data.database

import androidx.room3.Query

/** What the Activity list adds up: the rows above a row, a month's money and the payees the transactions name. */
interface BudgetActivitySumQueries {
    @Query(ActivityWindowSql.PLAIN_SUM_DATED)
    suspend fun sumPlainAmountsNewerThanDated(
        budgetId: String,
        accountId: String,
        cursorDate: String,
        cursorSortOrder: Double,
        cursorId: String,
    ): Long

    @Query(ActivityWindowSql.PLAIN_SUM_UNDATED)
    suspend fun sumPlainAmountsNewerThanUndated(
        budgetId: String,
        accountId: String,
        cursorSortOrder: Double,
        cursorId: String,
    ): Long

    @Query(ActivityWindowSql.SPLIT_SUM_DATED)
    suspend fun sumSplitTotalsNewerThanDated(
        budgetId: String,
        accountId: String,
        cursorDate: String,
        cursorSortOrder: Double,
        cursorId: String,
    ): Long

    @Query(ActivityWindowSql.SPLIT_SUM_UNDATED)
    suspend fun sumSplitTotalsNewerThanUndated(
        budgetId: String,
        accountId: String,
        cursorSortOrder: Double,
        cursorId: String,
    ): Long

    @Query(ActivityWindowSql.MONTH_SUMS)
    suspend fun sumMonthAmounts(
        budgetId: String,
        accountId: String?,
        monthStart: String,
        nextMonthStart: String,
    ): ActivityMonthSums

    @Query(ActivityWindowSql.PAYEE_IDS)
    suspend fun findTransactionPayeeIds(budgetId: String): List<String>

    @Query(ActivityWindowSql.SPLIT_PARTS)
    suspend fun findSplitParts(
        budgetId: String,
        parentId: String,
    ): List<BudgetRecordEntity>

    @Query(ActivityWindowSql.SELECTION_ROWS)
    suspend fun findSelectionRows(
        budgetId: String,
        recordIds: List<String>,
    ): List<ActivitySelectionRow>

    @Query(ActivityWindowSql.ROW_COUNT)
    suspend fun countActivityRows(
        budgetId: String,
        accountId: String?,
    ): Long

    @Query(ActivityWindowSql.HAS_NO_PAYEE)
    suspend fun hasTransactionWithoutPayee(budgetId: String): Boolean
}
