package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.addedTransactionIds
import app.tandemforactual.data.planning.adoptTransactionIds
import app.tandemforactual.data.store.reasonFor
import app.tandemforactual.ui.core.automation.AutomationLog
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Moves what Tandem keeps by an id an earlier version made to the transaction's own id: automation entries,
 * reimbursements and payments marked as not a share. Run it after planning sync, so changes another device made to an
 * already moved record win; when that sync failed for now, planning data waits for the next one. Nothing changes while
 * the budget is read-only. Returns whether planning data moved.
 */
internal suspend fun TandemMobileSession.adoptTransactionIds(budgetId: String): Boolean {
    if (writeLock.reasonFor(budgetId) != null) return false
    return recoverExpected({
        withContext(Dispatchers.Default) {
            val actualIds: suspend (Set<String>) -> Map<String, String> = { apiClient.addedTransactionIds(budgetId, it) }
            storage?.database?.let { AutomationLog(it, budgetId).adoptTransactionIds(actualIds) }
            !planning.syncStatus.failedForNow && planning.planningStore(budgetId)?.adoptTransactionIds(actualIds) == true
        }
    }) { false }
}

/** Whether the last planning sync failed in a way the next one is likely to get past. */
internal val PlanningSyncStatus.failedForNow: Boolean
    get() = this == PlanningSyncStatus.WAITING || this == PlanningSyncStatus.BUSY
