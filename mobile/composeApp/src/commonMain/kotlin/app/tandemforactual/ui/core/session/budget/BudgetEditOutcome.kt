package app.tandemforactual.ui.core.session.budget
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.actual.CHANGED_ON_ANOTHER_DEVICE
import app.tandemforactual.data.store.completeBudgetMutationAfterConfirmation
import app.tandemforactual.data.store.markBudgetMutationConflict
import app.tandemforactual.data.store.markBudgetMutationRejected
import app.tandemforactual.data.store.markBudgetMutationUncertain
import app.tandemforactual.data.store.remapPendingAccountReferences
import app.tandemforactual.data.store.remapPendingCategoryReferences
import app.tandemforactual.data.store.remapPendingPayeeReferences
import app.tandemforactual.data.store.returnBudgetMutationToQueue
import app.tandemforactual.data.store.saveLocalPayee
import app.tandemforactual.ui.core.GROUP_FIELD
import app.tandemforactual.ui.core.GROUP_ID_COLUMN
import app.tandemforactual.ui.core.OPERATION_REJECTED_ERROR_CODE
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BudgetMutationFailureDisposition
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.BudgetReorderQueueState
import app.tandemforactual.ui.core.session.HttpStatus
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.awaitCategoryCreateRefresh
import app.tandemforactual.ui.core.session.awaitCategoryGroupRefresh
import app.tandemforactual.ui.core.session.awaitRefresh
import app.tandemforactual.ui.core.session.budget.BudgetEditQueue
import app.tandemforactual.ui.core.session.budget.BudgetEdits
import app.tandemforactual.ui.core.session.budgetMutationFailureDisposition
import app.tandemforactual.ui.core.session.budgetMutationFailureMessage
import app.tandemforactual.ui.core.session.budgetMutationNeedsRefresh
import app.tandemforactual.ui.core.session.complete
import app.tandemforactual.ui.core.session.completeCategoryCreate
import app.tandemforactual.ui.core.session.completeCategoryGroupCreate
import app.tandemforactual.ui.core.session.failHeadAfterSend
import app.tandemforactual.ui.core.session.feedback.BudgetActionOutcome
import app.tandemforactual.ui.core.session.holdForReview
import app.tandemforactual.ui.core.session.isSignInFailureStatus
import app.tandemforactual.ui.core.session.queuedMutationFailureMessage
import app.tandemforactual.ui.core.session.recordWhileSending
import app.tandemforactual.ui.core.session.shouldCompleteBudgetMutationAfterOutcome
import app.tandemforactual.ui.core.session.waitForConnection
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_queue_added_waiting_refresh
import app.tandemforactual.ui.generated.resources.session_queue_created_waiting_refresh
import app.tandemforactual.ui.generated.resources.session_queue_renamed_waiting_refresh
import app.tandemforactual.ui.generated.resources.session_queue_saved_refreshing_category
import app.tandemforactual.ui.generated.resources.session_queue_saved_refreshing_group
import app.tandemforactual.ui.generated.resources.session_queue_saved_waiting_refresh
import app.tandemforactual.ui.generated.resources.session_queue_sign_in_to_send
import app.tandemforactual.ui.generated.resources.session_queue_waiting_connection_refresh
import app.tandemforactual.ui.generated.resources.session_queue_waiting_recovery

/** After an edit is sent: records the ids Actual gave anything new, marks the stored mutation, and moves the queue on. */
internal suspend fun BudgetEditQueue.settleAfterSend(
    request: QueuedBudgetReorder,
    moved: Boolean,
    isRefreshOnlyRequest: Boolean,
    actionOutcome: BudgetActionOutcome,
    createdCategoryGroupId: String?,
    createdCategoryId: String?,
    createdPayeeId: String?,
    createdAccountId: String?,
) {
    remapCreatedIds(request, createdCategoryId, createdPayeeId, createdAccountId)
    val outcome = recordStoredOutcome(request, moved, isRefreshOnlyRequest, actionOutcome)
    var settledAsCreatedRecord = false
    updateBudgetReorderQueue { queue ->
        createdRecordQueue(
            queue,
            request,
            moved,
            outcome.refreshFailed,
            createdCategoryGroupId,
            createdCategoryId,
            createdPayeeId,
            createdAccountId,
        )?.also { settledAsCreatedRecord = true } ?: queue
    }
    val heldForReplacedBudget = !outcome.refreshFailed && host.replacedBudgets.report(request.budgetId, actionOutcome.errorCode)
    if (!settledAsCreatedRecord && !heldForReplacedBudget) advanceQueueAfterSend(request, moved, outcome, actionOutcome)
    if (moved &&
        request.kind in
        setOf(
            BudgetReorderKind.CREATE_CATEGORY,
            BudgetReorderKind.REFRESH_CATEGORY_CREATE,
            BudgetReorderKind.CREATE_PAYEE,
            BudgetReorderKind.CREATE_ACCOUNT,
        ) &&
        !hasPendingTransactionDependency(request.budgetId)
    ) {
        host.synchronize(request.budgetId, request.encryptionPassword, background = true)
    }
}

