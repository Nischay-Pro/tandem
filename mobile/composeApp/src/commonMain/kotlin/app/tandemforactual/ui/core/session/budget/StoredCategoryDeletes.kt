package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.counting.PendingCategoryDeletes
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalBudgetMutationQueueSnapshot
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.data.store.peekBudgetMutationQueue
import app.tandemforactual.ui.core.CATEGORY_GROUP_RECORD
import app.tandemforactual.ui.core.CATEGORY_RECORD
import app.tandemforactual.ui.core.session.BudgetReorderQueueState
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.decodeBudgetReorderQueue
import app.tandemforactual.ui.core.session.decodeBudgetReorderQueueOperationOrder
import app.tandemforactual.ui.core.session.enqueue
import app.tandemforactual.ui.core.session.orderBudgetMutationQueueItems
import app.tandemforactual.ui.core.state.pendingCategoryDeletesFor

/** The saved budget changes in the order they were queued, each null when it can't be read. */
internal fun LocalBudgetMutationQueueSnapshot.queuedMoves(): List<QueuedBudgetReorder?> =
    orderBudgetMutationQueueItems(
        items = items,
        operationOrder = decodeBudgetReorderQueueOperationOrder(metadataJson),
        operationId = OutboxOperationEntity::operationId,
        createdAtEpochMs = OutboxOperationEntity::createdAtEpochMs,
    ).map { operation ->
        decodeBudgetReorderQueue(operation.patchJson).moves.singleOrNull()?.copy(operationId = operation.operationId)
    }

/**
 * [budgetId]'s category and group deletes saved on this device and not yet synced, those being sent included, read as
 * the app's queue reads them, for readers outside the app's session such as Shortcuts and Siri.
 */
internal suspend fun LocalBudgetRepository.storedCategoryDeletes(budgetId: String): PendingCategoryDeletes {
    val snapshot = peekBudgetMutationQueue()
    val metadata = decodeBudgetReorderQueue(snapshot.metadataJson)
    return snapshot
        .queuedMoves()
        .filterNotNull()
        .fold(BudgetReorderQueueState()) { state, move -> state.enqueue(move) }
        .copy(categoryGroupIdAliases = metadata.categoryGroupIdAliases, categoryIdAliases = metadata.categoryIdAliases)
        .pendingCategoryDeletesFor(budgetId, findRecords(budgetId, CATEGORY_RECORD), findRecords(budgetId, CATEGORY_GROUP_RECORD))
}
