package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.AuthenticatedDevice
import app.tandemforactual.api.client.exportStoredSession
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.ui.core.BUDGET_CACHE_OWNER_KEY
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_server_switch_blocked_busy
import app.tandemforactual.ui.generated.resources.session_server_switch_blocked_locked_vault
import app.tandemforactual.ui.generated.resources.session_server_switch_blocked_pending
import app.tandemforactual.ui.generated.resources.session_server_switch_blocked_unverified
import app.tandemforactual.ui.generated.resources.session_server_switch_failed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Makes [server] the signed-in server, keeping the one it replaces saved. Each server's budgets stay on the device, so
 * switching first waits for any change the current server doesn't have yet: nothing queued here is ever sent to the
 * other server.
 */
internal suspend fun TandemMobileSession.switchToSavedServer(server: SavedServer): Boolean {
    serverSwitchError = serverSwitchBlocker()
    val previousSession = apiClient.exportStoredSession()
    val previous =
        previousSession?.let { session ->
            val url = apiClient.currentServerUrl.orEmpty()
            SavedServer(url, session, authenticatedDevice?.let { budgetCacheOwner(url, it.principalId) }.orEmpty(), budgets)
        }
    val device = if (serverSwitchError == null) restoreSavedServer(server, previousSession) else null
    if (device != null) useSavedServer(server, device, previous)
    return device != null
}

internal fun TandemMobileSession.clearServerSwitchError() {
    serverSwitchError = null
}

private suspend fun TandemMobileSession.restoreSavedServer(
    server: SavedServer,
    previousSession: String?,
): AuthenticatedDevice? =
    try {
        apiClient.restoreStoredSession(server.session).also { preferencesStore?.putValue(BUDGET_CACHE_OWNER_KEY, server.owner) }
    } catch (error: CancellationException) {
        withContext(NonCancellable) { restorePreviousSessionAfterSignIn(previousSession) }
        throw error
    } catch (_: Exception) {
        restorePreviousSessionAfterSignIn(previousSession)
        serverSwitchError = uiText(Res.string.session_server_switch_failed)
        null
    }

private suspend fun TandemMobileSession.useSavedServer(
    server: SavedServer,
    device: AuthenticatedDevice,
    previous: SavedServer?,
) {
    authenticatedDevice = device
    connectedServerHeaders = apiClient.customHeaders
    serverCapabilities = null
    capabilitiesCheckedAtEpochMs = 0L
    budgets = server.budgets
    budgetCatalogLoaded = true
    budgetCatalogVersion += 1
    clearSignInFailures()
    saveSavedServers(savedServers.filterNot { sameServer(it.serverUrl, server.serverUrl) } + listOfNotNull(previous))
    persistCurrentSession()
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

internal suspend fun TandemMobileSession.serverSwitchBlocker() = pendingWorkBlocker(switchMessages)
