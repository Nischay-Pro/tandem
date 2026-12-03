package app.tandemforactual.ui.core.session.schedules

import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_schedule_action_delete
import app.tandemforactual.ui.generated.resources.session_schedule_action_other
import app.tandemforactual.ui.generated.resources.session_schedule_status_conflict
import app.tandemforactual.ui.generated.resources.session_schedule_status_queued
import app.tandemforactual.ui.generated.resources.session_schedule_status_rejected
import app.tandemforactual.ui.generated.resources.session_schedule_status_sending
import app.tandemforactual.ui.generated.resources.session_schedule_status_sign_in
import app.tandemforactual.ui.generated.resources.session_schedule_status_uncertain
import app.tandemforactual.ui.generated.resources.session_undo
import app.tandemforactual.ui.generated.resources.sync_check_status
import app.tandemforactual.ui.generated.resources.sync_schedule_action_create
import app.tandemforactual.ui.generated.resources.sync_schedule_action_edit
import app.tandemforactual.ui.generated.resources.sync_schedule_action_post
import app.tandemforactual.ui.generated.resources.sync_schedule_action_skip
import app.tandemforactual.ui.generated.resources.sync_try_again
import org.jetbrains.compose.resources.StringResource

/** What a queued schedule action's status means, in words the person sees. */
internal fun scheduleActionStatusText(operation: OutboxOperationEntity): UiText {
    val actionLabel =
        when (operation.action) {
            "skip" -> uiText(Res.string.sync_schedule_action_skip)
            "post" -> uiText(Res.string.sync_schedule_action_post)
            "edit" -> uiText(Res.string.sync_schedule_action_edit)
            "create" -> uiText(Res.string.sync_schedule_action_create)
            "delete" -> uiText(Res.string.session_schedule_action_delete)
            else -> uiText(Res.string.session_schedule_action_other)
        }
    return when (operation.status) {
        "queued" -> {
            if (operation.lastErrorCode in setOf("invalid_device_credential", "sign_in_required", "sign_in_expired")) {
                uiText(Res.string.session_schedule_status_sign_in)
            } else {
                uiText(Res.string.session_schedule_status_queued, actionLabel)
            }
        }

        "sending" -> {
            uiText(Res.string.session_schedule_status_sending, actionLabel)
        }

        "uncertain" -> {
            uiText(Res.string.session_schedule_status_uncertain, actionLabel)
        }

        "conflict" -> {
            uiText(Res.string.session_schedule_status_conflict)
        }

        "rejected" -> {
            uiText(Res.string.session_schedule_status_rejected, actionLabel)
        }

        else -> {
            UiText.Plain("")
        }
    }
}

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
        operation.status == "uncertain" -> ScheduleStatusAction.CHECK_STATUS
        operation.status == "queued" && operation.attemptCount == 0 -> ScheduleStatusAction.UNDO
        operation.status == "queued" -> ScheduleStatusAction.RETRY
        else -> null
    }
