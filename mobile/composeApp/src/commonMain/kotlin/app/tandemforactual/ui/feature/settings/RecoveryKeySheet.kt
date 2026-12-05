@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import app.tandemforactual.ui.core.session.parseRecoveryKey
import app.tandemforactual.ui.design.buttons.SecondaryButton
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.recovery_key_detail
import app.tandemforactual.ui.generated.resources.recovery_key_from_other_device
import app.tandemforactual.ui.generated.resources.recovery_key_incomplete
import app.tandemforactual.ui.generated.resources.recovery_key_lost_device
import app.tandemforactual.ui.generated.resources.recovery_key_placeholder
import app.tandemforactual.ui.generated.resources.recovery_key_replace
import app.tandemforactual.ui.generated.resources.recovery_key_replace_warning
import app.tandemforactual.ui.generated.resources.recovery_key_title
import app.tandemforactual.ui.generated.resources.recovery_key_use
import org.jetbrains.compose.resources.stringResource

/** Shows this device's planning recovery key, or takes the one from a device that already shares planning records. */
@Composable
internal fun RecoveryKeySheet(
    visible: Boolean,
    recoveryKey: String,
    onUseKey: (ByteArray) -> Unit,
    onReplaceKey: () -> Unit,
    canReplace: Boolean,
    onDismiss: () -> Unit,
) {
    var confirmingReplace by remember(visible) { mutableStateOf(false) }
    val palette = tandemPalette
    var entered by remember(visible) { mutableStateOf("") }
    var error by remember(visible) { mutableStateOf<String?>(null) }
    val incompleteKey = stringResource(Res.string.recovery_key_incomplete)
    TandemTaskSheet(visible = visible, onDismissRequest = onDismiss, onDismissed = {}, secure = true) {
        SheetCard(
            header = {
                TandemModalHeader(stringResource(Res.string.recovery_key_title), onClose = onDismiss)
            },
        ) {
            Text(
                stringResource(Res.string.recovery_key_detail),
                color = palette.muted,
                fontSize = TandemTypography.compactBody,
            )
            Text(recoveryKey, color = palette.text, fontSize = TandemTypography.body, fontWeight = FontWeight.Medium)
            TextFieldCard(
                stringResource(Res.string.recovery_key_from_other_device),
                entered,
                { entered = it.take(80) },
                TextFieldOptions(
                    placeholder = stringResource(Res.string.recovery_key_placeholder),
                    keyboardOptions =
                        KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                        ),
                ),
            )
            error?.let { InlineMessage(it, InlineMessageKind.ERROR) }
            TandemActionButton(
                stringResource(Res.string.recovery_key_use),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                enabled = entered.isNotBlank(),
            ) {
                val key = parseRecoveryKey(entered)
                if (key == null) error = incompleteKey else onUseKey(key)
            }
            if (canReplace) ReplaceKeyAction(confirmingReplace, { confirmingReplace = true }, onReplaceKey)
        }
    }
}

/** Lost a device: replace the key after a confirmation that every other device will need the new one. */
@Composable
private fun ReplaceKeyAction(
    confirming: Boolean,
    onAsk: () -> Unit,
    onReplace: () -> Unit,
) {
    if (!confirming) {
        SecondaryButton(stringResource(Res.string.recovery_key_lost_device), Modifier.fillMaxWidth(), onClick = onAsk)
        return
    }
    InlineMessage(
        stringResource(Res.string.recovery_key_replace_warning),
        InlineMessageKind.WARNING,
    )
    TandemActionButton(
        stringResource(Res.string.recovery_key_replace),
        TandemActionButtonTone.DESTRUCTIVE,
        Modifier.fillMaxWidth(),
        onClick = onReplace,
    )
}
