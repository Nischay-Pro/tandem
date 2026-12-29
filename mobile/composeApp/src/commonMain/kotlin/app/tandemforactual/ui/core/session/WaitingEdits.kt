package app.tandemforactual.ui.core.session

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.countWrites
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.SCHEDULE_ACTION_RECORD
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.session.budget.budgetMutationReviewsFor
import app.tandemforactual.ui.core.session.budget.pendingBudgetMutationsFor
import app.tandemforactual.ui.core.state.PlanningSyncStatus

/**
 * The edits of [budgetId] waiting to be sent, as a person counts them: one per edit made, never one per message Actual
 * stores for it. [writes] are the budget's saved edits; [extensionRecords] is how many Tandem extension records wait,
 * which only the open budget has. Every screen that says what is unsent counts through here.
 */
internal fun TandemMobileSession.waitingEditCount(
    budgetId: String,
    writes: List<OutboxOperationEntity> = pendingWrites,
    extensionRecords: Int = openExtensionRecords(),
): Int {
    val sendable = setOf(QUEUED_STATUS, SENDING_STATUS)
    val saved = writes.count { it.budgetId == budgetId && it.recordType in SENT_RECORDS && it.status in sendable }
    return waitingEditCountOf(budgetId, saved, extensionRecords)
}

/** The same count from how many saved edits wait, for a budget whose writes aren't held in memory. */
internal fun TandemMobileSession.waitingEditCountOf(
    budgetId: String,
    saved: Int,
    extensionRecords: Int,
): Int {
    val underReview = budgetQueue.budgetMutationReviewsFor(budgetId).mapTo(mutableSetOf()) { it.operationId }
    val moves = budgetQueue.pendingBudgetMutationsFor(budgetId).count { it.operationId !in underReview }
    // The copy's changes include the saved edits it has applied, so the larger of the two is taken, never their sum. An
    // edit whose outcome is unknown may be among them and already counts for review, but never takes the count to none.
    val uncertain = pendingWrites.count { it.budgetId == budgetId && it.recordType in SENT_RECORDS && it.status == UNCERTAIN_STATUS }
    val inCopy = unsentInCopy[budgetId] ?: 0
    val apart = (inCopy - uncertain).coerceAtLeast(minOf(inCopy, 1))
    return maxOf(saved + moves, apart) + extensionRecords
}

/** The edits of [budgetId] that Actual has set aside for a decision: unknown, conflicting or rejected ones. */
internal fun TandemMobileSession.reviewEditCount(budgetId: String): Int {
    val undecided = setOf(UNCERTAIN_STATUS, CONFLICT_STATUS, REJECTED_STATUS)
    val needingReview = pendingWrites.count { it.budgetId == budgetId && it.recordType in SENT_RECORDS && it.status in undecided }
    return needingReview + budgetQueue.budgetMutationReviewsFor(budgetId).size
}

/** The edits of [budgetId] that Actual hasn't taken: those waiting to send plus those that need a decision. */
internal fun TandemMobileSession.pendingEditCount(budgetId: String): Int = waitingEditCount(budgetId) + reviewEditCount(budgetId)

internal suspend fun LocalBudgetRepository.sentWriteCount(budgetId: String): Int =
    listOf(QUEUED_STATUS, SENDING_STATUS).sumOf { countWrites(budgetId, SENT_RECORDS.toList(), it) }

internal val SENT_RECORDS = setOf(TRANSACTION_RECORD, SCHEDULE_ACTION_RECORD)

/** The open budget's extension records waiting for extension sync, none while it is off. */
internal fun TandemMobileSession.openExtensionRecords(): Int =
    planning.pendingChanges
        .takeIf { planning.syncStatus != PlanningSyncStatus.OFF }
        .orEmpty()
        .size
