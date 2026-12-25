package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.store.CreatedRecordKind
import app.tandemforactual.data.store.remapPendingAccountReferences
import app.tandemforactual.data.store.remapPendingCategoryReferences
import app.tandemforactual.data.store.remapPendingPayeeReferences
import app.tandemforactual.data.store.rememberCreatedId
import app.tandemforactual.data.store.saveLocalPayee
import app.tandemforactual.ui.core.session.QueuedBudgetReorder

internal suspend fun BudgetEditQueue.remapCreatedIds(
    request: QueuedBudgetReorder,
    createdGroupIdAfterAction: String?,
    createdCategoryIdAfterAction: String?,
    createdPayeeIdAfterAction: String?,
    createdAccountIdAfterAction: String?,
) {
    if (createdGroupIdAfterAction != null) {
        host.repository?.rememberCreatedId(request.budgetId, CreatedRecordKind.GROUP, request.itemId, createdGroupIdAfterAction)
    }
    if (createdCategoryIdAfterAction != null) {
        host.repository?.remapPendingCategoryReferences(request.budgetId, request.itemId, createdCategoryIdAfterAction)
    }
    if (createdPayeeIdAfterAction != null) {
        host.repository?.remapPendingPayeeReferences(request.budgetId, request.itemId, createdPayeeIdAfterAction)
        host.schedules.refreshScheduleActionQueue(request.budgetId)
        host.schedules.retryQueuedScheduleActions()
        request.name?.let { host.repository?.saveLocalPayee(request.budgetId, createdPayeeIdAfterAction, it) }
    }
    if (createdAccountIdAfterAction != null) {
        host.repository?.remapPendingAccountReferences(request.budgetId, request.itemId, createdAccountIdAfterAction)
        edits.remapQueuedAccountReferences(request.operationId, request.itemId, createdAccountIdAfterAction)
        host.planning.moveAccountKind(request.budgetId, request.itemId, createdAccountIdAfterAction)
    }
}
