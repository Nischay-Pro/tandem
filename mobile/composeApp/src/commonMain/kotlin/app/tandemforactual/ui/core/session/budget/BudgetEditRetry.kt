package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.completeBudgetMutationAfterConfirmation
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.retryBudgetMutationAfterReview
import app.tandemforactual.ui.core.BUDGET_MONTH_RECORD
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.ENABLED_FIELD
import app.tandemforactual.ui.core.MONTH_FIELD
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.budgetMutationNeedsRefresh
import app.tandemforactual.ui.core.session.budgetMutationRequestForRetry
import app.tandemforactual.ui.core.session.budgetMutationRequiresActualCheck
import app.tandemforactual.ui.core.session.budgetMutationRetryNeedsNewKey
import app.tandemforactual.ui.core.session.decodeBudgetReorderQueue
import app.tandemforactual.ui.core.session.enqueue
import app.tandemforactual.ui.core.session.enqueueChosen
import app.tandemforactual.ui.core.session.parseQueuePayload
import app.tandemforactual.ui.core.session.replaceOperationId
import app.tandemforactual.ui.core.session.resumeAfterConnection
import app.tandemforactual.ui.core.session.waitsForNewerChoice
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.budgetMonthCategoryCarryover
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_mutation_cannot_tell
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
            requeueWithNewKey(operation, request)
        } else {
            resumeAfterReview(localRepository, operation, request, operationId)
        }
    if (requeued) {
        host.replacePendingWrites(localRepository.readPendingWrites(operation.budgetId))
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
    completeAppliedMutationInQueue(request.copy(operationId = operation.operationId))
    persistCurrentBudgetReorderQueue()
    host.replacePendingWrites(localRepository.readPendingWrites(operation.budgetId))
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
            appliedOnDevice(operation) && requeue(localRepository, request.copy(operationId = operation.operationId))
        }
    if (settles) {
        host.replacePendingWrites(localRepository.readPendingWrites(operation.budgetId))
        retryQueuedBudgetReorders()
        return
    }
    val refreshed =
        host.synchronize(
            operation.budgetId,
            request.encryptionPassword,
            retryQueuedBudgetMutations = false,
        )
    if (refreshed != null) {
        if (request.kind == BudgetReorderKind.SET_CATEGORY_CARRYOVER) {
            val payload = request.payloadJson?.let(::parseQueuePayload)
            val monthId = payload?.stringValue(MONTH_FIELD)
            val desiredCarryover = payload?.booleanValue(ENABLED_FIELD)
            val refreshedMonth =
                monthId?.let { localRepository.findRecord(operation.budgetId, BUDGET_MONTH_RECORD, it) }
            val actualCarryover = budgetMonthCategoryCarryover(refreshedMonth?.remoteJson, request.itemId)
            if (desiredCarryover != null && actualCarryover == desiredCarryover) {
                val confirmedRequest = request.copy(operationId = operation.operationId)
                val confirmed =
                    runCatching {
                        localRepository.completeBudgetMutationAfterConfirmation(operation.operationId)
                    }.isSuccess
                if (confirmed) {
                    completeAppliedMutationInQueue(confirmedRequest)
                    persistCurrentBudgetReorderQueue()
                    host.replacePendingWrites(localRepository.readPendingWrites(operation.budgetId))
                    retryQueuedBudgetReorders()
                    return
                }
            }
        }
        host.replacePendingWrites(localRepository.readPendingWrites(operation.budgetId))
        if (operation.operationId in reviewedOperationIds) {
            cannotTellOperationIds += operation.operationId
            host.reportTransactionWriteMessage(uiText(Res.string.sync_mutation_cannot_tell))
        }
    }
}

/**
 * Sending a refused edit again is a new decision, so it counts as made now. One a newer change stopped is queued without a
 * connection too: when it's sent, it's compared again.
 */
private suspend fun BudgetEditQueue.requeueWithNewKey(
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
    budgetQueuePersistenceMutex.withLock {
        val current = budgetReorderQueueState
        val nextQueue =
            if (current.moves.any { it.operationId == operation.operationId }) {
                current.replaceOperationId(operation.operationId, replacementOperationId)
            } else {
                current.enqueueChosen(operation.operationId, replacement)
            }
        persistBudgetReorderQueueNow(nextQueue, setOf(operation.operationId))
        budgetReorderQueueState = nextQueue
    }
    return true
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
): Boolean {
    if (runCatching { localRepository.retryBudgetMutationAfterReview(request.operationId) }.isFailure) return false
    updateBudgetReorderQueue { queue ->
        if (queue.moves.none { it.operationId == request.operationId }) {
            queue.enqueue(request)
        } else {
            queue.resumeAfterConnection()
        }
    }
    persistCurrentBudgetReorderQueue()
    return true
}

private suspend fun BudgetEditQueue.completeAppliedMutationInQueue(request: QueuedBudgetReorder) {
    updateBudgetReorderQueue { queue ->
        val withRequest = if (queue.moves.none { it.operationId == request.operationId }) queue.enqueue(request) else queue
        completeAppliedBudgetMutationAfterRefresh(withRequest, request)
    }
}
