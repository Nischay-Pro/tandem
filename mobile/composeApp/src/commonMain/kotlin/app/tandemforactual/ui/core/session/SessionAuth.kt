package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.AuthenticatedDevice
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.exportStoredSession
import app.tandemforactual.api.client.listBudgets
import app.tandemforactual.api.client.readActualLoginMethods
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.api.client.signInWithPassword
import app.tandemforactual.api.client.signInWithToken
import app.tandemforactual.ui.core.NETWORK_ERROR_CODE
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.serverAddressHost
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.retryQueuedBudgetReorders
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sign_in_expired
import app.tandemforactual.ui.generated.resources.session_sign_in_failed
import app.tandemforactual.ui.generated.resources.session_sign_in_finish_failed
import app.tandemforactual.ui.generated.resources.session_sign_in_options_failed
import kotlinx.coroutines.CancellationException

/**
 * Reads the server's sign-in options with the headers typed on the server address step. With none typed, the signed-in
 * server keeps its own headers and any other server gets none. While another server is being added, a client of its own
 * reads them, so the signed-in server's headers never change.
 */
internal suspend fun TandemMobileSession.loadActualLoginMethods(
    serverUrl: String,
    typedHeaders: Map<String, String> = emptyMap(),
) {
    if (addingServer) {
        rememberAddServerHeaders(typedHeaders)
    } else {
        apiClient.customHeaders = typedHeaders.ifEmpty { connectedServerHeadersFor(serverUrl) }
    }
    actualLoginMethods = null
    isLoadingLoginMethods = true
    signInError = null
    try {
        actualLoginMethods =
            if (addingServer) {
                addServerClient().use { it.readActualLoginMethods(serverUrl) }
            } else {
                apiClient.readActualLoginMethods(serverUrl)
            }
        isServerReachable = true
    } catch (error: CancellationException) {
        throw error
    } catch (error: TandemApiException) {
        isServerReachable = error.indicatesTandemReachable()
        signInError = signInOptionsFailureMessage(error.errorCode, error.httpStatus, serverAddressHost(serverUrl))
    } catch (_: Exception) {
        isServerReachable = false
        signInError =
            apiFailureMessage(
                NETWORK_ERROR_CODE,
                null,
                ApiFailureContext.SIGN_IN,
                uiText(Res.string.session_sign_in_options_failed),
                serverAddressHost(serverUrl),
            )
    } finally {
        isLoadingLoginMethods = false
    }
}

private fun TandemMobileSession.connectedServerHeadersFor(serverUrl: String): Map<String, String> {
    val connected = apiClient.currentServerUrl?.takeIf { isAuthenticated } ?: return emptyMap()
    return if (serverAddressHost(connected) == serverAddressHost(serverUrl)) connectedServerHeaders else emptyMap()
}

/** Puts the signed-in server's own headers back after another server's sign-in options were checked. */
internal fun TandemMobileSession.restoreConnectedServerHeaders() {
    if (isAuthenticated) apiClient.customHeaders = connectedServerHeaders
}

internal fun TandemMobileSession.clearActualLoginMethodState() {
    actualLoginMethods = null
    signInError = null
    isLoadingLoginMethods = false
    credentialStorageError = null
}

internal suspend fun TandemMobileSession.signInWithPassword(
    serverUrl: String,
    password: String,
    deviceName: String,
): Boolean = signIn(serverUrl) { apiClient.signInWithPassword(serverUrl, password, deviceName) }

/** Signs in with an API key made in Actual's security settings; it opens only the budgets the key was made for. */
internal suspend fun TandemMobileSession.signInWithApiKey(
    serverUrl: String,
    key: String,
): Boolean = signIn(serverUrl, usingApiKey = true) { apiClient.signInWithToken(serverUrl, key) }

