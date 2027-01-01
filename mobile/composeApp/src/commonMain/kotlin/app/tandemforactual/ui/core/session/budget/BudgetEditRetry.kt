package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.completeBudgetMutationAfterConfirmation
import app.tandemforactual.data.store.retryBudgetMutationAfterReview
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.budgetMutationNeedsRefresh
import app.tandemforactual.ui.core.session.budgetMutationRequestForRetry
import app.tandemforactual.ui.core.session.budgetMutationRequiresActualCheck
import app.tandemforactual.ui.core.session.budgetMutationRetryNeedsNewKey
import app.tandemforactual.ui.core.session.decodeBudgetReorderQueue
import app.tandemforactual.ui.core.session.enqueue
import app.tandemforactual.ui.core.session.enqueueChosen
import app.tandemforactual.ui.core.session.replaceOperationId
import app.tandemforactual.ui.core.session.resumeAfterConnection
import app.tandemforactual.ui.core.session.waitsForNewerChoice
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sync_failed
import kotlin.uuid.Uuid
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

internal fun BudgetEditQueue.retryBudgetMutation(operationId: String) {
    if (isCorrectingBudgetMutation || operationId in retryingOperationIds) return
    retryingOperationIds += operationId
    host.sessionScope.launch {
        try {
            retryBudgetMutationNow(operationId)
        } finally {
            retryingOperationIds -= operationId
        }
    }
}

private suspend fun BudgetEditQueue.retryBudgetMutationNow(operationId: String) {
    val readOnlyReason = host.writeLock.reason()
    if (readOnlyReason == null) retryStoredMutation(operationId) else host.reportReadOnly(readOnlyReason)
}

private suspend fun BudgetEditQueue.retryStoredMutation(operationId: String) {
    val localRepository = host.repository ?: return
    val operation = host.pendingWrites.firstOrNull { it.operationId == operationId } ?: return
    val request = retryRequestFor(operation) ?: return
    when {
        budgetMutationNeedsRefresh(operation.lastErrorCode) -> completeAfterRefresh(localRepository, operation, request)
        budgetMutationRequiresActualCheck(operation.lastErrorCode) -> confirmWithActual(localRepository, operation, request)
        else -> requeueAndRetry(localRepository, operation, request, operationId)
    }
}

private suspend fun BudgetEditQueue.requeueAndRetry(
    localRepository: LocalBudgetRepository,
    operation: OutboxOperationEntity,
    request: QueuedBudgetReorder,
    operationId: String,
) {
    val requeued =
        if (budgetMutationRetryNeedsNewKey(operation.lastErrorCode)) {
            requeueWithNewKey(localRepository, operation, request)
        } else {
            resumeAfterReview(localRepository, operation, request, operationId)
        }
    if (requeued) {
        host.refreshPendingWrites(localRepository, operation.budgetId)
        retryQueuedBudgetReorders()
    }
}

internal fun BudgetEditQueue.retryRequestFor(operation: OutboxOperationEntity): QueuedBudgetReorder? =
    decodeBudgetReorderQueue(operation.patchJson)
        .moves
        .singleOrNull()
        ?.let { move ->
            if (move.encryptionPassword == null) {
                move.copy(encryptionPassword = host.scheduleActionEncryptionPasswords[operation.budgetId])
            } else {
                move
            }
        }

private suspend fun BudgetEditQueue.completeAfterRefresh(
    localRepository: LocalBudgetRepository,
    operation: OutboxOperationEntity,
    request: QueuedBudgetReorder,
) {
    val refreshed =
        host.synchronize(
            operation.budgetId,
            request.encryptionPassword,
            retryQueuedBudgetMutations = false,
        )
    if (refreshed == null) return
    runCatching { localRepository.completeBudgetMutationAfterConfirmation(operation.operationId) }
        .getOrNull() ?: return
    // The queue of storage opened meanwhile isn't the one this edit was confirmed in.
    if (host.repository === localRepository) completeAppliedMutationInQueue(request.copy(operationId = operation.operationId))
    persistCurrentBudgetReorderQueue()
    host.refreshPendingWrites(localRepository, operation.budgetId)
    retryQueuedBudgetReorders()
}

