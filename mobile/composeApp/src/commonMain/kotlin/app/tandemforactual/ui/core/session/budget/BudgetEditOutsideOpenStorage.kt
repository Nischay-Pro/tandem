package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.store.createdRecordIds
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BudgetMutationQueuePersistence
import app.tandemforactual.ui.core.session.BudgetReorderQueueState
import app.tandemforactual.ui.core.session.LocalBudgetRepositoryMutationQueuePersistence
import app.tandemforactual.ui.core.session.localStorageFailureMessage
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.session.save
import app.tandemforactual.ui.core.session.withCreatedIds
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_change_save_failed

/**
 * An edit is only queued in storage of its own budget. Null when that's the storage open now; otherwise whether the edit
 * was saved: behind what waits in main storage, or not at all while its budget is locked, which the person is told.
 * Callers hold [BudgetEditQueue.budgetQueuePersistenceMutex].
 */
internal suspend fun BudgetEditQueue.persistOutsideOpenStorage(transform: (BudgetReorderQueueState) -> BudgetReorderQueueState): Boolean? {
    val budgetId = transform(BudgetReorderQueueState()).moves.firstOrNull()?.budgetId ?: return null
    val home = host.queueStorageFor(budgetId)
    return when {
        home === host.budgetMutationQueuePersistence -> {
            null
        }

        home == null -> {
            host.feedback.budgetActionMessage = uiText(Res.string.session_change_save_failed)
            false
        }

        else -> {
            appendToStoredQueue(home, transform)
        }
    }
}

private suspend fun BudgetEditQueue.appendToStoredQueue(
    storage: BudgetMutationQueuePersistence,
    transform: (BudgetReorderQueueState) -> BudgetReorderQueueState,
): Boolean =
    recoverExpected({
        val stored = storage.read().toQueueState()
        val created = (storage as? LocalBudgetRepositoryMutationQueuePersistence)?.repository?.createdRecordIds().orEmpty()
        val next = transform(stored).withEditTimes(stored, host.nowEpochMillis()).withCreatedIds(created, stored.moves)
        storage.save(next, host.nowEpochMillis())
        host.feedback.budgetActionMessage = null
        true
    }) { error ->
        host.feedback.budgetActionMessage = localStorageFailureMessage(error, uiText(Res.string.session_change_save_failed))
        false
    }