private suspend fun BudgetEditQueue.remapCreatedIds(
    request: QueuedBudgetReorder,
    createdCategoryIdAfterAction: String?,
    createdPayeeIdAfterAction: String?,
    createdAccountIdAfterAction: String?,
) {
    if (createdCategoryIdAfterAction != null) {
        host.repository?.remapPendingCategoryReferences(request.budgetId, request.itemId, createdCategoryIdAfterAction)
    }
    if (createdPayeeIdAfterAction != null) {
        host.repository?.remapPendingPayeeReferences(request.budgetId, request.itemId, createdPayeeIdAfterAction)
        request.name?.let { host.repository?.saveLocalPayee(request.budgetId, createdPayeeIdAfterAction, it) }
    }
    if (createdAccountIdAfterAction != null) {
        host.repository?.remapPendingAccountReferences(request.budgetId, request.itemId, createdAccountIdAfterAction)
        edits.remapQueuedAccountReferences(request.operationId, request.itemId, createdAccountIdAfterAction)
        host.planning.moveAccountKind(request.budgetId, request.itemId, createdAccountIdAfterAction)
    }
}

private suspend fun BudgetEditQueue.recordStoredOutcome(
    request: QueuedBudgetReorder,
    moved: Boolean,
    isRefreshOnlyRequest: Boolean,
    actionOutcome: BudgetActionOutcome,
): BudgetSendOutcome {
    val refreshFailed = actionOutcome.appliedButRefreshFailed
    val operationOutcomeUncertain = actionOutcome.leftOutcomeUncertain()
    val operationResultUnavailable = budgetMutationNeedsRefresh(actionOutcome.errorCode)
    val resultRefreshSucceeded =
        operationResultUnavailable &&
            host.withoutBudgetActionFeedback {
                host.synchronize(
                    request.budgetId,
                    request.encryptionPassword,
                    retryQueuedBudgetMutations = false,
                    background = true,
                ) != null
            }
    val completed =
        shouldCompleteBudgetMutationAfterOutcome(
            mutationApplied = moved,
            refreshFailedAfterMutation = refreshFailed,
            resultUnavailable = operationResultUnavailable,
            resultRefreshSucceeded = resultRefreshSucceeded,
        )
    recordWhileSending { storeOutcome(request, completed, isRefreshOnlyRequest, actionOutcome) }
    return BudgetSendOutcome(refreshFailed, operationOutcomeUncertain, operationResultUnavailable, resultRefreshSucceeded)
}

private suspend fun BudgetEditQueue.storeOutcome(
    request: QueuedBudgetReorder,
    completed: Boolean,
    isRefreshOnlyRequest: Boolean,
    actionOutcome: BudgetActionOutcome,
) {
    if (completed) {
        host.repository?.completeBudgetMutationAfterConfirmation(request.operationId)
    } else if (actionOutcome.leftOutcomeUncertain()) {
        host.repository?.markBudgetMutationUncertain(
            request.operationId,
            actionOutcome.errorCode ?: "http-${actionOutcome.httpStatus}",
        )
    } else if (isRefreshOnlyRequest) {
        host.repository?.returnBudgetMutationToQueue(request.operationId, "refresh-unavailable")
    } else if (isSignInFailureStatus(actionOutcome.httpStatus)) {
        host.repository?.returnBudgetMutationToQueue(request.operationId, "sign-in-required")
    } else if (actionOutcome.errorCode == OPERATION_REJECTED_ERROR_CODE) {
        host.repository?.markBudgetMutationRejected(request.operationId, OPERATION_REJECTED_ERROR_CODE)
    } else if (actionOutcome.httpStatus == HttpStatus.CONFLICT) {
        host.repository?.markBudgetMutationConflict(request.operationId, actionOutcome.errorCode ?: "http-409")
    } else if (actionOutcome.shouldRetry || host.replacedBudgets.report(request.budgetId, actionOutcome.errorCode)) {
        host.repository?.returnBudgetMutationToQueue(request.operationId, actionOutcome.errorCode ?: "retry-later")
    } else {
        host.repository?.markBudgetMutationRejected(
            request.operationId,
            actionOutcome.errorCode ?: "local-validation",
        )
    }
}

