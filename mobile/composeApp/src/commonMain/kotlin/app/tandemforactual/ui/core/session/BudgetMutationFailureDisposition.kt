package app.tandemforactual.ui.core.session

import app.tandemforactual.data.actual.CATEGORY_RESTORE_CHANGED
import app.tandemforactual.data.actual.CATEGORY_RESTORE_NAME_TAKEN
import app.tandemforactual.data.actual.MOVE_CATEGORY_MISSING
import app.tandemforactual.data.actual.MOVE_OVER_LIMIT
import app.tandemforactual.data.actual.MOVE_SOURCE_SHORT
import app.tandemforactual.data.actual.MOVE_TYPE_MISMATCH
import app.tandemforactual.data.actual.MOVE_UNDER_LIMIT
import app.tandemforactual.ui.core.CATEGORY_RESTORE_UNAVAILABLE_ERROR_CODE
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.IDEMPOTENCY_KEY_REUSED_ERROR_CODE
import app.tandemforactual.ui.core.INVALID_REQUEST_ERROR_CODE
import app.tandemforactual.ui.core.OPERATION_IN_PROGRESS_ERROR_CODE
import app.tandemforactual.ui.core.OPERATION_REJECTED_ERROR_CODE
import app.tandemforactual.ui.core.OPERATION_RESULT_UNAVAILABLE_ERROR_CODE
import app.tandemforactual.ui.core.OPERATION_UNCERTAIN_ERROR_CODE
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.SEND_INTERRUPTED_ERROR_CODE
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_category_restore_changed
import app.tandemforactual.ui.generated.resources.session_category_restore_name_taken
import app.tandemforactual.ui.generated.resources.session_category_restore_unavailable
import app.tandemforactual.ui.generated.resources.session_move_category_missing
import app.tandemforactual.ui.generated.resources.session_move_over_limit
import app.tandemforactual.ui.generated.resources.session_move_source_short
import app.tandemforactual.ui.generated.resources.session_move_type_mismatch
import app.tandemforactual.ui.generated.resources.session_move_under_limit
import app.tandemforactual.ui.generated.resources.session_mutation_budget_replaced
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

internal fun budgetMutationFailureDisposition(errorCode: String?): BudgetMutationFailureDisposition =
    when (errorCode) {
        SEND_INTERRUPTED_ERROR_CODE -> BudgetMutationFailureDisposition.SEND_INTERRUPTED
        OPERATION_IN_PROGRESS_ERROR_CODE -> BudgetMutationFailureDisposition.OPERATION_IN_PROGRESS
        OPERATION_UNCERTAIN_ERROR_CODE -> BudgetMutationFailureDisposition.OPERATION_UNCERTAIN
        OPERATION_REJECTED_ERROR_CODE -> BudgetMutationFailureDisposition.OPERATION_REJECTED
        IDEMPOTENCY_KEY_REUSED_ERROR_CODE -> BudgetMutationFailureDisposition.IDEMPOTENCY_KEY_REUSED
        OPERATION_RESULT_UNAVAILABLE_ERROR_CODE -> BudgetMutationFailureDisposition.RESULT_UNAVAILABLE
        INVALID_REQUEST_ERROR_CODE, in moveRefusals.keys -> BudgetMutationFailureDisposition.INPUT_REJECTED
        else -> BudgetMutationFailureDisposition.REVIEW
    }

/** Which of Tandem's checks refused a category's Undo or a move on this device, or null when [errorCode] names none. */
internal fun budgetEditRefusal(errorCode: String?): UiText? = (categoryRestoreRefusals[errorCode] ?: moveRefusals[errorCode])?.let(::uiText)

/** Why Actual refused a queued edit: the specific reason when there is one, else what kind of edit failed. */
internal fun queuedMutationFailureMessage(
    kind: BudgetReorderKind,
    errorCode: String?,
): UiText = budgetEditRefusal(errorCode) ?: budgetMutationFailureMessage(kind)

private val categoryRestoreRefusals =
    mapOf(
        CATEGORY_RESTORE_CHANGED to Res.string.session_category_restore_changed,
        CATEGORY_RESTORE_NAME_TAKEN to Res.string.session_category_restore_name_taken,
        CATEGORY_RESTORE_UNAVAILABLE_ERROR_CODE to Res.string.session_category_restore_unavailable,
    )

private val moveRefusals =
    mapOf(
        MOVE_CATEGORY_MISSING to Res.string.session_move_category_missing,
        MOVE_OVER_LIMIT to Res.string.session_move_over_limit,
        MOVE_SOURCE_SHORT to Res.string.session_move_source_short,
        MOVE_TYPE_MISMATCH to Res.string.session_move_type_mismatch,
        MOVE_UNDER_LIMIT to Res.string.session_move_under_limit,
    )

internal fun budgetMutationFailureMessage(errorCode: String?): UiText =
    budgetEditRefusal(errorCode) ?: when (errorCode) {
        IDEMPOTENCY_KEY_REUSED_ERROR_CODE -> uiText(Res.string.session_mutation_idempotency_key_reused)
        OPERATION_IN_PROGRESS_ERROR_CODE -> uiText(Res.string.session_mutation_operation_in_progress)
        SEND_INTERRUPTED_ERROR_CODE -> uiText(Res.string.session_mutation_send_interrupted)
        OPERATION_UNCERTAIN_ERROR_CODE -> uiText(Res.string.session_mutation_operation_uncertain)
        OPERATION_REJECTED_ERROR_CODE -> uiText(Res.string.session_mutation_operation_rejected)
        OPERATION_RESULT_UNAVAILABLE_ERROR_CODE -> uiText(Res.string.session_saved_not_refreshed)
        INVALID_REQUEST_ERROR_CODE -> uiText(Res.string.session_mutation_invalid_request)
        in REPLACED_BUDGET_ERROR_CODES -> uiText(Res.string.session_mutation_budget_replaced)
        else -> uiText(Res.string.session_mutation_unexpected)
    }

internal fun budgetMutationFailureMessage(
    errorCode: String?,
    kind: BudgetReorderKind?,
    itemName: String?,
): UiText =
    when {
        errorCode == INVALID_REQUEST_ERROR_CODE && isBudgetOrderMutation(kind) -> {
            val name = itemName?.takeIf(String::isNotBlank)?.asUiText() ?: uiText(Res.string.session_mutation_this_item)
            uiText(Res.string.session_mutation_reorder_rejected, name)
        }

        errorCode == INVALID_REQUEST_ERROR_CODE && kind == BudgetReorderKind.SET_CATEGORY_AMOUNT -> {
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
): Boolean = errorCode == INVALID_REQUEST_ERROR_CODE && isBudgetOrderMutation(kind)

internal fun budgetMutationStatusLabel(status: String): StringResource =
    when (status) {
        CONFLICT_STATUS -> Res.string.sync_needs_review
        UNCERTAIN_STATUS -> Res.string.sync_uncertain_heading_unknown
        REJECTED_STATUS -> Res.string.sync_rejected_title
        QUEUED_STATUS -> Res.string.sync_uncertain_heading_queued
        SENDING_STATUS -> Res.string.sync_uncertain_heading_sending
        else -> Res.string.sync_mutation_pending
    }
