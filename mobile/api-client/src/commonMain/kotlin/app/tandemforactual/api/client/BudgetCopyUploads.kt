package app.tandemforactual.api.client

import androidx.sqlite.SQLiteException
import app.tandemforactual.data.actual.ActualBudgetKey
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.appliedOperations
import app.tandemforactual.data.actual.loggedAfter
import app.tandemforactual.data.actual.savedNode
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.MAX_SET_ASIDE_COPIES
import app.tandemforactual.data.database.SetAsideCopy
import app.tandemforactual.data.store.reasonFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Whether Actual has everything the device's copy holds, once a sync sent the rest; fails when it can't sync. Always false
 * while the budget is read-only, since a sync then only receives.
 */
suspend fun TandemApiClient.budgetCopyReachedActual(
    budgetId: String,
    password: String?,
): Boolean =
    call {
        val budget = budget(budgetId, password, download = false)
        val writable = budget.isWritable()
        budget.synchronize()
        writable && budget.isWritable() && budget.unsentChanges() == 0
    }

/**
 * [count] changes a device copy hasn't sent; unless [exact], Actual can already have some or all of them. [notApplied] are
 * the queued operations asked about that the copy doesn't hold, so they aren't among those changes.
 */
data class DeviceCopyChanges(
    val count: Int,
    val exact: Boolean,
    val notApplied: Set<String> = emptySet(),
)

/**
 * The changes only the device's copy of a budget may hold, none when there's no copy. Read without a sign-in or a
 * connection. Fails when the copy is locked or can't be read. A copy saved by an earlier version counts all of its own
 * changes until a sync confirms them, and one of a budget reset on the server never gets that far.
 */
suspend fun TandemApiClient.deviceCopyChanges(
    budgetId: String,
    password: String?,
    queued: Set<String> = emptySet(),
): DeviceCopyChanges =
    withContext(Dispatchers.IO) {
        withBudgetKey(budgetId, password) { unlock ->
            val open = openBudgets[budgetId]
            if (open != null) return@withBudgetKey open.locked { open.db.ownChanges(queued) }
            val db = budgetFiles?.let { openClosedCopy(it, budgetId, unlock) }
            if (db == null) return@withBudgetKey DeviceCopyChanges(0, exact = true, notApplied = queued)
            try {
                db.ownChanges(queued)
            } finally {
                db.close()
            }
        }
    }

/**
 * Whether a copy of this budget that was set aside may hold changes Actual never got. True for an encrypted one whose key
 * isn't known here.
 */
suspend fun TandemApiClient.setAsideCopyMayHoldChanges(budgetId: String): Boolean =
    withContext(Dispatchers.IO) {
        budgetMutex.withLock { budgetFiles?.setAsideCopies(budgetId).orEmpty().any { mayHoldChanges(budgetId, it) } }
    }

/** Whether setting one more copy aside would delete one that may hold changes Actual never got. */
suspend fun TandemApiClient.downloadAgainMayDropChanges(budgetId: String): Boolean =
    withContext(Dispatchers.IO) {
        budgetMutex.withLock {
            val copies = budgetFiles?.setAsideCopies(budgetId).orEmpty()
            copies.size >= MAX_SET_ASIDE_COPIES && copies.any { mayHoldChanges(budgetId, it) }
        }
    }

private fun TandemApiClient.mayHoldChanges(
    budgetId: String,
    copy: SetAsideCopy,
): Boolean {
    val info = copy.keyInfo?.let(ActualDirectBudget::decodeKeyInfo)
    val key = budgetUnlocks[budgetId]?.takeIf { it.info == info }?.key
    if (copy.keyInfo != null && key == null) return true
    return try {
        val db = copy.open(key?.let { ActualDirectBudget.copyKey(it, budgetId) })
        try {
            db.ownChanges().count > 0
        } finally {
            db.close()
        }
    } catch (_: SQLiteException) {
        true
    }
}

private fun openClosedCopy(
    files: ActualBudgetFiles,
    budgetId: String,
    unlock: (ActualKeyInfo) -> ActualBudgetKey,
): ActualDatabase? {
    val sealed = files.sealedKeyInfo(budgetId) ?: return files.open(budgetId)
    val info = ActualDirectBudget.decodeKeyInfo(sealed) ?: throw TandemApiException("encrypted_budget")
    val key = ActualDirectBudget.copyKey(unlock(info), budgetId)
    return files.openSealed(budgetId, key) ?: throw TandemApiException("no_device_copy")
}

/** A download that never finished has no sync table yet, so nothing was ever saved to it. */
private fun ActualDatabase.ownChanges(queued: Set<String> = emptySet()): DeviceCopyChanges {
    val downloaded = first("SELECT 1 AS found FROM sqlite_master WHERE name = 'tandem_direct_sync'") != null
    if (!downloaded) return DeviceCopyChanges(0, exact = true, notApplied = queued)
    val confirmed = confirmedThrough()
    val node = savedNode() ?: throw TandemApiException("no_device_copy")
    val notApplied = queued - appliedOperations(queued)
    return DeviceCopyChanges(loggedAfter(confirmed ?: 0L, node), exact = confirmed != null, notApplied = notApplied)
}

private suspend fun ActualDirectBudget.isWritable(): Boolean = writeLock.reasonFor(groupId) == null
