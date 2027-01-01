package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BUDGET_KEY_UNSUPPORTED_ERROR
import app.tandemforactual.api.client.DEVICE_COPY_UNREADABLE_ERROR
import app.tandemforactual.api.client.READ_ONLY_ERROR
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.data.store.BudgetSyncRemoteException
import app.tandemforactual.ui.core.ADDRESS_UNREACHABLE_ERROR_CODE
import app.tandemforactual.ui.core.BANK_SYNC_FAILED_ERROR_CODE
import app.tandemforactual.ui.core.BUDGET_PASSWORD_ATTEMPTS_EXCEEDED
import app.tandemforactual.ui.core.BUDGET_PASSWORD_INCORRECT_ERROR_CODE
import app.tandemforactual.ui.core.BUDGET_PASSWORD_REQUIRED_ERROR_CODE
import app.tandemforactual.ui.core.BUDGET_UNAVAILABLE_ERROR_CODE
import app.tandemforactual.ui.core.CERTIFICATE_UNTRUSTED_ERROR_CODE
import app.tandemforactual.ui.core.FILE_ACCESS_DENIED_ERROR_CODE
import app.tandemforactual.ui.core.FILE_HAS_NEW_KEY_ERROR_CODE
import app.tandemforactual.ui.core.FILE_HAS_RESET_ERROR_CODE
import app.tandemforactual.ui.core.IDEMPOTENCY_KEY_REUSED_ERROR_CODE
import app.tandemforactual.ui.core.IDENTITY_MISMATCH_ERROR_CODE
import app.tandemforactual.ui.core.INVALID_CREDENTIALS_ERROR_CODE
import app.tandemforactual.ui.core.INVALID_DEVICE_CREDENTIAL_ERROR_CODE
import app.tandemforactual.ui.core.INVALID_REQUEST_ERROR_CODE
import app.tandemforactual.ui.core.NETWORK_ERROR_CODE
import app.tandemforactual.ui.core.OPERATION_IN_PROGRESS_ERROR_CODE
import app.tandemforactual.ui.core.OPERATION_NOT_FOUND_ERROR_CODE
import app.tandemforactual.ui.core.OPERATION_REJECTED_ERROR_CODE
import app.tandemforactual.ui.core.OPERATION_RESULT_UNAVAILABLE_ERROR_CODE
import app.tandemforactual.ui.core.OPERATION_UNCERTAIN_ERROR_CODE
import app.tandemforactual.ui.core.OUT_OF_SYNC_ERROR_CODE
import app.tandemforactual.ui.core.RATE_LIMITED_ERROR_CODE
import app.tandemforactual.ui.core.SCHEDULE_CHANGED_ERROR_CODE
import app.tandemforactual.ui.core.SERVER_TIMEOUT_ERROR_CODE
import app.tandemforactual.ui.core.SERVER_UNAVAILABLE_ERROR_CODE
import app.tandemforactual.ui.core.SIGN_IN_EXPIRED_ERROR_CODE
import app.tandemforactual.ui.core.SIGN_IN_REQUIRED_ERROR_CODE
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.platform.DeviceConnectivity
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_api_actual_only
import app.tandemforactual.ui.generated.resources.session_api_actual_operation_failed
import app.tandemforactual.ui.generated.resources.session_api_actual_unavailable
import app.tandemforactual.ui.generated.resources.session_api_address_unreachable
import app.tandemforactual.ui.generated.resources.session_api_bank_sync_busy
import app.tandemforactual.ui.generated.resources.session_api_bank_sync_failed
import app.tandemforactual.ui.generated.resources.session_api_budget_key_unsupported
import app.tandemforactual.ui.generated.resources.session_api_budget_password_attempts_exceeded
import app.tandemforactual.ui.generated.resources.session_api_budget_password_required
import app.tandemforactual.ui.generated.resources.session_api_budget_sync_failed
import app.tandemforactual.ui.generated.resources.session_api_budget_too_large
import app.tandemforactual.ui.generated.resources.session_api_budget_unavailable
import app.tandemforactual.ui.generated.resources.session_api_certificate_untrusted
import app.tandemforactual.ui.generated.resources.session_api_device_copy_unreadable
import app.tandemforactual.ui.generated.resources.session_api_device_offline
import app.tandemforactual.ui.generated.resources.session_api_duplicate_imported_id
import app.tandemforactual.ui.generated.resources.session_api_file_has_new_key
import app.tandemforactual.ui.generated.resources.session_api_host_unreachable
import app.tandemforactual.ui.generated.resources.session_api_idempotency_key_reused
import app.tandemforactual.ui.generated.resources.session_api_invalid_budget_archive
import app.tandemforactual.ui.generated.resources.session_api_invalid_budget_password
import app.tandemforactual.ui.generated.resources.session_api_invalid_credentials
import app.tandemforactual.ui.generated.resources.session_api_invalid_device_credential
import app.tandemforactual.ui.generated.resources.session_api_invalid_request
import app.tandemforactual.ui.generated.resources.session_api_invalid_request_sign_in
import app.tandemforactual.ui.generated.resources.session_api_invalid_sync_reply
import app.tandemforactual.ui.generated.resources.session_api_key_bank_permission
import app.tandemforactual.ui.generated.resources.session_api_key_budget_access
import app.tandemforactual.ui.generated.resources.session_api_key_not_allowed
import app.tandemforactual.ui.generated.resources.session_api_not_enough_memory
import app.tandemforactual.ui.generated.resources.session_api_not_found
import app.tandemforactual.ui.generated.resources.session_api_not_found_sync
import app.tandemforactual.ui.generated.resources.session_api_operation_in_progress
import app.tandemforactual.ui.generated.resources.session_api_operation_not_found
import app.tandemforactual.ui.generated.resources.session_api_operation_rejected
import app.tandemforactual.ui.generated.resources.session_api_operation_uncertain
import app.tandemforactual.ui.generated.resources.session_api_rate_limited
import app.tandemforactual.ui.generated.resources.session_api_schedule_changed
import app.tandemforactual.ui.generated.resources.session_api_server_timeout
import app.tandemforactual.ui.generated.resources.session_api_server_unavailable
import app.tandemforactual.ui.generated.resources.session_api_sign_in_required
import app.tandemforactual.ui.generated.resources.session_api_statement_preview_failed
import app.tandemforactual.ui.generated.resources.session_api_status_bad_request
import app.tandemforactual.ui.generated.resources.session_api_status_forbidden
import app.tandemforactual.ui.generated.resources.session_api_status_server_error
import app.tandemforactual.ui.generated.resources.session_api_status_throttled
import app.tandemforactual.ui.generated.resources.session_api_status_unauthorized
import app.tandemforactual.ui.generated.resources.session_api_storage_failed
import app.tandemforactual.ui.generated.resources.session_api_sync_history_reset
import app.tandemforactual.ui.generated.resources.session_api_tandem_not_ready
import app.tandemforactual.ui.generated.resources.session_api_tandem_route_unavailable
import app.tandemforactual.ui.generated.resources.session_read_only_mode
import app.tandemforactual.ui.generated.resources.session_saved_not_refreshed
import app.tandemforactual.ui.generated.resources.session_sync_other_account
import app.tandemforactual.ui.generated.resources.session_sync_recovery_check_server
import app.tandemforactual.ui.generated.resources.session_sync_recovery_choose_budget
import app.tandemforactual.ui.generated.resources.session_sync_recovery_download_again
import app.tandemforactual.ui.generated.resources.session_sync_recovery_sign_in
import app.tandemforactual.ui.generated.resources.sync_try_again
import org.jetbrains.compose.resources.StringResource

