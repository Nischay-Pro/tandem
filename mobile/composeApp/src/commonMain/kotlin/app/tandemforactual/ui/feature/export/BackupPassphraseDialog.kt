@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.export

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.FieldErrorMessage
import app.tandemforactual.ui.design.sheets.SheetActions
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_open_again
import app.tandemforactual.ui.generated.resources.backup_open_encrypted_detail
import app.tandemforactual.ui.generated.resources.backup_open_title
import app.tandemforactual.ui.generated.resources.backup_passphrase
import app.tandemforactual.ui.generated.resources.setup_open
import org.jetbrains.compose.resources.stringResource

/** Asks for the passphrase an encrypted backup file was made with, to open it. */
@Composable
internal fun BackupPassphraseDialog(
    visible: Boolean,
    error: UiText?,
    opening: Boolean,
    again: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    var passphrase by remember(visible) { mutableStateOf("") }
    TandemChoiceDialog(visible = visible, onDismissRequest = onDismiss) {
        SheetCard(
            header = {
                TandemModalHeader(stringResource(Res.string.backup_open_title), onClose = onDismiss)
            },
            actions = {
                SheetActions(
                    label = stringResource(Res.string.setup_open),
                    onClick = { onSubmit(passphrase) },
                    enabled = passphrase.isNotEmpty(),
                    loading = opening,
                )
            },
        ) {
            BodyText(stringResource(Res.string.backup_open_encrypted_detail))
            if (again) BodyText(stringResource(Res.string.backup_open_again))
            TextFieldCard(
                stringResource(Res.string.backup_passphrase),
                passphrase,
                { passphrase = it },
                TextFieldOptions(isSecret = true, onSubmit = { if (passphrase.isNotEmpty()) onSubmit(passphrase) }),
            )
            FieldErrorMessage(error?.resolve())
        }
    }
}
