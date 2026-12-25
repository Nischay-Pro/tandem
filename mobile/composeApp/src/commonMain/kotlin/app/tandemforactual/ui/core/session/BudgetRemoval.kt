package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.deleteBudgetFromServer
import app.tandemforactual.api.client.removeBudget
import app.tandemforactual.api.client.retireBudget
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.planning.deleteBudget
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.countWrites
import app.tandemforactual.data.store.emptyLog
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.forgetBudgetServers
import app.tandemforactual.data.store.hasUnsentWrites
import app.tandemforactual.data.store.importBudgetWrites
import app.tandemforactual.data.store.removeBudget
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.pendingBudgetMutationsFor
import app.tandemforactual.ui.core.session.budget.retryQueuedBudgetReorders
import app.tandemforactual.ui.core.session.budget.settleAppliedEdit
import app.tandemforactual.ui.core.session.budget.updateBudgetReorderQueue
import app.tandemforactual.ui.core.state.UNSYNCED_TRANSACTION_WRITE_STATUSES
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_delete_budget_failed
import app.tandemforactual.ui.generated.resources.session_download_again_keep_failed
import app.tandemforactual.ui.generated.resources.session_download_again_relock_first
import app.tandemforactual.ui.generated.resources.session_download_again_unlock_first
import app.tandemforactual.ui.generated.resources.session_remove_budget_blocked
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** Why [budgetId] can't be removed from this device yet, or null when it can. */
internal suspend fun TandemMobileSession.removeBudgetBlocker(budgetId: String): UiText? =
    if (unsentChangeCount(budgetId) > 0 || changedCopies(setOf(budgetId)).waiting.isNotEmpty()) {
        uiText(Res.string.session_remove_budget_blocked)
    } else {
        null
    }

internal suspend fun TandemMobileSession.removeBudgetFromDevice(
    budgetId: String,
    vault: EncryptedBudgetVault?,
): UiText? {
    removeBudgetBlocker(budgetId)?.let { return it }
    eraseBudgetFromDevice(budgetId, vault)
    return null
}

/** Erases everything this device holds for [budgetId]: its records, edits, planning, keys and encrypted copy. */
internal suspend fun TandemMobileSession.eraseBudgetFromDevice(
    budgetId: String,
    vault: EncryptedBudgetVault?,
) {
    listOfNotNull(
        mainStorage?.database,
        budgetStorage?.takeIf { it.budgetId == budgetId }?.database,
    ).distinct().forEach { it.planningRecordDao().deleteBudget(budgetId) }
    if (boundEncryptedBudgetId == budgetId) unbindEncryptedBudgetDatabase()
    if (budgetQueue.budgetReorderQueue.moves.any { it.budgetId == budgetId }) {
        budgetQueue.updateBudgetReorderQueue { it.withoutBudget(budgetId) }
    }
    mainStorage?.repository?.removeBudget(budgetId)
    mainStorage?.database?.let { database -> expectedResult { database.emptyLog() } }
    apiClient.removeBudget(budgetId)
    vault?.delete(budgetId)
    markVaultUnsentEdits(budgetId, unsent = false)
    forgetSealedInboxKeys(budgetId)
    planning.keyring.forget(budgetId)
    preferencesStore?.forgetBudgetServers(listOf(budgetId))
    forgetCachedBudget(budgetId)
    loadLocalRecords(budgetId)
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
    val refusal =
        withNothingSending {
            try {
                apiClient.deleteBudgetFromServer(budgetId)
                null
            } catch (error: CancellationException) {
                throw error
            } catch (error: TandemApiException) {
                error.userFacingMessage(fallback, ApiFailureContext.GENERAL)
            } catch (_: Exception) {
                fallback
            }.also { if (it == null) withContext(NonCancellable) { forgetDeletedBudget(budgetId, vault) } }
        }
    if (refusal == null) {
        budgetQueue.retryQueuedBudgetReorders()
        loadBudgets()
    }
    return refusal
}

