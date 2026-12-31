package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.budgetEditSaved
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.BUDGET_MUTATION_RECORD
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import kotlinx.coroutines.sync.withLock

/**
 * Looks again at the edits left unsure, once a sync shows the device's copy can answer. One the copy saved goes back in
 * the queue, where sending it only returns the saved outcome. One the copy doesn't have stays for review: the copy may
 * have been replaced since it was sent, and a replaced copy holds the edit without its mark, so sending it again could
 * apply it twice.
 */
internal suspend fun BudgetEditQueue.recheckUncertainEdits(budgetId: String) {
    val repository = host.repository ?: return
    val unsure =
        repository.readPendingWrites(budgetId).filter {
            it.recordType == BUDGET_MUTATION_RECORD && it.status == UNCERTAIN_STATUS
        }
    val requeued = unsure.count { sendMutex.withLock { requeueIfSaved(repository, it.operationId) } }
    if (requeued > 0) host.refreshPendingWrites(repository, budgetId)
}

private suspend fun BudgetEditQueue.requeueIfSaved(
    repository: LocalBudgetRepository,
    operationId: String,
): Boolean {
    val operation = repository.findWrite(operationId)?.takeIf { it.status == UNCERTAIN_STATUS } ?: return false
    val request = retryRequestFor(operation) ?: return false
    return editSavedOnDevice(operation) == true && requeue(repository, request.copy(operationId = operation.operationId))
}

/** Whether the device's copy saved [operation]'s edit, or null when there's no copy that can tell. */
internal suspend fun BudgetEditQueue.editSavedOnDevice(operation: OutboxOperationEntity): Boolean? =
    try {
        host.apiClient.budgetEditSaved(
            operation.budgetId,
            operation.operationId,
            host.scheduleActionEncryptionPasswords[operation.budgetId],
            operation.updatedAtEpochMs,
        )
    } catch (_: TandemApiException) {
        null
    }
