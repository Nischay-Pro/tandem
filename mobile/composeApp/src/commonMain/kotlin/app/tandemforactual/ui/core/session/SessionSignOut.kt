package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.forgetSession
import app.tandemforactual.api.client.removeBudget
import app.tandemforactual.data.planning.UnsyncedPlanningRecord
import app.tandemforactual.data.planning.deviceOnlyPlanningRecords
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.budgetsWithUnresolvedWrites
import app.tandemforactual.data.store.clearAllLocalData
import app.tandemforactual.ui.core.VAULTS_WITH_UNSENT_EDITS_KEY
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_credential_restore_failed
import app.tandemforactual.ui.generated.resources.session_sign_out_blocked_busy
import app.tandemforactual.ui.generated.resources.session_sign_out_blocked_locked_vault
import app.tandemforactual.ui.generated.resources.session_sign_out_blocked_other_person
import app.tandemforactual.ui.generated.resources.session_sign_out_blocked_pending
import app.tandemforactual.ui.generated.resources.session_sign_out_blocked_unverified
import app.tandemforactual.ui.generated.resources.session_sign_out_cache_clear_failed
import app.tandemforactual.ui.generated.resources.session_sign_out_cache_cleared_credential_lost
import app.tandemforactual.ui.generated.resources.session_sign_out_cache_cleared_unfinished
import app.tandemforactual.ui.generated.resources.session_sign_out_credential_check_failed
import app.tandemforactual.ui.generated.resources.session_sign_out_credential_remove_failed
import app.tandemforactual.ui.generated.resources.session_sign_out_credential_unrestored
import app.tandemforactual.ui.generated.resources.session_sign_out_purge_credential_lost
import app.tandemforactual.ui.generated.resources.session_sign_out_purge_failed
import app.tandemforactual.ui.generated.resources.session_sign_out_purge_restored
import app.tandemforactual.ui.generated.resources.session_sign_out_purge_revoked
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource

/** Signs out and erases what this session keeps, then runs [finish] for the rest, all of it as one sign-out under way. */
internal suspend fun TandemMobileSession.signOutAndClearLocalData(finish: suspend () -> Unit = {}): Boolean {
    if (isSigningOut) return false
    isSigningOut = true
    signOutError = null
    signOutNotice = null
    val progress = SignOutProgress()
    return try {
        stopOpening(mayBeRefused = true)
        val blocker = signOutBlocker()
        if (blocker != null) signOutError = blocker
        val signedOut = blocker == null && forgetOtherServers() && signOutAndPurge(progress)
        if (signedOut) finish()
        signedOut
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        if (!progress.cacheTablesCleared) erasure?.cancel()
        signOutError =
            if (progress.cacheTablesCleared) {
                uiText(Res.string.session_sign_out_cache_cleared_unfinished)
            } else {
                uiText(Res.string.session_sign_out_cache_clear_failed)
            }
        false
    } finally {
        isSigningOut = false
    }
}

private class SignOutProgress {
    var cacheTablesCleared = false
}

private suspend fun TandemMobileSession.signOutAndPurge(progress: SignOutProgress): Boolean {
    progress.cacheTablesCleared = mainStorage == null
    val store = credentialStore
    val storedCredential =
        try {
            store?.let { withContext(Dispatchers.Default) { it.read() } }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            signOutError = uiText(Res.string.session_sign_out_credential_check_failed)
            return false
        }
    withContext(Dispatchers.Default) { erasure?.begin() }
    val deviceRevoked = revokeDeviceForSignOut()
    val signedOut =
        removeStoredCredential(store, storedCredential) && purgeLocalData(store, storedCredential, progress, deviceRevoked)
    if (signedOut) clearSignedOutState() else erasure?.cancel()
    return signedOut
}

private suspend fun TandemMobileSession.removeStoredCredential(
    store: DeviceCredentialStore?,
    storedCredential: String?,
): Boolean =
    try {
        if (store != null) withContext(Dispatchers.Default) { store.clear() }
        isCredentialStored = false
        credentialStorageError = null
        true
    } catch (error: CancellationException) {
        withContext(NonCancellable) { restoreSavedCredential(store, storedCredential) }
        throw error
    } catch (_: Exception) {
        val restored = restoreSavedCredential(store, storedCredential)
        signOutError =
            if (storedCredential != null && !restored) {
                uiText(Res.string.session_sign_out_credential_unrestored)
            } else {
                uiText(Res.string.session_sign_out_credential_remove_failed)
            }
        false
    }

