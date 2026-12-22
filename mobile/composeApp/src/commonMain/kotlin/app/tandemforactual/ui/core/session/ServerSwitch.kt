package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.AuthenticatedDevice
import app.tandemforactual.api.client.exportStoredSession
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.data.store.AppPreferencesStore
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
import app.tandemforactual.ui.generated.resources.session_server_switch_not_saved
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Signs in to saved [server], keeping the current one saved. Runs one at a time and finishes even if the caller goes. */
internal suspend fun TandemMobileSession.switchToSavedServer(server: SavedServer): Boolean =
    sessionScope.async { serverSwitchMutex.withLock { switchUnderLock(server) } }.await()

internal fun TandemMobileSession.clearServerSwitchError() {
    serverSwitchError = null
}

private suspend fun TandemMobileSession.switchUnderLock(server: SavedServer): Boolean {
    serverSwitchError = null
    rereadSavedServersIfNeeded()
    val target = savedServers.firstOrNull { sameServer(it.serverUrl, server.serverUrl) }
    return when {
        isAuthenticated && sameServer(apiClient.currentServerUrl, server.serverUrl) -> {
            true
        }

        target == null -> {
            serverSwitchError = uiText(Res.string.session_server_switch_not_saved)
            false
        }

        else -> {
            switchWhenIdle(target)
        }
    }
}

/** Lets a refresh or edit in progress finish, for a while, then swaps with no sync able to start part way. */
private suspend fun TandemMobileSession.switchWhenIdle(target: SavedServer): Boolean {
    isSwitchingServer = true
    return try {
        val idle = withTimeoutOrNull(serverSwitchWaitMillis) { while (isBusyForSignOut) delay(SERVER_SWITCH_RECHECK_MILLIS) } != null
        if (!idle) serverSwitchError = uiText(Res.string.session_server_switch_blocked_busy)
        idle && withContext(NonCancellable) { withSynchronizationLock { swapServers(target) } }
    } finally {
        isSwitchingServer = false
    }
}

/** Saves both sign-ins, then the new one, then erases and marks the new server active, so a restart loses neither. */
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
        store != null && budgetsToErase(store, target.owner) == null -> uiText(Res.string.session_server_switch_blocked_other_account)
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
        if (previousSession != null) {
            persistCurrentSession()
            refreshLocalServerRoute()
        }
        return uiText(Res.string.session_server_switch_failed)
    }
    preferencesStore?.let { store -> eraseBudgets(store, budgetsToErase(store, target.owner).orEmpty()) }
    preferencesStore?.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, target.owner)
    useSavedServer(target, device)
    saveSavedServers(savedServers.filterNot { sameServer(it.serverUrl, target.serverUrl) })
    onServerSwitched(SwitchedServer(target.serverUrl, apiClient.localServerAddress.orEmpty()))
    return null
}

private fun TandemMobileSession.currentAsSavedServer(session: String): SavedServer? {
    val owner = signedInBudgetCacheOwner() ?: return null
    return SavedServer(apiClient.currentServerUrl.orEmpty(), session, owner, budgets)
}

private suspend fun TandemMobileSession.restoreSavedSession(session: String): AuthenticatedDevice? =
    try {
        apiClient.restoreStoredSession(session)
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
    heldBudgets = emptyList()
    budgetCatalogLoaded = true
    budgetCatalogVersion += 1
    isUsingLocalServer = false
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
