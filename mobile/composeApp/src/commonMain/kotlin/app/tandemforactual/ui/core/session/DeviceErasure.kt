package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.eraseBudgetFiles
import app.tandemforactual.api.client.removeBudget
import app.tandemforactual.api.client.retireBudget
import app.tandemforactual.api.client.strayCopyMayHoldChanges
import app.tandemforactual.data.store.eraseEverything
import app.tandemforactual.data.store.withoutSyncing
import app.tandemforactual.ui.core.VAULTS_WITH_UNSENT_EDITS_KEY
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.planning.withoutExchanging
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sign_out_erase_unfinished
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Everything the platform keeps for budgets outside the app's own database: their copies, vaults, sealed inboxes, queued
 * backups, shared files and secrets, and the watches and automation apps that act on them.
 */
interface DeviceErasure {
    /** Whether an erase began and never finished. */
    val pending: Boolean

    /** Whether copies an earlier version's erase left behind were dealt with. Kept outside the database, which can be rebuilt. */
    var leftoversChecked: Boolean

    /**
     * Notes that everything must go, then stops background work on budgets. If Tandem closes before [finish], the next start
     * deletes the rest first.
     */
    fun begin()

    /** Forgets [begin], when nothing was erased after all. */
    fun cancel()

    /** Whether [databaseEmptied] was noted since [begin]. */
    val databaseEmpty: Boolean

    /** Notes that the app's database is empty, so a next start needn't delete it. */
    fun databaseEmptied()

    /** Deletes everything outside the app's database; false, still [pending], when some of it couldn't be. */
    fun finish(): Boolean

    /** The budgets with a copy in use on this device, whether or not Tandem still knows them. */
    fun copiedBudgetIds(): Set<String>
}

/**
 * The last part of signing out and erasing, once the screens let go of every budget: empties the database but for
 * [settings], then deletes what's left outside it. What can't be deleted now goes at the next start. No sync of a budget or
 * its plans runs meanwhile, and one that began before can't write a budget back. When one won't stop, the next start
 * finishes too.
 */
internal suspend fun TandemMobileSession.finishErasing(settings: Map<String, String>) =
    withContext(NonCancellable) {
        val erased =
            withoutSyncing {
                withoutExchanging { certain ->
                    val emptied =
                        expectedResult {
                            mainStorage?.database?.eraseEverything(settings)
                            if (certain) erasure?.databaseEmptied()
                        }.isSuccess
                    certain && emptied && eraseOutsideDatabase()
                }
            }
        if (!erased) signOutNotice = uiText(Res.string.session_sign_out_erase_unfinished)
        onOwnerChanged()
    }

/** Finishes an erase that was cut short; false while some of it is still here, so no one may sign in yet. */
internal suspend fun TandemMobileSession.finishPendingErase(): Boolean =
    erasure?.pending != true || withoutSyncing { withoutExchanging { certain -> certain && eraseOutsideDatabase() } }

/** False while the database still holds budgets too: only the next start can delete it, and needs the mark to know. */
private suspend fun TandemMobileSession.eraseOutsideDatabase(): Boolean {
    val device = erasure ?: return true
    return device.databaseEmpty && expectedResult { apiClient.eraseBudgetFiles { device.finish() } }.getOrDefault(false)
}

/**
 * Once after an update, deletes the copies an earlier version's erase left behind, so nobody who opens such a budget later
 * gets the old one. A copy that may hold changes Actual never got is set aside instead.
 *
 * Without an encrypted budget here, only an erase leaves the list of vaults with unsent edits saved but empty. Otherwise the
 * database may have been rebuilt, and then every copy in use would look left behind, so none is touched.
 */
internal suspend fun TandemMobileSession.removeLeftoverCopies() {
    val device = erasure?.takeUnless { it.leftoversChecked } ?: return
    val store = preferencesStore ?: return
    if (!savedServersReadable || credentialStorageError != null) return
    expectedResult {
        val copied = device.copiedBudgetIds()
        val erasedBefore = store.read()[VAULTS_WITH_UNSENT_EDITS_KEY]?.isBlank() == true
        if (erasedBefore && copied.none { budgetVault?.hasStore(it) == true }) {
            (copied - localBudgetIdsOnDevice() - budgetServerMap().keys).forEach { removeLeftover(it) }
        }
        device.leftoversChecked = true
    }
}

private suspend fun TandemMobileSession.removeLeftover(budgetId: String) {
    val mayHoldChanges = expectedResult { apiClient.strayCopyMayHoldChanges(budgetId) }.getOrDefault(true)
    if (mayHoldChanges) apiClient.retireBudget(budgetId) else apiClient.removeBudget(budgetId)
}