/** Actual may or may not have applied the edit, so it has to be checked before anything else is sent. */
private fun BudgetActionOutcome.leftOutcomeUncertain(): Boolean =
    budgetMutationFailureDisposition(errorCode) in
        setOf(
            BudgetMutationFailureDisposition.OPERATION_IN_PROGRESS,
            BudgetMutationFailureDisposition.OPERATION_UNCERTAIN,
        ) ||
        httpStatus == HttpStatus.REQUEST_TIMEOUT ||
        httpStatus in HttpStatus.SERVER_ERROR

/** Next queue state for creates, renames and their refreshes, or null when the general rules apply. */
private fun BudgetEditQueue.createdRecordQueue(
    queue: BudgetReorderQueueState,
    request: QueuedBudgetReorder,
    moved: Boolean,
    refreshFailed: Boolean,
    createdCategoryGroupIdAfterAction: String?,
    createdCategoryIdAfterAction: String?,
    createdPayeeIdAfterAction: String?,
    createdAccountIdAfterAction: String?,
): BudgetReorderQueueState? =
    when {
        request.kind == BudgetReorderKind.CREATE_CATEGORY_GROUP -> {
            createdGroupQueue(queue, request, moved, refreshFailed, createdCategoryGroupIdAfterAction)
        }

        request.kind == BudgetReorderKind.CREATE_CATEGORY -> {
            createdCategoryQueue(queue, request, moved, refreshFailed, createdCategoryIdAfterAction)
        }

        request.kind == BudgetReorderKind.RENAME_CATEGORY_GROUP && refreshFailed -> {
            queue.awaitCategoryGroupRefresh(
                request,
                request.itemId,
                BudgetReorderKind.REFRESH_CATEGORY_GROUP_RENAME,
                uiText(Res.string.session_queue_renamed_waiting_refresh),
            )
        }

        request.kind == BudgetReorderKind.RENAME_CATEGORY && refreshFailed -> {
            queue.awaitRefresh(request, uiText(Res.string.session_queue_renamed_waiting_refresh))
        }

        request.kind == BudgetReorderKind.CREATE_PAYEE && createdPayeeIdAfterAction != null -> {
            queue.complete(request, refreshFailed, uiText(Res.string.session_queue_added_waiting_refresh))
        }

        request.kind != BudgetReorderKind.CREATE_ACCOUNT || createdAccountIdAfterAction == null -> {
            null
        }

        refreshFailed -> {
            queue.awaitRefresh(request, uiText(Res.string.session_queue_created_waiting_refresh))
        }

        else -> {
            queue.complete(request, refreshFailed = false, message = null)
        }
    }

private fun BudgetEditQueue.createdGroupQueue(
    queue: BudgetReorderQueueState,
    request: QueuedBudgetReorder,
    moved: Boolean,
    refreshFailed: Boolean,
    createdGroupId: String?,
): BudgetReorderQueueState? =
    when {
        refreshFailed && createdGroupId != null -> {
            queue.awaitCategoryGroupRefresh(
                request,
                createdGroupId,
                BudgetReorderKind.REFRESH_CATEGORY_GROUP_CREATE,
                uiText(Res.string.session_queue_created_waiting_refresh),
            )
        }

        moved && createdGroupId != null -> {
            queue.completeCategoryGroupCreate(request, createdGroupId)
        }

        !request.refreshOnly || !moved -> {
            null
        }

        else -> {
            val actualGroupId = host.categoryGroupRecords.firstOrNull { it.displayName == request.name }?.recordId
            if (actualGroupId != null) {
                queue.completeCategoryGroupCreate(request, actualGroupId)
            } else {
                queue.awaitRefresh(request, uiText(Res.string.session_queue_saved_refreshing_group))
            }
        }
    }

private fun BudgetEditQueue.createdCategoryQueue(
    queue: BudgetReorderQueueState,
    request: QueuedBudgetReorder,
    moved: Boolean,
    refreshFailed: Boolean,
    createdCategoryId: String?,
): BudgetReorderQueueState? =
    when {
        refreshFailed && createdCategoryId != null -> {
            queue.awaitCategoryCreateRefresh(
                request,
                createdCategoryId,
                uiText(Res.string.session_queue_created_waiting_refresh),
            )
        }

        moved && createdCategoryId != null -> {
            queue.completeCategoryCreate(request, createdCategoryId)
        }

        !request.refreshOnly || !moved -> {
            null
        }

        else -> {
            val actualCategoryId =
                host.categoryRecords
                    .firstOrNull { record ->
                        record.displayName == request.name &&
                            record.recordBody()?.let { body ->
                                body.stringValue(GROUP_FIELD) == request.parentGroupId ||
                                    body.stringValue(GROUP_ID_COLUMN) == request.parentGroupId
                            } == true
                    }?.recordId
            if (actualCategoryId != null) {
                queue.completeCategoryCreate(request, actualCategoryId)
            } else {
                queue.awaitRefresh(request, uiText(Res.string.session_queue_saved_refreshing_category))
            }
        }
    }

