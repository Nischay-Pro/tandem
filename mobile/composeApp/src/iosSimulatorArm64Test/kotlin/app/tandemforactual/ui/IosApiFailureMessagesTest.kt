package app.tandemforactual.ui

import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.data.store.BudgetSyncRemoteException
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.ApiFailureContext
import app.tandemforactual.ui.core.session.apiFailureMessage
import app.tandemforactual.ui.core.session.indicatesTandemReachable
import app.tandemforactual.ui.core.session.userFacingMessage
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_api_actual_unavailable
import app.tandemforactual.ui.generated.resources.session_api_address_unreachable
import app.tandemforactual.ui.generated.resources.session_api_invalid_budget_password
import app.tandemforactual.ui.generated.resources.session_api_invalid_credentials
import app.tandemforactual.ui.generated.resources.session_api_not_found
import app.tandemforactual.ui.generated.resources.session_api_not_found_sync
import app.tandemforactual.ui.generated.resources.session_api_operation_not_found
import app.tandemforactual.ui.generated.resources.session_api_schedule_changed
import app.tandemforactual.ui.generated.resources.session_api_status_bad_request
import app.tandemforactual.ui.generated.resources.session_api_status_forbidden
import app.tandemforactual.ui.generated.resources.session_api_status_server_error
import app.tandemforactual.ui.generated.resources.session_api_status_throttled
import app.tandemforactual.ui.generated.resources.session_api_status_unauthorized
import app.tandemforactual.ui.generated.resources.session_api_tandem_route_unavailable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class IosApiFailureMessagesTest {
    @Test
    fun actualLoginAvailabilityDistinguishesTheFourConnectionOutcomes() =
        runTest {
            assertLoginMethodsOutcomes(loginMethodsOutcomes())
        }

    @Test
    fun signInAndSyncUseTheSameNetworkAndServiceMessages() {
        val cases =
            listOf(
                "network-error" to (null to uiText(Res.string.session_api_address_unreachable)),
                "http-404" to (404 to uiText(Res.string.session_api_tandem_route_unavailable)),
                "http-405" to (405 to uiText(Res.string.session_api_tandem_route_unavailable)),
                "http-400" to (400 to uiText(Res.string.session_api_status_bad_request)),
                "http-422" to (422 to uiText(Res.string.session_api_status_bad_request)),
                "http-408" to (408 to uiText(Res.string.session_api_status_throttled)),
                "http-429" to (429 to uiText(Res.string.session_api_status_throttled)),
                "http-500" to (500 to uiText(Res.string.session_api_status_server_error)),
                "http-502" to (502 to uiText(Res.string.session_api_status_server_error)),
                "http-503" to (503 to uiText(Res.string.session_api_status_server_error)),
                "http-504" to (504 to uiText(Res.string.session_api_status_server_error)),
                "schedule_changed" to (409 to uiText(Res.string.session_api_schedule_changed)),
                "actual_unavailable" to (503 to uiText(Res.string.session_api_actual_unavailable)),
            )

        cases.forEach { (code, expected) ->
            val signIn = apiFailureMessage(code, expected.first, ApiFailureContext.SIGN_IN, FALLBACK)
            val sync = apiFailureMessage(code, expected.first, ApiFailureContext.SYNC, FALLBACK)
            assertEquals(expected.second, signIn, "sign-in: $code")
            assertEquals(signIn, sync, "sync: $code")
        }

        val thrownNetwork =
            TandemApiException("network-error", cause = IllegalStateException("private host details"))
                .userFacingMessage(FALLBACK, ApiFailureContext.SIGN_IN)
        assertEquals(uiText(Res.string.session_api_address_unreachable), thrownNetwork)
        val thrownSyncNetwork =
            TandemApiException("network-error", cause = IllegalStateException("private host details"))
                .userFacingMessage(FALLBACK, ApiFailureContext.SYNC)
        assertEquals(thrownNetwork, thrownSyncNetwork)

        listOf(ApiFailureContext.SIGN_IN, ApiFailureContext.SYNC).forEach { context ->
            assertEquals(uiText(Res.string.session_api_status_unauthorized), apiFailureMessage("http-401", 401, context, FALLBACK))
            assertEquals(uiText(Res.string.session_api_status_forbidden), apiFailureMessage("http-403", 403, context, FALLBACK))
        }

        assertEquals(
            uiText(Res.string.session_api_not_found_sync),
            apiFailureMessage("not_found", 404, ApiFailureContext.SYNC, FALLBACK),
        )
        assertEquals(
            uiText(Res.string.session_api_not_found),
            apiFailureMessage("not_found", 404, ApiFailureContext.GENERAL, FALLBACK),
        )
    }

    @Test
    fun passwordMessagesRequireAnExplicitCredentialsCode() {
        assertEquals(
            uiText(Res.string.session_api_invalid_credentials),
            apiFailureMessage("invalid_credentials", 401, ApiFailureContext.SIGN_IN, FALLBACK),
        )
        assertEquals(
            uiText(Res.string.session_api_invalid_budget_password),
            apiFailureMessage("invalid_budget_password", 422, ApiFailureContext.SYNC, FALLBACK),
        )
        assertEquals(
            uiText(Res.string.session_api_status_bad_request),
            apiFailureMessage("http-422", 422, ApiFailureContext.SYNC, FALLBACK),
        )
    }

    @Test
    fun operationStatusNotFoundDoesNotLookLikeABudgetWasRemoved() {
        assertEquals(
            uiText(Res.string.session_api_operation_not_found),
            apiFailureMessage("operation_not_found", 404, ApiFailureContext.SYNC, FALLBACK),
        )
        assertEquals(
            uiText(Res.string.session_api_tandem_route_unavailable),
            apiFailureMessage("http-404", 404, ApiFailureContext.SYNC, FALLBACK),
        )
        assertFalse(TandemApiException("http-404", 404).indicatesTandemReachable())
        assertTrue(TandemApiException("not_found", 404).indicatesTandemReachable())
        assertFalse(BudgetSyncRemoteException("http-404", 404).indicatesTandemReachable())
        assertTrue(BudgetSyncRemoteException("not_found", 404).indicatesTandemReachable())
    }

    private companion object {
        val FALLBACK = "fallback".asUiText()
    }
}
