package app.tandemforactual.data.database

import androidx.room3.Query

/** What search keeps of each transaction's notes beside them, and the reads that fill it. */
interface BudgetSearchTextQueries {
    @Query("SELECT MIN(budgetId) FROM budget_records WHERE budgetId > :budgetId")
    suspend fun findNextBudgetId(budgetId: String): String?

    @Query(
        """
        SELECT budgetId, recordId, notes, searchText, searchTags FROM budget_records
        WHERE budgetId = :budgetId AND recordType = 'transaction' AND recordId > :recordId AND notes IS NOT NULL
        ORDER BY recordId LIMIT :limit
        """,
    )
    suspend fun findSearchTextBatch(
        budgetId: String,
        recordId: String,
        limit: Int,
    ): List<SearchTextRow>

    @Query(
        """
        SELECT DISTINCT amountMinor FROM budget_records
        WHERE budgetId = :budgetId AND recordType = 'transaction' AND amountMinor IS NOT NULL
        """,
    )
    suspend fun findAmounts(budgetId: String): List<Long>

    @Query(
        """
        UPDATE budget_records SET searchText = :searchText, searchTags = :searchTags
        WHERE budgetId = :budgetId AND recordType = 'transaction' AND recordId = :recordId AND notes = :notes
        """,
    )
    suspend fun updateSearchText(
        budgetId: String,
        recordId: String,
        notes: String,
        searchText: String,
        searchTags: String,
    ): Int
}

/** A transaction's notes with the search columns stored for them. */
data class SearchTextRow(
    val budgetId: String,
    val recordId: String,
    val notes: String,
    val searchText: String,
    val searchTags: String,
)
