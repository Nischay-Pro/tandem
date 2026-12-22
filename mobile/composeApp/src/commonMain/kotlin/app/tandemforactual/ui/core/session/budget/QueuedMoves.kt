package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalBudgetMutationQueueSnapshot
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.decodeBudgetReorderQueue
import app.tandemforactual.ui.core.session.decodeBudgetReorderQueueOperationOrder
import app.tandemforactual.ui.core.session.orderBudgetMutationQueueItems

/** The saved budget changes in the order they were queued, each null when it can't be read. */
internal fun LocalBudgetMutationQueueSnapshot.queuedMoves(): List<QueuedBudgetReorder?> =
    orderBudgetMutationQueueItems(
        items = items,
        operationOrder = decodeBudgetReorderQueueOperationOrder(metadataJson),
        operationId = OutboxOperationEntity::operationId,
        createdAtEpochMs = OutboxOperationEntity::createdAtEpochMs,
    ).map(OutboxOperationEntity::queuedMove)

/** The budget change saved in this row, or null when it can't be read. */
internal fun OutboxOperationEntity.queuedMove(): QueuedBudgetReorder? =
    decodeBudgetReorderQueue(patchJson).moves.singleOrNull()?.copy(operationId = operationId)
