package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.deleteBudgetFromServer
import app.tandemforactual.api.client.removeBudget
import app.tandemforactual.api.client.retireBudget
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.inbox.InboxKeyring
import app.tandemforactual.data.planning.deleteBudget
import app.tandemforactual.data.planning.handOverPlanning
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.countWrites
import app.tandemforactual.data.store.emptyLog
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.forgetBudgetServers
import app.tandemforactual.data.store.hasUnsentWrites
import app.tandemforactual.data.store.importBudgetWrites
import app.tandemforactual.data.store.removeBudget
import app.tandemforactual.data.store.storeHeldForReview
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.dropQueuedChanges
import app.tandemforactual.ui.core.session.budget.pendingBudgetMutationsFor
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.retryQueuedBudgetReorders
import app.tandemforactual.ui.core.session.planning.folderMemoryPrefix
import app.tandemforactual.ui.core.session.planning.withoutExchanging
import app.tandemforactual.ui.core.state.UNSYNCED_TRANSACTION_WRITE_STATUSES
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_delete_budget_failed
import app.tandemforactual.ui.generated.resources.session_download_again_keep_failed
import app.tandemforactual.ui.generated.resources.session_download_again_relock_first
import app.tandemforactual.ui.generated.resources.session_download_again_sync_running
import app.tandemforactual.ui.generated.resources.session_download_again_unlock_first
import app.tandemforactual.ui.generated.resources.session_remove_budget_blocked
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource

