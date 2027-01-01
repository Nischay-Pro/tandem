package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.markSentAgainUnsure
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

/**
 * Sends an unsure edit again after a check that couldn't tell whether Actual has it, which only the person's tap on Send
 * again does. It happens once, under the send lock, so a sender still running finishes first.
 */
internal fun BudgetEditQueue.sendBudgetMutationAgain(operationId: String) {
    if (operationId !in cannotTellOperationIds || operationId in retryingOperationIds) return
    retryingOperationIds += operationId
    host.sessionScope.launch {
        try {
            sendAgainNow(operationId)
        } finally {
            retryingOperationIds -= operationId
        }
    }
}

private suspend fun BudgetEditQueue.sendAgainNow(operationId: String) {
    val repository = host.repository
    val readOnlyReason = host.writeLock.reason()
    if (readOnlyReason != null) host.reportReadOnly(readOnlyReason)
    val budgetId = if (repository != null && readOnlyReason == null) requeueUnderLock(repository, operationId) else null
    if (repository != null && budgetId != null) {
        cannotTellOperationIds -= operationId
        host.refreshPendingWrites(repository, budgetId)
        retryQueuedBudgetReorders()
    }
}

private suspend fun BudgetEditQueue.requeueUnderLock(
    repository: LocalBudgetRepository,
    operationId: String,
): String? =
    sendMutex.withLock {
        val operation = repository.findWrite(operationId)?.takeIf { it.status == UNCERTAIN_STATUS }
        val request = operation?.let { retryRequestFor(it) }
        operation?.budgetId?.takeIf {
            val queued = request != null && requeue(repository, request.copy(operationId = operationId))
            if (queued) repository.markSentAgainUnsure(operationId)
            queued
        }
    }
