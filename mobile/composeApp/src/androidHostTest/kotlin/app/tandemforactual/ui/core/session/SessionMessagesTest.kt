package app.tandemforactual.ui.core.session
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.data.store.BudgetSyncRemoteException
import app.tandemforactual.ui.core.OPEN_ID_PROOF_TTL_MILLIS
import app.tandemforactual.ui.core.SEND_INTERRUPTED_ERROR_CODE
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_api_actual_only
import app.tandemforactual.ui.generated.resources.session_api_actual_operation_failed
import app.tandemforactual.ui.generated.resources.session_api_actual_unavailable
import app.tandemforactual.ui.generated.resources.session_api_address_unreachable
import app.tandemforactual.ui.generated.resources.session_api_bank_sync_busy
import app.tandemforactual.ui.generated.resources.session_api_bank_sync_failed
import app.tandemforactual.ui.generated.resources.session_api_duplicate_imported_id
import app.tandemforactual.ui.generated.resources.session_api_idempotency_key_reused
import app.tandemforactual.ui.generated.resources.session_api_invalid_budget_password
import app.tandemforactual.ui.generated.resources.session_api_invalid_credentials
import app.tandemforactual.ui.generated.resources.session_api_invalid_device_credential
import app.tandemforactual.ui.generated.resources.session_api_invalid_request
import app.tandemforactual.ui.generated.resources.session_api_invalid_request_sign_in
import app.tandemforactual.ui.generated.resources.session_api_not_found
import app.tandemforactual.ui.generated.resources.session_api_not_found_sync
import app.tandemforactual.ui.generated.resources.session_api_operation_in_progress
import app.tandemforactual.ui.generated.resources.session_api_operation_not_found
import app.tandemforactual.ui.generated.resources.session_api_operation_rejected
import app.tandemforactual.ui.generated.resources.session_api_operation_uncertain
import app.tandemforactual.ui.generated.resources.session_api_schedule_changed
import app.tandemforactual.ui.generated.resources.session_api_sign_in_required
import app.tandemforactual.ui.generated.resources.session_api_statement_preview_failed
import app.tandemforactual.ui.generated.resources.session_api_status_bad_request
import app.tandemforactual.ui.generated.resources.session_api_status_forbidden
import app.tandemforactual.ui.generated.resources.session_api_status_server_error
import app.tandemforactual.ui.generated.resources.session_api_status_throttled
import app.tandemforactual.ui.generated.resources.session_api_status_unauthorized
import app.tandemforactual.ui.generated.resources.session_api_tandem_not_ready
import app.tandemforactual.ui.generated.resources.session_api_tandem_route_unavailable
import app.tandemforactual.ui.generated.resources.session_mutation_hidden_category_missing
import app.tandemforactual.ui.generated.resources.session_mutation_idempotency_key_reused
import app.tandemforactual.ui.generated.resources.session_mutation_operation_in_progress
import app.tandemforactual.ui.generated.resources.session_mutation_operation_rejected
import app.tandemforactual.ui.generated.resources.session_mutation_operation_uncertain
import app.tandemforactual.ui.generated.resources.session_mutation_reorder_rejected
import app.tandemforactual.ui.generated.resources.session_mutation_unexpected
import app.tandemforactual.ui.generated.resources.session_saved_not_refreshed
import app.tandemforactual.ui.generated.resources.sync_needs_review
import app.tandemforactual.ui.generated.resources.sync_rejected_title
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_queued
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_unknown
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SessionMessagesTest {
    @Test
    fun openIdVerifierSurvivesBackgroundTimeButIsBoundToServerAndExpires() {
        var now = 1_000L
        val state = OpenIdLoginProofState { now }
        val requestProof = state.begin("https://tandem.example")

        assertEquals(43, requestProof.codeChallenge.length)
        assertEquals(43, requestProof.callbackState.length)
        assertNull(state.takeVerifierForCallback("https://tandem.example", "X".repeat(43)))
        assertNotNull(state.takeVerifierForCallback("https://tandem.example", requestProof.callbackState))
        assertNull(state.takeVerifierForCallback("https://tandem.example", requestProof.callbackState))

        now += 60_000L
        val nextProof = state.begin("https://tandem.example")
        assertNull(state.takeVerifierForCallback("https://other.example", nextProof.callbackState))
        assertNull(state.takeVerifierForCallback("https://tandem.example", nextProof.callbackState))

        val expiringProof = state.begin("https://tandem.example")
        now += OPEN_ID_PROOF_TTL_MILLIS
        assertNull(state.takeVerifierForCallback("https://tandem.example", expiringProof.callbackState))
    }

    @Test
    fun openIdTransientVerifierRestoresForCompletionThenExpiresOnRestore() {
        var now = 1_000L
        val original = OpenIdLoginProofState { now }
        val requestProof = original.begin("https://tandem.example")
        val snapshot = original.saveTransientSnapshot()

        val restored = OpenIdLoginProofState.restoreTransientSnapshot(snapshot, { now })
        assertNotNull(restored.takeVerifierForCallback("https://tandem.example", requestProof.callbackState))
        assertNull(restored.takeVerifierForCallback("https://tandem.example", requestProof.callbackState))

        now += OPEN_ID_PROOF_TTL_MILLIS
        val expired = OpenIdLoginProofState.restoreTransientSnapshot(snapshot, { now })
        assertNull(expired.takeVerifierForCallback("https://tandem.example", requestProof.callbackState))
        val overlong =
            OpenIdLoginProofState.restoreTransientSnapshot(
                listOf("verifier", "https://tandem.example", requestProof.callbackState, (now + OPEN_ID_PROOF_TTL_MILLIS * 2).toString()),
                { now },
            )
        assertNull(overlong.takeVerifierForCallback("https://tandem.example", requestProof.callbackState))
        original.clear()
        assertNull(original.takeVerifierForCallback("https://tandem.example", requestProof.callbackState))
        assertEquals(listOf("", "", "", "0", "false"), original.saveTransientSnapshot())
    }

    @Test
    fun cancellingOpenIdSignInClearsTheTransientVerifier() {
        val now = 1_000L
        val state = OpenIdLoginProofState { now }
        val requestProof = state.begin("https://tandem.example")
        val session = TandemMobileSession(TandemApiClient(), null, { now }, openIdLoginProofState = state)

        session.cancelActualOpenIdSignIn()

        assertNull(state.takeVerifierForCallback("https://tandem.example", requestProof.callbackState))
        assertEquals(listOf("", "", "", "0", "false"), state.saveTransientSnapshot())
    }

    @Test
    fun acceptsOnlyShortLivedTandemOpenIdReturnsWithMatchingState() {
        val token = "4f0c6a1e-2b1d-4c51-9d4e-1a2b3c4d5e6f"
        val callbackState = "S".repeat(43)
        val base = "app.tandemforactual://localhost/signin/complete"
        assertEquals(ActualOpenIdReturn(token, callbackState), actualOpenIdReturn("$base/$callbackState/openid-cb?token=$token"))
        assertNull(actualOpenIdReturn("https://tandem.example/signin/complete/$callbackState/openid-cb?token=$token"))
        assertNull(actualOpenIdReturn("app.tandemforactual://signin/complete/$callbackState/openid-cb?token=$token"))
        assertNull(actualOpenIdReturn("app.tandemforactual://localhost:8123/signin/complete/$callbackState/openid-cb?token=$token"))
        assertNull(actualOpenIdReturn("$base/short/openid-cb?token=$token"))
        assertNull(actualOpenIdReturn("$base/$callbackState/openid-cb?token=x"))
        assertNull(actualOpenIdReturn("$base/$callbackState/openid-cb?token=$token&token=$token"))
        assertNull(actualOpenIdReturn("$base/$callbackState/openid-cb?token=$token#fragment"))
        assertNull(actualOpenIdReturn("$base?code=${"C".repeat(43)}&state=$callbackState"))
    }

    @Test
    fun mapsServerStatusesToAppMessagesWithoutShowingServerText() {
        assertEquals(
            uiText(Res.string.session_api_status_server_error),
            TandemApiException("database trace: private detail", httpStatus = 503).userFacingMessage("fallback".asUiText()),
        )
        assertEquals(
            uiText(Res.string.session_api_status_bad_request),
            TandemApiException("raw validation detail", httpStatus = 422).userFacingMessage("fallback".asUiText()),
        )
        assertEquals(
            "fallback".asUiText(),
            TandemApiException("raw transport detail").userFacingMessage("fallback".asUiText()),
        )
        assertEquals(
            uiText(Res.string.session_api_duplicate_imported_id),
            TandemApiException("duplicate_imported_id", httpStatus = 400, safeMessageOverride = "untrusted server text")
                .userFacingMessage("fallback".asUiText()),
        )
    }

    @Test
    fun commonApiErrorsExplainWhatHappenedAndGiveOneNextStep() {
        val messages =
            listOf(
                "actual_only" to
                    (null to uiText(Res.string.session_api_actual_only)),
                "address_unreachable" to (null to uiText(Res.string.session_api_address_unreachable)),
                "actual_unavailable" to (null to uiText(Res.string.session_api_actual_unavailable)),
                "tandem_not_ready" to (null to uiText(Res.string.session_api_tandem_not_ready)),
                "tandem_route_unavailable" to
                    (null to uiText(Res.string.session_api_tandem_route_unavailable)),
                "sign_in_required" to (null to uiText(Res.string.session_api_sign_in_required)),
                "invalid_credentials" to (null to uiText(Res.string.session_api_invalid_credentials)),
                "invalid_budget_password" to (null to uiText(Res.string.session_api_invalid_budget_password)),
                "invalid_device_credential" to (null to uiText(Res.string.session_api_invalid_device_credential)),
                "sign_in_expired" to (null to uiText(Res.string.session_api_invalid_device_credential)),
                "bank_sync_failed" to (null to uiText(Res.string.session_api_bank_sync_failed)),
                "bank_sync_busy" to (null to uiText(Res.string.session_api_bank_sync_busy)),
                "duplicate_imported_id" to (null to uiText(Res.string.session_api_duplicate_imported_id)),
                "statement_preview_failed" to
                    (null to uiText(Res.string.session_api_statement_preview_failed)),
                "actual_operation_failed" to (null to uiText(Res.string.session_api_actual_operation_failed)),
                "operation_uncertain" to
                    (null to uiText(Res.string.session_api_operation_uncertain)),
                "operation_in_progress" to (null to uiText(Res.string.session_api_operation_in_progress)),
                "schedule_changed" to (409 to uiText(Res.string.session_api_schedule_changed)),
                "operation_rejected" to (null to uiText(Res.string.session_api_operation_rejected)),
                "idempotency_key_reused" to
                    (null to uiText(Res.string.session_api_idempotency_key_reused)),
                "operation_result_unavailable" to
                    (null to uiText(Res.string.session_saved_not_refreshed)),
                "invalid_request" to (null to uiText(Res.string.session_api_invalid_request)),
                "server-error" to (503 to uiText(Res.string.session_api_status_server_error)),
            )

        messages.forEach { (code, expected) ->
            assertEquals(expected.second, budgetApiErrorMessage(code, expected.first, "fallback".asUiText()), code)
        }
    }

    @Test
    fun signInAndSyncShareOutageMessagesAndOnlyNamePasswordsForCredentialFailures() {
        val fallback = "fallback".asUiText()
        val sharedOutages =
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
                "actual_unavailable" to (503 to uiText(Res.string.session_api_actual_unavailable)),
            )

        sharedOutages.forEach { (code, expected) ->
            val signIn = apiFailureMessage(code, expected.first, ApiFailureContext.SIGN_IN, fallback)
            val sync = apiFailureMessage(code, expected.first, ApiFailureContext.SYNC, fallback)
            assertEquals(expected.second, signIn, "sign-in: $code")
            assertEquals(signIn, sync, "sync: $code")
        }
        assertEquals(
            uiText(Res.string.session_api_status_server_error),
            apiFailureMessage("http-503", null, ApiFailureContext.SYNC, fallback),
        )

        val thrownNetwork =
            TandemApiException("network-error", cause = IllegalStateException("private host details"))
                .userFacingMessage(fallback, ApiFailureContext.SIGN_IN)
        assertEquals(uiText(Res.string.session_api_address_unreachable), thrownNetwork)
        val thrownSyncNetwork =
            TandemApiException("network-error", cause = IllegalStateException("private host details"))
                .userFacingMessage(fallback, ApiFailureContext.SYNC)
        assertEquals(thrownNetwork, thrownSyncNetwork)

        listOf(ApiFailureContext.SIGN_IN, ApiFailureContext.SYNC).forEach { context ->
            assertEquals(uiText(Res.string.session_api_status_unauthorized), apiFailureMessage("http-401", 401, context, fallback))
            assertEquals(uiText(Res.string.session_api_status_forbidden), apiFailureMessage("http-403", 403, context, fallback))
        }

        assertNotFoundDependsOnWhatWasAsked(fallback)
        assertCredentialAndRequestMessages(fallback)
    }

    @Test
    fun mapsEveryBudgetMutationConflictCodeToItsRecoveryActionAndMessage() {
        val cases =
            mapOf(
                "operation_in_progress" to
                    (
                        BudgetMutationFailureDisposition.OPERATION_IN_PROGRESS to
                            uiText(Res.string.session_mutation_operation_in_progress)
                    ),
                "operation_uncertain" to
                    (
                        BudgetMutationFailureDisposition.OPERATION_UNCERTAIN to
                            uiText(Res.string.session_mutation_operation_uncertain)
                    ),
                "operation_rejected" to
                    (
                        BudgetMutationFailureDisposition.OPERATION_REJECTED to
                            uiText(Res.string.session_mutation_operation_rejected)
                    ),
                "idempotency_key_reused" to
                    (
                        BudgetMutationFailureDisposition.IDEMPOTENCY_KEY_REUSED to
                            uiText(Res.string.session_mutation_idempotency_key_reused)
                    ),
                "operation_result_unavailable" to
                    (
                        BudgetMutationFailureDisposition.RESULT_UNAVAILABLE to
                            uiText(Res.string.session_saved_not_refreshed)
                    ),
            )

        cases.forEach { (code, expected) ->
            assertEquals(expected.first, budgetMutationFailureDisposition(code), code)
            assertEquals(expected.second, budgetMutationFailureMessage(code), code)
        }
        assertEquals(
            cases.size,
            cases.values
                .map { it.first }
                .distinct()
                .size,
        )
        val recoveryActions =
            mapOf(
                "operation_in_progress" to (true to false),
                "operation_uncertain" to (false to true),
                "operation_rejected" to (true to false),
                "idempotency_key_reused" to (true to false),
                "operation_result_unavailable" to (false to false),
            )
        recoveryActions.forEach { (code, expected) ->
            assertEquals(expected.first, budgetMutationCanRetry(code), "$code can retry")
            assertEquals(expected.second, budgetMutationRequiresActualCheck(code), "$code requires an Actual check")
        }
        assertRetryKeysAndRefreshes()
        assertRejectedOrdersAskForAServerUpdate()
    }

    @Test
    fun budgetMutationRetryUsesFreshKeysOnlyForTerminalRequestsAndBlocksUnknownOutcomes() {
        val request =
            QueuedBudgetReorder(
                budgetId = "budget-1",
                scopeId = "group-1",
                kind = BudgetReorderKind.RENAME_CATEGORY,
                itemId = "category-1",
                targetId = null,
                desiredOrder = emptyList(),
                encryptionPassword = null,
                name = "Household",
                operationId = "original-key",
            )

        assertEquals(
            request,
            budgetMutationRequestForRetry(request, "operation_in_progress", "replacement-key"),
        )
        assertNull(budgetMutationRequestForRetry(request, "operation_uncertain", "replacement-key"))
        listOf("operation_rejected", "idempotency_key_reused").forEach { code ->
            val retry = budgetMutationRequestForRetry(request, code, "replacement-key")
            assertEquals("replacement-key", retry?.operationId, code)
            assertEquals(request.copy(operationId = "replacement-key"), retry, code)
            assertTrue(budgetMutationRetryNeedsNewKey(code), code)
        }
        listOf("operation_uncertain", "operation_result_unavailable", "unexpected_409", null).forEach { code ->
            assertNull(budgetMutationRequestForRetry(request, code, "replacement-key"), "$code must not be replayed")
            assertFalse(budgetMutationCanRetry(code), "$code must not offer a retry")
            assertFalse(budgetMutationRetryNeedsNewKey(code), "$code must not mint a retry key")
        }
        assertTrue(budgetMutationCanRetry("operation_in_progress"))
        assertTrue(budgetMutationRequiresActualCheck("operation_uncertain"))
        assertFalse(budgetMutationRequiresActualCheck("operation_in_progress"))
        assertEquals(uiText(Res.string.session_mutation_unexpected), budgetMutationFailureMessage("unexpected_409"))
    }

    @Test
    fun budgetMutationReviewUsesTheSharedUserFacingStatusNames() {
        assertEquals(Res.string.sync_needs_review, budgetMutationStatusLabel("conflict"))
        assertEquals(Res.string.sync_uncertain_heading_unknown, budgetMutationStatusLabel("uncertain"))
        assertEquals(Res.string.sync_rejected_title, budgetMutationStatusLabel("rejected"))
        assertEquals(Res.string.sync_uncertain_heading_queued, budgetMutationStatusLabel("queued"))
    }

    private fun assertNotFoundDependsOnWhatWasAsked(fallback: UiText) {
        assertEquals(
            uiText(Res.string.session_api_not_found_sync),
            apiFailureMessage("not_found", 404, ApiFailureContext.SYNC, fallback),
        )
        assertEquals(
            uiText(Res.string.session_api_not_found),
            apiFailureMessage("not_found", 404, ApiFailureContext.GENERAL, fallback),
        )
        assertEquals(
            uiText(Res.string.session_api_operation_not_found),
            apiFailureMessage("operation_not_found", 404, ApiFailureContext.SYNC, fallback),
        )
        assertFalse(TandemApiException("http-404", 404).indicatesTandemReachable())
        assertTrue(TandemApiException("not_found", 404).indicatesTandemReachable())
        assertFalse(BudgetSyncRemoteException("http-404", 404).indicatesTandemReachable())
        assertTrue(BudgetSyncRemoteException("not_found", 404).indicatesTandemReachable())
    }

    private fun assertCredentialAndRequestMessages(fallback: UiText) {
        assertEquals(
            uiText(Res.string.session_api_invalid_credentials),
            apiFailureMessage("invalid_credentials", 401, ApiFailureContext.SIGN_IN, fallback),
        )
        assertEquals(
            uiText(Res.string.session_api_invalid_budget_password),
            apiFailureMessage("invalid_budget_password", 422, ApiFailureContext.SYNC, fallback),
        )
        assertEquals(
            uiText(Res.string.session_api_invalid_request_sign_in),
            apiFailureMessage("invalid_request", 400, ApiFailureContext.SIGN_IN, fallback),
        )
        assertEquals(
            uiText(Res.string.session_api_status_bad_request),
            apiFailureMessage("http-422", 422, ApiFailureContext.SYNC, fallback),
        )
    }

    private fun assertRetryKeysAndRefreshes() {
        assertTrue(budgetMutationRetryNeedsNewKey("operation_rejected"))
        assertTrue(budgetMutationRetryNeedsNewKey("idempotency_key_reused"))
        assertFalse(budgetMutationRetryNeedsNewKey("operation_in_progress"))
        assertFalse(budgetMutationRetryNeedsNewKey("operation_uncertain"))
        assertFalse(budgetMutationRetryNeedsNewKey("operation_result_unavailable"))
        assertTrue(budgetMutationNeedsRefresh("operation_result_unavailable"))
        assertFalse(budgetMutationNeedsRefresh("operation_uncertain"))
        assertEquals(BudgetMutationFailureDisposition.SEND_INTERRUPTED, budgetMutationFailureDisposition(SEND_INTERRUPTED_ERROR_CODE))
        assertTrue(budgetMutationCanRetry(SEND_INTERRUPTED_ERROR_CODE))
        assertFalse(budgetMutationRequiresActualCheck(SEND_INTERRUPTED_ERROR_CODE))
        assertFalse(budgetMutationRetryNeedsNewKey(SEND_INTERRUPTED_ERROR_CODE))
        assertFalse(budgetMutationNeedsRefresh(SEND_INTERRUPTED_ERROR_CODE))
        assertEquals(BudgetMutationFailureDisposition.INPUT_REJECTED, budgetMutationFailureDisposition("invalid_request"))
        assertTrue(budgetMutationCanRetry("invalid_request"))
        assertTrue(budgetMutationRetryNeedsNewKey("invalid_request"))
        assertFalse(budgetMutationRequiresActualCheck("invalid_request"))
        assertEquals(
            uiText(Res.string.session_mutation_hidden_category_missing, "Beauty".asUiText()),
            budgetMutationFailureMessage("invalid_request", BudgetReorderKind.SET_CATEGORY_AMOUNT, "Beauty"),
        )
    }

    private fun assertRejectedOrdersAskForAServerUpdate() {
        val orderKinds =
            listOf(
                BudgetReorderKind.CATEGORY,
                BudgetReorderKind.CATEGORY_GROUP,
                BudgetReorderKind.MOVE_CATEGORY_TO_GROUP,
                BudgetReorderKind.MOVE_ACCOUNT,
            )
        orderKinds.forEach { kind ->
            assertTrue(isRejectedBudgetOrderRequest("invalid_request", kind), "$kind needs server update guidance")
            assertEquals(
                uiText(Res.string.session_mutation_reorder_rejected, "Jewelry".asUiText()),
                budgetMutationFailureMessage("invalid_request", kind, "Jewelry"),
                kind.name,
            )
        }
        assertFalse(isRejectedBudgetOrderRequest("invalid_request", BudgetReorderKind.RENAME_CATEGORY))
        assertFalse(isRejectedBudgetOrderRequest("operation_rejected", BudgetReorderKind.CATEGORY))
    }
}