internal enum class ApiFailureContext {
    SIGN_IN,
    SYNC,
    GENERAL,
}

internal fun apiFailureMessage(
    errorCode: String,
    httpStatus: Int?,
    context: ApiFailureContext,
    fallback: UiText,
    host: String? = null,
    deviceOffline: Boolean = DeviceConnectivity.isOffline,
): UiText {
    val fixed = fixedFailureMessages[errorCode]
    return when {
        fixed != null -> uiText(fixed)
        errorCode == ADDRESS_UNREACHABLE_ERROR_CODE || errorCode == NETWORK_ERROR_CODE -> unreachableMessage(host, deviceOffline)
        errorCode == INVALID_REQUEST_ERROR_CODE -> invalidRequestMessage(context)
        errorCode == "not_found" -> notFoundMessage(context)
        else -> statusFailureMessage(apiFailureHttpStatus(errorCode, httpStatus), fallback)
    }
}

private val fixedFailureMessages: Map<String, StringResource> =
    mapOf(
        "actual_only" to Res.string.session_api_actual_only,
        READ_ONLY_ERROR to Res.string.session_read_only_mode,
        CERTIFICATE_UNTRUSTED_ERROR_CODE to Res.string.session_api_certificate_untrusted,
        "actual_unavailable" to Res.string.session_api_actual_unavailable,
        SERVER_UNAVAILABLE_ERROR_CODE to Res.string.session_api_server_unavailable,
        RATE_LIMITED_ERROR_CODE to Res.string.session_api_rate_limited,
        "tandem_not_ready" to Res.string.session_api_tandem_not_ready,
        SERVER_TIMEOUT_ERROR_CODE to Res.string.session_api_server_timeout,
        "tandem_route_unavailable" to Res.string.session_api_tandem_route_unavailable,
        INVALID_CREDENTIALS_ERROR_CODE to Res.string.session_api_invalid_credentials,
        "invalid_budget_password" to Res.string.session_api_invalid_budget_password,
        INVALID_DEVICE_CREDENTIAL_ERROR_CODE to Res.string.session_api_invalid_device_credential,
        SIGN_IN_EXPIRED_ERROR_CODE to Res.string.session_api_invalid_device_credential,
        SIGN_IN_REQUIRED_ERROR_CODE to Res.string.session_api_sign_in_required,
        IDENTITY_MISMATCH_ERROR_CODE to Res.string.session_sync_other_account,
        "api_key_not_allowed" to Res.string.session_api_key_not_allowed,
        "permission_denied" to Res.string.session_api_key_bank_permission,
        FILE_ACCESS_DENIED_ERROR_CODE to Res.string.session_api_key_budget_access,
        BANK_SYNC_FAILED_ERROR_CODE to Res.string.session_api_bank_sync_failed,
        "bank_sync_busy" to Res.string.session_api_bank_sync_busy,
        "duplicate_imported_id" to Res.string.session_api_duplicate_imported_id,
        "statement_preview_failed" to Res.string.session_api_statement_preview_failed,
        "actual_operation_failed" to Res.string.session_api_actual_operation_failed,
        "budget_sync_failed" to Res.string.session_api_budget_sync_failed,
        "budget_too_large" to Res.string.session_api_budget_too_large,
        "not_enough_memory" to Res.string.session_api_not_enough_memory,
        "invalid_budget_archive" to Res.string.session_api_invalid_budget_archive,
        "storage_failed" to Res.string.session_api_storage_failed,
        "invalid_sync_reply" to Res.string.session_api_invalid_sync_reply,
        BUDGET_PASSWORD_REQUIRED_ERROR_CODE to Res.string.session_api_budget_password_required,
        BUDGET_PASSWORD_INCORRECT_ERROR_CODE to Res.string.session_api_invalid_budget_password,
        BUDGET_KEY_UNSUPPORTED_ERROR to Res.string.session_api_budget_key_unsupported,
        BUDGET_PASSWORD_ATTEMPTS_EXCEEDED to Res.string.session_api_budget_password_attempts_exceeded,
        OPERATION_UNCERTAIN_ERROR_CODE to Res.string.session_api_operation_uncertain,
        OPERATION_IN_PROGRESS_ERROR_CODE to Res.string.session_api_operation_in_progress,
        OPERATION_NOT_FOUND_ERROR_CODE to Res.string.session_api_operation_not_found,
        DEVICE_COPY_UNREADABLE_ERROR to Res.string.session_api_device_copy_unreadable,
        FILE_HAS_RESET_ERROR_CODE to Res.string.session_api_sync_history_reset,
        OUT_OF_SYNC_ERROR_CODE to Res.string.session_api_sync_history_reset,
        FILE_HAS_NEW_KEY_ERROR_CODE to Res.string.session_api_file_has_new_key,
        BUDGET_UNAVAILABLE_ERROR_CODE to Res.string.session_api_budget_unavailable,
        SCHEDULE_CHANGED_ERROR_CODE to Res.string.session_api_schedule_changed,
        OPERATION_REJECTED_ERROR_CODE to Res.string.session_api_operation_rejected,
        IDEMPOTENCY_KEY_REUSED_ERROR_CODE to Res.string.session_api_idempotency_key_reused,
        OPERATION_RESULT_UNAVAILABLE_ERROR_CODE to Res.string.session_saved_not_refreshed,
    )

