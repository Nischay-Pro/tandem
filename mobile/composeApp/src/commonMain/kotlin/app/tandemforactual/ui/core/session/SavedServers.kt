package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.AuthenticatedDevice
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.exportStoredSession
import app.tandemforactual.api.client.listBudgets
import app.tandemforactual.api.client.signInWithPassword
import app.tandemforactual.api.client.signInWithToken
import app.tandemforactual.ui.core.NETWORK_ERROR_CODE
import app.tandemforactual.ui.core.format.serverAddressHost
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_add_server_already_signed_in
import app.tandemforactual.ui.generated.resources.session_saved_servers_save_failed
import app.tandemforactual.ui.generated.resources.session_sign_in_expired
import app.tandemforactual.ui.generated.resources.session_sign_in_failed
import app.tandemforactual.ui.generated.resources.session_sign_in_finish_failed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource

internal suspend fun TandemMobileSession.loadSavedServers() {
    val store = savedServerStore ?: return
    savedServers =
        try {
            decodeSavedServers(withContext(Dispatchers.Default) { store.read() })
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            emptyList()
        }
}

internal suspend fun TandemMobileSession.saveSavedServers(servers: List<SavedServer>): Boolean {
    val store = savedServerStore
    try {
        if (store != null) {
            withContext(Dispatchers.Default) { if (servers.isEmpty()) store.clear() else store.write(encodeSavedServers(servers)) }
        }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        return false
    }
    savedServers = servers
    return true
}

/** Forgets every saved server, as signing out of the device does. */
internal suspend fun TandemMobileSession.forgetSavedServers() {
    saveSavedServers(emptyList())
}

/** The signed-in server no longer needs a saved entry once it is the one in use. */
internal suspend fun TandemMobileSession.dropSavedServer(serverUrl: String?) {
    val remaining = savedServers.filterNot { sameServer(it.serverUrl, serverUrl) }
    if (remaining.size != savedServers.size) saveSavedServers(remaining)
}

internal suspend fun TandemMobileSession.addServerWithPassword(
    serverUrl: String,
    password: String,
    deviceName: String,
    headers: Map<String, String>,
): Boolean = addServer(serverUrl, headers) { signInWithPassword(serverUrl, password, deviceName) }

internal suspend fun TandemMobileSession.addServerWithApiKey(
    serverUrl: String,
    key: String,
    headers: Map<String, String>,
): Boolean = addServer(serverUrl, headers, usingApiKey = true) { signInWithToken(serverUrl, key) }

internal suspend fun TandemMobileSession.completeAddServerOpenId(
    serverUrl: String,
    code: String,
    callbackState: String,
    headers: Map<String, String>,
): Boolean {
    val verifier = openIdLoginProofState.takeVerifierForCallback(serverUrl, callbackState)
    openIdLoginProofState.clear()
    if (verifier == null) {
        signInError = uiText(Res.string.session_sign_in_expired)
        return false
    }
    return addServer(serverUrl, headers, failure = Res.string.session_sign_in_finish_failed) { signInWithToken(serverUrl, code) }
}

/**
 * Signs in to another server with a client of its own, so the signed-in server, its open budget and its local data stay
 * as they are. The new server is saved with its budgets and is switched to only when one of them is opened.
 */
private suspend fun TandemMobileSession.addServer(
    serverUrl: String,
    headers: Map<String, String>,
    usingApiKey: Boolean = false,
    failure: StringResource = Res.string.session_sign_in_failed,
    attempt: suspend TandemApiClient.() -> AuthenticatedDevice,
): Boolean {
    signInError = null
    isSigningIn = true
    val host = serverAddressHost(serverUrl)
    return try {
        val server =
            newServerClient().use { client ->
                client.customHeaders = headers
                val device = client.attempt()
                val url = client.currentServerUrl ?: serverUrl
                SavedServer(url, client.exportStoredSession().orEmpty(), budgetCacheOwner(url, device.principalId), client.listBudgets())
            }
        when {
            isAuthenticated && sameServer(server.serverUrl, apiClient.currentServerUrl) -> {
                signInError = uiText(Res.string.session_add_server_already_signed_in)
                false
            }

            !saveSavedServers(savedServers.filterNot { sameServer(it.serverUrl, server.serverUrl) } + server) -> {
                signInError = uiText(Res.string.session_saved_servers_save_failed)
                false
            }

            else -> {
                true
            }
        }
    } catch (error: CancellationException) {
        throw error
    } catch (error: TandemApiException) {
        signInError =
            if (failure == Res.string.session_sign_in_failed) {
                signInFailureMessage(error.errorCode, error.httpStatus, host, usingApiKey)
            } else {
                error.userFacingMessage(uiText(failure), ApiFailureContext.SIGN_IN, host)
            }
        false
    } catch (_: Exception) {
        signInError = apiFailureMessage(NETWORK_ERROR_CODE, null, ApiFailureContext.SIGN_IN, uiText(failure), host)
        false
    } finally {
        isSigningIn = false
    }
}
