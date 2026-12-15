package app.tandemforactual.ui.core.session.schedules

import app.tandemforactual.data.store.cancelQueuedScheduleAction
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.RESTORE_ACTION
import app.tandemforactual.ui.core.session.recoverExpected

/**
 * Takes back a schedule's delete: one still waiting on this device is dropped, and one already sent is followed by a
 * restore that brings the schedule and its rule back with the same ids.
 */
internal suspend fun ScheduleActionController.undoScheduleDelete(
    budgetId: String,
    scheduleId: String,
    encryptionPassword: String?,
): Boolean {
    val waiting =
        pendingScheduleActionsFor(budgetId, scheduleId).lastOrNull { it.action == DELETE_ACTION && it.status == QUEUED_STATUS }
    val repository = host.repository
    val dropped =
        waiting != null &&
            repository != null &&
            recoverExpected({ repository.cancelQueuedScheduleAction(waiting.operationId) }) { false }
    if (!dropped) return manageBudgetSchedule(budgetId, scheduleId, RESTORE_ACTION, null, encryptionPassword)
    refreshScheduleActionQueue(budgetId)
    return true
}
