package app.tandemforactual.data.database

import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

/** The budget's off-budget accounts, read like the screens do: a flag that is `true` or the text "true". Their transactions carry no category. */
private const val OFF_BUDGET_ACCOUNTS =
    """
    SELECT recordId FROM (
      SELECT recordId, CASE WHEN json_valid(COALESCE(localJson, remoteJson)) THEN COALESCE(localJson, remoteJson) END AS body
      FROM budget_records
      WHERE budgetId = :budgetId AND recordType = 'account')
    WHERE json_type(body, '$.offbudget') = 'true'
      OR (json_type(body, '$.offbudget') = 'text' AND json_extract(body, '$.offbudget') = 'true')
      OR json_type(body, '$.offBudget') = 'true'
      OR (json_type(body, '$.offBudget') = 'text' AND json_extract(body, '$.offBudget') = 'true')
    """

/** The payees that move money to a budget account. Actual gives such a transfer no category, whether or not it is linked. */
private const val BUDGET_TRANSFER_PAYEES =
    """
    SELECT payee.recordId FROM budget_records payee
    JOIN budget_records account ON account.budgetId = payee.budgetId AND account.recordType = 'account'
      AND account.recordId = json_extract(
        CASE WHEN json_valid(COALESCE(payee.localJson, payee.remoteJson)) THEN COALESCE(payee.localJson, payee.remoteJson) END,
        '$.transfer_acct')
    WHERE payee.budgetId = :budgetId AND payee.recordType = 'payee' AND payee.remoteDeleted = 0 AND account.remoteDeleted = 0
      AND account.recordId NOT IN ($OFF_BUDGET_ACCOUNTS)
    """

/** A new split becomes a parent only once Actual has it. Until then its lines, which carry the categories, are in its own body. */
private const val NOT_AN_UNSENT_SPLIT =
    "COALESCE(json_array_length(CASE WHEN json_valid(localJson) THEN localJson END, '$.subtransactions'), 0) = 0"

interface BudgetTransactionQueries {
    @Query(
        """
    SELECT recordId, recordDate, accountId, categoryId, payeeId, amountMinor, notes,
           cleared, reconciled, approved, matched, transfer, isParent,
           CASE WHEN isParent = 1 THEN COALESCE(localJson, remoteJson) END AS splitJson
    FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction'
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    ORDER BY recordDate DESC, sortOrder DESC, recordId ASC
    """,
    )
    fun observeSearchableTransactions(budgetId: String): Flow<List<SearchableBudgetTransaction>>

    @Query(
        """
    SELECT notes FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction'
      AND notes LIKE '%#%'
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    """,
    )
    fun observeNotesWithHash(budgetId: String): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM budget_records WHERE budgetId = :budgetId")
    fun observeRecordCount(budgetId: String): Flow<Long>

    @Query(
        """
    SELECT payeeId, importedPayee, COUNT(*) AS total FROM (
        SELECT payeeId,
               CASE json_type(body, '$.importedPayee')
                   WHEN 'text' THEN json_extract(body, '$.importedPayee')
                   WHEN 'integer' THEN CAST(json_extract(body, '$.importedPayee') AS TEXT)
                   WHEN 'real' THEN CAST(json_extract(body, '$.importedPayee') AS TEXT)
                   WHEN 'true' THEN 'true'
                   WHEN 'false' THEN 'false'
               END AS importedPayee
        FROM (
            SELECT payeeId, CASE WHEN json_valid(COALESCE(localJson, remoteJson)) THEN COALESCE(localJson, remoteJson) END AS body
            FROM budget_records
            WHERE budgetId = :budgetId AND recordType = 'transaction' AND payeeId IS NOT NULL
              AND localDeleted = 0
              AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
        )
    )
    WHERE importedPayee IS NOT NULL AND trim(importedPayee, ' ' || char(9, 10, 11, 12, 13)) <> ''
    GROUP BY payeeId, importedPayee
    ORDER BY payeeId, importedPayee
    """,
    )
    fun observeImportedTexts(budgetId: String): Flow<List<ImportedTextCount>>

