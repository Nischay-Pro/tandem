package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.discardWrite
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.SCHEDULE_ACTION_RECORD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.discardUnsentOperation
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.state.UNSYNCED_TRANSACTION_WRITE_STATUSES
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_discard_in_use
import app.tandemforactual.ui.generated.resources.session_discard_maybe_in_actual
import app.tandemforactual.ui.generated.resources.session_discard_started_syncing
import app.tandemforactual.ui.generated.resources.session_discard_verify_failed
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.StringResource

/** Why a budget change waiting to sync can't be discarded, with the message that says so. */
internal enum class WaitingDiscardBlock(
    val message: StringResource,
) {
    SENDING(Res.string.session_discard_started_syncing),

    /** The queue isn't loaded, or doesn't hold the change, so nothing it depends on can be checked. */
    UNVERIFIED(Res.string.session_discard_verify_failed),

    /** Tandem sent it before, or Actual applied it and Tandem only waits to refresh. */
    MAYBE_IN_ACTUAL(Res.string.session_discard_maybe_in_actual),

    /** Another pending change uses a category, group, payee or account it adds. */
    IN_USE(Res.string.session_discard_in_use),
}

private val refreshKinds =
    setOf(
        BudgetReorderKind.REFRESH_CATEGORY_GROUP_CREATE,
        BudgetReorderKind.REFRESH_CATEGORY_GROUP_RENAME,
        BudgetReorderKind.REFRESH_CATEGORY_CREATE,
        BudgetReorderKind.REFRESH_CATEGORY_RENAME,
    )

internal val recordCreateKinds =
    setOf(
        BudgetReorderKind.CREATE_CATEGORY_GROUP,
        BudgetReorderKind.CREATE_CATEGORY,
        BudgetReorderKind.CREATE_PAYEE,
        BudgetReorderKind.CREATE_ACCOUNT,
    )

/** Kinds whose order only lists every group as shown when they were queued; it's never sent. */
private val groupListKinds =
    setOf(
        BudgetReorderKind.CREATE_CATEGORY_GROUP,
        BudgetReorderKind.RENAME_CATEGORY_GROUP,
        BudgetReorderKind.DELETE_CATEGORY_GROUP,
    )

private val dependentRecordTypes = setOf(TRANSACTION_RECORD, SCHEDULE_ACTION_RECORD)

/** The waiting changes that discarding [operationId] takes out of the queue, itself first; none once it has left the queue. */
internal fun BudgetEditQueue.discardedWith(operationId: String): List<QueuedBudgetReorder> {
    val queue = budgetReorderQueue
    val move = queue.moves.firstOrNull { it.operationId == operationId } ?: return emptyList()
    val kept = queue.discardUnsentOperation(operationId).moves.toSet()
    return listOf(move) + queue.moves.filter { it != move && it !in kept }
}

/** Why waiting [operation] can't be discarded, checked against [pendingWrites]; null when it can. */
internal fun BudgetEditQueue.waitingDiscardBlock(
    operation: OutboxOperationEntity,
    pendingWrites: List<OutboxOperationEntity>,
): WaitingDiscardBlock? {
    val move = budgetReorderQueue.moves.firstOrNull { it.operationId == operation.operationId }
    return when {
        operation.status != QUEUED_STATUS || isSendingBudgetMutation(operation.operationId) -> WaitingDiscardBlock.SENDING
        !budgetQueueLoaded || move == null -> WaitingDiscardBlock.UNVERIFIED
        operation.attemptCount > 0 || takesAStartedChange(move, pendingWrites) -> WaitingDiscardBlock.MAYBE_IN_ACTUAL
        addsRecordUsedElsewhere(move, pendingWrites) -> WaitingDiscardBlock.IN_USE
        else -> null
    }
}

/**
 * Discards waiting [operationId] and the changes that depend on it, under the queue lock so the sender can't start it
 * in between; the reason it can't be discarded otherwise.
 */
internal suspend fun BudgetEditQueue.discardWaitingBudgetMutation(
    repository: LocalBudgetRepository,
    operationId: String,
): WaitingDiscardBlock? =
    budgetQueuePersistenceMutex.withLock {
        val operation = repository.findWrite(operationId) ?: return@withLock WaitingDiscardBlock.SENDING
        waitingDiscardBlock(operation, repository.readPendingWrites(operation.budgetId))?.let { return@withLock it }
        if (!recoverExpected({ repository.discardWrite(operationId).let { true } }) { false }) return@withLock WaitingDiscardBlock.SENDING
        budgetReorderQueueState = budgetReorderQueueState.discardUnsentOperation(operationId)
        recoverExpected({ persistBudgetReorderQueueNow(budgetReorderQueueState) }) { offerBudgetReorderQueueSaveRetry(it) }
        null
    }

private fun QueuedBudgetReorder.isRefresh(): Boolean = refreshOnly || kind in refreshKinds

/** Whether [move], or a change that would go with it, was sent before or only waits to refresh. */
private fun BudgetEditQueue.takesAStartedChange(
    move: QueuedBudgetReorder,
    pendingWrites: List<OutboxOperationEntity>,
): Boolean {
    val started = pendingWrites.filter { it.status != QUEUED_STATUS || it.attemptCount > 0 }.map { it.operationId }
    return discardedWith(move.operationId).any {
        it.isRefresh() || it.operationId in started || isSendingBudgetMutation(it.operationId)
    }
}

private fun BudgetEditQueue.addsRecordUsedElsewhere(
    move: QueuedBudgetReorder,
    pendingWrites: List<OutboxOperationEntity>,
): Boolean {
    val dropped = discardedWith(move.operationId)
    val added = dropped.filter { it.kind in recordCreateKinds }.map { it.itemId }
    if (added.isEmpty()) return false
    val keptMoves = budgetReorderQueue.moves.filter { it !in dropped }.map { it.references() }
    val writes =
        pendingWrites
            .filter {
                it.budgetId == move.budgetId && it.recordType in dependentRecordTypes &&
                    it.status in UNSYNCED_TRANSACTION_WRITE_STATUSES
            }.map { listOfNotNull(it.patchJson, it.optimisticJson).joinToString(" ") }
    return (keptMoves + writes).any { text -> added.any(text::contains) }
}

private fun QueuedBudgetReorder.references(): String =
    (
        listOfNotNull(itemId, targetId, parentGroupId, scopeId, payloadJson) +
            desiredOrder.takeUnless { kind in groupListKinds }.orEmpty() + baseOrder
    ).joinToString(" ")
