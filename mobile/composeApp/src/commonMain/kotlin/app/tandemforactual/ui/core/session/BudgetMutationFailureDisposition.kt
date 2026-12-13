package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_mutation_hidden_category_missing
import app.tandemforactual.ui.generated.resources.session_mutation_idempotency_key_reused
import app.tandemforactual.ui.generated.resources.session_mutation_invalid_request
import app.tandemforactual.ui.generated.resources.session_mutation_operation_in_progress
import app.tandemforactual.ui.generated.resources.session_mutation_operation_rejected
import app.tandemforactual.ui.generated.resources.session_mutation_operation_uncertain
import app.tandemforactual.ui.generated.resources.session_mutation_reorder_rejected
import app.tandemforactual.ui.generated.resources.session_mutation_send_interrupted
import app.tandemforactual.ui.generated.resources.session_mutation_this_category
import app.tandemforactual.ui.generated.resources.session_mutation_this_item
import app.tandemforactual.ui.generated.resources.session_mutation_unexpected
import app.tandemforactual.ui.generated.resources.session_saved_not_refreshed
import app.tandemforactual.ui.generated.resources.sync_mutation_pending
import app.tandemforactual.ui.generated.resources.sync_needs_review
import app.tandemforactual.ui.generated.resources.sync_rejected_title
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_queued
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_sending
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_unknown
import org.jetbrains.compose.resources.StringResource

internal fun isRetryableBudgetMutationStatus(httpStatus: Int?): Boolean =
    when (httpStatus) {
        HttpStatus.REQUEST_TIMEOUT, HttpStatus.TOO_EARLY, HttpStatus.TOO_MANY_REQUESTS -> true
        null -> false
        else -> httpStatus in HttpStatus.SERVER_ERROR
    }

internal fun isSignInFailureStatus(httpStatus: Int?): Boolean = httpStatus == HttpStatus.UNAUTHORIZED || httpStatus == HttpStatus.FORBIDDEN

internal fun shouldKeepBudgetMutationQueued(httpStatus: Int?): Boolean =
    httpStatus == null ||
        isRetryableBudgetMutationStatus(httpStatus)

internal enum class BudgetMutationFailureDisposition {
    OPERATION_IN_PROGRESS,
    OPERATION_UNCERTAIN,
    OPERATION_REJECTED,
    IDEMPOTENCY_KEY_REUSED,
    RESULT_UNAVAILABLE,
    INPUT_REJECTED,

    /**
     * The app stopped while a request was in flight, so this device never saw the server's answer.
     * The server journals maintenance requests by idempotency key, so resending with the same key
     * either applies the change once or returns the earlier outcome.
     */
    SEND_INTERRUPTED,
    REVIEW,
}

/** Local outbox code written when a `sending` entry is found after the app process restarts. */
internal const val SEND_INTERRUPTED_ERROR_CODE = "process-restarted-during-send"

internal fun budgetMutationFailureDisposition(errorCode: String?): BudgetMutationFailureDisposition =
    when (errorCode) {
        SEND_INTERRUPTED_ERROR_CODE -> BudgetMutationFailureDisposition.SEND_INTERRUPTED
        "operation_in_progress" -> BudgetMutationFailureDisposition.OPERATION_IN_PROGRESS
        "operation_uncertain" -> BudgetMutationFailureDisposition.OPERATION_UNCERTAIN
        "operation_rejected" -> BudgetMutationFailureDisposition.OPERATION_REJECTED
        "idempotency_key_reused" -> BudgetMutationFailureDisposition.IDEMPOTENCY_KEY_REUSED
        "operation_result_unavailable" -> BudgetMutationFailureDisposition.RESULT_UNAVAILABLE
        "invalid_request" -> BudgetMutationFailureDisposition.INPUT_REJECTED
        else -> BudgetMutationFailureDisposition.REVIEW
    }

internal fun budgetMutationFailureMessage(errorCode: String?): UiText =
    when (errorCode) {
        "idempotency_key_reused" -> uiText(Res.string.session_mutation_idempotency_key_reused)
        "operation_in_progress" -> uiText(Res.string.session_mutation_operation_in_progress)
        SEND_INTERRUPTED_ERROR_CODE -> uiText(Res.string.session_mutation_send_interrupted)
        "operation_uncertain" -> uiText(Res.string.session_mutation_operation_uncertain)
        "operation_rejected" -> uiText(Res.string.session_mutation_operation_rejected)
        "operation_result_unavailable" -> uiText(Res.string.session_saved_not_refreshed)
        "invalid_request" -> uiText(Res.string.session_mutation_invalid_request)
        else -> uiText(Res.string.session_mutation_unexpected)
    }

internal fun budgetMutationFailureMessage(
    errorCode: String?,
    kind: BudgetReorderKind?,
    itemName: String?,
): UiText =
    when {
        errorCode == "invalid_request" && isBudgetOrderMutation(kind) -> {
            val name = itemName?.takeIf(String::isNotBlank)?.asUiText() ?: uiText(Res.string.session_mutation_this_item)
            uiText(Res.string.session_mutation_reorder_rejected, name)
        }

        errorCode == "invalid_request" && kind == BudgetReorderKind.SET_CATEGORY_AMOUNT -> {
            val categoryName = itemName?.takeIf(String::isNotBlank)?.asUiText() ?: uiText(Res.string.session_mutation_this_category)
            uiText(Res.string.session_mutation_hidden_category_missing, categoryName)
        }

        else -> {
            budgetMutationFailureMessage(errorCode)
        }
    }

internal fun isBudgetOrderMutation(kind: BudgetReorderKind?): Boolean =
    kind in
        setOf(
            BudgetReorderKind.CATEGORY,
            BudgetReorderKind.CATEGORY_GROUP,
            BudgetReorderKind.MOVE_CATEGORY_TO_GROUP,
            BudgetReorderKind.MOVE_ACCOUNT,
        )

internal fun isRejectedBudgetOrderRequest(
    errorCode: String?,
    kind: BudgetReorderKind?,
): Boolean = errorCode == "invalid_request" && isBudgetOrderMutation(kind)

internal fun budgetMutationStatusLabel(status: String): StringResource =
    when (status) {
        "conflict" -> Res.string.sync_needs_review
        "uncertain" -> Res.string.sync_uncertain_heading_unknown
        "rejected" -> Res.string.sync_rejected_title
        "queued" -> Res.string.sync_uncertain_heading_queued
        "sending" -> Res.string.sync_uncertain_heading_sending
        else -> Res.string.sync_mutation_pending
    }