private suspend fun TandemMobileSession.purgeLocalData(
    store: DeviceCredentialStore?,
    storedCredential: String?,
    progress: SignOutProgress,
    deviceRevoked: Boolean,
): Boolean =
    try {
        val budgetIds = localBudgetIdsOnDevice() + budgetServerMap().keys
        budgetStorage?.repository?.clearAllLocalData()
        unbindEncryptedBudgetDatabase()
        forgetSealedInboxKeys()
        budgetQueue.budgetQueuePersistenceMutex.withLock {
            mainStorage?.repository?.clearAllLocalData()
            progress.cacheTablesCleared = true
            preferencesStore?.putValue(AppPreferencesStore.PENDING_BUDGET_REORDERS_KEY, "")
            preferencesStore?.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, "")
            preferencesStore?.putValue(VAULTS_WITH_UNSENT_EDITS_KEY, "")
            budgetQueue.budgetReorderQueueState = BudgetReorderQueueState()
            budgetQueue.budgetQueueLoaded = true
        }
        planning.keyring.forgetAll()
        preferencesStore?.remove(AppPreferencesStore.BUDGET_SERVERS_KEY)
        budgetIds.forEach { apiClient.removeBudget(it) }
        true
    } catch (error: CancellationException) {
        withContext(NonCancellable) {
            if (!progress.cacheTablesCleared || erasure == null) {
                reportLocalPurgeFailure(store, storedCredential, progress.cacheTablesCleared, deviceRevoked)
                erasure?.cancel()
            }
        }
        throw error
    } catch (_: Exception) {
        val finishesLater = progress.cacheTablesCleared && erasure != null
        if (!finishesLater) reportLocalPurgeFailure(store, storedCredential, progress.cacheTablesCleared, deviceRevoked)
        finishesLater
    }

/** Planning records that exist only on this device, private ones included, so erasing it deletes them for good. */
internal suspend fun TandemMobileSession.unsyncedPlanningRecords(): List<UnsyncedPlanningRecord> =
    listOfNotNull(mainStorage, budgetStorage).flatMap { it.database.planningRecordDao().deviceOnlyPlanningRecords() }

/** What to tell the person when unsent work holds up signing out or switching servers. */
internal class PendingWorkMessages(
    val busy: StringResource,
    val unverified: StringResource,
    val pending: StringResource,
    val lockedVault: StringResource,
)

private val signOutMessages =
    PendingWorkMessages(
        busy = Res.string.session_sign_out_blocked_busy,
        unverified = Res.string.session_sign_out_blocked_unverified,
        pending = Res.string.session_sign_out_blocked_pending,
        lockedVault = Res.string.session_sign_out_blocked_locked_vault,
    )

/** Why signing out and erasing can't start yet, or null when it can. */
internal suspend fun TandemMobileSession.signOutBlocker(): UiText? {
    val others = budgetsKeptForOthers()
    return pendingWorkBlocker(signOutMessages, others)
        ?: uiText(Res.string.session_sign_out_blocked_other_person).takeIf { hasUnsentChanges(others - abandonedBudgetIds) }
}

/**
 * Why work this server doesn't have yet holds up leaving it, or null when nothing does. Work on [ignoring], budgets from
 * other servers, waits for its own server and holds nothing up here.
 */
internal suspend fun TandemMobileSession.pendingWorkBlocker(
    messages: PendingWorkMessages,
    ignoring: Set<String> = emptySet(),
): UiText? {
    if (isBusyForSignOut) {
        return uiText(messages.busy)
    }
    if (!budgetQueue.restoreBudgetReorderQueue()) {
        return uiText(messages.unverified)
    }
    val waiting =
        budgetQueue.budgetReorderQueue.moves.map { it.budgetId } +
            listOfNotNull(mainStorage, budgetStorage).flatMap { it.repository.budgetsWithUnresolvedWrites() } +
            changedCopies(localBudgetIdsOnDevice() + budgetServerMap().keys - ignoring).waiting
    val unsent = waiting.toSet() - ignoring
    if (unsent.isNotEmpty()) {
        return uiText(messages.pending, budgetNames(unsent))
    }
    if ((vaultsWithUnsentEdits() - setOfNotNull(boundEncryptedBudgetId) - ignoring).isNotEmpty()) {
        return uiText(messages.lockedVault)
    }
    return null
}

