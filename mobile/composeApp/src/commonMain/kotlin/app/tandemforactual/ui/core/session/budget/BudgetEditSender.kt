package app.tandemforactual.ui.core.session.budget
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.api.client.madeAt
import app.tandemforactual.data.store.beginBudgetMutation
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.reasonFor
import app.tandemforactual.data.store.serverReasonFor
import app.tandemforactual.ui.core.COMMITTED_STATUS
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.DISCARDED_STATUS
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import app.tandemforactual.ui.core.QUEUE_RESTORE_RETRY_MILLIS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.budget.BudgetEditQueue
import app.tandemforactual.ui.core.session.budgetMutationFailureMessage
import app.tandemforactual.ui.core.session.failHeadAfterSend
import app.tandemforactual.ui.core.session.feedback.recordBudgetActionOutcome
import app.tandemforactual.ui.core.session.foldOrderDrafts
import app.tandemforactual.ui.core.session.hasOrderDraftsAtHead
import app.tandemforactual.ui.core.session.heldMoves
import app.tandemforactual.ui.core.session.holdForReview
import app.tandemforactual.ui.core.session.isOrderDraft
import app.tandemforactual.ui.core.session.isWaitingForPassword
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.session.resumeAfterConnection
import app.tandemforactual.ui.core.session.waitForConnection
import app.tandemforactual.ui.core.session.withSendableBudgetFirst
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_change_no_longer_pending
import app.tandemforactual.ui.generated.resources.session_queue_refresh_save_failed
import app.tandemforactual.ui.generated.resources.session_queue_waiting_connection
import app.tandemforactual.ui.generated.resources.session_queue_waiting_read_only
import app.tandemforactual.ui.generated.resources.session_queue_waiting_refresh_retry
import app.tandemforactual.ui.generated.resources.session_queue_waiting_server_update
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock

/** Runs outside editor screens so leaving a route cannot cancel unsent reorder operations. */
internal suspend fun BudgetEditQueue.processQueuedBudgetReorders() {
    if (host.isSigningOut) return
    while (!host.isSigningOut && !restoreBudgetReorderQueue()) delay(QUEUE_RESTORE_RETRY_MILLIS)
    if (host.isSigningOut) return
    var observedRetrySignal = budgetReorderRetrySignal
    var running = true
    while (running) {
        val request = snapshotFlow { budgetReorderQueue.moves.firstOrNull() }.first { it != null }
        snapshotFlow { isCorrectingBudgetMutation }.first { !it }
        when {
            request == null || budgetReorderQueue.moves.firstOrNull() != request -> {}

            request.isOrderDraft() -> {
                running = foldOrderDraftsWhenReady()
            }

            request in budgetReorderQueue.heldMoves() -> {
                observedRetrySignal = awaitChoiceOrPassOver(request, observedRetrySignal)
            }

            else -> {
                persistCurrentBudgetReorderQueue()
                observedRetrySignal =
                    if (request.isWaitingForPassword() || request.budgetId in host.replacedBudgets) {
                        awaitSendableBudget(request, observedRetrySignal)
                    } else {
                        sendWhenReady(request, observedRetrySignal)
                    }
            }
        }
    }
}

private suspend fun BudgetEditQueue.awaitSendableBudget(
    request: QueuedBudgetReorder,
    observedRetrySignal: Int,
): Int {
    snapshotFlow {
        budgetReorderRetrySignal != observedRetrySignal ||
            budgetReorderQueue.moves.firstOrNull() != request ||
            budgetReorderQueue.withSendableBudgetFirst(host.replacedBudgets::contains) != null
    }.first { it }
    val observed = budgetReorderRetrySignal
    moveSendableBudgetFirst()
    return observed
}

private suspend fun BudgetEditQueue.sendWhenReady(
    request: QueuedBudgetReorder,
    observedRetrySignal: Int,
): Int {
    var observed =
        if (budgetReorderQueue.waitingForConnection) {
            snapshotFlow { budgetReorderRetrySignal }
                .first { it != observedRetrySignal }
                .also { updateBudgetReorderQueue { queue -> queue.resumeAfterConnection() } }
        } else {
            budgetReorderRetrySignal
        }
    val readOnly = host.writeLock.reasonFor(request.budgetId) != null
    if (readOnly && passOverBudgetElsewhere(request.budgetId)) return observed
    val waitReason =
        when {
            readOnly -> Res.string.session_queue_waiting_read_only
            !host.isServerReachable || !host.apiClient.isAuthenticated -> Res.string.session_queue_waiting_connection
            host.missingServerFeature(request.kind) != null -> Res.string.session_queue_waiting_server_update
            else -> null
        }
    if (waitReason == null) {
        snapshotFlow { isCorrectingBudgetMutation || host.isPerformingBudgetAction || host.isSyncing }.first { !it }
        sendMutex.withLock { sendHeadIfStillFirst(request) }
        return observed
    }
    updateBudgetReorderQueue { it.waitForConnection(request, uiText(waitReason)) }
    if (readOnly) {
        awaitWritable(request.budgetId)
    } else {
        observed = snapshotFlow { budgetReorderRetrySignal }.first { it != observed }
    }
    updateBudgetReorderQueue { it.resumeAfterConnection() }
    return observed
}

