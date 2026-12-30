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
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.IMPORTED_PAYEE_FIELD
import app.tandemforactual.ui.core.OPERATION_NOT_FOUND_ERROR_CODE
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_dot_pair
import app.tandemforactual.ui.generated.resources.sync_conflict_discard_confirm
import app.tandemforactual.ui.generated.resources.sync_conflict_discard_dismiss
import app.tandemforactual.ui.generated.resources.sync_conflict_discard_message
import app.tandemforactual.ui.generated.resources.sync_conflict_discard_title
import app.tandemforactual.ui.generated.resources.sync_conflict_keep_actual
import app.tandemforactual.ui.generated.resources.sync_conflict_keep_actual_detail
import app.tandemforactual.ui.generated.resources.sync_uncertain_removal_warning
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.jetbrains.compose.resources.stringResource

internal fun conflictSnapshot(operation: OutboxOperationEntity?): JsonObject? =
    (operation?.optimisticJson ?: operation?.baseSnapshotJson)
        ?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() }

internal fun conflictReviewRevisionChanged(
    reviewedRevision: String?,
    latestRevision: String?,
): Boolean =
    !reviewedRevision.isNullOrBlank() &&
        !latestRevision.isNullOrBlank() &&
        reviewedRevision != latestRevision

internal fun canResolveReviewedConflict(
    reviewedRevision: String?,
    latestRevision: String?,
): Boolean =
    !reviewedRevision.isNullOrBlank() &&
        reviewedRevision == latestRevision

internal fun conflictReplacementForRecord(
    pendingWrites: List<OutboxOperationEntity>,
    selectedOperationId: String?,
    recordId: String?,
): OutboxOperationEntity? =
    if (recordId.isNullOrBlank()) {
        null
    } else {
        pendingWrites.firstOrNull {
            it.status == CONFLICT_STATUS && it.recordId == recordId && it.operationId != selectedOperationId
        }
    }

internal fun conflictPayeeTitle(
    operation: OutboxOperationEntity?,
    liveTransactions: List<TransactionItem>,
    mobileSession: TandemMobileSession,
): String? {
    val transaction = operation?.let { write -> liveTransactions.firstOrNull { it.recordId == write.recordId } }
    if (transaction != null) return transaction.payee
    val snapshot = conflictSnapshot(operation) ?: return null
    return snapshot.stringValue(IMPORTED_PAYEE_FIELD)?.takeIf(String::isNotBlank)
        ?: snapshot.stringValue(PAYEE_FIELD)?.let { payeeId ->
            mobileSession.storedPayeeRecords.firstOrNull { it.recordId == payeeId }?.recordName()
        }
}

internal fun canOfferUncertainWriteRecoveryActions(
    operationStatus: String,
    statusCheckFinished: Boolean,
): Boolean = statusCheckFinished && operationStatus == UNCERTAIN_STATUS

internal fun isUncertainWriteOperationNotFound(errorCode: String?): Boolean = errorCode == OPERATION_NOT_FOUND_ERROR_CODE

internal fun isBudgetMutationReviewable(status: String): Boolean =
    status in setOf(QUEUED_STATUS, SENDING_STATUS, UNCERTAIN_STATUS, CONFLICT_STATUS, REJECTED_STATUS)

/** Who a removal warning is about: with names hidden, the day says which entry it is. */
@Composable
internal fun removalSubject(
    payee: String,
    date: String,
): String = if (LocalMaskNames.current) stringResource(Res.string.session_dot_pair, maskedName(payee), date) else payee

@Composable
internal fun uncertainWriteRemovalWarning(
    payee: String,
    amount: String,
): String = stringResource(Res.string.sync_uncertain_removal_warning, payee, amount)

internal data class ConflictInboxItemUi(
    val id: String,
    val title: String,
    val description: String,
    val merchantIcon: org.jetbrains.compose.resources.DrawableResource?,
    val categoryIcon: androidx.compose.ui.graphics.vector.ImageVector?,
)

@Composable
internal fun KeepLastSyncedConflictAction(
    operationId: String,
    reviewedRevision: String,
    enabled: Boolean,
    onResolveConflict: (String, Boolean, String) -> Unit,
) {
    var confirmDiscard by rememberSaveable(operationId) { mutableStateOf(false) }
    TandemActionButton(
        stringResource(Res.string.sync_conflict_keep_actual),
        tone = TandemActionButtonTone.DESTRUCTIVE,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        onClick = { confirmDiscard = true },
    )
    Text(
        stringResource(Res.string.sync_conflict_keep_actual_detail),
        color = tandemPalette.muted,
        fontSize = TandemTypography.caption,
    )
    if (confirmDiscard) {
        DestructiveConfirmationDialog(
            title = stringResource(Res.string.sync_conflict_discard_title),
            message = stringResource(Res.string.sync_conflict_discard_message),
            confirmLabel = stringResource(Res.string.sync_conflict_discard_confirm),
            dismissLabel = stringResource(Res.string.sync_conflict_discard_dismiss),
            enabled = enabled,
            onDismissRequest = { confirmDiscard = false },
            onConfirm = {
                confirmDiscard = false
                onResolveConflict(operationId, false, reviewedRevision)
            },
        )
    }
}
