package app.tandemforactual.data.database

import androidx.room3.Query

/** Activity rows read a window at a time: the rows next to a cursor in each order the list can have. */
interface BudgetActivityWindowQueries {
    @Query(ActivityWindowSql.DATED_OLDER)
    suspend fun findDatedOlder(
        budgetId: String,
        cursorDate: String,
        cursorSortOrder: Double,
        cursorId: String,
        limit: Int,
    ): List<BudgetRecordEntity>

    @Query(ActivityWindowSql.DATED_NEWER)
    suspend fun findDatedNewer(
        budgetId: String,
        cursorDate: String,
        cursorSortOrder: Double,
        cursorId: String,
        limit: Int,
    ): List<BudgetRecordEntity>

    @Query(ActivityWindowSql.DATED_OLDER_ACCOUNT)
    suspend fun findDatedOlderInAccount(
        budgetId: String,
        accountId: String,
        cursorDate: String,
        cursorSortOrder: Double,
        cursorId: String,
        limit: Int,
    ): List<BudgetRecordEntity>

    @Query(ActivityWindowSql.DATED_NEWER_ACCOUNT)
    suspend fun findDatedNewerInAccount(
        budgetId: String,
        accountId: String,
        cursorDate: String,
        cursorSortOrder: Double,
        cursorId: String,
        limit: Int,
    ): List<BudgetRecordEntity>

    @Query(ActivityWindowSql.UNDATED_OLDER)
    suspend fun findUndatedOlder(
        budgetId: String,
        accountId: String?,
        cursorSortOrder: Double,
        cursorId: String,
        limit: Int,
    ): List<BudgetRecordEntity>

    @Query(ActivityWindowSql.UNDATED_NEWER)
    suspend fun findUndatedNewer(
        budgetId: String,
        accountId: String?,
        cursorSortOrder: Double,
        cursorId: String,
        limit: Int,
    ): List<BudgetRecordEntity>

    @Query(ActivityWindowSql.LARGEST_FORWARD)
    suspend fun findLargestForward(
        budgetId: String,
        accountId: String?,
        hasCursor: Boolean,
        cursorAmountKey: Long,
        cursorDate: String?,
        cursorSortOrder: Double,
        cursorId: String,
        limit: Int,
    ): List<BudgetRecordEntity>

    @Query(ActivityWindowSql.LARGEST_BACKWARD)
    suspend fun findLargestBackward(
        budgetId: String,
        accountId: String?,
        hasCursor: Boolean,
        cursorAmountKey: Long,
        cursorDate: String?,
        cursorSortOrder: Double,
        cursorId: String,
        limit: Int,
    ): List<BudgetRecordEntity>

    @Query(ActivityWindowSql.SMALLEST_FORWARD)
    suspend fun findSmallestForward(
        budgetId: String,
        accountId: String?,
        hasCursor: Boolean,
        cursorAmountKey: Long,
        cursorDate: String?,
        cursorSortOrder: Double,
        cursorId: String,
        limit: Int,
    ): List<BudgetRecordEntity>

    @Query(ActivityWindowSql.SMALLEST_BACKWARD)
    suspend fun findSmallestBackward(
        budgetId: String,
        accountId: String?,
        hasCursor: Boolean,
        cursorAmountKey: Long,
        cursorDate: String?,
        cursorSortOrder: Double,
        cursorId: String,
        limit: Int,
    ): List<BudgetRecordEntity>
}
