@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.runtime.Composable
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_conflict_discard_confirm
import app.tandemforactual.ui.generated.resources.sync_conflict_discard_dismiss
import app.tandemforactual.ui.generated.resources.sync_conflict_discard_message
import app.tandemforactual.ui.generated.resources.sync_conflict_discard_title
import org.jetbrains.compose.resources.stringResource

/** Confirmation dialog for discarding this device's edit in favour of Actual's version. */
@Composable
internal fun DiscardConflictEditDialog(
    enabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.sync_conflict_discard_title),
        message = stringResource(Res.string.sync_conflict_discard_message),
        confirmLabel = stringResource(Res.string.sync_conflict_discard_confirm),
        dismissLabel = stringResource(Res.string.sync_conflict_discard_dismiss),
        enabled = enabled,
        onDismissRequest = onDismiss,
        onConfirm = onConfirm,
    )
}
