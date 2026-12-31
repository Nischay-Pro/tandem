@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import app.tandemforactual.ui.core.session.fittingRecoveryKey
import app.tandemforactual.ui.core.session.parseRecoveryKey
import app.tandemforactual.ui.core.session.planning.PlanningController
import app.tandemforactual.ui.core.ui.LockedRecoveryKey
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.ConfirmedDestructiveButton
import app.tandemforactual.ui.design.sheets.DestructiveConfirmation
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.recovery_key_after_sync
import app.tandemforactual.ui.generated.resources.recovery_key_detail
import app.tandemforactual.ui.generated.resources.recovery_key_from_other_device
import app.tandemforactual.ui.generated.resources.recovery_key_incomplete
import app.tandemforactual.ui.generated.resources.recovery_key_lost_device
import app.tandemforactual.ui.generated.resources.recovery_key_needed
import app.tandemforactual.ui.generated.resources.recovery_key_placeholder
import app.tandemforactual.ui.generated.resources.recovery_key_replace
import app.tandemforactual.ui.generated.resources.recovery_key_replace_warning
import app.tandemforactual.ui.generated.resources.recovery_key_scan
import app.tandemforactual.ui.generated.resources.recovery_key_title
import app.tandemforactual.ui.generated.resources.recovery_key_use
import app.tandemforactual.ui.generated.resources.setup_cancel
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ScanQrCode
import org.jetbrains.compose.resources.stringResource

/** Shows this device's planning recovery key, or takes the one from a device that already shares planning records. */
@Composable
internal fun RecoveryKeySheet(
    visible: Boolean,
    recoveryKey: String?,
    needsKey: Boolean,
    onUseKey: (ByteArray) -> Unit,
    onScan: () -> Unit,
    onReplaceKey: () -> Unit,
    canReplace: Boolean,
    appLockOn: Boolean,
    onDismiss: () -> Unit,
) {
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
            RecoveryKeyText(recoveryKey, needsKey, appLockOn, visible)
            TextFieldCard(
                stringResource(Res.string.recovery_key_from_other_device),
                entered,
                { entered = it.take(MAX_ENTERED_KEY_LENGTH) },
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
            TandemActionButton(
                stringResource(Res.string.recovery_key_scan),
                TandemActionButtonTone.NEUTRAL,
                Modifier.fillMaxWidth(),
                icon = Lucide.ScanQrCode,
                onClick = onScan,
            )
            if (canReplace) ReplaceKeyButton(onReplaceKey)
        }
    }
}

/** This device's recovery key in groups, behind the app lock check when the app lock is on, or why there is none to show. */
@Composable
private fun RecoveryKeyText(
    recoveryKey: String?,
    needsKey: Boolean,
    appLockOn: Boolean,
    visible: Boolean,
) {
    if (recoveryKey == null) {
        val why = if (needsKey) Res.string.recovery_key_needed else Res.string.recovery_key_after_sync
        InlineMessage(stringResource(why), InlineMessageKind.INFO)
        return
    }
    LockedRecoveryKey(appLockOn, visible) {
        Text(
            recoveryKey,
            color = tandemPalette.text,
            fontSize = TandemTypography.body,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
        )
    }
}

/** Replaces the key after a lost device, once confirmed. */
@Composable
private fun ReplaceKeyButton(onReplaceKey: () -> Unit) {
    ConfirmedDestructiveButton(
        label = stringResource(Res.string.recovery_key_lost_device),
        confirmation =
            DestructiveConfirmation(
                title = stringResource(Res.string.recovery_key_lost_device),
                message = stringResource(Res.string.recovery_key_replace_warning),
                confirmLabel = stringResource(Res.string.recovery_key_replace),
                dismissLabel = stringResource(Res.string.setup_cancel),
            ),
        modifier = Modifier.fillMaxWidth(),
        onConfirm = onReplaceKey,
    )
}

private const val MAX_ENTERED_KEY_LENGTH = 80

/** The key to show as this budget's, or null while none is known to fit, and whether it has been saved. */
@Composable
internal fun rememberShownRecoveryKey(
    planning: PlanningController,
    budgetId: String,
    vararg changes: Any?,
): Pair<String?, Boolean> {
    val status = planning.syncStatus
    val key = remember(budgetId, status, *changes) { planning.keyring.fittingRecoveryKey(budgetId, status) }
    val versions by planning.keyring.recoveryKeyVersions.collectAsState()
    val saved = remember(budgetId, key, versions[budgetId], *changes) { key != null && planning.keyring.recoveryKeySaved(budgetId) }
    return key to saved
}