/** A sync that's still opening its budget has sent nothing, so it can't hold anyone up, however slow its key is. */
internal val TandemMobileSession.isBusyForSignOut: Boolean
    get() = (isSyncing && !syncPresentation.opening) || isSavingTransaction || isPerformingBudgetAction || isLoadingBudgets

private suspend fun TandemMobileSession.revokeDeviceForSignOut(): Boolean {
    var deviceRevoked = false
    if (apiClient.isAuthenticated) {
        try {
            revokeCurrentDeviceForSignOut()
            deviceRevoked = true
        } catch (error: CancellationException) {
            throw error
        } catch (error: TandemApiException) {
            if (error.deviceAlreadyForgotten()) {
                deviceRevoked = true
            } else {
                signOutNotice = signOutRevocationNotice(error.httpStatus)
            }
        } catch (_: Exception) {
            signOutNotice = signOutRevocationNotice(httpStatus = null)
        }
    }
    return deviceRevoked
}

private suspend fun TandemMobileSession.restoreSavedCredential(
    store: DeviceCredentialStore?,
    storedCredential: String?,
): Boolean {
    if (store == null || storedCredential == null) {
        isCredentialStored = false
        return true
    }
    return try {
        withContext(NonCancellable + Dispatchers.Default) {
            store.write(storedCredential)
        }
        isCredentialStored = true
        credentialStorageError = null
        true
    } catch (_: Exception) {
        isCredentialStored = false
        credentialStorageError = uiText(Res.string.session_credential_restore_failed)
        false
    }
}

private suspend fun TandemMobileSession.reportLocalPurgeFailure(
    store: DeviceCredentialStore?,
    storedCredential: String?,
    cacheTablesCleared: Boolean,
    deviceRevoked: Boolean,
) {
    val restored = restoreSavedCredential(store, storedCredential)
    signOutError =
        when {
            cacheTablesCleared && storedCredential != null && !restored -> {
                uiText(Res.string.session_sign_out_cache_cleared_credential_lost)
            }

            cacheTablesCleared -> {
                uiText(Res.string.session_sign_out_cache_cleared_unfinished)
            }

            storedCredential != null && !restored -> {
                uiText(Res.string.session_sign_out_purge_credential_lost)
            }

            deviceRevoked -> {
                uiText(Res.string.session_sign_out_purge_revoked)
            }

            storedCredential != null -> {
                uiText(Res.string.session_sign_out_purge_restored)
            }

            else -> {
                uiText(Res.string.session_sign_out_purge_failed)
            }
        }
}

private suspend fun TandemMobileSession.clearSignedOutState() {
    cancelActualOpenIdSignIn()
    apiClient.forgetSession()
    apiClient.customHeaders = emptyMap()
    connectedServerHeaders = emptyMap()
    authenticatedDevice = null
    budgets = emptyList()
    cachedBudgets = emptyList()
    heldBudgets = emptyList()
    abandonedBudgetIds = emptySet()
    budgetCatalogLoaded = false
    budgetCatalogVersion += 1
    forgetServerReachability()
    hasCachedSnapshot = false
    cachedSnapshotBudgetId = ""
    isCredentialStored = false
    credentialStorageError = null
    deviceRevocationError = null
    budgetError = null
    isLoadingBudgets = false
    localSyncState = null
    budgetDisplaySettings = null
    budgetDisplaySettingsBudgetId = null
    transactionRecords = emptyList()
    uncategorizedTransactionRecords = emptyList()
    activity.reset()
    activitySearchRecords = emptyList()
    activitySearchRecordsBudgetId = ""
    payeeRecords = emptyList()
    categoryRecords = emptyList()
    categoryGroupRecords = emptyList()
    budgetMonthIds = emptyList()
    selectedBudgetMonthRecord = null
    isLoadingSelectedBudgetMonth = false
    selectedBudgetMonthObservationKey = ""
    accountRecords = emptyList()
    accountGroupRecords = emptyList()
    scheduleRecords = emptyList()
    ruleRecords = emptyList()
    pendingWrites = emptyList()
    conflictRecordsByRecordId = emptyMap()
    cachedTransactionCount = 0
    syncedTransactionCount = 0
    conflicts.reset()
    transactionWriteMessage = null
    syncCompleteBudgetId = null
    lastSyncSummary = null
    syncPresentation = SyncPresentationState()
}
