package app.tandemforactual.ui.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.data.planning.UnsyncedPlanningRecord
import app.tandemforactual.data.planning.unsyncedPlanningRecords
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.clearAllLocalData
import app.tandemforactual.data.store.hasUnresolvedWrites
import app.tandemforactual.ui.core.BUDGET_CACHE_OWNER_KEY
import app.tandemforactual.ui.core.VAULTS_WITH_UNSENT_EDITS_KEY
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_check_connection_try_again
import app.tandemforactual.ui.generated.resources.session_credential_restore_failed
import app.tandemforactual.ui.generated.resources.session_sign_out_blocked_busy
import app.tandemforactual.ui.generated.resources.session_sign_out_blocked_locked_vault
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

internal suspend fun TandemMobileSession.forgetDevice() {
    if (authenticatedDevice == null || isRevokingDevice) return
    deviceRevocationError = null
    isRevokingDevice = true
    try {
        try {
            apiClient.revokeCurrentDevice()
        } catch (error: CancellationException) {
            throw error
        } catch (error: TandemApiException) {
            if (error.httpStatus != 401 && error.httpStatus != 404) {
                deviceRevocationError = uiText(Res.string.session_check_connection_try_again)
                return
            }
        } catch (_: Exception) {
            deviceRevocationError = uiText(Res.string.session_check_connection_try_again)
            return
        }
        clearDeviceSession()
    } finally {
        isRevokingDevice = false
    }
}

internal suspend fun TandemMobileSession.forgetDeviceLocally() {
    if (authenticatedDevice == null || isRevokingDevice) return
    deviceRevocationError = null
    clearDeviceSession()
}

internal suspend fun TandemMobileSession.signOutAndClearLocalData(): Boolean {
    if (isSigningOut) return false
    isSigningOut = true
    signOutError = null
    signOutNotice = null
    var cacheTablesCleared = false
    try {
        signOutBlocker()?.let {
            signOutError = it
            return false
        }
        cacheTablesCleared = mainStorage == null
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
        val deviceRevoked = revokeDeviceForSignOut()

        try {
            if (store != null) withContext(Dispatchers.Default) { store.clear() }
            isCredentialStored = false
            credentialStorageError = null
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
            return false
        }

        try {
            budgetStorage?.repository?.clearAllLocalData()
            unbindEncryptedBudgetDatabase()
            forgetSealedInboxKeys()
            budgetQueue.budgetQueuePersistenceMutex.withLock {
                mainStorage?.repository?.clearAllLocalData()
                cacheTablesCleared = true
                preferencesStore?.putValue(AppPreferencesStore.PENDING_BUDGET_REORDERS_KEY, "")
                preferencesStore?.putValue(BUDGET_CACHE_OWNER_KEY, "")
                preferencesStore?.putValue(VAULTS_WITH_UNSENT_EDITS_KEY, "")
                budgetQueue.budgetReorderQueueState = BudgetReorderQueueState()
                budgetQueue.budgetQueueLoaded = true
            }
            planning.keyring.forgetAll()
        } catch (error: CancellationException) {
            withContext(NonCancellable) { reportLocalPurgeFailure(store, storedCredential, cacheTablesCleared, deviceRevoked) }
            throw error
        } catch (_: Exception) {
            reportLocalPurgeFailure(store, storedCredential, cacheTablesCleared, deviceRevoked)
            return false
        }
        clearSignedOutState()
        return true
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        signOutError =
            if (cacheTablesCleared) {
                uiText(Res.string.session_sign_out_cache_cleared_unfinished)
            } else {
                uiText(Res.string.session_sign_out_cache_clear_failed)
            }
        return false
    } finally {
        isSigningOut = false
    }
}

/** Planning records that exist only on this device, so erasing it deletes them for good. */
internal suspend fun TandemMobileSession.unsyncedPlanningRecords(): List<UnsyncedPlanningRecord> =
    listOfNotNull(mainStorage, budgetStorage).flatMap { it.database.planningRecordDao().unsyncedPlanningRecords() }

/** Why signing out and erasing can't start yet, or null when it can. */
internal suspend fun TandemMobileSession.signOutBlocker(): UiText? {
    if (isSyncing || isSavingTransaction || isPerformingBudgetAction || isLoadingBudgets) {
        return uiText(Res.string.session_sign_out_blocked_busy)
    }
    if (!budgetQueue.restoreBudgetReorderQueue()) {
        return uiText(Res.string.session_sign_out_blocked_unverified)
    }
    if (budgetQueue.budgetReorderQueue.moves.isNotEmpty()) {
        return uiText(Res.string.session_sign_out_blocked_pending)
    }
    if (listOfNotNull(mainStorage, budgetStorage).any { it.repository.hasUnresolvedWrites() }) {
        return uiText(Res.string.session_sign_out_blocked_pending)
    }
    if ((vaultsWithUnsentEdits() - setOfNotNull(boundEncryptedBudgetId)).isNotEmpty()) {
        return uiText(Res.string.session_sign_out_blocked_locked_vault)
    }
    return null
}

private suspend fun TandemMobileSession.revokeDeviceForSignOut(): Boolean {
    var deviceRevoked = false
    if (apiClient.isAuthenticated) {
        try {
            revokeCurrentDeviceForSignOut()
            deviceRevoked = true
        } catch (error: CancellationException) {
            throw error
        } catch (error: TandemApiException) {
            if (error.httpStatus == 401 || error.httpStatus == 404) {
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
    openIdLoginProofState.clear()
    apiClient.forgetSession()
    apiClient.customHeaders = emptyMap()
    connectedServerHeaders = emptyMap()
    authenticatedDevice = null
    budgets = emptyList()
    cachedBudgets = emptyList()
    budgetCatalogLoaded = false
    budgetCatalogVersion += 1
    isServerReachable = false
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

internal suspend fun TandemMobileSession.clearDeviceSession() {
    openIdLoginProofState.clear()
    apiClient.forgetSession()
    authenticatedDevice = null
    budgets = emptyList()
    budgetCatalogLoaded = false
    isServerReachable = false
    budgetError = null
    clearStoredCredential()
}
