package app.tandemforactual.ui.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sign_out_revocation_unconfirmed
import app.tandemforactual.ui.generated.resources.session_sign_out_still_linked

internal fun signOutRevocationNotice(httpStatus: Int?): UiText =
    if (httpStatus == null) {
        uiText(Res.string.session_sign_out_still_linked)
    } else {
        uiText(Res.string.session_sign_out_revocation_unconfirmed)
    }

internal fun TandemApiException.userFacingMessage(
    fallback: UiText,
    context: ApiFailureContext = ApiFailureContext.GENERAL,
    host: String? = null,
): UiText = apiFailureMessage(errorCode, httpStatus, context, fallback, host)

internal fun budgetApiErrorMessage(
    errorCode: String,
    httpStatus: Int?,
    fallback: UiText,
): UiText = apiFailureMessage(errorCode, httpStatus, ApiFailureContext.GENERAL, fallback)
