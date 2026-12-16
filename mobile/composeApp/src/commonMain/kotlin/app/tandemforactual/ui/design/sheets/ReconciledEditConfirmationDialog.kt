@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reconciled_edit_cancel
import app.tandemforactual.ui.generated.resources.reconciled_edit_confirm
import app.tandemforactual.ui.generated.resources.reconciled_edit_message
import app.tandemforactual.ui.generated.resources.reconciled_edit_title
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ReconciledEditConfirmationDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
) {
    TandemChoiceDialog(visible, onDismissRequest) {
        SheetCard(
            spacing = TandemSpacing.small,
            header = {
                TandemModalHeader(
                    title = stringResource(Res.string.reconciled_edit_title),
                    titleSize = TandemTypography.cardTitle,
                    onClose = onDismissRequest,
                )
            },
            actions = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TandemActionButton(
                        stringResource(Res.string.reconciled_edit_cancel),
                        TandemActionButtonTone.NEUTRAL,
                        Modifier.weight(1f),
                        onClick = onDismissRequest,
                    )
                    TandemActionButton(
                        stringResource(Res.string.reconciled_edit_confirm),
                        TandemActionButtonTone.DESTRUCTIVE,
                        Modifier.weight(1f),
                        onClick = onConfirm,
                    )
                }
            },
        ) {
            BodyText(stringResource(Res.string.reconciled_edit_message))
        }
    }
}
