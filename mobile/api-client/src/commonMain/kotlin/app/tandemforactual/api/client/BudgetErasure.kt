package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.savedNode
import app.tandemforactual.data.store.budgetErasures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Closes every budget and runs [erase], which deletes their files. Whatever else in this process still had one open, such
 * as background sync, can't use it any more, nor download it again with the sign-in it had.
 */
suspend fun <T> TandemApiClient.eraseBudgetFiles(erase: () -> T): T {
    closeBudgets()
    return withContext(Dispatchers.IO) {
        budgetMutex.withLock {
            withoutBudgetsInUse(erase).also { signedInErasures = budgetErasures.value }
        }
    }
}

/**
 * Whether a copy no budget here belongs to may hold changes Actual never got. When no sync ever confirmed which ones it
 * has, the time of the copy's last sync decides.
 */
suspend fun TandemApiClient.strayCopyMayHoldChanges(budgetId: String): Boolean {
    val changes = deviceCopyChanges(budgetId, null)
    if (changes.exact || changes.count == 0) return changes.count > 0
    return withContext(Dispatchers.IO) {
        budgetMutex.withLock {
            val db = budgetFiles?.open(budgetId) ?: return@withLock true
            try {
                val synced = db.first("SELECT timestamp FROM tandem_direct_sync WHERE id = 1")?.get("timestamp") as String?
                synced == null || db.changedSince(synced)
            } finally {
                db.close()
            }
        }
    }
}

/** Whether this copy saved a change of its own after [synced]. */
private fun ActualDatabase.changedSince(synced: String): Boolean {
    val node = savedNode() ?: return true
    val newer = "SELECT 1 AS found FROM messages_crdt WHERE timestamp > ?1 AND substr(timestamp, -length(?2)) = ?2 LIMIT 1"
    return first(newer, synced, node) != null
}