/** Goes on with [TandemMobileSession.signInQuestion]'s sign-in, once the server still takes it, erasing what was asked about. */
internal suspend fun TandemMobileSession.continueSignIn(): Boolean {
    val question = signInQuestion ?: return false
    signInQuestion = null
    return signIn(question.atRisk.serverUrl, approved = question.atRisk.budgetIds) {
        apiClient.restoreStoredSession(question.session).also { apiClient.listBudgets() }
    }
}

private suspend fun TandemMobileSession.signIn(
    serverUrl: String,
    usingApiKey: Boolean = false,
    approved: Set<String> = emptySet(),
    attempt: suspend () -> AuthenticatedDevice,
): Boolean {
    signInError = null
    signOutNotice = null
    deviceRevocationError = null
    isSigningIn = true
    cachedBudgets = emptyList()
    openIdLoginProofState.clear()
    val previousSession = apiClient.exportStoredSession()
    return try {
        val signedInDevice = attempt()
        acceptAuthenticatedIdentity(signedInDevice, previousSession, approved).also { accepted -> if (accepted) finishSignIn() }
    } catch (error: CancellationException) {
        throw error
    } catch (error: TandemApiException) {
        isServerReachable = error.indicatesTandemReachable()
        signInError = signInFailureMessage(error.errorCode, error.httpStatus, serverAddressHost(serverUrl), usingApiKey)
        restorePreviousSessionAfterSignIn(previousSession)
        false
    } catch (_: Exception) {
        isServerReachable = false
        signInError =
            apiFailureMessage(
                NETWORK_ERROR_CODE,
                null,
                ApiFailureContext.SIGN_IN,
                uiText(Res.string.session_sign_in_failed),
                serverAddressHost(serverUrl),
            )
        restorePreviousSessionAfterSignIn(previousSession)
        false
    } finally {
        isSigningIn = false
        if (apiClient.isAuthenticated) loadCachedBudgets()
    }
}

private suspend fun TandemMobileSession.finishSignIn() {
    isServerReachable = true
    persistCurrentSession()
    loadBudgets()
    budgetQueue.retryQueuedBudgetReorders()
}

internal fun TandemMobileSession.reportSignInError(message: UiText) {
    signInError = message
}

internal suspend fun TandemMobileSession.completeActualOpenIdSignIn(
    serverUrl: String,
    code: String,
    callbackState: String,
): Boolean {
    signInError = null
    deviceRevocationError = null
    isSigningIn = true
    val previousSession = apiClient.exportStoredSession()
    val codeVerifier = openIdLoginProofState.takeVerifierForCallback(serverUrl, callbackState)
    if (codeVerifier == null) {
        signInError = uiText(Res.string.session_sign_in_expired)
        isSigningIn = false
        return false
    }
    cachedBudgets = emptyList()
    return try {
        val signedInDevice = apiClient.signInWithToken(serverUrl, code)
        openIdLoginProofState.clear()
        acceptAuthenticatedIdentity(signedInDevice, previousSession).also { accepted -> if (accepted) finishSignIn() }
    } catch (error: CancellationException) {
        openIdLoginProofState.clear()
        throw error
    } catch (error: TandemApiException) {
        isServerReachable = error.indicatesTandemReachable()
        signInError =
            error.userFacingMessage(
                uiText(Res.string.session_sign_in_finish_failed),
                ApiFailureContext.SIGN_IN,
                serverAddressHost(serverUrl),
            )
        restorePreviousSessionAfterSignIn(previousSession)
        false
    } catch (_: Exception) {
        isServerReachable = false
        signInError =
            apiFailureMessage(
                NETWORK_ERROR_CODE,
                null,
                ApiFailureContext.SIGN_IN,
                uiText(Res.string.session_sign_in_finish_failed),
                serverAddressHost(serverUrl),
            )
        restorePreviousSessionAfterSignIn(previousSession)
        false
    } finally {
        isSigningIn = false
        openIdLoginProofState.clear()
        if (apiClient.isAuthenticated) loadCachedBudgets()
    }
}
