package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.store.cancelQueuedBudgetMutation
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.localStorageFailureMessage
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.session.withdraw
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_change_save_failed
import app.tandemforactual.ui.generated.resources.sync_try_again
import kotlinx.coroutines.sync.withLock

/**
 * Takes back the category delete queued as [deleteOperationId]: still waiting on this device, it's dropped; rejected by
 * Actual, there's nothing to undo; already sent, a restore follows that keeps the category hidden until it brings it
 * back exactly.
 */
internal suspend fun BudgetEditQueue.undoBudgetCategoryDelete(
    budgetId: String,
    categoryId: String,
    deleteOperationId: String,
    encryptionPassword: String?,
): Boolean {
    if (!restoreBudgetReorderQueue()) return false
    val repository = host.repository
    val dropped =
        repository != null &&
            budgetQueuePersistenceMutex.withLock {
                val waiting = budgetReorderQueueState.moves.firstOrNull { it.operationId == deleteOperationId } ?: return@withLock false
                if (!recoverExpected({ repository.cancelQueuedBudgetMutation(waiting.operationId) }) { false }) return@withLock false
                budgetReorderQueueState = budgetReorderQueueState.withdraw(waiting)
                recoverExpected({ persistBudgetReorderQueueNow(budgetReorderQueueState) }) { offerQueueSaveRetry(it) }
                true
            }
    if (dropped) return true
    val delete = repository?.let { recoverExpected({ it.findWrite(deleteOperationId) }) { null } }
    return delete?.status == REJECTED_STATUS || enqueueBudgetCategoryRestore(budgetId, categoryId, encryptionPassword)
}

private fun BudgetEditQueue.offerQueueSaveRetry(error: Exception) {
    host.feedback.setBudgetActionMessage(
        text = localStorageFailureMessage(error, uiText(Res.string.session_change_save_failed)),
        actionLabel = uiText(Res.string.sync_try_again),
        retryAction = { retryQueueSave() },
    )
}

private suspend fun BudgetEditQueue.retryQueueSave(): Boolean =
    recoverExpected({
        persistCurrentBudgetReorderQueue()
        host.feedback.clearBudgetActionMessage()
        true
    }) {
        offerQueueSaveRetry(it)
        false
    }
