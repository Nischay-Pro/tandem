package app.tandemforactual.ui.core.session.budget

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.data.actual.CHANGED_ON_ANOTHER_DEVICE
import app.tandemforactual.data.store.budgetMutationsRejectedWith
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.reasonFor
import app.tandemforactual.ui.core.DISCARDED_STATUS
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.SUPERSEDED_STATUS
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BudgetReorderQueueState
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.heldMoves
import app.tandemforactual.ui.core.session.stopForNewerChange
import app.tandemforactual.ui.core.session.takesBack
import app.tandemforactual.ui.core.session.withUnheldFirst
import app.tandemforactual.ui.core.session.withdraw
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_mutation_changed_elsewhere
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Lets the edits [request] doesn't concern go ahead of it, or waits until one can or the person has chosen. */
internal suspend fun BudgetEditQueue.awaitChoiceOrPassOver(
    request: QueuedBudgetReorder,
    observedRetrySignal: Int,
): Int {
    val closed =
        budgetReorderQueue.moves
            .map { it.budgetId }
            .distinct()
            .filter { it in host.replacedBudgets || host.writeLock.reasonFor(it) != null }
    val unheldFirst = { queue: BudgetReorderQueueState -> queue.withUnheldFirst { it.budgetId !in closed } }
    val changed =
        snapshotFlow {
            budgetReorderRetrySignal != observedRetrySignal ||
                budgetReorderQueue.moves.firstOrNull() != request ||
                request !in budgetReorderQueue.heldMoves() ||
                unheldFirst(budgetReorderQueue) != null
        }
    if (closed.isEmpty()) changed.first { it } else withTimeoutOrNull(CLOSED_BUDGET_RECHECK_MILLIS) { changed.first { it } }
    val observed = budgetReorderRetrySignal
    val moved =
        budgetQueuePersistenceMutex.withLock {
            val next = unheldFirst(budgetReorderQueueState)
            next?.let { budgetReorderQueueState = it }
            next != null
        }
    if (moved) persistCurrentBudgetReorderQueue()
    return observed
}

/** A budget that was read-only or replaced can open again without telling the queue. */
private const val CLOSED_BUDGET_RECHECK_MILLIS = 5 * MILLIS_PER_SECOND

/**
 * Settles [request] after another device's newer change stopped it: it waits for the person's choice, or goes quietly when
 * a later edit already answers that. Refreshes either way, to show the newer change.
 */
internal suspend fun BudgetEditQueue.settleStoppedByNewerChange(request: QueuedBudgetReorder) {
    val message = uiText(Res.string.session_mutation_changed_elsewhere)
    val waits =
        budgetQueuePersistenceMutex.withLock {
            budgetReorderQueueState = budgetReorderQueueState.stopForNewerChange(request, message)
            budgetReorderQueueState.awaitingChoice.any { it.operationId == request.operationId }
        }
    val stored = host.repository?.findWrite(request.operationId)?.status == REJECTED_STATUS
    persistCurrentBudgetReorderQueue(if (stored && !waits) setOf(request.operationId) else emptySet())
    host.withoutBudgetActionFeedback {
        host.synchronize(request.budgetId, request.encryptionPassword, retryQueuedBudgetMutations = false, background = true)
    }
    if (waits) clearBudgetReorderMessageAfterDelay(request.budgetId, request.scopeId, message)
}

/** The stopped edits still waiting for a choice from before Tandem was opened. */
internal suspend fun BudgetEditQueue.storedChoices(): List<QueuedBudgetReorder> =
    host.repository
        ?.budgetMutationsRejectedWith(CHANGED_ON_ANOTHER_DEVICE)
        .orEmpty()
        .mapNotNull { it.queuedMove() }

/**
 * [next] without the undos it adds for an edit that was stopped just before, so Actual's newer value stays. The undo of a
 * hold is two edits, and the first one already answers the choice.
 */
internal suspend fun BudgetEditQueue.withoutNeedlessUndos(next: BudgetReorderQueueState): BudgetReorderQueueState {
    val current = budgetReorderQueueState
    return (next.moves - current.moves.toSet())
        .filter { undo -> current.awaitingChoice.any(undo::takesBack) || takesBackAnAnsweredEdit(undo, current) }
        .fold(next) { queue, undo -> queue.withdraw(undo) }
}

private suspend fun BudgetEditQueue.takesBackAnAnsweredEdit(
    undo: QueuedBudgetReorder,
    current: BudgetReorderQueueState,
): Boolean {
    val undone = undo.undoes?.takeIf { id -> current.moves.none { it.operationId == id } } ?: return false
    return host.repository?.findWrite(undone)?.status in setOf(SUPERSEDED_STATUS, DISCARDED_STATUS)
}
