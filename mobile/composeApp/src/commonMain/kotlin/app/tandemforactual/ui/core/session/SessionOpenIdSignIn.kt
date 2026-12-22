package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.startActualOpenIdSignIn
import app.tandemforactual.ui.core.INVALID_CREDENTIALS_ERROR_CODE
import app.tandemforactual.ui.core.NETWORK_ERROR_CODE
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.serverAddressHost
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_openid_no_owner
import app.tandemforactual.ui.generated.resources.session_openid_provider_failed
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
    openIdLoginProofState.clear()
    var redirectReady = false
    try {
        val requestProof = openIdLoginProofState.begin(serverUrl, addsServer = addingServer)
        scheduleOpenIdProofExpiry()
        val client = if (addingServer) addServerClient() else apiClient
        val redirect =
            try {
                client.startActualOpenIdSignIn(serverUrl, deviceName, requestProof.codeChallenge, requestProof.callbackState)
            } finally {
                if (client !== apiClient) client.close()
            }
        redirectReady = true
        return redirect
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
        if (!redirectReady) openIdLoginProofState.clear()
    }
    return null
}

/** Actual asks the first person to sign in with OpenID for the server's password, which only its web page can do. */
private fun openIdStartFailure(errorCode: String): UiText? =
    when (errorCode) {
        INVALID_CREDENTIALS_ERROR_CODE -> uiText(Res.string.session_openid_no_owner)
        "openid_setup_failed" -> uiText(Res.string.session_openid_provider_failed)
        else -> null
    }

internal fun TandemMobileSession.cancelActualOpenIdSignIn() {
    openIdLoginProofState.clear()
}

/** Ends a browser sign-in that won't come back, saying [why]; an answer that still arrives is refused. */
internal fun TandemMobileSession.stopActualOpenIdSignIn(why: StringResource) {
    cancelActualOpenIdSignIn()
    reportSignInError(uiText(why))
}

internal fun TandemMobileSession.scheduleOpenIdProofExpiry() {
    val remainingTtlMillis = openIdLoginProofState.remainingTtlMillis()
    if (remainingTtlMillis > 0) {
        sessionScope.launch {
            delay(remainingTtlMillis)
            openIdLoginProofState.expireIfNeeded()
        }
    }
}
