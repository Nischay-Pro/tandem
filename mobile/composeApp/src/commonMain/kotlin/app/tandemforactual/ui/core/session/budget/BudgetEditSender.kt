package app.tandemforactual.ui.core.session.budget
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.data.store.beginBudgetMutation
import app.tandemforactual.data.store.isLocked
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.budget.BudgetEditQueue
import app.tandemforactual.ui.core.session.budget.BudgetEdits
import app.tandemforactual.ui.core.session.budgetMutationFailureMessage
import app.tandemforactual.ui.core.session.failHead
import app.tandemforactual.ui.core.session.feedback.recordBudgetActionOutcome
import app.tandemforactual.ui.core.session.foldOrderDrafts
import app.tandemforactual.ui.core.session.hasOrderDraftsAtHead
import app.tandemforactual.ui.core.session.holdForReview
import app.tandemforactual.ui.core.session.isOrderDraft
import app.tandemforactual.ui.core.session.isWaitingForPassword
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock

/** Runs outside editor screens so leaving a route cannot cancel unsent reorder operations. */
internal suspend fun BudgetEditQueue.processQueuedBudgetReorders() {
    if (host.isSigningOut) return
    while (!host.isSigningOut && !restoreBudgetReorderQueue()) delay(1_000)
    if (host.isSigningOut) return
    var observedRetrySignal = budgetReorderRetrySignal
    while (true) {
        val request = snapshotFlow { budgetReorderQueue.moves.firstOrNull() }.first { it != null } ?: continue
        snapshotFlow { isCorrectingBudgetMutation }.first { !it }
        if (budgetReorderQueue.moves.firstOrNull() != request) continue
        if (request.isOrderDraft()) {
            if (!foldOrderDraftsWhenReady()) return
            continue
        }
        persistCurrentBudgetReorderQueue()
        if (request.isWaitingForPassword()) {
            val signal = observedRetrySignal
            snapshotFlow {
                budgetReorderRetrySignal != signal ||
                    budgetReorderQueue.moves.firstOrNull() != request ||
                    budgetReorderQueue.withSendableBudgetFirst() != null
            }.first { it }
            observedRetrySignal = budgetReorderRetrySignal
            moveSendableBudgetFirst()
            continue
        }
        if (budgetReorderQueue.waitingForConnection) {
            observedRetrySignal = snapshotFlow { budgetReorderRetrySignal }.first { it != observedRetrySignal }
            updateBudgetReorderQueue { it.resumeAfterConnection() }
        } else {
            observedRetrySignal = budgetReorderRetrySignal
        }
        if (host.writeLock.isLocked()) {
            updateBudgetReorderQueue { it.waitForConnection(request, uiText(Res.string.session_queue_waiting_read_only)) }
            while (host.writeLock.isLocked()) delay(READ_ONLY_RECHECK_MILLIS)
            updateBudgetReorderQueue { it.resumeAfterConnection() }
            continue
        }
        if (!host.isServerReachable || !host.apiClient.isAuthenticated) {
            updateBudgetReorderQueue { it.waitForConnection(request, uiText(Res.string.session_queue_waiting_connection)) }
            observedRetrySignal = snapshotFlow { budgetReorderRetrySignal }.first { it != observedRetrySignal }
            updateBudgetReorderQueue { it.resumeAfterConnection() }
            continue
        }
        if (host.missingServerFeature(request.kind) != null) {
            updateBudgetReorderQueue {
                it.waitForConnection(request, uiText(Res.string.session_queue_waiting_server_update))
            }
            observedRetrySignal = snapshotFlow { budgetReorderRetrySignal }.first { it != observedRetrySignal }
            updateBudgetReorderQueue { it.resumeAfterConnection() }
            continue
        }
        snapshotFlow { isCorrectingBudgetMutation || host.isPerformingBudgetAction || host.isSyncing }.first { !it }
        sendHeadIfStillFirst(request)
    }
}

private suspend fun BudgetEditQueue.moveSendableBudgetFirst() {
    val moved =
        budgetQueuePersistenceMutex.withLock {
            val next = budgetReorderQueueState.withSendableBudgetFirst() ?: return@withLock false
            budgetReorderQueueState = next
            true
        }
    if (moved) persistCurrentBudgetReorderQueue()
}

private suspend fun BudgetEditQueue.sendHeadIfStillFirst(queuedRequest: QueuedBudgetReorder) {
    budgetQueuePersistenceMutex.withLock {
        if (budgetReorderQueueState.moves.firstOrNull() != queuedRequest) return
        sendingBudgetMutationOperationId = queuedRequest.operationId
    }
    try {
        val request = if (queuedRequest.refreshBeforeSend) refreshBeforeSending(queuedRequest) ?: return else queuedRequest
        if (!beginBudgetMutationOrSettle(request)) return
        sendBudgetMutation(request)
    } finally {
        sendingBudgetMutationOperationId = null
    }
}

private suspend fun BudgetEditQueue.foldOrderDraftsWhenReady(): Boolean {
    awaitBudgetOrderFlush()
    if (host.isSigningOut) return false
    if (!budgetReorderQueue.hasOrderDraftsAtHead()) return true
    snapshotFlow { isPersistingBudgetMutation }.first { !it }
    try {
        budgetQueuePersistenceMutex.withLock {
            val folded = budgetReorderQueueState.foldOrderDrafts()
            persistBudgetReorderQueueNow(folded)
            budgetReorderQueueState = folded
        }
        orderDraftsHeldSinceEpochMs = null
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        delay(1_000)
    }
    return true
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
    try {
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
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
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
                "uncertain", "conflict", "rejected" -> budgetMutationFailureMessage(stored.lastErrorCode)
                "discarded", "committed" -> uiText(Res.string.session_change_no_longer_pending)
                else -> null
            }
        if (stateMessage != null) {
            updateBudgetReorderQueue { queue ->
                if (stored?.status in setOf("uncertain", "conflict")) {
                    queue.holdForReview(request, stateMessage)
                } else {
                    queue.failHead(request, stateMessage)
                }
            }
            persistCurrentBudgetReorderQueue()
        } else {
            delay(100)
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
                    val dispatched = dispatch(request)
                    createdCategoryGroupId = dispatched.categoryGroupId
                    createdCategoryId = dispatched.categoryId
                    createdPayeeId = dispatched.payeeId
                    createdAccountId = dispatched.accountId
                    dispatched.moved
                }
            }
        }
    if (host.budgetMutationQueuePersistence !== target) return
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