private suspend fun TandemMobileSession.forgetDeletedBudget(
    budgetId: String,
    vault: EncryptedBudgetVault?,
) {
    mainStorage?.database?.planningRecordDao()?.deleteBudget(budgetId)
    planning.keyring.forget(budgetId)
    if (boundEncryptedBudgetId == budgetId) unbindEncryptedBudgetDatabase()
    budgetQueue.updateBudgetReorderQueue { it.withoutBudget(budgetId) }
    mainStorage?.repository?.removeBudget(budgetId)
    vault?.delete(budgetId)
    markVaultUnsentEdits(budgetId, unsent = false)
    forgetSealedInboxKeys(budgetId)
    preferencesStore?.forgetBudgetServers(listOf(budgetId))
    forgetCachedBudget(budgetId)
    loadLocalRecords(budgetId)
}

/** Edits to [budgetId] on this device that Actual doesn't have yet. */
internal suspend fun TandemMobileSession.unsentChangeCount(budgetId: String): Int {
    val saved = repository?.let { store -> UNSYNCED_TRANSACTION_WRITE_STATUSES.sumOf { store.countWrites(budgetId, it) } } ?: 0
    val queued = budgetQueue.pendingBudgetMutationsFor(budgetId)
    val uncounted =
        queued.map { it.operationId }.distinct().count {
            repository?.findWrite(it)?.status !in
                UNSYNCED_TRANSACTION_WRITE_STATUSES
        }
    return saved + uncounted
}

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
            repository?.hasUnsentWrites(budgetId) == true -> {
            uiText(Res.string.session_download_again_relock_first)
        }

        else -> {
            null
        }
    }

/**
 * Recovers from a reset in Actual: the device's copy is set aside, the budget is downloaded fresh, and edits it could not
 * send are queued again to replay against the new copy, or kept for review when the old one may have applied them.
 * Returns how many unsent edits there were, or null when [downloadAgainBlocker] says it would lose them or they couldn't
 * be stored, and nothing was changed.
 */
internal suspend fun TandemMobileSession.downloadBudgetAgain(
    budgetId: String,
    vault: EncryptedBudgetVault?,
    password: String? = null,
): Int? {
    if (downloadAgainBlocker(budgetId, password) != null) return null
    if (boundEncryptedBudgetId == budgetId) applySealedInbox(budgetId, replayPassword(budgetId, password))
    val unsent = withNothingSending { setCopyAside(budgetId, vault, password) } ?: return null
    loadLocalRecords(budgetId)
    loadBudgets()
    return unsent
}

/** The part of [downloadBudgetAgain] that no edit may be sent during, or the old copy could apply it unnoticed. */
private suspend fun TandemMobileSession.setCopyAside(
    budgetId: String,
    vault: EncryptedBudgetVault?,
    password: String?,
): Int? {
    val inActual = copyReachedActual(budgetId, password)
    if (inActual) budgetQueue.settleAppliedEdit(budgetId) { copyApplied(budgetId, it, password) == true }
    val replay = editsToReplay(budgetId, password, inActual)
    val unsent = unsentChangeCount(budgetId)
    return withContext(NonCancellable) {
        val encrypted = boundEncryptedBudgetId == budgetId
        if (encrypted && !storeReplayInNewVault(budgetId, vault, replayPassword(budgetId, password), replay)) {
            syncPresentation =
                syncPresentation.failed(uiText(Res.string.session_download_again_keep_failed))
            return@withContext null
        }
        if (encrypted) unbindEncryptedBudgetDatabase()
        apiClient.retireBudget(budgetId)
        mainStorage?.repository?.removeBudget(budgetId, keeping = if (encrypted) emptyList() else replay)
        if (!encrypted || replay.isEmpty()) vault?.deleteCurrent(budgetId)
        markVaultUnsentEdits(budgetId, unsent = encrypted && replay.isNotEmpty())
        forgetSealedInboxKeys(budgetId)
        forgetCachedBudget(budgetId)
        unsent
    }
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

private fun TandemMobileSession.forgetCachedBudget(budgetId: String) {
    cachedBudgetsState.update { budgets -> budgets.filterNot { it.budgetId == budgetId } }
}
