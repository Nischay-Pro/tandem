package app.tandemforactual.ui.core.session.budget

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.OutboxOperationEntity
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

internal fun BudgetEditQueue.budgetMutationReviewsFor(budgetId: String): List<OutboxOperationEntity> =
    host.pendingWrites.filter {
        it.budgetId == budgetId &&
            it.recordType == "budget-mutation" &&
            it.status in setOf("uncertain", "conflict", "rejected")
    }

internal fun BudgetEditQueue.budgetMutationWaitingForConnection(move: QueuedBudgetReorder): Boolean =
    budgetReorderQueue.waitingForConnection && budgetReorderQueue.moves.firstOrNull() == move

internal fun BudgetEditQueue.budgetMutationsWaitingForConnection(budgetId: String): Boolean =
    budgetReorderQueue.waitingForConnection && budgetReorderQueue.moves.firstOrNull()?.budgetId == budgetId
