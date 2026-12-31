package app.tandemforactual.ui.core.session

import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.api.client.lockBudget
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.store.budgetWrites
import app.tandemforactual.data.store.removeBudget
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun TandemMobileSession.encryptedStorageMissing(budgetId: String): Boolean =
    budgetId in encryptedStorageRequired && budgetStorage?.budgetId != budgetId

/**
 * True for an encrypted budget whose vault isn't open: the server's list says so, this device has a vault for it, or it
 * was opened or restored as encrypted this session.
 */
internal fun TandemMobileSession.vaultLocked(budgetId: String): Boolean =
    boundEncryptedBudgetId != budgetId &&
        (
            budgetId in encryptedStorageRequired ||
                budgetId in openedVaults ||
                budgetId in storedVaults ||
                (budgetVault != null && budgets.any { it.budgetId == budgetId && it.isEncrypted })
        )

internal suspend fun TandemMobileSession.bindEncryptedBudgetDatabase(
    budgetId: String,
    database: TandemDatabase?,
    saved: Boolean = true,
) {
    val previous =
        withSynchronizationLock {
            val replaced = budgetStorage
            vaultUnsentEditsWatch?.cancel()
            vaultUnsentEditsWatch = null
            // Before the swap, so the queue of the storage left is never taken for the new one's.
            budgetQueue.budgetQueueLoaded = false
            budgetStorage = database?.let { BudgetStorage(it, budgetId) }
            if (database != null) openedVaults += budgetId
            budgetQueue.budgetQueueLoaded = false
            budgetQueue.budgetReorderQueueState = BudgetReorderQueueState()
            databaseGeneration += 1
            storageChanges.update { it.copy(storage = it.storage + 1) }
            if (syncCompleteBudgetId == budgetId) syncCompleteBudgetId = null
            replaced
        }
    // At once, so what waits isn't unknown until a sync gets to it.
    sessionScope.launch {
        // A sign-out erases what would be read.
        snapshotFlow { isSigningOut }.first { !it }
        budgetQueue.restoreBudgetReorderQueue()
    }
    val watched = earlierCopies.watchedVault
    // A vault that isn't saved says nothing about the one on the device.
    watchVaultPlans(budgetId, database.takeIf { saved })
    if (previous != null && previous.budgetId != null) {
        // Once more, as the watch may not have seen the last write.
        if (previous.database === watched) recordVaultPlans(previous.budgetId, previous.database)
        closeLater(previous.database)
    }
    loadLocalRecords(budgetId)
}

/** Closes [database] once work already running on it has had time to finish. */
internal fun TandemMobileSession.closeLater(database: TandemDatabase) {
    sessionScope.launch {
        delay(ENCRYPTED_DATABASE_CLOSE_DELAY_MILLIS)
        runCatching { database.closeDatabase() }
    }
}

internal suspend fun TandemMobileSession.unbindEncryptedBudgetDatabase() {
    val budgetId = budgetStorage?.budgetId ?: return
    sealedInboxSource = null
    scheduleActionEncryptionPasswords.remove(budgetId)
    bindEncryptedBudgetDatabase(budgetId, null)
    budgetVault?.forgetKey(budgetId)
    closeLockedCopy(budgetId)
}

/** Forgets what a password check for [budgetId] opened, when it ended too late to unlock the budget. Not cancellable. */
internal suspend fun TandemMobileSession.dropUnlock(budgetId: String) {
    withContext(NonCancellable) {
        if (boundEncryptedBudgetId == budgetId) unbindEncryptedBudgetDatabase() else closeLockedCopy(budgetId)
        // Last, as a sync this waited for keeps the password again.
        scheduleActionEncryptionPasswords.remove(budgetId)
    }
}

/** Closes the Actual copy of a locked budget. It outlives the screen that locked it, and waits for a sync or edit running. */
internal fun TandemMobileSession.closeLockedCopy(budgetId: String) {
    sessionScope.launch { apiClient.lockBudget(budgetId) { boundEncryptedBudgetId != budgetId } }
}

internal fun TandemMobileSession.synchronizeInBackground(
    budgetId: String,
    encryptionPassword: String,
) {
    sessionScope.launch { synchronize(budgetId = budgetId, encryptionPassword = encryptionPassword) }
}

internal fun TandemMobileSession.forgetEncryptionPasswords() {
    scheduleActionEncryptionPasswords.clear()
}

internal suspend fun TandemMobileSession.mainBudgetWrites(budgetId: String): List<OutboxOperationEntity> =
    mainStorage?.repository?.budgetWrites(budgetId).orEmpty()

internal suspend fun TandemMobileSession.removeBudgetFromMainStorage(budgetId: String) {
    mainStorage?.repository?.removeBudget(budgetId)
}

private const val ENCRYPTED_DATABASE_CLOSE_DELAY_MILLIS = 3 * MILLIS_PER_SECOND
