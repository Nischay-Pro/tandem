package app.tandemforactual.ui.core.session

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal suspend fun TandemMobileSession.loadSavedServers() {
    val store = savedServerStore ?: return
    val state =
        try {
            decodeSavedServers(withContext(Dispatchers.Default) { store.read() })
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            SavedServerState()
        }
    useSavedServerState(state)
}

private fun TandemMobileSession.useSavedServerState(state: SavedServerState) {
    savedServers = state.servers
    addingServer = state.addingServerHeaders != null
    addServerHeaders = state.addingServerHeaders.orEmpty()
}

/** Writes [state] to the saved-servers store, and uses it once it's saved. False when it couldn't be saved. */
private suspend fun TandemMobileSession.writeSavedServerState(state: SavedServerState): Boolean {
    val store = savedServerStore
    try {
        if (store != null) {
            withContext(Dispatchers.Default) { if (state == SavedServerState()) store.clear() else store.write(encodeSavedServers(state)) }
        }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        return false
    }
    useSavedServerState(state)
    return true
}

internal suspend fun TandemMobileSession.saveSavedServers(servers: List<SavedServer>): Boolean =
    writeSavedServerState(SavedServerState(servers, addServerHeaders.takeIf { addingServer }))

/** Forgets every saved server, as signing out of the device does. False when their sign-ins are still stored. */
internal suspend fun TandemMobileSession.forgetSavedServers(): Boolean = writeSavedServerState(SavedServerState())

/** The signed-in server no longer needs a saved entry once it is the one in use. */
internal suspend fun TandemMobileSession.dropSavedServer(serverUrl: String?) {
    val remaining = savedServers.filterNot { sameServer(it.serverUrl, serverUrl) }
    if (remaining.size != savedServers.size) saveSavedServers(remaining)
}

/** Starts "Add another server". Its sign-in uses a client of its own, so the signed-in server keeps its headers. */
internal suspend fun TandemMobileSession.beginAddingServer() {
    if (!writeSavedServerState(SavedServerState(savedServers, emptyMap()))) {
        addingServer = true
        addServerHeaders = emptyMap()
    }
}

/** Keeps the headers typed for the server being added, so a browser sign-in that restarts the app still sends them. */
internal suspend fun TandemMobileSession.rememberAddServerHeaders(headers: Map<String, String>) {
    if (!addingServer || headers == addServerHeaders) return
    if (!writeSavedServerState(SavedServerState(savedServers, headers))) addServerHeaders = headers
}

/** Ends "Add another server", whether it signed in or was left. */
internal suspend fun TandemMobileSession.finishAddingServer() {
    if (!addingServer) return
    if (!writeSavedServerState(SavedServerState(savedServers))) {
        addingServer = false
        addServerHeaders = emptyMap()
    }
}
