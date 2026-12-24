@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.schedule_actions_wait_for_sync
import org.jetbrains.compose.resources.stringResource

/** Says why the buttons are off while a change to the schedule is still waiting. */
@Composable
internal fun ScheduleActionsWaitNotice(show: Boolean) {
    if (show) InlineMessage(stringResource(Res.string.schedule_actions_wait_for_sync), InlineMessageKind.INFO)
}
