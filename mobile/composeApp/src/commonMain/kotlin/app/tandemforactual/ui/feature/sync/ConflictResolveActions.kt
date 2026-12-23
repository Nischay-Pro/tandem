@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_conflict_keep_this_version
import app.tandemforactual.ui.generated.resources.sync_conflict_only_this_replaced
import app.tandemforactual.ui.generated.resources.sync_review_choose_version
import app.tandemforactual.ui.generated.resources.sync_review_delete_caption
import app.tandemforactual.ui.generated.resources.sync_review_delete_confirm
import app.tandemforactual.ui.generated.resources.sync_review_delete_message
import app.tandemforactual.ui.generated.resources.sync_review_delete_title
import app.tandemforactual.ui.generated.resources.sync_review_keep_reviewing
import app.tandemforactual.ui.generated.resources.sync_review_replace_confirm
import app.tandemforactual.ui.generated.resources.sync_review_replace_message
import app.tandemforactual.ui.generated.resources.sync_review_replace_title
import org.jetbrains.compose.resources.stringResource

/** Resolution feedback and the button that keeps the chosen version. */
@Composable
internal fun ConflictResolveActions(
    operation: OutboxOperationEntity,
    review: ConflictReviewState,
    keepThisDeviceEnabled: Boolean,
    keepActualEnabled: Boolean,
    mobileSession: TandemMobileSession,
    onResolveConflict: (String, Boolean, String) -> Unit,
) {
    mobileSession.conflicts.conflictResolutionFeedback
        ?.takeIf { it.operationId == operation.operationId }
        ?.let { feedback -> BodyText(feedback.message.resolve()) }
    ConflictKeepButton(
        operationId = operation.operationId,
        deleting = operation.action == LocalWriteAction.DELETE.name,
        keepThisDevice = review.keepThisDevice,
        enabled =
            when (review.keepThisDevice) {
                true -> keepThisDeviceEnabled
                false -> keepActualEnabled
                null -> false
            },
    ) { keepThisDevice -> onResolveConflict(operation.operationId, keepThisDevice, review.reviewedRevision.orEmpty()) }
}

/**
 * Keeps the chosen version once the person confirms, since either choice drops the other edit. Nothing is chosen at
 * first, and keeping a deletion says so on the button.
 */
@Composable
internal fun ConflictKeepButton(
    operationId: String,
    deleting: Boolean,
    keepThisDevice: Boolean?,
    enabled: Boolean,
    onKeep: (Boolean) -> Unit,
) {
    var confirming by rememberSaveable(operationId) { mutableStateOf(false) }
    val deletes = deleting && keepThisDevice == true
    Text(
        stringResource(
            when {
                keepThisDevice == null -> Res.string.sync_review_choose_version
                deletes -> Res.string.sync_review_delete_caption
                else -> Res.string.sync_conflict_only_this_replaced
            },
        ),
        color = tandemPalette.muted,
        fontSize = TandemTypography.caption,
    )
    val label = if (deletes) Res.string.sync_review_delete_confirm else Res.string.sync_conflict_keep_this_version
    TandemActionButton(stringResource(label), TandemActionButtonTone.PRIMARY, Modifier.fillMaxWidth(), enabled = enabled) {
        confirming = true
    }
    if (!confirming || keepThisDevice == null) return
    val dismiss = { confirming = false }
    val confirm = {
        if (confirming) {
            confirming = false
            onKeep(keepThisDevice)
        }
    }
    if (keepThisDevice) {
        KeepDeviceVersionDialog(deletes, enabled, dismiss, confirm)
    } else {
        DiscardConflictEditDialog(enabled, dismiss, confirm)
    }
}

@Composable
private fun KeepDeviceVersionDialog(
    deleting: Boolean,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    DestructiveConfirmationDialog(
        title = stringResource(if (deleting) Res.string.sync_review_delete_title else Res.string.sync_review_replace_title),
        message = stringResource(if (deleting) Res.string.sync_review_delete_message else Res.string.sync_review_replace_message),
        confirmLabel = stringResource(if (deleting) Res.string.sync_review_delete_confirm else Res.string.sync_review_replace_confirm),
        dismissLabel = stringResource(Res.string.sync_review_keep_reviewing),
        enabled = enabled,
        onDismissRequest = onDismiss,
        onConfirm = onConfirm,
    )
}
