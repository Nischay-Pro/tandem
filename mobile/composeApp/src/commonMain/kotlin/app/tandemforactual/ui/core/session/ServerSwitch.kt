package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.AuthenticatedDevice
import app.tandemforactual.api.client.exportStoredSession
import app.tandemforactual.api.client.listBudgets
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

/**
 * Signs in to saved [server], keeping the current one saved. Runs one at a time and finishes even if the caller goes.
 * False with [TandemMobileSession.switchQuestion] set when it would delete plans of budgets not yet [approved].
 */
internal suspend fun TandemMobileSession.switchToSavedServer(
    server: SavedServer,
    approved: Set<String> = emptySet(),
): Boolean = sessionScope.async { serverSwitchMutex.withLock { switchUnderLock(server, approved) } }.await()

internal fun TandemMobileSession.clearServerSwitchError() {
    serverSwitchError = null
    serverSwitchHeldUpBy = null
    switchQuestion = null
}

private suspend fun TandemMobileSession.switchUnderLock(
    server: SavedServer,
    approved: Set<String>,
): Boolean {
    clearServerSwitchError()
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
            switchWhenIdle(target, approved)
        }
    }
}

/** Lets a refresh or edit in progress finish, for a while, then swaps with no sync able to start part way. */
private suspend fun TandemMobileSession.switchWhenIdle(
    target: SavedServer,
    approved: Set<String>,
): Boolean {
    isSwitchingServer = true
    return try {
        val idle = withTimeoutOrNull(serverSwitchWaitMillis) { while (isBusyForSignOut) delay(SERVER_SWITCH_RECHECK_MILLIS) } != null
        if (!idle) serverSwitchError = uiText(Res.string.session_server_switch_blocked_busy)
        idle && withContext(NonCancellable) { withSynchronizationLock { swapServers(target, approved) } }
    } finally {
        isSwitchingServer = false
    }
}

/** Saves both sign-ins, then the new one, then erases and marks the new server active, so a restart loses neither. */
private suspend fun TandemMobileSession.swapServers(
    target: SavedServer,
    approved: Set<String>,
): Boolean {
    val original = savedServers
    val previousSession = apiClient.exportStoredSession()?.takeIf { isAuthenticated }
    val others = budgetsFromOtherServers()
    val pendingWork = pendingWorkBlocker(switchMessages, others)
    if (pendingWork != null) serverSwitchHeldUpBy = budgetWithUnsentWork(others)
    var refusal = pendingWork ?: keepBothServers(target, previousSession)
    if (refusal == null) switchQuestion = questionBeforeSwitch(target, approved)
    if (refusal == null && switchQuestion == null) refusal = signInTo(target, previousSession, checkFirst = approved.isNotEmpty())
    val switched = refusal == null && switchQuestion == null
    if (!switched) {
        serverSwitchError = refusal
        if (savedServers != original) saveSavedServers(original)
    }
    return switched
}

private suspend fun TandemMobileSession.questionBeforeSwitch(
    target: SavedServer,
    approved: Set<String>,
): SwitchQuestion? {
    val store = preferencesStore ?: return null
    val erase = budgetsToErase(store, target.owner).orEmpty()
    return plansAtRisk(store, erase, target.owner, target.serverUrl, approved)?.let { SwitchQuestion(it, target) }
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

/** [checkFirst] asks the server whether it still takes the sign-in, before plans kept only here are erased for it. */
private suspend fun TandemMobileSession.signInTo(
    target: SavedServer,
    previousSession: String?,
    checkFirst: Boolean,
): UiText? {
    val device = restoreSavedSession(target.session, checkFirst)
    if (device == null || !persistCurrentSession()) {
        restorePreviousSessionAfterSignIn(previousSession)
        if (previousSession != null) {
            persistCurrentSession()
            refreshLocalServerRoute()
        }
        return uiText(Res.string.session_server_switch_failed)
    }
    preferencesStore?.let { store -> eraseBudgets(store, budgetsToErase(store, target.owner).orEmpty()) }
    ownerMutex.withLock {
        authenticatedDevice = device
        preferencesStore?.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, target.owner)
    }
    useSavedServer(target)
    saveSavedServers(savedServers.filterNot { sameServer(it.serverUrl, target.serverUrl) })
    onServerSwitched(SwitchedServer(target.serverUrl, apiClient.localServerAddress.orEmpty()))
    return null
}

private fun TandemMobileSession.currentAsSavedServer(session: String): SavedServer? {
    val owner = signedInBudgetCacheOwner() ?: return null
    return SavedServer(apiClient.currentServerUrl.orEmpty(), session, owner, budgets)
}

private suspend fun TandemMobileSession.restoreSavedSession(
    session: String,
    checkFirst: Boolean,
): AuthenticatedDevice? =
    try {
        apiClient.restoreStoredSession(session).also { if (checkFirst) apiClient.listBudgets() }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }

private suspend fun TandemMobileSession.useSavedServer(server: SavedServer) {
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