private suspend fun BudgetEditQueue.confirmWithActual(
    localRepository: LocalBudgetRepository,
    operation: OutboxOperationEntity,
    request: QueuedBudgetReorder,
) {
    // Sending it again only returns the outcome this device saved, unless the copy is replaced in between.
    val settles =
        sendMutex.withLock {
            editSavedOnDevice(operation) == true &&
                requeue(localRepository, request.copy(operationId = operation.operationId), savedOnDevice = true)
        }
    if (settles) {
        host.refreshPendingWrites(localRepository, operation.budgetId)
        retryQueuedBudgetReorders()
        return
    }
    val refreshed =
        host.synchronize(
            operation.budgetId,
            request.encryptionPassword,
            retryQueuedBudgetMutations = false,
        )
    if (refreshed == null) {
        host.reportTransactionWriteMessage(host.syncError ?: uiText(Res.string.session_sync_failed))
    } else {
        settleOrReportAfterCheck(localRepository, operation, request)
    }
}

/**
 * Sending a refused edit again is a new decision, so it counts as made now. One a newer change stopped is queued without a
 * connection too: when it's sent, it's compared again.
 */
private suspend fun BudgetEditQueue.requeueWithNewKey(
    localRepository: LocalBudgetRepository,
    operation: OutboxOperationEntity,
    request: QueuedBudgetReorder,
): Boolean {
    if (operation.status !in setOf(CONFLICT_STATUS, REJECTED_STATUS)) return false
    val refreshed =
        operation.waitsForNewerChoice() ||
            host.synchronize(operation.budgetId, request.encryptionPassword, retryQueuedBudgetMutations = false) != null
    if (!refreshed) return false
    val replacementOperationId = Uuid.random().toString()
    val replacement =
        budgetMutationRequestForRetry(
            request,
            operation.lastErrorCode,
            replacementOperationId,
        )?.copy(editedAtEpochMs = host.nowEpochMillis()) ?: return false
    return budgetQueuePersistenceMutex.withLock {
        val current = budgetReorderQueueState
        val nextQueue =
            if (current.moves.any { it.operationId == operation.operationId }) {
                current.replaceOperationId(operation.operationId, replacementOperationId)
            } else {
                current.enqueueChosen(operation.operationId, replacement)
            }
        // Storage opened since [operation] was read has its own queue, which the replacement doesn't belong in.
        host.repository === localRepository && persistBudgetReorderQueueNow(nextQueue, setOf(operation.operationId))
    }
}

private suspend fun BudgetEditQueue.resumeAfterReview(
    localRepository: LocalBudgetRepository,
    operation: OutboxOperationEntity,
    request: QueuedBudgetReorder,
    operationId: String,
): Boolean {
    val retryRequest =
        budgetMutationRequestForRetry(
            request,
            operation.lastErrorCode,
            operation.operationId,
        ) ?: return false
    return requeue(localRepository, retryRequest.copy(operationId = operationId))
}

/** Puts a reviewed [request] back in the queue under the same operation id, so one already applied isn't applied again. */
internal suspend fun BudgetEditQueue.requeue(
    localRepository: LocalBudgetRepository,
    request: QueuedBudgetReorder,
    savedOnDevice: Boolean = false,
): Boolean {
    val queued = runCatching { localRepository.retryBudgetMutationAfterReview(request.operationId, savedOnDevice) }
    if (queued.isFailure) return false
    updateBudgetReorderQueue { queue ->
        when {
            // The queue of storage opened meanwhile; [request] stays queued where it was read from.
            host.repository !== localRepository -> queue

            queue.moves.none { it.operationId == request.operationId } -> queue.enqueue(request)

            else -> queue.resumeAfterConnection()
        }
    }
    persistCurrentBudgetReorderQueue()
    return true
}

internal suspend fun BudgetEditQueue.completeAppliedMutationInQueue(request: QueuedBudgetReorder) {
    updateBudgetReorderQueue { queue ->
        val withRequest = if (queue.moves.none { it.operationId == request.operationId }) queue.enqueue(request) else queue
        completeAppliedBudgetMutationAfterRefresh(withRequest, request)
    }
}
