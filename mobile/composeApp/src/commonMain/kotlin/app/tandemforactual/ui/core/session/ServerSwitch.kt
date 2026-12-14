package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.AuthenticatedDevice
import app.tandemforactual.api.client.exportStoredSession
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.api.client.setLocalServerUrl
import app.tandemforactual.ui.core.BUDGET_CACHE_OWNER_KEY
import app.tandemforactual.ui.core.SERVER_SWITCH_RECHECK_MILLIS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_saved_servers_save_failed
import app.tandemforactual.ui.generated.resources.session_server_switch_blocked_busy
import app.tandemforactual.ui.generated.resources.session_server_switch_blocked_locked_vault
import app.tandemforactual.ui.generated.resources.session_server_switch_blocked_other_account
import app.tandemforactual.ui.generated.resources.session_server_switch_blocked_pending
import app.tandemforactual.ui.generated.resources.session_server_switch_blocked_unverified
import app.tandemforactual.ui.generated.resources.session_server_switch_failed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Makes [server] the signed-in server, keeping the one it replaces saved. Each budget stays tied to the server it came
 * from, so only that server ever syncs or changes it. One switch runs at a time, outside the screen that asked for it,
 * and once it starts writing it finishes, whatever happens to the caller. Its writes are ordered so a restart at any
 * point signs in to one of the two servers with nothing erased.
 */
internal suspend fun TandemMobileSession.switchToSavedServer(server: SavedServer): Boolean =
    sessionScope.async { serverSwitchMutex.withLock { switchUnderLock(server) } }.await()

internal fun TandemMobileSession.clearServerSwitchError() {
    serverSwitchError = null
}

private suspend fun TandemMobileSession.switchUnderLock(server: SavedServer): Boolean {
    serverSwitchError = null
    val target = savedServers.firstOrNull { sameServer(it.serverUrl, server.serverUrl) }
    return when {
        isAuthenticated && sameServer(apiClient.currentServerUrl, server.serverUrl) -> true
        target == null -> false
        else -> switchWhenIdle(target)
    }
}

/** Lets a refresh or edit in progress finish, then swaps with no sync able to start part way. */
private suspend fun TandemMobileSession.switchWhenIdle(target: SavedServer): Boolean {
    isSwitchingServer = true
    return try {
        while (isBusyForSignOut) delay(SERVER_SWITCH_RECHECK_MILLIS)
        synchronizationMutex.withLock { withContext(NonCancellable) { swapServers(target) } }
    } finally {
        isSwitchingServer = false
    }
}

/**
 * Saves both sign-ins, readies the budgets, then saves the new sign-in, and only then marks the new server as the one
 * the budgets answer to. A restart before the sign-in is saved comes back to the first server, and one after it finishes
 * the switch: either way both stay saved and nothing is erased.
 */
private suspend fun TandemMobileSession.swapServers(target: SavedServer): Boolean {
    val original = savedServers
    val previousSession = apiClient.exportStoredSession()?.takeIf { isAuthenticated }
    val refusal =
        pendingWorkBlocker(switchMessages, budgetsFromOtherServers())
            ?: keepBothServers(target, previousSession)
            ?: signInTo(target, previousSession)
    if (refusal != null) {
        serverSwitchError = refusal
        if (savedServers != original) saveSavedServers(original)
    }
    return refusal == null
}

private suspend fun TandemMobileSession.keepBothServers(
    target: SavedServer,
    previousSession: String?,
): UiText? {
    val previous = previousSession?.let { session -> currentAsSavedServer(session) }
    val keeping =
        savedServers.filterNot { saved -> previous != null && sameServer(saved.serverUrl, previous.serverUrl) } + listOfNotNull(previous)
    val store = preferencesStore
    return when {
        !saveSavedServers(keeping) -> uiText(Res.string.session_saved_servers_save_failed)
        store != null && !adoptLocalBudgets(store, target.owner) -> uiText(Res.string.session_server_switch_blocked_other_account)
        else -> null
    }
}

private suspend fun TandemMobileSession.signInTo(
    target: SavedServer,
    previousSession: String?,
): UiText? {
    val device = restoreSavedSession(target.session)
    if (device == null || !persistCurrentSession()) {
        restorePreviousSessionAfterSignIn(previousSession)
        if (previousSession != null) persistCurrentSession()
        return uiText(Res.string.session_server_switch_failed)
    }
    preferencesStore?.putValue(BUDGET_CACHE_OWNER_KEY, target.owner)
    useSavedServer(target, device)
    saveSavedServers(savedServers.filterNot { sameServer(it.serverUrl, target.serverUrl) })
    return null
}

private fun TandemMobileSession.currentAsSavedServer(session: String): SavedServer? {
    val owner = signedInBudgetCacheOwner() ?: return null
    return SavedServer(apiClient.currentServerUrl.orEmpty(), session, owner, budgets)
}

private suspend fun TandemMobileSession.restoreSavedSession(session: String): AuthenticatedDevice? =
    try {
        apiClient.restoreStoredSession(session).also { apiClient.setLocalServerUrl(null) }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }

private suspend fun TandemMobileSession.useSavedServer(
    server: SavedServer,
    device: AuthenticatedDevice,
) {
    authenticatedDevice = device
    connectedServerHeaders = apiClient.customHeaders
    serverCapabilities = null
    capabilitiesCheckedAtEpochMs = 0L
    budgets = server.budgets
    budgetCatalogLoaded = true
    budgetCatalogVersion += 1
    clearSignInFailures()
    loadCachedBudgets()
    sessionScope.launch { loadBudgets() }
}

private val switchMessages =
    PendingWorkMessages(
        busy = Res.string.session_server_switch_blocked_busy,
        unverified = Res.string.session_server_switch_blocked_unverified,
        pending = Res.string.session_server_switch_blocked_pending,
        lockedVault = Res.string.session_server_switch_blocked_locked_vault,
    )
