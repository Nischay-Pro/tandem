package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.completeBudgetMutationAfterConfirmation
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.BUDGET_MONTH_RECORD
import app.tandemforactual.ui.core.ENABLED_FIELD
import app.tandemforactual.ui.core.MONTH_FIELD
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.parseQueuePayload
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.budgetMonthCategoryCarryover
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_mutation_cannot_tell

/** After a check with Actual that worked: a carryover Actual already shows is done, any other unsure edit says so. */
internal suspend fun BudgetEditQueue.settleOrReportAfterCheck(
    localRepository: LocalBudgetRepository,
    operation: OutboxOperationEntity,
    request: QueuedBudgetReorder,
) {
    if (request.kind == BudgetReorderKind.SET_CATEGORY_CARRYOVER && settleCarryoverActualAlreadyHas(localRepository, operation, request)) {
        return
    }
    host.replacePendingWrites(localRepository.readPendingWrites(operation.budgetId))
    if (operation.operationId in reviewedOperationIds) {
        cannotTellOperationIds += operation.operationId
        host.reportTransactionWriteMessage(uiText(Res.string.sync_mutation_cannot_tell))
    }
}

private suspend fun BudgetEditQueue.settleCarryoverActualAlreadyHas(
    localRepository: LocalBudgetRepository,
    operation: OutboxOperationEntity,
    request: QueuedBudgetReorder,
): Boolean {
    val payload = request.payloadJson?.let(::parseQueuePayload)
    val monthId = payload?.stringValue(MONTH_FIELD)
    val desiredCarryover = payload?.booleanValue(ENABLED_FIELD)
    val refreshedMonth = monthId?.let { localRepository.findRecord(operation.budgetId, BUDGET_MONTH_RECORD, it) }
    val actualCarryover = budgetMonthCategoryCarryover(refreshedMonth?.remoteJson, request.itemId)
    val confirmed =
        desiredCarryover != null &&
            actualCarryover == desiredCarryover &&
            runCatching { localRepository.completeBudgetMutationAfterConfirmation(operation.operationId) }.isSuccess
    if (confirmed) {
        completeAppliedMutationInQueue(request.copy(operationId = operation.operationId))
        persistCurrentBudgetReorderQueue()
        host.replacePendingWrites(localRepository.readPendingWrites(operation.budgetId))
        retryQueuedBudgetReorders()
    }
    return confirmed
}
