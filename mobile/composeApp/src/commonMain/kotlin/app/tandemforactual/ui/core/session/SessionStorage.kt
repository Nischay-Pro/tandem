package app.tandemforactual.ui.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.deleteBudgetFromServer
import app.tandemforactual.api.client.removeBudget
import app.tandemforactual.api.client.retireBudget
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.planning.deleteBudget
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.budgetWrites
import app.tandemforactual.data.store.importBudgetWrites
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.removeBudget
import app.tandemforactual.data.store.unsentWrites
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.pendingBudgetMutationCount
import app.tandemforactual.ui.core.state.UNSYNCED_TRANSACTION_WRITE_STATUSES
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_delete_budget_failed
import app.tandemforactual.ui.generated.resources.session_download_again_keep_failed
import app.tandemforactual.ui.generated.resources.session_download_again_relock_first
import app.tandemforactual.ui.generated.resources.session_download_again_unlock_first
import app.tandemforactual.ui.generated.resources.session_remove_budget_blocked
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

internal fun TandemMobileSession.encryptedStorageMissing(budgetId: String): Boolean =
    budgetId in encryptedStorageRequired && budgetStorage?.budgetId != budgetId

internal suspend fun TandemMobileSession.bindEncryptedBudgetDatabase(
    budgetId: String,
    database: TandemDatabase?,
) {
    val previous =
        synchronizationMutex.withLock {
            val replaced = budgetStorage
            vaultUnsentEditsWatch?.cancel()
            vaultUnsentEditsWatch = null
            budgetStorage = database?.let { BudgetStorage(it, budgetId) }
            budgetQueue.budgetQueueLoaded = false
            budgetQueue.budgetReorderQueueState = BudgetReorderQueueState()
            databaseGeneration += 1
            replaced
        }
    if (previous != null && previous.budgetId != null) {
        sessionScope.launch {
            delay(ENCRYPTED_DATABASE_CLOSE_DELAY_MILLIS)
            runCatching { previous.database.closeDatabase() }
        }
    }
    loadLocalRecords(budgetId)
}