private suspend fun BudgetEditQueue.advanceQueueAfterSend(
    request: QueuedBudgetReorder,
    moved: Boolean,
    outcome: BudgetSendOutcome,
    actionOutcome: BudgetActionOutcome,
) {
    val (refreshFailed, operationOutcomeUncertain, operationResultUnavailable, resultRefreshSucceeded) = outcome
    if (refreshFailed) {
        // The mutation has already been accepted. Keep the optimistic
        // state and show its retryable refresh status in the queue;
        // the sync transport error belongs on the cloud indicator.
        updateBudgetReorderQueue { it.awaitRefresh(request, uiText(Res.string.session_queue_saved_waiting_refresh)) }
    } else if (operationResultUnavailable) {
        updateBudgetReorderQueue { queue ->
            if (resultRefreshSucceeded) {
                completeAppliedBudgetMutationAfterRefresh(queue, request)
            } else {
                queue.awaitRefresh(request, uiText(Res.string.session_queue_saved_waiting_refresh))
            }
        }
    } else if (operationOutcomeUncertain) {
        val message = budgetMutationFailureMessage(actionOutcome.errorCode)
        updateBudgetReorderQueue { it.holdForReview(request, message) }
    } else if (actionOutcome.httpStatus == HttpStatus.CONFLICT) {
        host.withoutBudgetActionFeedback {
            host.synchronize(
                request.budgetId,
                request.encryptionPassword,
                retryQueuedBudgetMutations = false,
                background = true,
            )
        }
        val message = budgetMutationFailureMessage(actionOutcome.errorCode)
        updateBudgetReorderQueue { it.failHeadAfterSend(request, message, actionOutcome.errorCode == OPERATION_REJECTED_ERROR_CODE) }
    } else if ((
            request.refreshOnly ||
                request.kind in
                setOf(
                    BudgetReorderKind.REFRESH_CATEGORY_GROUP_CREATE,
                    BudgetReorderKind.REFRESH_CATEGORY_GROUP_RENAME,
                    BudgetReorderKind.REFRESH_CATEGORY_CREATE,
                    BudgetReorderKind.REFRESH_CATEGORY_RENAME,
                )
        ) &&
        !moved
    ) {
        updateBudgetReorderQueue { it.waitForConnection(request, uiText(Res.string.session_queue_waiting_connection_refresh)) }
    } else if (moved) {
        updateBudgetReorderQueue { it.complete(request, refreshFailed, null) }
    } else if (isSignInFailureStatus(actionOutcome.httpStatus)) {
        updateBudgetReorderQueue { it.waitForConnection(request, uiText(Res.string.session_queue_sign_in_to_send)) }
    } else if (actionOutcome.shouldRetry || !host.isServerReachable || !host.apiClient.isAuthenticated) {
        updateBudgetReorderQueue { it.waitForConnection(request, uiText(Res.string.session_queue_waiting_recovery)) }
    } else {
        failRejected(request, actionOutcome)
    }
}

/**
 * Actual refused the edit. A refused restore also refreshes, since a delete with Undo already tapped skips its refresh, and
 * so does an edit another device's newer change stopped, to show that change.
 */
private suspend fun BudgetEditQueue.failRejected(
    request: QueuedBudgetReorder,
    actionOutcome: BudgetActionOutcome,
) {
    val failure = queuedMutationFailureMessage(request.kind, actionOutcome.errorCode)
    updateBudgetReorderQueue { it.failHeadAfterSend(request, failure, storedRejected = true) }
    if (request.kind == BudgetReorderKind.RESTORE_CATEGORY || actionOutcome.errorCode == CHANGED_ON_ANOTHER_DEVICE) {
        host.withoutBudgetActionFeedback {
            host.synchronize(request.budgetId, request.encryptionPassword, retryQueuedBudgetMutations = false, background = true)
        }
    }
    clearBudgetReorderMessageAfterDelay(request.budgetId, request.scopeId, failure)
}
