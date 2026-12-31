package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.budgetEditSaved
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.markBudgetMutationUncertain
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.BUDGET_MUTATION_RECORD
import app.tandemforactual.ui.core.SEND_INTERRUPTED_ERROR_CODE
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.budgetMutationFailureMessage
import app.tandemforactual.ui.core.session.holdForReview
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
    val resend = request.copy(operationId = operation.operationId)
    return editSavedOnDevice(operation) == true && requeue(repository, resend, savedOnDevice = true)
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

/**
 * Stops [request] from going out when it was cut off mid-send and no copy can tell whether it was made, as sending it
 * could make the change twice.
 */
internal suspend fun BudgetEditQueue.holdCutOffEdit(request: QueuedBudgetReorder): Boolean {
    if (request.onlyRefreshes()) return false
    val repository = host.repository ?: return true
    val stored = repository.findWrite(request.operationId) ?: return true
    if (stored.lastErrorCode != SEND_INTERRUPTED_ERROR_CODE) return false
    val saved = editSavedOnDevice(stored)
    // Locked or swapped during the check: the row stays as it is, for the next unlock to recover.
    val swapped = host.repository !== repository
    if (!swapped && saved == null) {
        repository.markBudgetMutationUncertain(request.operationId, SEND_INTERRUPTED_ERROR_CODE)
        updateBudgetReorderQueue { it.holdForReview(request, budgetMutationFailureMessage(SEND_INTERRUPTED_ERROR_CODE)) }
        persistCurrentBudgetReorderQueue()
    }
    return swapped || saved == null
}

internal fun QueuedBudgetReorder.onlyRefreshes(): Boolean =
    refreshOnly ||
        kind in
        setOf(
            BudgetReorderKind.REFRESH_CATEGORY_GROUP_CREATE,
            BudgetReorderKind.REFRESH_CATEGORY_GROUP_RENAME,
            BudgetReorderKind.REFRESH_CATEGORY_CREATE,
            BudgetReorderKind.REFRESH_CATEGORY_RENAME,
        )
