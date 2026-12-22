@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.schedule_left_to_actual
import org.jetbrains.compose.resources.stringResource

/** Why a schedule set to be added automatically isn't, and how to add it, when Tandem can't read its rule. */
@Composable
internal fun ScheduleLeftToActualNotice(schedule: LiveScheduleSummary) {
    if (schedule.leftToActual) InlineMessage(stringResource(Res.string.schedule_left_to_actual), InlineMessageKind.WARNING)
}