    /**
     * The newest [limit] on-budget transactions waiting for a category, without the body the server sent: the screens read
     * the cached columns and the body of an edit waiting on this device, never the server's. A budget nobody has
     * categorized yet lists every transaction here, so only a window of them is read; [observeUncategorizedCount] has
     * the whole number.
     */
    @Query(
        """
    SELECT budgetId, recordType, recordId, NULL AS remoteJson, remoteRevision, localJson, localDeleted, remoteDeleted,
           syncGeneration, recordDate, accountId, categoryId, payeeId, amountMinor, budgetMonth, displayName, notes,
           cleared, reconciled, approved, matched, transfer, isParent, sortOrder, parentId
    FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction'
      AND categoryId IS NULL AND isParent = 0 AND $NOT_AN_UNSENT_SPLIT
      AND (payeeId IS NULL OR payeeId NOT IN ($BUDGET_TRANSFER_PAYEES))
      AND (accountId IS NULL OR accountId NOT IN ($OFF_BUDGET_ACCOUNTS))
      AND amountMinor IS NOT NULL
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    ORDER BY recordDate DESC, sortOrder DESC, recordId ASC
    LIMIT :limit
    """,
    )
    fun observeUncategorizedTransactions(
        budgetId: String,
        limit: Int,
    ): Flow<List<BudgetRecordEntity>>

    @Query(
        """
    SELECT COUNT(*) FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction'
      AND categoryId IS NULL AND isParent = 0 AND $NOT_AN_UNSENT_SPLIT
      AND (payeeId IS NULL OR payeeId NOT IN ($BUDGET_TRANSFER_PAYEES))
      AND (accountId IS NULL OR accountId NOT IN ($OFF_BUDGET_ACCOUNTS))
      AND amountMinor IS NOT NULL
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    """,
    )
    fun observeUncategorizedCount(budgetId: String): Flow<Long>

    @Query(
        """
    SELECT recordId FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction'
      AND categoryId IS NULL AND isParent = 0 AND $NOT_AN_UNSENT_SPLIT
      AND (payeeId IS NULL OR payeeId NOT IN ($BUDGET_TRANSFER_PAYEES))
      AND (accountId IS NULL OR accountId NOT IN (:offBudgetAccountIds))
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    """,
    )
    suspend fun findUncategorizedTransactionIds(
        budgetId: String,
        offBudgetAccountIds: List<String>,
    ): List<String>

    @Query(
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND accountId = :accountId
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    ORDER BY recordDate DESC, sortOrder DESC, recordId ASC
    LIMIT :limit
    OFFSET :offset
    """,
    )
    fun observeRecentTransactionsForAccount(
        budgetId: String,
        accountId: String,
        limit: Int,
        offset: Int,
    ): Flow<List<BudgetRecordEntity>>

    @Query(
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction'
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND recordDate <= :cursorDate
      AND NOT (recordDate = :cursorDate AND (sortOrder > :cursorSortOrder OR (sortOrder = :cursorSortOrder AND recordId <= :cursorId)))
    ORDER BY recordDate DESC, sortOrder DESC, recordId ASC
    LIMIT :limit
    """,
    )
    suspend fun findDatedTransactionPage(
        budgetId: String,
        cursorDate: String,
        cursorSortOrder: Double,
        cursorId: String,
        limit: Int,
    ): List<BudgetRecordEntity>

    @Query(
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction'
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
      AND recordDate IS NULL AND recordId > :cursorId
    ORDER BY recordId ASC
    LIMIT :limit
    """,
    )
    suspend fun findUndatedTransactionPage(
        budgetId: String,
        cursorId: String,
        limit: Int,
    ): List<BudgetRecordEntity>

    @Query(
        """
    SELECT recordId FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND recordId IN (:keys)
      AND (localJson IS NOT NULL OR localDeleted = 1 OR remoteDeleted = 0)
    UNION
    SELECT importedId FROM (
      SELECT CASE WHEN json_valid(COALESCE(localJson, remoteJson))
        THEN json_extract(COALESCE(localJson, remoteJson), '$.importedId') END AS importedId
      FROM budget_records
      WHERE budgetId = :budgetId AND recordType = 'transaction'
        AND (localJson IS NOT NULL OR localDeleted = 1 OR remoteDeleted = 0)
    ) WHERE importedId IN (:keys)
    """,
    )
    suspend fun findKnownTransactionKeys(
        budgetId: String,
        keys: List<String>,
    ): List<String>

    @Query(
        """
    SELECT * FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND COALESCE(localJson, remoteJson) LIKE :pattern
      AND localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))
    """,
    )
    fun observeVisibleTransactionsLike(
        budgetId: String,
        pattern: String,
    ): Flow<List<BudgetRecordEntity>>
}
