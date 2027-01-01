@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.planning.PendingPlanningChange
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.SCHEDULE_ACTION_RECORD
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.automation.HeldEntry
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.budgetMutationReviewsFor
import app.tandemforactual.ui.core.session.budget.pendingBudgetMutationsFor
import app.tandemforactual.ui.core.session.heldEntriesFor
import app.tandemforactual.ui.core.session.waitingEditCount
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.PlanningSyncStatus

/** The selected budget's sync work, split by what needs review and what is waiting to send. */
internal data class SyncCenterWork(
    val transactionsNeedingReview: List<OutboxOperationEntity>,
    val transactionsWaiting: List<OutboxOperationEntity>,
    val budgetMutations: List<QueuedBudgetReorder>,
    val budgetMutationReviews: List<OutboxOperationEntity>,
    val schedulesNeedingReview: List<OutboxOperationEntity>,
    val schedulesWaiting: List<OutboxOperationEntity>,
    /** Tandem extension records waiting for extension sync, while the server runs it. */
    val extensionWaiting: List<PendingPlanningChange>,
    /** May be more than the edits listed here: what the app saved itself counts too. */
    val waitingCount: Int = transactionsWaiting.size + budgetMutations.size + schedulesWaiting.size + extensionWaiting.size,
    /** Transactions automation saved while the budget was locked that couldn't be added. */
    val heldEntries: List<HeldEntry> = emptyList(),
) {
    val attentionCount = transactionsNeedingReview.size + budgetMutationReviews.size + schedulesNeedingReview.size + heldEntries.size

    /** Work still to send, including edits whose result is unknown: every sync checks those again. */
    val hasUnsentWork: Boolean
        get() = waitingCount > 0 || (transactionsNeedingReview + schedulesNeedingReview).any { it.status == UNCERTAIN_STATUS }
}

internal fun syncCenterWork(
    state: AppState,
    mobileSession: TandemMobileSession,
): SyncCenterWork {
    val transactionsNeedingReview =
        mobileSession.pendingWrites.filter {
            it.budgetId == state.selectedBudgetId &&
                it.recordType == TRANSACTION_RECORD &&
                it.status in setOf(CONFLICT_STATUS, UNCERTAIN_STATUS, REJECTED_STATUS)
        }
    val transactionsWaiting =
        mobileSession.pendingWrites.filter {
            it.budgetId == state.selectedBudgetId && it.recordType == TRANSACTION_RECORD &&
                it.status in setOf(QUEUED_STATUS, SENDING_STATUS)
        }
    val budgetMutationReviews = mobileSession.budgetQueue.budgetMutationReviewsFor(state.selectedBudgetId)
    val underReview = budgetMutationReviews.map { it.operationId }
    val budgetMutations =
        mobileSession.budgetQueue.pendingBudgetMutationsFor(state.selectedBudgetId).filterNot { it.operationId in underReview }
    val scheduleActions =
        mobileSession.pendingWrites.filter {
            it.budgetId == state.selectedBudgetId &&
                it.recordType == SCHEDULE_ACTION_RECORD &&
                it.status in setOf(QUEUED_STATUS, SENDING_STATUS, UNCERTAIN_STATUS, CONFLICT_STATUS, REJECTED_STATUS)
        }
    val schedulesNeedingReview = scheduleActions.filter { it.status in setOf(UNCERTAIN_STATUS, CONFLICT_STATUS, REJECTED_STATUS) }
    val schedulesWaiting = scheduleActions.filter { it.status in setOf(QUEUED_STATUS, SENDING_STATUS) }
    return SyncCenterWork(
        transactionsNeedingReview,
        transactionsWaiting,
        budgetMutations,
        budgetMutationReviews,
        schedulesNeedingReview,
        schedulesWaiting,
        mobileSession.planning.pendingChanges
            .takeIf { mobileSession.planning.syncStatus != PlanningSyncStatus.OFF }
            .orEmpty(),
        waitingCount = mobileSession.waitingEditCount(state.selectedBudgetId),
        heldEntries = mobileSession.heldEntriesFor(state.selectedBudgetId),
    )
}
