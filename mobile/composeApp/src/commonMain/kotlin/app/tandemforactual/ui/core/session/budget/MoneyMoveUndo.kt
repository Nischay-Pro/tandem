package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.budgetEditApplied
import app.tandemforactual.data.actual.MovedMoney
import app.tandemforactual.data.store.cancelQueuedBudgetMutation
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.FROM_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.MONTH_FIELD
import app.tandemforactual.ui.core.TO_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.parseQueuePayload
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.session.undoneMove
import app.tandemforactual.ui.core.session.withdraw
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.stringValue
import kotlinx.coroutines.sync.withLock

/**
 * Drops the move [moved] from the queue when it never left this device and is the budget's last waiting change, as if it
 * had never been made. False when it can't, so its undo has to follow it.
 */
internal suspend fun BudgetEditQueue.withdrawUnsentMove(
    budgetId: String,
    month: String,
    moved: MovedMoney,
): Boolean {
    val repository = host.repository
    if (repository == null || host.refuseWriteInReadOnlyMode() || !restoreBudgetReorderQueue()) return false
    return budgetQueuePersistenceMutex.withLock {
        val waiting = budgetReorderQueueState.moves.lastOrNull { it.budgetId == budgetId }?.takeIf { it.makes(month, moved) }
        val dropped =
            waiting != null &&
                recoverExpected({
                    val tries = repository.findWrite(waiting.operationId)?.attemptCount ?: 0
                    (tries == 0 || neverApplied(waiting)) && repository.cancelQueuedBudgetMutation(waiting.operationId)
                }) { false }
        if (waiting != null && dropped) {
            budgetReorderQueueState = budgetReorderQueueState.withdraw(waiting)
            recoverExpected({ persistBudgetReorderQueueNow(budgetReorderQueueState) }) { offerBudgetReorderQueueSaveRetry(it) }
        }
        dropped
    }
}

private fun QueuedBudgetReorder.makes(
    month: String,
    moved: MovedMoney,
): Boolean {
    val payload = payloadJson?.takeIf { kind == BudgetReorderKind.MOVE_BUDGET_MONEY }?.let(::parseQueuePayload) ?: return false
    return payload.undoneMove() == null &&
        payload.stringValue(MONTH_FIELD) == month &&
        payload.stringValue(FROM_CATEGORY_ID_FIELD) == moved.fromCategoryId &&
        payload.stringValue(TO_CATEGORY_ID_FIELD) == moved.toCategoryId &&
        payload.longValue(AMOUNT_MINOR_FIELD) == moved.amount
}

/** Whether the device's copy says a move Tandem tried to send was never applied; false when it can't tell. */
private suspend fun BudgetEditQueue.neverApplied(move: QueuedBudgetReorder): Boolean =
    try {
        !host.apiClient.budgetEditApplied(move.budgetId, move.operationId, move.encryptionPassword)
    } catch (_: TandemApiException) {
        false
    }