private suspend fun BudgetEditQueue.awaitWritable(budgetId: String) {
    while (host.writeLock.reasonFor(budgetId) != null && !passOverBudgetElsewhere(budgetId)) delay(READ_ONLY_RECHECK_MILLIS)
}

/** Puts a budget that can send first while [budgetId] is kept under another sign-in; false when that isn't so or none can. */
internal suspend fun BudgetEditQueue.passOverBudgetElsewhere(budgetId: String): Boolean {
    if (host.writeLock.serverReasonFor(budgetId) == null) return false
    val ready =
        budgetReorderQueue.moves
            .minus(budgetReorderQueue.heldMoves())
            .distinctBy { it.budgetId }
            .firstOrNull {
                !it.isWaitingForPassword() && it.budgetId !in host.replacedBudgets && host.writeLock.reasonFor(it.budgetId) == null
            }
            ?: return false
    budgetQueuePersistenceMutex.withLock {
        val (readyMoves, otherMoves) = budgetReorderQueueState.moves.partition { it.budgetId == ready.budgetId }
        budgetReorderQueueState = budgetReorderQueueState.copy(moves = readyMoves + otherMoves)
    }
    persistCurrentBudgetReorderQueue()
    return true
}

private suspend fun BudgetEditQueue.moveSendableBudgetFirst() {
    val moved =
        budgetQueuePersistenceMutex.withLock {
            val next = budgetReorderQueueState.withSendableBudgetFirst(host.replacedBudgets::contains) ?: return@withLock false
            budgetReorderQueueState = next
            true
        }
    if (moved) persistCurrentBudgetReorderQueue()
}

internal suspend fun BudgetEditQueue.sendHeadIfStillFirst(queuedRequest: QueuedBudgetReorder) {
    val stillFirst =
        budgetQueuePersistenceMutex.withLock {
            (budgetReorderQueueState.moves.firstOrNull() == queuedRequest).also { first ->
                if (first) sendingBudgetMutationOperationId = queuedRequest.operationId
            }
        }
    if (!stillFirst) return
    try {
        val request = if (queuedRequest.refreshBeforeSend) refreshBeforeSending(queuedRequest) else queuedRequest
        if (request != null && beginBudgetMutationOrSettle(request)) sendBudgetMutation(request)
    } finally {
        sendingBudgetMutationOperationId = null
    }
}

private suspend fun BudgetEditQueue.foldOrderDraftsWhenReady(): Boolean {
    awaitBudgetOrderFlush()
    val signingOut = host.isSigningOut
    if (!signingOut && budgetReorderQueue.hasOrderDraftsAtHead()) {
        snapshotFlow { isPersistingBudgetMutation }.first { !it }
        recoverExpected({
            budgetQueuePersistenceMutex.withLock {
                val folded = budgetReorderQueueState.foldOrderDrafts()
                persistBudgetReorderQueueNow(folded)
                budgetReorderQueueState = folded
            }
            orderDraftsHeldSinceEpochMs = null
        }) { delay(ORDER_FOLD_RETRY_MILLIS) }
    }
    return !signingOut
}

