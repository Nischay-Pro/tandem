package app.tandemforactual.ui.core.session.budget

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.budgetEditApplied
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.cancelQueuedBudgetMutation
import app.tandemforactual.data.store.discardWrite
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.ui.core.DISCARDED_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.SUPERSEDED_STATUS
import app.tandemforactual.ui.core.session.EditIdentity
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.buildsOn
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.session.withdraw
import app.tandemforactual.ui.core.session.withoutChoice
import kotlinx.coroutines.sync.withLock

/**
 * Undoes the budget edit queued as [operationId]. One Actual never got is taken back here, so nothing is sent: it's still
 * waiting, or it was refused, also when a newer change from another device stopped it. Otherwise [reverse] queues an edit
 * that puts back what was there.
 */
internal suspend fun BudgetEditQueue.undoEdit(
    budgetId: String,
    operationId: String,
    reverse: suspend (EditIdentity) -> Boolean,
): Boolean = takeBack(budgetId, operationId) || reverse(EditIdentity(undoes = operationId))

private suspend fun BudgetEditQueue.takeBack(
    budgetId: String,
    operationId: String,
): Boolean {
    val repository = host.repository
    if (repository == null || host.refuseWriteInReadOnlyMode() || !restoreBudgetReorderQueue()) return false
    val taken =
        budgetQueuePersistenceMutex.withLock {
            val moves = budgetReorderQueueState.moves.filter { it.budgetId == budgetId }
            val waiting = moves.firstOrNull { it.operationId == operationId }
            when {
                waiting == null -> dropRefused(repository, operationId)
                isSendingBudgetMutation(operationId) -> false
                moves.dropWhile { it != waiting }.drop(1).any { it.buildsOn(waiting) } -> false
                else -> withdrawNeverSent(repository, waiting)
            }
        }
    if (taken) retryQueuedBudgetReorders()
    return taken
}

private suspend fun BudgetEditQueue.dropRefused(
    repository: LocalBudgetRepository,
    operationId: String,
): Boolean =
    recoverExpected({
        when (repository.findWrite(operationId)?.status) {
            REJECTED_STATUS -> {
                repository.discardWrite(operationId)
                budgetReorderQueueState = budgetReorderQueueState.withoutChoice(operationId)
                true
            }

            SUPERSEDED_STATUS, DISCARDED_STATUS -> {
                true
            }

            else -> {
                false
            }
        }
    }) { false }

private suspend fun BudgetEditQueue.withdrawNeverSent(
    repository: LocalBudgetRepository,
    waiting: QueuedBudgetReorder,
): Boolean {
    val dropped =
        recoverExpected({
            repository.cancelQueuedBudgetMutation(waiting.operationId) ||
                (neverApplied(waiting) && repository.discardWrite(waiting.operationId).status == DISCARDED_STATUS)
        }) { false }
    if (dropped) {
        budgetReorderQueueState = budgetReorderQueueState.withdraw(waiting)
        recoverExpected({ persistBudgetReorderQueueNow(budgetReorderQueueState) }) { offerBudgetReorderQueueSaveRetry(it) }
    }
    return dropped
}

/** Whether the device's copy says an edit Tandem tried to send was never applied; false when it can't tell. */
private suspend fun BudgetEditQueue.neverApplied(edit: QueuedBudgetReorder): Boolean =
    try {
        !host.apiClient.budgetEditApplied(edit.budgetId, edit.operationId, edit.encryptionPassword)
    } catch (_: TandemApiException) {
        false
    }
