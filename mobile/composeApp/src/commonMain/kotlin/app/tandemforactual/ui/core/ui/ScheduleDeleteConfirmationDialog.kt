@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.schedule_delete
import app.tandemforactual.ui.generated.resources.schedule_delete_message
import app.tandemforactual.ui.generated.resources.schedule_delete_message_hidden
import app.tandemforactual.ui.generated.resources.schedule_delete_title
import app.tandemforactual.ui.generated.resources.schedule_deleting
import app.tandemforactual.ui.generated.resources.schedule_keep
import org.jetbrains.compose.resources.stringResource

/** Confirms deleting the selected schedule, showing any failure from the last attempt. */
@Composable
internal fun ScheduleDeleteConfirmationDialog(
    mobileSession: TandemMobileSession,
    selectedSchedule: LiveScheduleSummary,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.schedule_delete_title),
        message =
            mobileSession.budgetActionMessage?.resolve()
                ?: if (LocalMaskNames.current) {
                    stringResource(Res.string.schedule_delete_message_hidden, formatLiveDate(selectedSchedule.nextDate))
                } else {
                    stringResource(Res.string.schedule_delete_message, selectedSchedule.name)
                },
        messageKind = mobileSession.feedback.budgetActionMessageKind.takeIf { mobileSession.budgetActionMessage != null },
        messageActionLabel = mobileSession.feedback.budgetActionMessageActionLabel?.resolve(),
        onMessageAction =
            if (mobileSession.feedback.budgetActionMessageActionLabel ==
                null
            ) {
                null
            } else {
                mobileSession.feedback::retryBudgetAction
            },
        confirmLabel =
            stringResource(
                if (mobileSession.isPerformingBudgetAction) Res.string.schedule_deleting else Res.string.schedule_delete,
            ),
        dismissLabel = stringResource(Res.string.schedule_keep),
        enabled = !mobileSession.isPerformingBudgetAction,
        onDismissRequest = onDismissRequest,
        onConfirm = onConfirm,
    )
}
