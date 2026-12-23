package app.tandemforactual.ui.core.session.schedules

import app.tandemforactual.data.actual.CHANGED_ON_ANOTHER_DEVICE
import app.tandemforactual.data.actual.SCHEDULE_RESTORE_CHANGED
import app.tandemforactual.data.actual.SCHEDULE_RESTORE_NAME_TAKEN
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.COMPLETE_ACTION
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.CREATE_ACTION
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.EDIT_ACTION
import app.tandemforactual.ui.core.INVALID_DEVICE_CREDENTIAL_ERROR_CODE
import app.tandemforactual.ui.core.POST_ACTION
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.RESTART_ACTION
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.SIGN_IN_EXPIRED_ERROR_CODE
import app.tandemforactual.ui.core.SIGN_IN_REQUIRED_ERROR_CODE
import app.tandemforactual.ui.core.SKIP_ACTION
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.UNPOST_ACTION
import app.tandemforactual.ui.core.UNSKIP_ACTION
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_schedule_action_delete
import app.tandemforactual.ui.generated.resources.session_schedule_action_other
import app.tandemforactual.ui.generated.resources.session_schedule_changed_elsewhere
import app.tandemforactual.ui.generated.resources.session_schedule_restore_changed
import app.tandemforactual.ui.generated.resources.session_schedule_restore_name_taken
import app.tandemforactual.ui.generated.resources.session_schedule_status_conflict
import app.tandemforactual.ui.generated.resources.session_schedule_status_queued
import app.tandemforactual.ui.generated.resources.session_schedule_status_rejected
import app.tandemforactual.ui.generated.resources.session_schedule_status_sending
import app.tandemforactual.ui.generated.resources.session_schedule_status_sign_in
import app.tandemforactual.ui.generated.resources.session_schedule_status_uncertain
import app.tandemforactual.ui.generated.resources.session_undo
import app.tandemforactual.ui.generated.resources.sync_check_status
import app.tandemforactual.ui.generated.resources.sync_schedule_action_complete
import app.tandemforactual.ui.generated.resources.sync_schedule_action_create
import app.tandemforactual.ui.generated.resources.sync_schedule_action_edit
import app.tandemforactual.ui.generated.resources.sync_schedule_action_post
import app.tandemforactual.ui.generated.resources.sync_schedule_action_restart
import app.tandemforactual.ui.generated.resources.sync_schedule_action_skip
import app.tandemforactual.ui.generated.resources.sync_schedule_action_unpost
import app.tandemforactual.ui.generated.resources.sync_schedule_action_unskip
import app.tandemforactual.ui.generated.resources.sync_try_again
import org.jetbrains.compose.resources.StringResource

private val scheduleActionLabels =
    mapOf(
        SKIP_ACTION to Res.string.sync_schedule_action_skip,
        POST_ACTION to Res.string.sync_schedule_action_post,
        UNPOST_ACTION to Res.string.sync_schedule_action_unpost,
        UNSKIP_ACTION to Res.string.sync_schedule_action_unskip,
        EDIT_ACTION to Res.string.sync_schedule_action_edit,
        CREATE_ACTION to Res.string.sync_schedule_action_create,
        DELETE_ACTION to Res.string.session_schedule_action_delete,
        COMPLETE_ACTION to Res.string.sync_schedule_action_complete,
        RESTART_ACTION to Res.string.sync_schedule_action_restart,
    )

/** What a queued schedule action's status means, in words the person sees. */
internal fun scheduleActionStatusText(operation: OutboxOperationEntity): UiText {
    val actionLabel = uiText(scheduleActionLabels[operation.action] ?: Res.string.session_schedule_action_other)
    return when (operation.status) {
        QUEUED_STATUS -> {
            if (operation.lastErrorCode in
                setOf(INVALID_DEVICE_CREDENTIAL_ERROR_CODE, SIGN_IN_REQUIRED_ERROR_CODE, SIGN_IN_EXPIRED_ERROR_CODE)
            ) {
                uiText(Res.string.session_schedule_status_sign_in)
            } else {
                uiText(Res.string.session_schedule_status_queued, actionLabel)
            }
        }

        SENDING_STATUS -> {
            uiText(Res.string.session_schedule_status_sending, actionLabel)
        }

        UNCERTAIN_STATUS -> {
            uiText(Res.string.session_schedule_status_uncertain, actionLabel)
        }

        CONFLICT_STATUS -> {
            uiText(Res.string.session_schedule_status_conflict)
        }

        REJECTED_STATUS -> {
            rejectedText(operation.lastErrorCode, actionLabel)
        }

        else -> {
            UiText.Plain("")
        }
    }
}

private fun rejectedText(
    errorCode: String?,
    actionLabel: UiText,
): UiText =
    when (errorCode) {
        CHANGED_ON_ANOTHER_DEVICE -> uiText(Res.string.session_schedule_changed_elsewhere)
        else -> scheduleRestoreRefusal(errorCode) ?: uiText(Res.string.session_schedule_status_rejected, actionLabel)
    }

/** Why a schedule's Undo was refused, or null when [errorCode] isn't one of its refusals. */
internal fun scheduleRestoreRefusal(errorCode: String?): UiText? = scheduleRestoreRefusals[errorCode]?.let(::uiText)

private val scheduleRestoreRefusals =
    mapOf(
        SCHEDULE_RESTORE_CHANGED to Res.string.session_schedule_restore_changed,
        SCHEDULE_RESTORE_NAME_TAKEN to Res.string.session_schedule_restore_name_taken,
    )

/** The step offered next to a queued schedule action's status. */
internal enum class ScheduleStatusAction(
    val label: StringResource,
) {
    CHECK_STATUS(Res.string.sync_check_status),
    UNDO(Res.string.session_undo),
    RETRY(Res.string.sync_try_again),
}

internal fun scheduleActionStatusAction(operation: OutboxOperationEntity): ScheduleStatusAction? =
    when {
        operation.status == UNCERTAIN_STATUS -> ScheduleStatusAction.CHECK_STATUS
        operation.status == QUEUED_STATUS && operation.attemptCount == 0 -> ScheduleStatusAction.UNDO
        operation.status == QUEUED_STATUS -> ScheduleStatusAction.RETRY
        else -> null
    }