/** Tells a device with no network apart from a server that doesn't answer. */
internal fun unreachableMessage(
    host: String?,
    deviceOffline: Boolean,
): UiText =
    when {
        deviceOffline -> uiText(Res.string.session_api_device_offline)
        host.isNullOrBlank() -> uiText(Res.string.session_api_address_unreachable)
        else -> uiText(Res.string.session_api_host_unreachable, host)
    }

private fun invalidRequestMessage(context: ApiFailureContext) =
    if (context == ApiFailureContext.SIGN_IN) {
        uiText(Res.string.session_api_invalid_request_sign_in)
    } else {
        uiText(Res.string.session_api_invalid_request)
    }

private fun notFoundMessage(context: ApiFailureContext) =
    if (context == ApiFailureContext.SYNC) {
        uiText(Res.string.session_api_not_found_sync)
    } else {
        uiText(Res.string.session_api_not_found)
    }

private fun statusFailureMessage(
    effectiveStatus: Int?,
    fallback: UiText,
): UiText =
    when (effectiveStatus) {
        HttpStatus.BAD_REQUEST, HttpStatus.UNPROCESSABLE_CONTENT -> uiText(Res.string.session_api_status_bad_request)
        HttpStatus.UNAUTHORIZED -> uiText(Res.string.session_api_status_unauthorized)
        HttpStatus.FORBIDDEN -> uiText(Res.string.session_api_status_forbidden)
        HttpStatus.NOT_FOUND, HttpStatus.METHOD_NOT_ALLOWED -> uiText(Res.string.session_api_tandem_route_unavailable)
        HttpStatus.REQUEST_TIMEOUT, HttpStatus.TOO_EARLY, HttpStatus.TOO_MANY_REQUESTS -> uiText(Res.string.session_api_status_throttled)
        in HttpStatus.SERVER_ERROR -> uiText(Res.string.session_api_status_server_error)
        else -> fallback
    }

