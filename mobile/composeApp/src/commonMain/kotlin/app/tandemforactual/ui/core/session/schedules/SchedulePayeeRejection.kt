package app.tandemforactual.ui.core.session.schedules

import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.markScheduleActionRejected
import app.tandemforactual.ui.core.PAYEE_NOT_CREATED
import app.tandemforactual.ui.core.QUEUED_STATUS

/** Ends the queued schedules that wait for a payee Actual refused to create, so they show as rejected and can be discarded. */
internal suspend fun ScheduleActionController.rejectActionsWaitingForPayee(
    repository: LocalBudgetRepository,
    budgetId: String,
    payeeId: String,
) {
    pendingScheduleActions
        .filter { it.budgetId == budgetId && it.status == QUEUED_STATUS && it.schedulePayeeId() == payeeId }
        .forEach { repository.markScheduleActionRejected(it.operationId, PAYEE_NOT_CREATED) }
    refreshScheduleActionQueue(budgetId)
}
