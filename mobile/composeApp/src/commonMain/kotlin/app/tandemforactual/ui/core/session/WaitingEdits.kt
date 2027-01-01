package app.tandemforactual.ui.core.session

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.countWrites
import app.tandemforactual.data.store.isDemoBudgetId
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
import app.tandemforactual.ui.core.state.UNSYNCED_TRANSACTION_WRITE_STATUSES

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
    val sent = writes.filter { it.budgetId == budgetId && it.recordType in SENT_RECORDS }
    val saved = sent.filter { it.status in sendable }
    val underReview = budgetQueue.budgetMutationReviewsFor(budgetId).mapTo(mutableSetOf()) { it.operationId }
    val moves = budgetQueue.pendingBudgetMutationsFor(budgetId).filter { it.operationId !in underReview }
    val missing = notInCopy[budgetId].orEmpty()
    val outside = saved.count { it.operationId in missing } + moves.count { it.operationId in missing }
    // An edit whose outcome is unknown may be among the copy's changes and already counts for review.
    val uncertain = sent.count { it.status == UNCERTAIN_STATUS }
    return unsentTotal(saved.size + moves.size, outside, unsentInCopy[budgetId] ?: 0, uncertain) + extensionRecords
}

/** How far the reads that could find an unsent edit have got. Only [DONE] lets a screen say none wait. */
internal enum class UnsentRead { UNDER_WAY, FAILED, DONE }

internal fun TandemMobileSession.unsentRead(budgetId: String): UnsentRead =
    when {
        budgetId.isBlank() || isDemoBudgetId(budgetId) -> UnsentRead.DONE
        !budgetQueue.budgetQueueLoaded -> UnsentRead.UNDER_WAY
        budgetId in unreadableCopies -> UnsentRead.FAILED
        budgetId in unsentInCopy -> UnsentRead.DONE
        else -> UnsentRead.UNDER_WAY
    }

/**
 * The copy's changes include the [queued] edits it has applied, so the larger of the two is taken, never their sum, and
 * the edits it doesn't hold, [outside] of it, are added. [uncertain] ones never take the copy's count to none.
 */
internal fun unsentTotal(
    queued: Int,
    outside: Int,
    inCopy: Int,
    uncertain: Int = 0,
): Int = maxOf(queued - outside, (inCopy - uncertain).coerceAtLeast(minOf(inCopy, 1))) + outside

/** The saved edits of [budgetId] in [stores] that Actual doesn't have yet. */
internal suspend fun unsyncedWriteCount(
    stores: List<LocalBudgetRepository>,
    budgetId: String,
): Int = stores.sumOf { store -> UNSYNCED_TRANSACTION_WRITE_STATUSES.sumOf { store.countWrites(budgetId, it) } }

/** The edits of [budgetId] that Actual has set aside for a decision: unknown, conflicting or rejected ones. */
internal fun TandemMobileSession.reviewEditCount(budgetId: String): Int {
    val undecided = setOf(UNCERTAIN_STATUS, CONFLICT_STATUS, REJECTED_STATUS)
    val needingReview = pendingWrites.count { it.budgetId == budgetId && it.recordType in SENT_RECORDS && it.status in undecided }
    return needingReview + budgetQueue.budgetMutationReviewsFor(budgetId).size + heldEntriesFor(budgetId).size
}

/** The edits of [budgetId] that Actual hasn't taken: those waiting to send plus those that need a decision. */
internal fun TandemMobileSession.pendingEditCount(budgetId: String): Int = waitingEditCount(budgetId) + reviewEditCount(budgetId)

internal val SENT_RECORDS = setOf(TRANSACTION_RECORD, SCHEDULE_ACTION_RECORD)

/** The open budget's extension records waiting for extension sync, none while it is off. */
internal fun TandemMobileSession.openExtensionRecords(): Int =
    planning.pendingChanges
        .takeIf { planning.syncStatus != PlanningSyncStatus.OFF }
        .orEmpty()
        .size
