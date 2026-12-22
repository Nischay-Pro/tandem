@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.runtime.Composable
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_mutation_discard_confirm
import app.tandemforactual.ui.generated.resources.sync_mutation_discard_dismiss
import app.tandemforactual.ui.generated.resources.sync_mutation_discard_item
import app.tandemforactual.ui.generated.resources.sync_mutation_discard_message
import app.tandemforactual.ui.generated.resources.sync_mutation_discard_title
import app.tandemforactual.ui.generated.resources.sync_mutation_discard_uncertain
import app.tandemforactual.ui.generated.resources.sync_mutation_discard_waiting
import app.tandemforactual.ui.generated.resources.sync_mutation_discard_waiting_dependents
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Confirmation dialog for discarding a pending budget change from this device. A change still waiting to sync lists
 * [dropped], every change the discard takes out of the queue with it. While [offReason] is set, it says why the
 * change can't be discarded and the confirm button is off. [mayBeInActual] warns that Actual may already have it.
 */
@Composable
internal fun DiscardBudgetMutationDialog(
    operation: OutboxOperationEntity,
    itemName: String,
    mayBeInActual: Boolean,
    dropped: List<String>,
    offReason: StringResource?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val waiting = operation.status == QUEUED_STATUS
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.sync_mutation_discard_title),
        message = discardMessage(operation.status, itemName, mayBeInActual, dependents = dropped.size - 1),
        confirmLabel = stringResource(Res.string.sync_mutation_discard_confirm),
        dismissLabel = stringResource(Res.string.sync_mutation_discard_dismiss),
        enabled = offReason == null,
        content = {
            if (waiting) dropped.forEach { BodyText(stringResource(Res.string.sync_mutation_discard_item, it)) }
            offReason?.let { InlineMessage(stringResource(it), InlineMessageKind.INFO) }
        },
        onDismissRequest = onDismiss,
        onConfirm = onConfirm,
    )
}

@Composable
private fun discardMessage(
    status: String,
    itemName: String,
    mayBeInActual: Boolean,
    dependents: Int,
): String =
    when {
        mayBeInActual -> stringResource(Res.string.sync_mutation_discard_uncertain, itemName)
        status != QUEUED_STATUS -> stringResource(Res.string.sync_mutation_discard_message)
        dependents > 0 -> pluralStringResource(Res.plurals.sync_mutation_discard_waiting_dependents, dependents, dependents)
        else -> stringResource(Res.string.sync_mutation_discard_waiting)
    }
