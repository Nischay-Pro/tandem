package app.tandemforactual.data.database

import androidx.room3.Dao
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

private const val USAGE_VISIBLE = """localDeleted = 0
      AND (localJson IS NOT NULL OR (remoteJson IS NOT NULL AND remoteDeleted = 0))"""

private const val USAGE_BODY = "COALESCE(localJson, remoteJson)"

/**
 * The one rule for counting transactions, as in Actual's transaction view: deleted ones are left out, a split counts its
 * lines and not their parent, and every account counts, off-budget ones included. [countsAsTransaction] is the same rule.
 */
private const val USAGE_LEAF_TRANSACTIONS = """FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND isParent = 0 AND +amountMinor IS NOT NULL
      AND $USAGE_VISIBLE"""

/** Whether a visible transaction counts as one, by the same rule as [BudgetUsageDao.countTransactions]. */
val SearchableBudgetTransaction.countsAsTransaction: Boolean get() = !isParent && amountMinor != null

private const val USAGE_RULE_ITEM_MATCH = """AS item,
        json_each(CASE WHEN item.type = 'object' THEN item.value ELSE '{}' END, '$.value') AS target
      WHERE (CASE WHEN item.type = 'object' THEN json_extract(item.value, '$.field') END) IN (:fields)
        AND target.value IN (:ids)"""

/** A transaction a schedule may account for. */
data class ScheduleCandidate(
    val recordId: String,
    val payeeId: String?,
    val amountMinor: Long?,
    val linked: Boolean,
)

/** How many transactions use one payee. */
data class PayeeTransactionCount(
    val payeeId: String,
    val transactions: Long,
)

@Dao
interface BudgetUsageDao {
    @Query("SELECT COUNT(*) $USAGE_LEAF_TRANSACTIONS")
    suspend fun countTransactions(budgetId: String): Long

    @Query("SELECT COUNT(*) $USAGE_LEAF_TRANSACTIONS")
    fun observeTransactionCount(budgetId: String): Flow<Long>

    @Query("SELECT payeeId, COUNT(*) AS transactions $USAGE_LEAF_TRANSACTIONS AND payeeId IS NOT NULL GROUP BY payeeId")
    suspend fun countTransactionsByPayee(budgetId: String): List<PayeeTransactionCount>

    @Query("SELECT COUNT(*) $USAGE_LEAF_TRANSACTIONS AND payeeId = :payeeId")
    suspend fun countPayeeTransactions(
        budgetId: String,
        payeeId: String,
    ): Long

    @Query("SELECT COUNT(*) $USAGE_LEAF_TRANSACTIONS AND accountId = :accountId")
    suspend fun countAccountTransactions(
        budgetId: String,
        accountId: String,
    ): Long

    @Query("SELECT COUNT(*) $USAGE_LEAF_TRANSACTIONS AND categoryId IN (:categoryIds)")
    suspend fun countCategoryTransactions(
        budgetId: String,
        categoryIds: List<String>,
    ): Long

    /** Months whose budget gives [categoryId] a non-zero amount, as Actual checks before it lets a category go without moving it. */
    @Query(
        """
    SELECT COUNT(*) FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'budget-month' AND $USAGE_VISIBLE
      AND (CASE WHEN json_valid($USAGE_BODY) = 1 THEN EXISTS (
        SELECT 1 FROM json_each($USAGE_BODY, '$.categoryGroups') AS grp,
          json_each(CASE WHEN grp.type = 'object' THEN grp.value ELSE '{}' END, '$.categories') AS cat
        WHERE cat.type = 'object' AND json_extract(cat.value, '$.id') = :categoryId
          AND COALESCE(json_extract(cat.value, '$.budgeted'), 0) != 0
      ) ELSE 0 END) = 1
    """,
    )
    suspend fun countCategoryBudgetedMonths(
        budgetId: String,
        categoryId: String,
    ): Long

    /**
     * The transactions linked to a schedule, and those paid to one of [payeeIds]. A split is one payment: it is matched by
     * its parent's total, and its parent's id is returned.
     */
    @Query(
        """
    SELECT COALESCE(parentId, recordId) AS recordId, payeeId, amountMinor,
      (CASE WHEN json_valid($USAGE_BODY) = 1 THEN json_extract($USAGE_BODY, '$.schedule') END) IS NOT NULL AS linked
    FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'transaction' AND recordDate BETWEEN :from AND :through AND $USAGE_VISIBLE
      AND (linked OR (parentId IS NULL AND payeeId IN (:payeeIds)))
    """,
    )
    suspend fun findScheduleCandidates(
        budgetId: String,
        from: String,
        through: String,
        payeeIds: Collection<String>,
    ): List<ScheduleCandidate>

    @Query(
        """
    SELECT recordId FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'category' AND $USAGE_VISIBLE
      AND (CASE WHEN json_valid($USAGE_BODY) = 1
        THEN COALESCE(json_extract($USAGE_BODY, '$.group'), json_extract($USAGE_BODY, '$.group_id'))
      END) = :groupId
    ORDER BY recordId ASC
    """,
    )
    suspend fun findGroupCategoryIds(
        budgetId: String,
        groupId: String,
    ): List<String>

    @Query(
        """
    SELECT COUNT(*) FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'rule' AND $USAGE_VISIBLE
      AND (CASE WHEN json_valid($USAGE_BODY) = 1 THEN
        COALESCE(json_extract($USAGE_BODY, '$.tombstone'), 0) = 0 AND EXISTS (
          SELECT 1 FROM json_each($USAGE_BODY, '$.conditions') $USAGE_RULE_ITEM_MATCH
          UNION ALL
          SELECT 1 FROM json_each($USAGE_BODY, '$.actions') $USAGE_RULE_ITEM_MATCH
        )
      ELSE 0 END) = 1
    """,
    )
    suspend fun countRulesReferencing(
        budgetId: String,
        fields: List<String>,
        ids: List<String>,
    ): Long

    @Query(
        """
    SELECT COUNT(*) FROM budget_records
    WHERE budgetId = :budgetId AND recordType = 'schedule' AND $USAGE_VISIBLE
      AND (CASE WHEN json_valid($USAGE_BODY) = 1 THEN json_extract($USAGE_BODY, '$.rule') END) = :ruleId
    """,
    )
    suspend fun countRuleSchedules(
        budgetId: String,
        ruleId: String,
    ): Long
}
