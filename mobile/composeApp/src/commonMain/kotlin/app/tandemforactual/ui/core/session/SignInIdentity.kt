package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.AuthenticatedDevice
import app.tandemforactual.api.client.forgetSession
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.data.planning.deleteBudget
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.budgetsWithUnresolvedWrites
import app.tandemforactual.data.store.clearAllLocalData
import app.tandemforactual.data.store.forgetBudgetServers
import app.tandemforactual.data.store.removeBudget
import app.tandemforactual.ui.core.BUDGET_CACHE_OWNER_KEY
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sign_in_pending_check_failed
import app.tandemforactual.ui.generated.resources.session_sign_in_pending_other_account
import app.tandemforactual.ui.generated.resources.session_sign_in_verify_failed
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.StringResource

/** Saves local cache ownership before any sync can expose another account's records. */
internal suspend fun TandemMobileSession.acceptAuthenticatedIdentity(
    device: AuthenticatedDevice,
    previousSession: String?,
): Boolean {
    authenticatedDevice = device
    val store = preferencesStore
    val refusal = store?.let { claimBudgetCache(it, device) }
    if (refusal != null) {
        restorePreviousSessionAfterSignIn(previousSession)
        signInError = uiText(refusal)
    } else {
        connectedServerHeaders = apiClient.customHeaders
        if (store != null) clearSignInFailures()
        dropSavedServer(apiClient.currentServerUrl)
    }
    return refusal == null
}

private suspend fun TandemMobileSession.claimBudgetCache(
    store: AppPreferencesStore,
    device: AuthenticatedDevice,
): StringResource? {
    val serverUrl = apiClient.currentServerUrl
    if (serverUrl.isNullOrBlank() || !apiClient.isAuthenticated) return Res.string.session_sign_in_verify_failed
    if (!budgetQueue.restoreBudgetReorderQueue()) return Res.string.session_sign_in_pending_check_failed
    removeSampleBudgets()
    val owner = budgetCacheOwner(serverUrl, device.principalId)
    if (!adoptLocalBudgets(store, owner)) return Res.string.session_sign_in_pending_other_account
    store.putValue(BUDGET_CACHE_OWNER_KEY, owner)
    return null
}

/**
 * Readies this device's budgets for [owner] to become the signed-in server. Budgets from a saved server, or from [owner]
 * itself, stay and only their own server can change them. Any other server's budgets are erased, as signing in to
 * another account always did, unless they hold edits that server doesn't have yet: then nothing changes and this is
 * false.
 */
internal suspend fun TandemMobileSession.adoptLocalBudgets(
    store: AppPreferencesStore,
    owner: String,
): Boolean {
    val previous = store.activeServer()
    previous?.let { claimLocalBudgets(it) }
    val kept = savedServers.mapTo(mutableSetOf()) { it.owner } + owner
    val servers = budgetServerMap()
    val local = localBudgetIdsOnDevice()
    val erase =
        local.filterTo(mutableSetOf()) { budgetId ->
            val server = servers[budgetId] ?: previous
            server == null || server !in kept
        }
    val blocked = erase.isNotEmpty() && hasUnsentChanges(erase)
    if (erase.isNotEmpty() && !blocked) eraseBudgets(store, erase, everything = erase == local && savedServers.isEmpty())
    return !blocked
}

private suspend fun TandemMobileSession.eraseBudgets(
    store: AppPreferencesStore,
    erase: Set<String>,
    everything: Boolean,
) {
    budgetQueue.budgetQueuePersistenceMutex.withLock {
        if (everything) {
            budgetQueue.budgetReorderQueueState = BudgetReorderQueueState()
            budgetQueue.budgetQueueLoaded = true
            listOfNotNull(mainStorage?.repository, repository).distinct().forEach { it.clearAllLocalData() }
            store.putValue(AppPreferencesStore.PENDING_BUDGET_REORDERS_KEY, "")
        } else {
            val storages = listOfNotNull(mainStorage, budgetStorage).distinct()
            erase.forEach { budgetId -> storages.forEach { it.eraseBudget(budgetId) } }
        }
        store.forgetBudgetServers(erase)
    }
    clearCachedBudgetPresentation()
}

private suspend fun TandemMobileSession.hasUnsentChanges(budgetIds: Set<String>): Boolean =
    budgetQueue.budgetReorderQueue.moves.any { it.budgetId in budgetIds } ||
        listOfNotNull(mainStorage?.repository, repository).any { repository ->
            repository.budgetsWithUnresolvedWrites().any { it in budgetIds }
        } ||
        vaultsWithUnsentEdits().any { it in budgetIds }

private suspend fun TandemMobileSession.BudgetStorage.eraseBudget(budgetId: String) {
    database.planningRecordDao().deleteBudget(budgetId)
    repository.removeBudget(budgetId)
}

/** A sign-in that worked answers every earlier "sign in again", so those go until a sync says otherwise. */
internal fun TandemMobileSession.clearSignInFailures() {
    if (syncRecovery == SyncRecovery.SIGN_IN) syncPresentation = syncPresentation.copy(error = null, errorCode = null, errorStatus = null)
    credentialStorageError = null
    planning.signedInAgain()
}

internal suspend fun TandemMobileSession.restorePreviousSessionAfterSignIn(previousSession: String?) {
    if (previousSession.isNullOrBlank()) {
        apiClient.forgetSession()
        authenticatedDevice = null
        return
    }
    try {
        authenticatedDevice = apiClient.restoreStoredSession(previousSession)
    } catch (_: Exception) {
        apiClient.forgetSession()
        authenticatedDevice = null
    }
}