internal suspend fun TandemMobileSession.unbindEncryptedBudgetDatabase() {
    val budgetId = budgetStorage?.budgetId ?: return
    sealedInboxSource = null
    scheduleActionEncryptionPasswords.remove(budgetId)
    bindEncryptedBudgetDatabase(budgetId, null)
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

/** Why [budgetId] can't be removed from this device yet, or null when it can. */
internal suspend fun TandemMobileSession.removeBudgetBlocker(budgetId: String): UiText? =
    if (unsentChangeCount(budgetId) > 0) uiText(Res.string.session_remove_budget_blocked) else null

internal suspend fun TandemMobileSession.removeBudgetFromDevice(
    budgetId: String,
    vault: EncryptedBudgetVault?,
): UiText? {
    removeBudgetBlocker(budgetId)?.let { return it }
    listOfNotNull(
        mainStorage?.database,
        budgetStorage?.takeIf { it.budgetId == budgetId }?.database,
    ).distinct().forEach { it.planningRecordDao().deleteBudget(budgetId) }
    if (boundEncryptedBudgetId == budgetId) unbindEncryptedBudgetDatabase()
    mainStorage?.repository?.removeBudget(budgetId)
    apiClient.removeBudget(budgetId)
    vault?.delete(budgetId)
    markVaultUnsentEdits(budgetId, unsent = false)
    forgetSealedInboxKeys(budgetId)
    planning.keyring.forget(budgetId)
    cachedBudgets = cachedBudgets.filterNot { it.budgetId == budgetId }
    loadLocalRecords(budgetId)
    return null
}

/**
 * Deletes [budgetId] from the Actual server for every device, then forgets it here; this device's copy is kept as a
 * dated backup. Returns why it couldn't be deleted, or null once it's gone.
 */
internal suspend fun TandemMobileSession.deleteBudgetFromServer(
    budgetId: String,
    vault: EncryptedBudgetVault?,
): UiText? {
    val fallback = uiText(Res.string.session_delete_budget_failed)
    try {
        apiClient.deleteBudgetFromServer(budgetId)
    } catch (error: CancellationException) {
        throw error
    } catch (error: TandemApiException) {
        return error.userFacingMessage(fallback, ApiFailureContext.GENERAL)
    } catch (_: Exception) {
        return fallback
    }
    if (boundEncryptedBudgetId == budgetId) unbindEncryptedBudgetDatabase()
    mainStorage?.repository?.removeBudget(budgetId)
    vault?.delete(budgetId)
    markVaultUnsentEdits(budgetId, unsent = false)
    forgetSealedInboxKeys(budgetId)
    cachedBudgets = cachedBudgets.filterNot { it.budgetId == budgetId }
    loadLocalRecords(budgetId)
    loadBudgets()
    return null
}

/** Edits to [budgetId] on this device that Actual doesn't have yet. */
internal suspend fun TandemMobileSession.unsentChangeCount(budgetId: String): Int =
    budgetQueue.pendingBudgetMutationCount(budgetId) +
        repository?.readPendingWrites(budgetId).orEmpty().count { it.status in UNSYNCED_TRANSACTION_WRITE_STATUSES }

/**
 * Why [budgetId] can't be downloaded again without losing edits Actual doesn't have yet, or null when it can. An
 * encrypted budget's edits live in its vault, so it must be unlocked to carry them over to the new copy.
 */
internal suspend fun TandemMobileSession.downloadAgainBlocker(
    budgetId: String,
    password: String?,
): UiText? =
    when {
        encryptedStorageMissing(budgetId) -> {
            uiText(Res.string.session_download_again_unlock_first)
        }

        boundEncryptedBudgetId == budgetId &&
            replayPassword(budgetId, password) == null &&
            repository?.unsentWrites(budgetId).orEmpty().isNotEmpty() -> {
            uiText(Res.string.session_download_again_relock_first)
        }

        else -> {
            null
        }
    }

private fun TandemMobileSession.replayPassword(
    budgetId: String,
    password: String?,
): String? = scheduleActionEncryptionPasswords[budgetId]?.takeIf { it.isNotBlank() } ?: password?.takeIf { it.isNotBlank() }

/**
 * Recovers from a reset in Actual: the device's copy is set aside, the budget is downloaded fresh, and edits it could not
 * send are queued again to replay against the new copy. Returns how many unsent edits there were, or null when
 * [downloadAgainBlocker] says it would lose them or they couldn't be stored, and nothing was changed.
 */
internal suspend fun TandemMobileSession.downloadBudgetAgain(
    budgetId: String,
    vault: EncryptedBudgetVault?,
    password: String? = null,
): Int? {
    if (downloadAgainBlocker(budgetId, password) != null) return null
    if (boundEncryptedBudgetId == budgetId) applySealedInbox(budgetId, replayPassword(budgetId, password))
    val unsent = unsentChangeCount(budgetId)
    val replay = repository?.unsentWrites(budgetId).orEmpty()
    val encrypted = boundEncryptedBudgetId == budgetId
    if (encrypted && !storeReplayInNewVault(budgetId, vault, replayPassword(budgetId, password), replay)) {
        syncPresentation =
            syncPresentation.failed(uiText(Res.string.session_download_again_keep_failed))
        return null
    }
    if (encrypted) unbindEncryptedBudgetDatabase()
    apiClient.retireBudget(budgetId)
    mainStorage?.repository?.removeBudget(budgetId, keeping = if (encrypted) emptyList() else replay)
    if (!encrypted || replay.isEmpty()) vault?.delete(budgetId)
    markVaultUnsentEdits(budgetId, unsent = encrypted && replay.isNotEmpty())
    forgetSealedInboxKeys(budgetId)
    cachedBudgets = cachedBudgets.filterNot { it.budgetId == budgetId }
    loadLocalRecords(budgetId)
    loadBudgets()
    return unsent
}

/**
 * Replaces an encrypted budget's vault with a new, empty one holding only its unsent edits, so they survive until it's
 * opened and downloaded again. The old vault is replaced only once the new one is saved. False when there's no vault or
 * password to make one with, or it couldn't be saved.
 */
private suspend fun TandemMobileSession.storeReplayInNewVault(
    budgetId: String,
    vault: EncryptedBudgetVault?,
    password: String?,
    replay: List<OutboxOperationEntity>,
): Boolean {
    if (replay.isEmpty()) return true
    if (vault == null || password.isNullOrBlank()) return false
    val fresh =
        try {
            vault.create(budgetId, password)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            return false
        }
    try {
        LocalBudgetRepository(fresh.database, writeLock = writeLock, now = nowEpochMillis).importBudgetWrites(replay)
        fresh.commit()
    } catch (error: CancellationException) {
        fresh.discard()
        throw error
    } catch (_: Exception) {
        fresh.discard()
        return false
    } finally {
        runCatching { fresh.database.closeDatabase() }
    }
    return true
}

internal suspend fun TandemMobileSession.mainBudgetWrites(budgetId: String): List<OutboxOperationEntity> =
    mainStorage?.repository?.budgetWrites(budgetId).orEmpty()

internal suspend fun TandemMobileSession.removeBudgetFromMainStorage(budgetId: String) {
    mainStorage?.repository?.removeBudget(budgetId)
}