private suspend fun BudgetEditQueue.refreshBeforeSending(request: QueuedBudgetReorder): QueuedBudgetReorder? {
    val refreshed =
        host.synchronize(
            budgetId = request.budgetId,
            encryptionPassword = request.encryptionPassword,
            sendQueuedWrites = false,
            retryQueuedBudgetMutations = false,
            background = true,
        )
    if (refreshed == null) {
        updateBudgetReorderQueue {
            it.waitForConnection(request, uiText(Res.string.session_queue_waiting_refresh_retry))
        }
        persistCurrentBudgetReorderQueue()
        return null
    }
    val refreshedRequest = budgetReorderQueue.moves.firstOrNull { it.operationId == request.operationId } ?: return null
    val readyRequest = refreshedRequest.copy(refreshBeforeSend = false)
    val saved =
        recoverExpected({
            budgetQueuePersistenceMutex.withLock {
                val next =
                    budgetReorderQueueState.copy(
                        moves =
                            budgetReorderQueueState.moves.map { move ->
                                if (move.operationId == request.operationId) readyRequest else move
                            },
                    )
                persistBudgetReorderQueueNow(next)
                budgetReorderQueueState = next
            }
            true
        }) { false }
    if (!saved) {
        updateBudgetReorderQueue {
            it.waitForConnection(request, uiText(Res.string.session_queue_refresh_save_failed))
        }
        persistCurrentBudgetReorderQueue()
        return null
    }
    return readyRequest
}

private suspend fun BudgetEditQueue.beginBudgetMutationOrSettle(request: QueuedBudgetReorder): Boolean {
    var mutationStarted = host.repository?.beginBudgetMutation(request.operationId) == true
    if (!mutationStarted) {
        persistCurrentBudgetReorderQueue()
        mutationStarted = host.repository?.beginBudgetMutation(request.operationId) == true
    }
    if (!mutationStarted) {
        val stored = host.repository?.readPendingWrites(request.budgetId)?.firstOrNull { it.operationId == request.operationId }
        val stateMessage =
            when (stored?.status) {
                UNCERTAIN_STATUS, CONFLICT_STATUS, REJECTED_STATUS -> budgetMutationFailureMessage(stored.lastErrorCode)
                DISCARDED_STATUS, COMMITTED_STATUS -> uiText(Res.string.session_change_no_longer_pending)
                else -> null
            }
        if (stateMessage != null) {
            updateBudgetReorderQueue { queue ->
                if (stored?.status in setOf(UNCERTAIN_STATUS, CONFLICT_STATUS)) {
                    queue.holdForReview(request, stateMessage)
                } else {
                    queue.failHeadAfterSend(request, stateMessage, stored?.status == REJECTED_STATUS)
                }
            }
            persistCurrentBudgetReorderQueue()
        } else {
            delay(BEGIN_MUTATION_RETRY_MILLIS)
        }
        return false
    }
    return true
}

private suspend fun BudgetEditQueue.sendBudgetMutation(request: QueuedBudgetReorder) {
    val target = host.budgetMutationQueuePersistence
    var createdCategoryGroupId: String? = null
    var createdCategoryId: String? = null
    var createdPayeeId: String? = null
    var createdAccountId: String? = null
    val deletedCategories = deletedCategoriesOf(request)
    val isRefreshOnlyRequest =
        request.refreshOnly ||
            request.kind in
            setOf(
                BudgetReorderKind.REFRESH_CATEGORY_GROUP_CREATE,
                BudgetReorderKind.REFRESH_CATEGORY_GROUP_RENAME,
                BudgetReorderKind.REFRESH_CATEGORY_CREATE,
                BudgetReorderKind.REFRESH_CATEGORY_RENAME,
            )
    val (moved, actionOutcome) =
        recordBudgetActionOutcome {
            host.withoutBudgetActionFeedback {
                if (isRefreshOnlyRequest) {
                    host.synchronize(request.budgetId, request.encryptionPassword, background = true) != null
                } else {
                    // An import matches its rows against the budget as it is now, so it has nothing older to protect.
                    val editedAt = request.editedAtEpochMs.takeUnless { request.kind == BudgetReorderKind.IMPORT_STATEMENT }
                    val dispatched = madeAt(editedAt) { dispatch(request) }
                    createdCategoryGroupId = dispatched.categoryGroupId
                    createdCategoryId = dispatched.categoryId
                    createdPayeeId = dispatched.payeeId
                    createdAccountId = dispatched.accountId
                    dispatched.moved
                }
            }
        }
    if (host.budgetMutationQueuePersistence !== target) return
    if (moved) remapDeletedCategories(request, deletedCategories)
    settleAfterSend(
        request,
        moved,
        isRefreshOnlyRequest,
        actionOutcome,
        createdCategoryGroupId,
        createdCategoryId,
        createdPayeeId,
        createdAccountId,
    )
    persistCurrentBudgetReorderQueue()
}

private const val READ_ONLY_RECHECK_MILLIS = MILLIS_PER_SECOND

private const val ORDER_FOLD_RETRY_MILLIS = MILLIS_PER_SECOND

private const val BEGIN_MUTATION_RETRY_MILLIS = 100L