/** Why [budgetId] can't be removed from this device yet, or null when it can. */
internal suspend fun TandemMobileSession.removeBudgetBlocker(budgetId: String): UiText? =
    if (unsentChangeCount(budgetId) > lockedSealedCount(setOf(budgetId)) || changedCopies(setOf(budgetId)).waiting.isNotEmpty()) {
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
    budgetQueue.dropQueuedChanges(budgetId)
    mainStorage?.repository?.removeBudget(budgetId)
    mainStorage?.database?.let { database -> expectedResult { database.emptyLog() } }
    apiClient.removeBudget(budgetId)
    vault?.delete(budgetId)
    markVaultUnsentEdits(budgetId, unsent = false)
    forgetSealedInboxKeys(budgetId)
    planning.keyring.forget(budgetId)
    preferencesStore?.forgetBudgetServers(listOf(budgetId))
    forgetEarlierCopy(budgetId)
    forgetEarlierVault(budgetId)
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
    budgetQueue.dropQueuedChanges(budgetId)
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
    budgetQueue.restoreBudgetReorderQueue()
    // A plain budget's edits stay in main storage while another budget's is open.
    val stores = listOfNotNull(mainStorage, budgetStorage).map { it.repository }.distinct()
    val saved = stores.sumOf { store -> UNSYNCED_TRANSACTION_WRITE_STATUSES.sumOf { store.countWrites(budgetId, it) } }
    val queued = budgetQueue.pendingBudgetMutationsFor(budgetId)
    val uncounted =
        queued.map { it.operationId }.distinct().count { operationId ->
            stores.none { it.findWrite(operationId)?.status in UNSYNCED_TRANSACTION_WRITE_STATUSES }
        }
    return saved + uncounted + sealedWaitingCount(budgetId)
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
            (repository?.hasUnsentWrites(budgetId) == true || hasVaultPlanning(budgetId) || sealedWaitingCount(budgetId) > 0) -> {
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
    leaveUnsent: Boolean = false,
): Int? {
    val opened = unlockedVault(budgetId)
    if (downloadAgainBlocker(budgetId, password) != null) return null
    if (boundEncryptedBudgetId == budgetId) applySealedInbox(budgetId, replayPassword(budgetId, password))
    val unsent = withNothingSending { setCopyAside(budgetId, vault, password, opened, leaveUnsent) } ?: return null
    loadLocalRecords(budgetId)
    loadBudgets()
    return unsent
}

/**
 * The part of [downloadBudgetAgain] that no edit may be sent during, or the old copy could apply it unnoticed. [opened] is
 * the vault that was unlocked when it began; nothing changes once another one, or none, is bound.
 */
private suspend fun TandemMobileSession.setCopyAside(
    budgetId: String,
    vault: EncryptedBudgetVault?,
    password: String?,
    opened: TandemDatabase?,
    leaveUnsent: Boolean,
): Int? {
    if (!sendAndSettleCopy(budgetId, password, leaveUnsent)) return null
    val replay = editsToReplay(budgetId, password)
    val unsent = unsentChangeCount(budgetId)
    return withContext(NonCancellable) {
        val carried = opened != null && (replay.isNotEmpty() || holdsMoreThanEdits(budgetId, opened))
        val stillOpen = unlockedVault(budgetId) === opened
        val failure =
            if (stillOpen && carried) {
                storeInNewVault(budgetId, checkNotNull(opened), vault, replayPassword(budgetId, password), replay)
            } else {
                null
            }
        if (!stillOpen || failure != null) {
            val reason = failure?.takeIf { unlockedVault(budgetId) === opened } ?: Res.string.session_download_again_unlock_first
            syncPresentation = syncPresentation.failed(uiText(reason))
            return@withContext null
        }
        if (opened != null && boundEncryptedBudgetId == budgetId) unbindEncryptedBudgetDatabase()
        // Stored before the copy goes, so a stop in between leaves both.
        val keptInMain = if (opened == null) replay else emptyList()
        repository?.storeHeldForReview(keptInMain)
        apiClient.retireBudget(budgetId)
        mainStorage?.repository?.removeBudget(budgetId, keeping = keptInMain)
        if (opened != null) {
            // The queue of main storage may have been read again before its rows of this budget went.
            budgetQueue.dropQueuedChanges(budgetId)
            if (!carried) vault?.deleteCurrent(budgetId)
            markVaultUnsentEdits(budgetId, unsent = replay.isNotEmpty())
        }
        forgetSealedInboxKeys(budgetId)
        forgetCachedBudget(budgetId)
        unsent
    }
}

/**
 * Replaces the vault [opened] with a new one holding only its unsent edits and its planning records, so they survive until
 * it's opened and downloaded again. The old vault is replaced only once the new one is saved. Null once it is, else why
 * nothing was replaced.
 */
private suspend fun TandemMobileSession.storeInNewVault(
    budgetId: String,
    opened: TandemDatabase,
    vault: EncryptedBudgetVault?,
    password: String?,
    replay: List<OutboxOperationEntity>,
): StringResource? {
    if (vault == null || password.isNullOrBlank()) return Res.string.session_download_again_keep_failed
    val fresh =
        try {
            vault.create(budgetId, password)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            return Res.string.session_download_again_keep_failed
        }
    var failure: StringResource? = Res.string.session_download_again_keep_failed
    try {
        LocalBudgetRepository(fresh.database, writeLock = writeLock, now = nowEpochMillis).importBudgetWrites(replay)
        InboxKeyring(opened, budgetId).copyTo(fresh.database)
        withoutExchanging { certain ->
            if (!certain) failure = Res.string.session_download_again_sync_running
            check(certain) { "Extension sync is still running" }
            opened.handOverPlanning(budgetId, fresh.database, folderMemoryPrefix(budgetId)) {
                check(unlockedVault(budgetId) === opened) { "The budget was locked" }
                fresh.commit()
                failure = null
            }
        }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        // [failure] says whether the new vault took over.
    } finally {
        if (failure == null) {
            // A lock during the handover forgot the key before the new vault kept it.
            if (boundEncryptedBudgetId != budgetId) vault.forgetKey(budgetId)
            closeLater(fresh.database)
        } else {
            fresh.discard()
            runCatching { fresh.database.closeDatabase() }
        }
    }
    return failure
}

internal fun TandemMobileSession.forgetCachedBudget(budgetId: String) {
    cachedBudgetsState.update { budgets -> budgets.filterNot { it.budgetId == budgetId } }
}
