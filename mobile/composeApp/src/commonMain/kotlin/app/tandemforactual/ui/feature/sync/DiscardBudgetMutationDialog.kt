@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.runtime.Composable
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_mutation_discard_confirm
import app.tandemforactual.ui.generated.resources.sync_mutation_discard_dismiss
import app.tandemforactual.ui.generated.resources.sync_mutation_discard_message
import app.tandemforactual.ui.generated.resources.sync_mutation_discard_title
import app.tandemforactual.ui.generated.resources.sync_mutation_discard_uncertain
import org.jetbrains.compose.resources.stringResource

/** Confirmation dialog for discarding a pending budget change from this device. */
@Composable
internal fun DiscardBudgetMutationDialog(
    operation: OutboxOperationEntity,
    itemName: String,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.sync_mutation_discard_title),
        message =
            if (operation.status == UNCERTAIN_STATUS) {
                stringResource(Res.string.sync_mutation_discard_uncertain, itemName)
            } else {
                stringResource(Res.string.sync_mutation_discard_message)
            },
        confirmLabel = stringResource(Res.string.sync_mutation_discard_confirm),
        dismissLabel = stringResource(Res.string.sync_mutation_discard_dismiss),
        enabled = enabled,
        onDismissRequest = onDismiss,
        onConfirm = onConfirm,
    )
}
