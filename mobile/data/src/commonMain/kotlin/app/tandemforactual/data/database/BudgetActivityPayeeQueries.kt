package app.tandemforactual.data.database

import androidx.room3.Query

/** Activity rows of a group of payees read a window at a time, the dated rows first and the undated ones after. */
interface BudgetActivityPayeeQueries {
    @Query(ActivityWindowSql.PAYEE_DATED_OLDER)
    suspend fun findPayeeDatedOlder(
        budgetId: String,
        payeeId: String?,
        accountId: String?,
        cursorDate: String,
        cursorSortOrder: Double,
        cursorId: String,
        limit: Int,
    ): List<BudgetRecordEntity>

    @Query(ActivityWindowSql.PAYEE_DATED_NEWER)
    suspend fun findPayeeDatedNewer(
        budgetId: String,
        payeeId: String?,
        accountId: String?,
        cursorDate: String,
        cursorSortOrder: Double,
        cursorId: String,
        limit: Int,
    ): List<BudgetRecordEntity>

    @Query(ActivityWindowSql.PAYEE_UNDATED_OLDER)
    suspend fun findPayeeUndatedOlder(
        budgetId: String,
        payeeId: String?,
        accountId: String?,
        cursorSortOrder: Double,
        cursorId: String,
        limit: Int,
    ): List<BudgetRecordEntity>

    @Query(ActivityWindowSql.PAYEE_UNDATED_NEWER)
    suspend fun findPayeeUndatedNewer(
        budgetId: String,
        payeeId: String?,
        accountId: String?,
        cursorSortOrder: Double,
        cursorId: String,
        limit: Int,
    ): List<BudgetRecordEntity>
}
