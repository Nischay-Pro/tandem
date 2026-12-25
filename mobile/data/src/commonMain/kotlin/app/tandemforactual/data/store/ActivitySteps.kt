package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordEntity

/**
 * What each of [rows], listed newest first, takes off the account's balance: its amount, or for a split part the split's
 * own total at its last part in the split's account and nothing at the others, as [activityBalanceBefore] counts.
 */
suspend fun LocalBudgetRepository.activitySteps(
    budgetId: String,
    rows: List<BudgetRecordEntity>,
): List<Long> {
    requireIdentifier(budgetId, "budgetId")
    val parts = mutableMapOf<String, List<BudgetRecordEntity>>()
    val parents = mutableMapOf<String, BudgetRecordEntity?>()
    return rows.map { row ->
        val parentId = row.parentId
        if (parentId == null) {
            row.amountMinor ?: 0L
        } else {
            val parent = parents.getOrPut(parentId) { findRecord(budgetId, "transaction", parentId) }
            val siblings = parts.getOrPut(parentId) { database.budgetRecordDao().findSplitParts(budgetId, parentId) }
            val last = siblings.lastOrNull { it.accountId == parent?.accountId }
            if (parent != null && row.accountId == parent.accountId && last?.recordId == row.recordId) parent.amountMinor ?: 0L else 0L
        }
    }
}
