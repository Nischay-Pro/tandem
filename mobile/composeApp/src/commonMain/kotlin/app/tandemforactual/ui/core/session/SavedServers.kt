package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sign_out_saved_servers_failed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads the saved servers. False when the store can't be read: they're then unknown, and nothing is erased or saved over them. */
internal suspend fun TandemMobileSession.loadSavedServers(): Boolean {
    val store = savedServerStore ?: return true
    val state =
        try {
            decodeSavedServers(withContext(Dispatchers.Default) { store.readUnlessLost() })
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
    savedServersReadable = state != null
    state?.let {
        useSavedServerState(it)
        addingServer = it.addingServerHeaders != null
    }
    return state != null
}

private fun TandemMobileSession.useSavedServerState(state: SavedServerState) {
    savedServers = state.servers
    addServerHeadersKept = state.addingServerHeaders != null
    addServerHeaders = state.addingServerHeaders.orEmpty()
}

/**
 * Writes [state] to the saved-servers store, and uses it once it's saved. False when it couldn't be saved, or when the
 * store couldn't be read: only [forgetting] every saved server may then replace it.
 */
private suspend fun TandemMobileSession.writeSavedServerState(
    state: SavedServerState,
    forgetting: Boolean = false,
): Boolean {
    val store = savedServerStore
    if (!savedServersReadable && !forgetting) return false
    try {
        if (store != null) {
            withContext(Dispatchers.Default) { if (state == SavedServerState()) store.clear() else store.write(encodeSavedServers(state)) }
        }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        return false
    }
    savedServersReadable = true
    useSavedServerState(state)
    return true
}

/** Tries reading the saved servers again after a failed read, before anything changes them. */
internal suspend fun TandemMobileSession.rereadSavedServersIfNeeded() {
    if (!savedServersReadable) loadSavedServers()
}

internal suspend fun TandemMobileSession.saveSavedServers(servers: List<SavedServer>): Boolean =
    writeSavedServerState(SavedServerState(servers, addServerHeaders.takeIf { addingServer || openIdLoginProofState.addsServer }))

/** Forgets every saved server, as signing out of the device does. False when their sign-ins are still stored. */
internal suspend fun TandemMobileSession.forgetSavedServers(): Boolean = writeSavedServerState(SavedServerState(), forgetting = true)

/** Forgets the other servers before signing out erases anything, and says so when it can't. */
internal suspend fun TandemMobileSession.forgetOtherServers(): Boolean =
    forgetSavedServers().also { forgotten ->
        if (!forgotten) signOutError = uiText(Res.string.session_sign_out_saved_servers_failed)
    }

/** The signed-in server no longer needs a saved entry once it is the one in use. */
internal suspend fun TandemMobileSession.dropSavedServer(serverUrl: String?) {
    val remaining = savedServers.filterNot { sameServer(it.serverUrl, serverUrl) }
    if (remaining.size != savedServers.size) saveSavedServers(remaining)
}

/** Starts "Add another server". Its sign-in uses a client of its own, so the signed-in server keeps its headers. */
internal suspend fun TandemMobileSession.beginAddingServer() {
    writeSavedServerState(SavedServerState(savedServers, emptyMap()))
    addingServer = true
    addServerHeaders = emptyMap()
}

/** Keeps the headers typed for the server being added, so a browser sign-in that restarts the app still sends them. */
internal suspend fun TandemMobileSession.rememberAddServerHeaders(headers: Map<String, String>) {
    if (!addingServer || headers == addServerHeaders) return
    if (!writeSavedServerState(SavedServerState(savedServers, headers))) addServerHeaders = headers
}

/**
 * Ends "Add another server" once it signed in or was left. While its browser sign-in is still waiting, only the add
 * mode ends: the headers stay saved for that sign-in, and go once it finishes, fails or expires.
 */
internal suspend fun TandemMobileSession.finishAddingServer() {
    addingServer = false
    if (!addServerHeadersKept || openIdLoginProofState.addsServer) return
    if (!writeSavedServerState(SavedServerState(savedServers))) {
        addServerHeadersKept = false
        addServerHeaders = emptyMap()
    }
}
