@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.sheets

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.design.buttons.ActionButtonRow
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.confirm_amount_edit
import app.tandemforactual.ui.generated.resources.confirm_amount_message
import app.tandemforactual.ui.generated.resources.confirm_amount_save
import app.tandemforactual.ui.generated.resources.confirm_amount_title
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AmountConfirmationDialog(
    visible: Boolean,
    formattedAmount: String,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
) {
    TandemChoiceDialog(visible, onDismissRequest) {
        SheetCard(
            spacing = TandemSpacing.small,
            header = {
                TandemModalHeader(
                    title = stringResource(Res.string.confirm_amount_title),
                    titleSize = TandemTypography.cardTitle,
                    onClose = onDismissRequest,
                )
            },
            actions = {
                ActionButtonRow {
                    TandemActionButton(
                        stringResource(Res.string.confirm_amount_edit),
                        TandemActionButtonTone.NEUTRAL,
                        Modifier.fillMaxWidth(),
                        onClick = onDismissRequest,
                    )
                    TandemActionButton(
                        stringResource(Res.string.confirm_amount_save),
                        TandemActionButtonTone.PRIMARY,
                        Modifier.fillMaxWidth(),
                        onClick = onConfirm,
                    )
                }
            },
        ) {
            BodyText(stringResource(Res.string.confirm_amount_message, formattedAmount))
        }
    }
}
