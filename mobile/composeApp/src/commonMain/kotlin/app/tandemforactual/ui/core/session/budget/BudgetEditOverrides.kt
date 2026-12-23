package app.tandemforactual.ui.core.session.budget

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.queued.countedWhileWaiting
import app.tandemforactual.ui.core.BUDGET_MUTATION_RECORD
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.BudgetReorderStatus
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.budget.BudgetEditQueue
import app.tandemforactual.ui.core.session.budget.BudgetEdits
import app.tandemforactual.ui.core.session.movesFor
import app.tandemforactual.ui.core.session.statusFor

internal fun BudgetEditQueue.hasPendingTransactionDependency(budgetId: String): Boolean =
    budgetReorderQueue.moves.any {
        it.budgetId == budgetId &&
            it.kind in setOf(BudgetReorderKind.CREATE_CATEGORY, BudgetReorderKind.CREATE_PAYEE, BudgetReorderKind.CREATE_ACCOUNT)
    }

internal fun BudgetEditQueue.budgetReorderMovesFor(
    budgetId: String,
    scopeId: String,
): List<QueuedBudgetReorder> = budgetReorderQueue.movesFor(budgetId, scopeId)

internal fun BudgetEditQueue.budgetReorderStatus(
    budgetId: String,
    scopeId: String,
): BudgetReorderStatus = budgetReorderQueue.statusFor(budgetId, scopeId)

internal fun BudgetEditQueue.pendingBudgetMutationCount(budgetId: String): Int = budgetReorderQueue.moves.count { it.budgetId == budgetId }

internal fun BudgetEditQueue.pendingBudgetMutationsFor(budgetId: String): List<QueuedBudgetReorder> =
    budgetReorderQueue.moves.filter {
        it.budgetId ==
            budgetId
    }

/** [budgetId]'s waiting changes that figures include, as saved data counts them: all but reviewed ones not [countedWhileWaiting]. */
internal fun BudgetEditQueue.countedMutationsFor(budgetId: String): List<QueuedBudgetReorder> {
    val held =
        budgetMutationReviewsFor(budgetId).filterNot { countedWhileWaiting(it.status, it.action) }.mapTo(mutableSetOf()) { it.operationId }
    return pendingBudgetMutationsFor(budgetId).filterNot { it.operationId in held }
}

internal fun BudgetEditQueue.budgetMutationReviewsFor(budgetId: String): List<OutboxOperationEntity> =
    host.pendingWrites.filter {
        it.budgetId == budgetId &&
            it.recordType == BUDGET_MUTATION_RECORD &&
            it.status in setOf(UNCERTAIN_STATUS, CONFLICT_STATUS, REJECTED_STATUS)
    }

/** Whether [operationId] is being sent to Actual right now, so it can no longer be discarded. */
internal fun BudgetEditQueue.isSendingBudgetMutation(operationId: String): Boolean = sendingBudgetMutationOperationId == operationId

internal fun BudgetEditQueue.budgetMutationWaitingForConnection(move: QueuedBudgetReorder): Boolean =
    budgetReorderQueue.waitingForConnection && budgetReorderQueue.moves.firstOrNull() == move

internal fun BudgetEditQueue.budgetMutationsWaitingForConnection(budgetId: String): Boolean =
    budgetReorderQueue.waitingForConnection && budgetReorderQueue.moves.firstOrNull()?.budgetId == budgetId
