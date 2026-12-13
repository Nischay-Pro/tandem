package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.ADDRESS_UNREACHABLE_ERROR_CODE
import app.tandemforactual.ui.core.INVALID_CREDENTIALS_ERROR_CODE
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.platform.DeviceConnectivity
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_api_invalid_api_key
import app.tandemforactual.ui.generated.resources.session_sign_in_access_gate
import app.tandemforactual.ui.generated.resources.session_sign_in_failed
import app.tandemforactual.ui.generated.resources.session_sign_in_not_actual
import app.tandemforactual.ui.generated.resources.session_sign_in_options_failed

/**
 * Why a server's sign-in options couldn't be read. Actual answers these without a sign-in, so a refusal or a page
 * that isn't Actual comes from a login page in front of the server, which needs custom headers.
 */
internal fun signInOptionsFailureMessage(
    errorCode: String,
    httpStatus: Int?,
    host: String?,
    deviceOffline: Boolean = DeviceConnectivity.isOffline,
): UiText =
    when {
        httpStatus == HttpStatus.UNAUTHORIZED || httpStatus == HttpStatus.FORBIDDEN -> {
            uiText(Res.string.session_sign_in_access_gate)
        }

        httpStatus != null && httpStatus in HttpStatus.SUCCESS_OR_REDIRECT && errorCode in NOT_ACTUAL_CODES -> {
            uiText(Res.string.session_sign_in_not_actual)
        }

        else -> {
            apiFailureMessage(
                errorCode,
                httpStatus,
                ApiFailureContext.SIGN_IN,
                uiText(Res.string.session_sign_in_options_failed),
                host,
                deviceOffline,
            )
        }
    }

/** Why signing in failed, naming the API key rather than the Actual password when a key was refused. */
internal fun signInFailureMessage(
    errorCode: String,
    httpStatus: Int?,
    host: String?,
    usingApiKey: Boolean,
    deviceOffline: Boolean = DeviceConnectivity.isOffline,
): UiText =
    if (usingApiKey && errorCode == INVALID_CREDENTIALS_ERROR_CODE) {
        uiText(Res.string.session_api_invalid_api_key)
    } else {
        apiFailureMessage(errorCode, httpStatus, ApiFailureContext.SIGN_IN, uiText(Res.string.session_sign_in_failed), host, deviceOffline)
    }

private val NOT_ACTUAL_CODES = setOf("invalid_response", ADDRESS_UNREACHABLE_ERROR_CODE)
