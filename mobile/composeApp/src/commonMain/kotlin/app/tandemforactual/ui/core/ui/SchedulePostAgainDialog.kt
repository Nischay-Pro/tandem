@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.design.buttons.PrimaryButton
import app.tandemforactual.ui.design.buttons.SecondaryButton
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.schedule_post_again_cancel
import app.tandemforactual.ui.generated.resources.schedule_post_again_confirm
import app.tandemforactual.ui.generated.resources.schedule_post_again_message
import app.tandemforactual.ui.generated.resources.schedule_post_again_title
import org.jetbrains.compose.resources.stringResource

/** Asks before posting a schedule whose current date already has a transaction linked to it. */
@Composable
internal fun SchedulePostAgainDialog(
    visible: Boolean,
    schedule: LiveScheduleSummary,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
) {
    TandemChoiceDialog(visible, onDismissRequest) {
        SheetCard(
            spacing = TandemSpacing.small,
            header = {
                TandemModalHeader(
                    title = stringResource(Res.string.schedule_post_again_title),
                    titleSize = TandemTypography.cardTitle,
                    onClose = onDismissRequest,
                )
            },
            actions = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SecondaryButton(stringResource(Res.string.schedule_post_again_cancel), Modifier.weight(1f), onClick = onDismissRequest)
                    PrimaryButton(
                        stringResource(Res.string.schedule_post_again_confirm),
                        modifier = Modifier.weight(1f),
                        onClick = onConfirm,
                    )
                }
            },
        ) {
            BodyText(stringResource(Res.string.schedule_post_again_message, schedule.name, formatLiveDate(schedule.nextDate)))
        }
    }
}
