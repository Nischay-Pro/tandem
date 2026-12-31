package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.data.store.BudgetSyncStatus
import app.tandemforactual.data.store.countWrites
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.readSyncState
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS

/**
 * Each budget's sync state on this device; an encrypted budget that isn't open keeps its state locked. [onRows] gets the
 * rows at once, and again as each copy is read. Only copies of budgets whose row shows a count are opened.
 */
internal suspend fun TandemMobileSession.budgetSyncOverview(
    openBudgetId: String,
    onRows: (List<BudgetSyncOverview>) -> Unit = {},
): List<BudgetSyncOverview> {
    val listed = budgets
    val rows = listed.map { syncRow(it, openBudgetId) }.toMutableList()
    onRows(rows.toList())
    rows.indices.sortedByDescending { rows[it].open }.forEach { index ->
        val row = rows[index]
        if (row.open || (!row.locked && row.lastSyncedAtEpochMs != null)) {
            refreshUnsentInCopy(row.budgetId)
            rows[index] = syncRow(listed[index], openBudgetId)
            onRows(rows.toList())
        }
    }
    return rows
}

private suspend fun TandemMobileSession.syncRow(
    budget: BudgetCatalogItem,
    openBudgetId: String,
): BudgetSyncOverview {
    val main = mainStorage?.repository
    val open = budget.budgetId == openBudgetId
    val sync = if (open) localSyncState else main?.readSyncState(budget.budgetId)
    return BudgetSyncOverview(
        budgetId = budget.budgetId,
        name = budget.name,
        open = open,
        locked = budget.isEncrypted && !open,
        lastSyncedAtEpochMs = sync?.lastSyncedAtEpochMs,
        failed =
            sync?.status == BudgetSyncStatus.FAILED.name ||
                sync?.status == BudgetSyncStatus.NEEDS_FULL_SYNC.name ||
                budget.budgetId in hiddenSyncFailures,
        waiting =
            if (open) {
                waitingEditCount(budget.budgetId, extensionRecords = openExtensionRecords())
            } else {
                waitingEditCount(budget.budgetId, main?.readPendingWrites(budget.budgetId).orEmpty(), extensionRecords = 0)
            },
        needsReview =
            if (open) {
                pendingWrites.count { it.status in REVIEW_STATUSES }
            } else {
                REVIEW_STATUSES.sumOf { main?.countWrites(budget.budgetId, it) ?: 0 }
            },
        counted =
            if (open) {
                unsentRead(budget.budgetId) == UnsentRead.DONE
            } else {
                budget.budgetId in unsentInCopy && budget.budgetId !in unreadableCopies
            },
        checking = open && unsentRead(budget.budgetId) == UnsentRead.UNDER_WAY,
    )
}

private val REVIEW_STATUSES = setOf(UNCERTAIN_STATUS, CONFLICT_STATUS, REJECTED_STATUS)
