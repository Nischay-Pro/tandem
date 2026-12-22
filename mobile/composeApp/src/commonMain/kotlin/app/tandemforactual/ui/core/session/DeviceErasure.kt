package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.eraseBudgetFiles
import app.tandemforactual.api.client.removeBudget
import app.tandemforactual.api.client.retireBudget
import app.tandemforactual.api.client.strayCopyMayHoldChanges
import app.tandemforactual.data.store.eraseEverything
import app.tandemforactual.ui.core.LEFTOVER_COPIES_CHECKED_KEY
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sign_out_erase_unfinished
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Everything the platform keeps for budgets outside the app's own database: their copies, vaults, sealed inboxes, queued
 * backups, shared files and secrets.
 */
interface DeviceErasure {
    /** Whether an erase began and never finished. */
    val pending: Boolean

    /** Notes that everything must go. If Tandem closes before [finish], the next start deletes the rest first. */
    fun begin()

    /** Forgets [begin], when nothing was erased after all. */
    fun cancel()

    /** Deletes everything; false, still [pending], when some of it couldn't be. */
    fun finish(): Boolean

    /** The budgets with a copy in use on this device, whether or not Tandem still knows them. */
    fun copiedBudgetIds(): Set<String>
}

/**
 * The last part of signing out and erasing, once the screens let go of every budget: empties the database but for
 * [settings], then deletes what's left outside it. What can't be deleted now goes at the next start.
 */
internal suspend fun TandemMobileSession.finishErasing(settings: Map<String, String>) =
    withContext(NonCancellable) {
        val emptied = expectedResult { mainStorage?.database?.eraseEverything(settings) }.isSuccess
        val erased = emptied && finishPendingErase()
        if (!erased) signOutNotice = uiText(Res.string.session_sign_out_erase_unfinished)
        onOwnerChanged()
    }

/** Finishes an erase that was cut short; false while some of it is still here, so no one may sign in yet. */
internal suspend fun TandemMobileSession.finishPendingErase(): Boolean {
    val device = erasure?.takeIf { it.pending } ?: return true
    return expectedResult { apiClient.eraseBudgetFiles { device.finish() } }.getOrDefault(false)
}

/**
 * Once after an update, deletes the copies an earlier version's erase left behind, so nobody who opens such a budget later
 * gets the old one. A copy that may hold changes Actual never got is set aside instead. Tries again at the next start when
 * it can't tell which budgets are still in use.
 */
internal suspend fun TandemMobileSession.removeLeftoverCopies() {
    val device = erasure ?: return
    val store = preferencesStore ?: return
    if (!savedServersReadable || credentialStorageError != null) return
    expectedResult {
        if (store.read()[LEFTOVER_COPIES_CHECKED_KEY] != null) return@expectedResult
        val known = localBudgetIdsOnDevice() + budgetServerMap().keys
        for (budgetId in device.copiedBudgetIds() - known) {
            if (budgetVault?.hasStore(budgetId) != true) removeLeftover(budgetId)
        }
        store.putValue(LEFTOVER_COPIES_CHECKED_KEY, true.toString())
    }
}

private suspend fun TandemMobileSession.removeLeftover(budgetId: String) {
    val mayHoldChanges = expectedResult { apiClient.strayCopyMayHoldChanges(budgetId) }.getOrDefault(true)
    if (mayHoldChanges) apiClient.retireBudget(budgetId) else apiClient.removeBudget(budgetId)
}
