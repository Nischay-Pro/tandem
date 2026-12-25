package app.tandemforactual.data.store

import androidx.sqlite.SQLiteStatement
import app.tandemforactual.data.actual.extractTagsFromText

/** A category a transaction shows, with whether it sits in an off-budget account (which shows none) and whether it is a split. */
data class ActivityCategoryUse(
    val categoryId: String?,
    val offBudget: Boolean,
    val isParent: Boolean,
)

/**
 * What the search suggestions and quick filters read of every transaction, each kept once and in the order the list
 * first shows it, so no list of the transactions is held.
 */
class ActivitySearchFacts(
    val accountIds: Set<String?>,
    val categoryUses: Set<ActivityCategoryUse>,
    val payeeIds: Set<String?>,
    val months: Set<String>,
    val tags: Set<String>,
    val hasCleared: Boolean,
    val hasReconciled: Boolean,
    val hasApproved: Boolean,
    val hasMatched: Boolean,
    val hasTransfer: Boolean,
    val hasReceipt: Boolean,
)

private const val FACT_ROWS =
    """SELECT recordId, recordDate, accountId, categoryId, payeeId, isParent, cleared, reconciled, approved, matched, transfer,
      CASE WHEN notes LIKE '%#%' THEN notes END
      $VISIBLE_TRANSACTIONS AND +amountMinor IS NOT NULL $IN_ORDER"""
private const val ID_COLUMN = 0
private const val DATE_COLUMN = 1
private const val ACCOUNT_COLUMN = 2
private const val CATEGORY_COLUMN = 3
private const val PAYEE_COLUMN = 4
private const val PARENT_COLUMN = 5
private const val CLEARED_COLUMN = 6
private const val RECONCILED_COLUMN = 7
private const val APPROVED_COLUMN = 8
private const val MATCHED_COLUMN = 9
private const val TRANSFER_COLUMN = 10
private const val NOTES_COLUMN = 11
private const val MONTH_LENGTH = 7

/**
 * The facts of [budgetId]'s transactions as the search records show them: a payee in [transferPayees] makes a row a
 * transfer, a row in [offBudgetAccounts] shows no category, and a row in [receiptKeys] has a receipt.
 */
suspend fun LocalBudgetRepository.readSearchFacts(
    budgetId: String,
    transferPayees: Set<String>,
    offBudgetAccounts: Set<String>,
    receiptKeys: Set<String>,
): ActivitySearchFacts {
    val accounts = LinkedHashSet<String?>()
    val categories = LinkedHashSet<ActivityCategoryUse>()
    val payees = LinkedHashSet<String?>()
    val months = LinkedHashSet<String>()
    val tags = LinkedHashSet<String>()
    val seen = BooleanArray(FLAG_COUNT)
    streamRows(FACT_ROWS, listOf(budgetId)) { row ->
        val account = row.textOrNull(ACCOUNT_COLUMN)
        val payee = row.textOrNull(PAYEE_COLUMN)
        val parent = row.getLong(PARENT_COLUMN) != 0L
        accounts += account
        payees += payee
        categories += ActivityCategoryUse(row.textOrNull(CATEGORY_COLUMN), account in offBudgetAccounts, parent)
        months += row.textOrNull(DATE_COLUMN).orEmpty().take(MONTH_LENGTH)
        row.textOrNull(NOTES_COLUMN)?.let { tags += extractTagsFromText(it) }
        row.markFlags(seen, parent, payee in transferPayees, row.getText(ID_COLUMN) in receiptKeys)
    }
    return ActivitySearchFacts(
        accounts,
        categories,
        payees,
        months,
        tags,
        seen[CLEARED],
        seen[RECONCILED],
        seen[APPROVED],
        seen[MATCHED],
        seen[TRANSFER],
        seen[RECEIPT],
    )
}

private const val CLEARED = 0
private const val RECONCILED = 1
private const val APPROVED = 2
private const val MATCHED = 3
private const val TRANSFER = 4
private const val RECEIPT = 5
private const val FLAG_COUNT = 6

private fun SQLiteStatement.markFlags(
    seen: BooleanArray,
    parent: Boolean,
    transferPayee: Boolean,
    receipt: Boolean,
) {
    if (!isNull(CLEARED_COLUMN)) seen[CLEARED] = true
    if (!isNull(RECONCILED_COLUMN)) seen[RECONCILED] = true
    if (!isNull(APPROVED_COLUMN)) seen[APPROVED] = true
    if (!isNull(MATCHED_COLUMN)) seen[MATCHED] = true
    if (isTransfer(parent, transferPayee)) seen[TRANSFER] = true
    if (receipt) seen[RECEIPT] = true
}

private fun SQLiteStatement.isTransfer(
    parent: Boolean,
    transferPayee: Boolean,
): Boolean = (!isNull(TRANSFER_COLUMN) && getLong(TRANSFER_COLUMN) != 0L) || (!parent && transferPayee)
