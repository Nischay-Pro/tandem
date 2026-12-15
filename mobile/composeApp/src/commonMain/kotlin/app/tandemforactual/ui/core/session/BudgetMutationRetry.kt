package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.INVALID_REQUEST_ERROR_CODE

internal fun budgetMutationRetryNeedsNewKey(errorCode: String?): Boolean =
    budgetMutationFailureDisposition(errorCode) in
        setOf(
            BudgetMutationFailureDisposition.OPERATION_REJECTED,
            BudgetMutationFailureDisposition.IDEMPOTENCY_KEY_REUSED,
            BudgetMutationFailureDisposition.INPUT_REJECTED,
        )

internal fun budgetMutationCanRetry(errorCode: String?): Boolean =
    budgetMutationFailureDisposition(errorCode) in
        setOf(
            BudgetMutationFailureDisposition.OPERATION_IN_PROGRESS,
            BudgetMutationFailureDisposition.SEND_INTERRUPTED,
            BudgetMutationFailureDisposition.OPERATION_REJECTED,
            BudgetMutationFailureDisposition.IDEMPOTENCY_KEY_REUSED,
            BudgetMutationFailureDisposition.INPUT_REJECTED,
        )

internal fun budgetMutationRequiresActualCheck(errorCode: String?): Boolean =
    budgetMutationFailureDisposition(errorCode) in
        setOf(
            BudgetMutationFailureDisposition.OPERATION_UNCERTAIN,
            BudgetMutationFailureDisposition.REVIEW,
        )

/** Returns null when replay is unsafe or the result must be refreshed first. */
internal fun budgetMutationRequestForRetry(
    request: QueuedBudgetReorder,
    errorCode: String?,
    replacementOperationId: String,
): QueuedBudgetReorder? =
    when (budgetMutationFailureDisposition(errorCode)) {
        BudgetMutationFailureDisposition.OPERATION_IN_PROGRESS,
        BudgetMutationFailureDisposition.SEND_INTERRUPTED,
        -> request

        BudgetMutationFailureDisposition.OPERATION_REJECTED,
        BudgetMutationFailureDisposition.IDEMPOTENCY_KEY_REUSED,
        BudgetMutationFailureDisposition.INPUT_REJECTED,
        -> request.copy(operationId = replacementOperationId)

        BudgetMutationFailureDisposition.OPERATION_UNCERTAIN,
        BudgetMutationFailureDisposition.RESULT_UNAVAILABLE,
        BudgetMutationFailureDisposition.REVIEW,
        -> null
    }

internal fun budgetMutationNeedsRefresh(errorCode: String?): Boolean =
    budgetMutationFailureDisposition(errorCode) == BudgetMutationFailureDisposition.RESULT_UNAVAILABLE

internal fun shouldCompleteBudgetMutationAfterOutcome(
    mutationApplied: Boolean,
    refreshFailedAfterMutation: Boolean,
    resultUnavailable: Boolean,
    resultRefreshSucceeded: Boolean,
): Boolean =
    mutationApplied ||
        refreshFailedAfterMutation ||
        (resultUnavailable && resultRefreshSucceeded)

/** True when Tandem's own checks stopped the change on this device, so Actual never saw it. */
internal fun isRefusedOnDevice(errorCode: String?): Boolean =
    errorCode == INVALID_REQUEST_ERROR_CODE || budgetEditRefusal(errorCode) != null
