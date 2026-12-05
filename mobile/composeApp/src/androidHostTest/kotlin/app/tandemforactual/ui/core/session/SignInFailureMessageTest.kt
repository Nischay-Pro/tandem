package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_api_invalid_api_key
import app.tandemforactual.ui.generated.resources.session_api_invalid_credentials
import app.tandemforactual.ui.generated.resources.session_api_rate_limited
import app.tandemforactual.ui.generated.resources.session_api_server_timeout
import app.tandemforactual.ui.generated.resources.session_sign_in_access_gate
import app.tandemforactual.ui.generated.resources.session_sign_in_not_actual
import app.tandemforactual.ui.generated.resources.session_sign_in_options_failed
import kotlin.test.Test
import kotlin.test.assertEquals

class SignInFailureMessageTest {
    private fun options(
        code: String,
        status: Int?,
    ) = signInOptionsFailureMessage(code, status, "budget.example.com", deviceOffline = false)

    @Test
    fun aRefusedSignInOptionsCheckPointsAtTheLoginPageInFrontOfActual() {
        assertEquals(uiText(Res.string.session_sign_in_access_gate), options("sign_in_expired", 401))
        assertEquals(uiText(Res.string.session_sign_in_access_gate), signInOptionsFailureMessage("sign_in_expired", 403, null))
    }

    @Test
    fun aPageThatIsNotActualSuggestsCustomHeadersOrTheAddress() {
        assertEquals(uiText(Res.string.session_sign_in_not_actual), options("invalid_response", 200))
        assertEquals(uiText(Res.string.session_sign_in_not_actual), options("address_unreachable", 302))
    }

    @Test
    fun otherFailuresKeepTheirOwnMessages() {
        assertEquals(uiText(Res.string.session_api_server_timeout), options("server_timeout", null))
        assertEquals(uiText(Res.string.session_api_rate_limited), options("rate_limited", 200))
        assertEquals(uiText(Res.string.session_sign_in_options_failed), options("unexpected_error", 600))
    }

    @Test
    fun aRefusedApiKeyIsNamedAsTheKeyNotThePassword() {
        assertEquals(
            uiText(Res.string.session_api_invalid_api_key),
            signInFailureMessage("invalid_credentials", 401, null, usingApiKey = true),
        )
        assertEquals(
            uiText(Res.string.session_api_invalid_credentials),
            signInFailureMessage("invalid_credentials", 400, null, usingApiKey = false, deviceOffline = false),
        )
        assertEquals(
            uiText(Res.string.session_api_server_timeout),
            signInFailureMessage("server_timeout", null, null, usingApiKey = true, deviceOffline = false),
        )
    }
}
