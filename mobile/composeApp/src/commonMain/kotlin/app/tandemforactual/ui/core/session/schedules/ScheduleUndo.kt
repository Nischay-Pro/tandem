package app.tandemforactual.ui.core.session.schedules

import app.tandemforactual.data.store.cancelQueuedScheduleAction
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.POST_ACTION
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.RESTORE_ACTION
import app.tandemforactual.ui.core.UNPOST_ACTION
import app.tandemforactual.ui.core.session.recoverExpected
import kotlinx.serialization.json.JsonObject

/**
 * Takes back a schedule's delete: one still waiting on this device is dropped, and one already sent is followed by a
 * restore that brings the schedule and its rule back with the same ids.
 */
internal suspend fun ScheduleActionController.undoScheduleDelete(
    budgetId: String,
    scheduleId: String,
    encryptionPassword: String?,
): Boolean =
    dropWaiting(budgetId, scheduleId, DELETE_ACTION) ||
        manageBudgetSchedule(budgetId, scheduleId, RESTORE_ACTION, null, encryptionPassword)

/**
 * Takes back a schedule's post: one still waiting on this device is dropped, and one already sent is followed by an
 * unpost that removes only the transaction the post added, named in [transaction], and returns the schedule to
 * [postedDate].
 */
internal suspend fun ScheduleActionController.undoSchedulePost(
    budgetId: String,
    scheduleId: String,
    postedDate: String,
    transaction: JsonObject,
    encryptionPassword: String?,
): Boolean =
    dropWaiting(budgetId, scheduleId, POST_ACTION) ||
        manageBudgetSchedule(budgetId, scheduleId, UNPOST_ACTION, null, encryptionPassword, transaction, expectedNextDate = postedDate)

private suspend fun ScheduleActionController.dropWaiting(
    budgetId: String,
    scheduleId: String,
    action: String,
): Boolean {
    val waiting = pendingScheduleActionsFor(budgetId, scheduleId).lastOrNull { it.action == action && it.status == QUEUED_STATUS }
    val repository = host.repository
    val dropped =
        waiting != null &&
            repository != null &&
            recoverExpected({ repository.cancelQueuedScheduleAction(waiting.operationId) }) { false }
    if (dropped) refreshScheduleActionQueue(budgetId)
    return dropped
}