internal fun apiFailureHttpStatus(
    errorCode: String,
    httpStatus: Int?,
): Int? = httpStatus ?: errorCode.removePrefix("http-").toIntOrNull()

internal fun TandemApiException.indicatesTandemReachable(): Boolean = errorCode.indicatesTandemReachable(httpStatus)

internal fun BudgetSyncRemoteException.indicatesTandemReachable(): Boolean = errorCode.indicatesTandemReachable(httpStatus)

private fun String.indicatesTandemReachable(httpStatus: Int?): Boolean =
    httpStatus != null && this !in setOf(NETWORK_ERROR_CODE, ADDRESS_UNREACHABLE_ERROR_CODE, "actual_only", "http-404")

internal enum class SyncRecovery(
    val label: StringResource,
) {
    RETRY(Res.string.sync_try_again),
    SIGN_IN(Res.string.session_sync_recovery_sign_in),
    CHECK_SERVER(Res.string.session_sync_recovery_check_server),
    CHOOSE_BUDGET(Res.string.session_sync_recovery_choose_budget),
    DOWNLOAD_AGAIN(Res.string.session_sync_recovery_download_again),
}

/** The step that fixes a failed sync; anything not listed is worth simply retrying. */
internal fun syncRecovery(
    errorCode: String?,
    httpStatus: Int? = null,
): SyncRecovery =
    when (errorCode) {
        null -> {
            SyncRecovery.RETRY
        }

        INVALID_DEVICE_CREDENTIAL_ERROR_CODE, SIGN_IN_EXPIRED_ERROR_CODE, SIGN_IN_REQUIRED_ERROR_CODE, IDENTITY_MISMATCH_ERROR_CODE -> {
            SyncRecovery.SIGN_IN
        }

        "actual_only", "tandem_route_unavailable" -> {
            SyncRecovery.CHECK_SERVER
        }

        "not_found", BUDGET_UNAVAILABLE_ERROR_CODE -> {
            SyncRecovery.CHOOSE_BUDGET
        }

        FILE_HAS_RESET_ERROR_CODE, FILE_HAS_NEW_KEY_ERROR_CODE, OUT_OF_SYNC_ERROR_CODE, DEVICE_COPY_UNREADABLE_ERROR -> {
            SyncRecovery.DOWNLOAD_AGAIN
        }

        else -> {
            when (apiFailureHttpStatus(errorCode, httpStatus)) {
                HttpStatus.UNAUTHORIZED -> SyncRecovery.SIGN_IN
                HttpStatus.NOT_FOUND, HttpStatus.METHOD_NOT_ALLOWED -> SyncRecovery.CHECK_SERVER
                else -> SyncRecovery.RETRY
            }
        }
    }
