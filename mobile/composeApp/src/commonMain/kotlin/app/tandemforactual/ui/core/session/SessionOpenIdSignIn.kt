package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.startActualOpenIdSignIn
import app.tandemforactual.ui.core.INVALID_CREDENTIALS_ERROR_CODE
import app.tandemforactual.ui.core.NETWORK_ERROR_CODE
import app.tandemforactual.ui.core.OPEN_ID_LATE_ANSWER_MILLIS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.serverAddressHost
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_openid_no_owner
import app.tandemforactual.ui.generated.resources.session_openid_not_ready
import app.tandemforactual.ui.generated.resources.session_openid_provider_failed
import app.tandemforactual.ui.generated.resources.session_openid_return_refused
import app.tandemforactual.ui.generated.resources.session_sign_in_not_finished
import app.tandemforactual.ui.generated.resources.session_sign_in_start_failed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource

internal suspend fun TandemMobileSession.startActualOpenIdSignIn(
    serverUrl: String,
    deviceName: String,
): String? {
    signInError = null
    signOutNotice = null
    isSigningIn = true
    cancelActualOpenIdSignIn()
    var page: String? = null
    try {
        val requestProof = openIdLoginProofState.begin(serverUrl, addsServer = addingServer)
        scheduleOpenIdProofExpiry()
        val returnUrl = OpenIdReturns.listen(requestProof.callbackState)
        if (returnUrl == null) {
            signInError = uiText(Res.string.session_openid_not_ready)
        } else {
            page = openIdPage(serverUrl, deviceName, requestProof.codeChallenge, returnUrl)
        }
    } catch (error: CancellationException) {
        throw error
    } catch (error: TandemApiException) {
        isServerReachable = error.indicatesTandemReachable()
        signInError =
            openIdStartFailure(error.errorCode) ?: error.userFacingMessage(
                uiText(Res.string.session_sign_in_start_failed),
                ApiFailureContext.SIGN_IN,
                serverAddressHost(serverUrl),
            )
    } catch (_: Exception) {
        isServerReachable = false
        signInError =
            apiFailureMessage(
                NETWORK_ERROR_CODE,
                null,
                ApiFailureContext.SIGN_IN,
                uiText(Res.string.session_sign_in_start_failed),
                serverAddressHost(serverUrl),
            )
    } finally {
        isSigningIn = false
        if (page == null) cancelActualOpenIdSignIn()
    }
    return page
}

private suspend fun TandemMobileSession.openIdPage(
    serverUrl: String,
    deviceName: String,
    codeChallenge: String,
    returnUrl: String,
): String {
    val client = if (addingServer) addServerClient() else apiClient
    return try {
        client.startActualOpenIdSignIn(serverUrl, deviceName, codeChallenge, returnUrl)
    } finally {
        if (client !== apiClient) client.close()
    }
}

/** Actual asks the first person to sign in with OpenID for the server's password, which only its web page can do. */
private fun openIdStartFailure(errorCode: String): UiText? =
    when (errorCode) {
        INVALID_CREDENTIALS_ERROR_CODE -> uiText(Res.string.session_openid_no_owner)
        "openid_setup_failed", "openid_provider_unreachable" -> uiText(Res.string.session_openid_provider_failed)
        "invalid_return_url" -> uiText(Res.string.session_openid_return_refused)
        else -> null
    }

internal fun TandemMobileSession.cancelActualOpenIdSignIn() {
    openIdLoginProofState.clear()
    OpenIdReturns.stop()
}

/** Ends a browser sign-in that won't come back, saying [why]; an answer that still arrives is refused. */
internal fun TandemMobileSession.stopActualOpenIdSignIn(why: StringResource) {
    cancelActualOpenIdSignIn()
    reportSignInError(uiText(why))
}

/** The sign-in page was closed. An answer still on its way, held up while the system had the app asleep, counts. */
internal fun TandemMobileSession.openIdPageClosed() {
    val state = openIdLoginProofState.waitingState ?: return
    sessionScope.launch {
        val answered = OpenIdReturns.answersWithin(state, OPEN_ID_LATE_ANSWER_MILLIS)
        if (!answered && openIdLoginProofState.waitingState == state) stopActualOpenIdSignIn(Res.string.session_sign_in_not_finished)
    }
}

/** Whether a browser sign-in was waiting when the system closed the app, so that nothing listens for its answer anymore. */
internal fun TandemMobileSession.lostOpenIdSignIn(): Boolean = openIdLoginProofState.waitingState?.let { !OpenIdReturns.knows(it) } ?: false

/**
 * Says the sign-in didn't finish once nobody answered in time, as when the page is closed. A page left with Back tells
 * Tandem nothing, so this is how that ends. Only an answer that comes too late says the sign-in is no longer active.
 */
internal fun TandemMobileSession.scheduleOpenIdProofExpiry() {
    val remainingTtlMillis = openIdLoginProofState.remainingTtlMillis()
    if (remainingTtlMillis > 0) {
        sessionScope.launch {
            delay(remainingTtlMillis)
            endUnansweredOpenIdSignIn()
        }
    }
}

internal fun TandemMobileSession.endUnansweredOpenIdSignIn() {
    if (openIdLoginProofState.expireIfNeeded()) reportSignInError(uiText(Res.string.session_sign_in_not_finished))
}
