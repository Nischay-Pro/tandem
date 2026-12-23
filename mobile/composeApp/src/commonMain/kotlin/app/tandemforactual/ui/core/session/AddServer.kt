package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.AuthenticatedDevice
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.exportStoredSession
import app.tandemforactual.api.client.listBudgets
import app.tandemforactual.api.client.signInWithPassword
import app.tandemforactual.api.client.signInWithToken
import app.tandemforactual.data.store.sameActualServer
import app.tandemforactual.data.store.serverIdentity
import app.tandemforactual.ui.core.NETWORK_ERROR_CODE
import app.tandemforactual.ui.core.format.serverAddressHost
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_add_server_already_signed_in
import app.tandemforactual.ui.generated.resources.session_add_server_same_budgets
import app.tandemforactual.ui.generated.resources.session_saved_servers_save_failed
import app.tandemforactual.ui.generated.resources.session_sign_in_expired
import app.tandemforactual.ui.generated.resources.session_sign_in_failed
import app.tandemforactual.ui.generated.resources.session_sign_in_finish_failed
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.StringResource

internal suspend fun TandemMobileSession.addServerWithPassword(
    serverUrl: String,
    password: String,
    deviceName: String,
    headers: Map<String, String>,
): Boolean {
    rememberAddServerHeaders(headers)
    return addServer(serverUrl) { signInWithPassword(serverUrl, password, deviceName) }
}

internal suspend fun TandemMobileSession.addServerWithApiKey(
    serverUrl: String,
    key: String,
    headers: Map<String, String>,
): Boolean {
    rememberAddServerHeaders(headers)
    return addServer(serverUrl, usingApiKey = true) { signInWithToken(serverUrl, key) }
}

/** Finishes a browser sign-in to the server being added, with the headers kept for it even if the app restarted. */
internal suspend fun TandemMobileSession.completeAddServerOpenId(
    serverUrl: String,
    code: String,
    callbackState: String,
): Boolean {
    val headers = addServerHeaders
    val verifier = openIdLoginProofState.takeVerifierForCallback(serverUrl, callbackState)
    openIdLoginProofState.clear()
    if (verifier == null) {
        signInError = uiText(Res.string.session_sign_in_expired)
        return false
    }
    return addServer(serverUrl, failure = Res.string.session_sign_in_finish_failed, headers = headers) { signInWithToken(serverUrl, code) }
}

internal enum class OpenIdReturn { FAILED, SIGNED_IN, ADDED_SERVER }

/** Finishes a browser sign-in. One started by "Add another server" adds that server, even after the app restarted. */
internal suspend fun TandemMobileSession.completeOpenIdReturn(
    serverUrl: String,
    code: String,
    callbackState: String,
): OpenIdReturn {
    val added = openIdLoginProofState.addedServerFor(callbackState)
    return when {
        added != null -> if (completeAddServerOpenId(added, code, callbackState)) OpenIdReturn.ADDED_SERVER else OpenIdReturn.FAILED
        completeActualOpenIdSignIn(serverUrl, code, callbackState) -> OpenIdReturn.SIGNED_IN
        else -> OpenIdReturn.FAILED
    }
}

/** A client of its own for the server being added, so the signed-in server never sees its headers. */
internal fun TandemMobileSession.addServerClient(): TandemApiClient = newServerClient().also { it.customHeaders = addServerHeaders }

/**
 * Signs in to another server with a client of its own, so the signed-in server, its open budget and its local data stay
 * as they are. The new server is saved with its budgets and is switched to only when one of them is opened.
 */
private suspend fun TandemMobileSession.addServer(
    serverUrl: String,
    usingApiKey: Boolean = false,
    failure: StringResource = Res.string.session_sign_in_failed,
    headers: Map<String, String> = addServerHeaders,
    attempt: suspend TandemApiClient.() -> AuthenticatedDevice,
): Boolean {
    signInError = null
    val host = serverAddressHost(serverUrl)
    return try {
        isSigningIn = true
        rereadSavedServersIfNeeded()
        val server =
            newServerClient().also { it.customHeaders = headers }.use { client ->
                val device = client.attempt()
                val url = client.currentServerUrl ?: serverUrl
                SavedServer(url, client.exportStoredSession().orEmpty(), serverIdentity(url, device.principalId), client.listBudgets())
            }
        val refusal = addServerRefusal(server) ?: saveAddedServer(server)
        refusal?.let { signInError = uiText(it) }
        refusal == null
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

/**
 * Why [server] can't be added: it's the signed-in server, or it lists a budget this device already has from another
 * server. That is the same server at another address, or a copy of one, and the two copies would share one local cache.
 */
private suspend fun TandemMobileSession.addServerRefusal(server: SavedServer): StringResource? {
    if (isAuthenticated && (sameServer(server.serverUrl, apiClient.currentServerUrl) || server.owner == signedInBudgetCacheOwner())) {
        return Res.string.session_add_server_already_signed_in
    }
    val others = savedServers.filterNot { sameServer(it.serverUrl, server.serverUrl) || it.owner == server.owner }
    val servers = budgetServerMap()
    val known =
        budgets.map { it.budgetId } +
            others.flatMap { other -> other.budgets.map { it.budgetId } } +
            servers.filterValues { !sameActualServer(it, server.owner) }.keys +
            (localBudgetIdsOnDevice() - servers.keys)
    return Res.string.session_add_server_same_budgets.takeIf { server.budgets.any { it.budgetId in known } }
}

private suspend fun TandemMobileSession.saveAddedServer(server: SavedServer): StringResource? {
    val servers = savedServers.filterNot { sameServer(it.serverUrl, server.serverUrl) || it.owner == server.owner } + server
    if (!saveSavedServers(servers)) return Res.string.session_saved_servers_save_failed
    finishAddingServer()
    return null
}
