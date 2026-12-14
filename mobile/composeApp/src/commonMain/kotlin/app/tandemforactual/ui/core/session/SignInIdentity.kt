package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.AuthenticatedDevice
import app.tandemforactual.api.client.forgetSession
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.clearAllLocalData
import app.tandemforactual.data.store.hasAnyLocalBudgetData
import app.tandemforactual.data.store.hasUnresolvedWrites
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
    val repositories = listOfNotNull(mainStorage?.repository, repository).distinct()
    val change = cacheOwnerChange(store, owner, repositories)
    if (change == CacheOwnerChange.BLOCKED_BY_UNSENT_CHANGES) return Res.string.session_sign_in_pending_other_account
    if (change == CacheOwnerChange.REPLACE) {
        budgetQueue.budgetQueuePersistenceMutex.withLock {
            budgetQueue.budgetReorderQueueState = BudgetReorderQueueState()
            budgetQueue.budgetQueueLoaded = true
            repositories.forEach { it.clearAllLocalData() }
            store.putValue(AppPreferencesStore.PENDING_BUDGET_REORDERS_KEY, "")
        }
        clearCachedBudgetPresentation()
    }
    store.putValue(BUDGET_CACHE_OWNER_KEY, owner)
    return null
}

private enum class CacheOwnerChange { KEEP, REPLACE, BLOCKED_BY_UNSENT_CHANGES }

private suspend fun TandemMobileSession.cacheOwnerChange(
    store: AppPreferencesStore,
    owner: String,
    repositories: List<LocalBudgetRepository>,
): CacheOwnerChange {
    val savedOwner = store.read()[BUDGET_CACHE_OWNER_KEY]?.takeIf(String::isNotBlank)
    val hasAnyLocalBudgetData = repositories.any { it.hasAnyLocalBudgetData() }
    val hasPendingBudgetChanges = budgetQueue.budgetReorderQueue.moves.isNotEmpty()
    val hasUnresolvedWrites = repositories.any { it.hasUnresolvedWrites() }
    val hasUnsentChanges = hasPendingBudgetChanges || hasUnresolvedWrites
    val changingOwner = savedOwner != null && savedOwner != owner
    val ownerUnknownWithLocalData = savedOwner == null && (hasAnyLocalBudgetData || hasUnsentChanges)
    return when {
        !changingOwner && !ownerUnknownWithLocalData -> CacheOwnerChange.KEEP
        hasUnsentChanges -> CacheOwnerChange.BLOCKED_BY_UNSENT_CHANGES
        savedServers.any { it.owner == owner } -> CacheOwnerChange.KEEP
        else -> CacheOwnerChange.REPLACE
    }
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
