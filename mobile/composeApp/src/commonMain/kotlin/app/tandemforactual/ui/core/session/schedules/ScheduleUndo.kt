package app.tandemforactual.ui.core.session.schedules

import app.tandemforactual.data.store.cancelQueuedScheduleAction
import app.tandemforactual.data.store.discardWrite
import app.tandemforactual.ui.core.COMPLETE_ACTION
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.POST_ACTION
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.RESTART_ACTION
import app.tandemforactual.ui.core.RESTORE_ACTION
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.SKIP_ACTION
import app.tandemforactual.ui.core.UNPOST_ACTION
import app.tandemforactual.ui.core.UNSKIP_ACTION
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.session.waitsForNewerChoice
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

/**
 * Takes back a skip of [skippedDate]: one still waiting on this device is dropped, and one already sent is followed by
 * an unskip that returns the schedule to that date.
 */
internal suspend fun ScheduleActionController.undoScheduleSkip(
    budgetId: String,
    scheduleId: String,
    skippedDate: String,
    encryptionPassword: String?,
): Boolean =
    dropWaiting(budgetId, scheduleId, SKIP_ACTION) ||
        manageBudgetSchedule(budgetId, scheduleId, UNSKIP_ACTION, null, encryptionPassword, expectedNextDate = skippedDate)

/** Takes back completing a schedule, or [restarted] it: one still waiting is dropped, and one already sent is reversed. */
internal suspend fun ScheduleActionController.undoScheduleCompletion(
    budgetId: String,
    scheduleId: String,
    restarted: Boolean,
    encryptionPassword: String?,
): Boolean {
    val done = if (restarted) RESTART_ACTION else COMPLETE_ACTION
    val reverse = if (restarted) COMPLETE_ACTION else RESTART_ACTION
    return dropWaiting(budgetId, scheduleId, done) || manageBudgetSchedule(budgetId, scheduleId, reverse, null, encryptionPassword)
}

/** Whether [scheduleId]'s action is being sent to Actual, or the budget is refreshing, so its result isn't on screen yet. */
internal fun ScheduleActionController.isApplying(
    budgetId: String,
    scheduleId: String,
): Boolean = host.isSyncing || pendingScheduleActionsFor(budgetId, scheduleId).any { it.status == SENDING_STATUS }

private suspend fun ScheduleActionController.dropWaiting(
    budgetId: String,
    scheduleId: String,
    action: String,
): Boolean {
    val waiting =
        pendingScheduleActionsFor(budgetId, scheduleId).lastOrNull {
            it.action == action && (it.status == QUEUED_STATUS || it.waitsForNewerChoice())
        }
    val repository = host.repository
    val dropped =
        waiting != null &&
            repository != null &&
            recoverExpected({
                if (waiting.waitsForNewerChoice()) {
                    repository.discardWrite(waiting.operationId)
                    true
                } else {
                    repository.cancelQueuedScheduleAction(waiting.operationId)
                }
            }) { false }
    if (dropped) refreshScheduleActionQueue(budgetId)
    return dropped
}
