@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.COMMITTED_STATUS
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.DISCARDED_STATUS
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.maskedSignedCurrency
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_check_again
import app.tandemforactual.ui.generated.resources.sync_check_status
import app.tandemforactual.ui.generated.resources.sync_done
import app.tandemforactual.ui.generated.resources.sync_field_amount
import app.tandemforactual.ui.generated.resources.sync_keep_edit
import app.tandemforactual.ui.generated.resources.sync_needs_review
import app.tandemforactual.ui.generated.resources.sync_rejected_remove_title
import app.tandemforactual.ui.generated.resources.sync_rejected_this_transaction
import app.tandemforactual.ui.generated.resources.sync_rejected_title
import app.tandemforactual.ui.generated.resources.sync_remove_edit
import app.tandemforactual.ui.generated.resources.sync_review
import app.tandemforactual.ui.generated.resources.sync_review_change
import app.tandemforactual.ui.generated.resources.sync_saved_on_this_device
import app.tandemforactual.ui.generated.resources.sync_transaction_fallback
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_check_failed
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_checking
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_committed
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_discarded
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_not_found
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_queued
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_sending
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_unknown
import app.tandemforactual.ui.generated.resources.sync_uncertain_message_checked
import app.tandemforactual.ui.generated.resources.sync_uncertain_message_checking
import app.tandemforactual.ui.generated.resources.sync_uncertain_message_committed
import app.tandemforactual.ui.generated.resources.sync_uncertain_message_conflict
import app.tandemforactual.ui.generated.resources.sync_uncertain_message_discarded
import app.tandemforactual.ui.generated.resources.sync_uncertain_message_not_found
import app.tandemforactual.ui.generated.resources.sync_uncertain_message_queued
import app.tandemforactual.ui.generated.resources.sync_uncertain_message_queued_checked
import app.tandemforactual.ui.generated.resources.sync_uncertain_message_rejected
import app.tandemforactual.ui.generated.resources.sync_uncertain_message_sending
import app.tandemforactual.ui.generated.resources.sync_uncertain_message_sending_now
import app.tandemforactual.ui.generated.resources.sync_uncertain_message_unknown
import app.tandemforactual.ui.generated.resources.sync_uncertain_nothing_message
import app.tandemforactual.ui.generated.resources.sync_uncertain_nothing_title
import app.tandemforactual.ui.generated.resources.sync_value_unavailable
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
private fun SettledChangeCard(onDone: () -> Unit) {
    EmptyStateCard(
        stringResource(Res.string.sync_uncertain_nothing_title),
        stringResource(Res.string.sync_uncertain_nothing_message),
        actionLabel = stringResource(Res.string.sync_done),
        onAction = onDone,
    )
}

@Composable
internal fun UncertainWriteDetailsScreen(
    state: AppState,
    operation: OutboxOperationEntity?,
    transaction: TransactionItem?,
    isChecked: Boolean,
    isNotFound: Boolean,
    checkError: String?,
    isSyncing: Boolean,
    onCheckStatus: () -> Unit,
    onRetry: () -> Unit,
    onDiscard: () -> Unit,
    onReviewConflict: () -> Unit,
    onReviewRejected: () -> Unit,
    onDone: () -> Unit,
) {
    val operationPayee =
        transaction?.let { removalSubject(it.payee, it.dateLabel) } ?: stringResource(Res.string.sync_rejected_this_transaction)
    val operationAmount = operation?.optimisticAmountMinor ?: transaction?.amountMinorUnits
    val operationAmountText = operationAmount?.let(state::maskedSignedCurrency) ?: stringResource(Res.string.sync_value_unavailable)
    var confirmDiscard by rememberSaveable(operation?.operationId) { mutableStateOf(false) }
    val checkErrorForOperation = checkError.takeIf { operation != null }
    val statusCheckFinished = isChecked && !isSyncing
    val canRetryOrRemove =
        operation != null &&
            canOfferUncertainWriteRecoveryActions(
                operation.status,
                statusCheckFinished,
            )
    PageColumn {
        if (operation == null) {
            SettledChangeCard(onDone)
        } else {
            val heading = uncertainWriteHeading(operation.status, checkErrorForOperation, isNotFound, isChecked, isSyncing)
            val message = uncertainWriteMessage(operation.status, checkErrorForOperation, isNotFound, isChecked, isSyncing)
            ReviewOutcomeCard(
                title = heading,
                explanation = message,
                isRejected = operation.status == REJECTED_STATUS || checkErrorForOperation != null,
            )
            UncertainWriteAmountCard(state, operation, transaction)
            UncertainWriteActions(
                state = state,
                status = operation.status,
                hasCheckError = checkErrorForOperation != null,
                canRetryOrRemove = canRetryOrRemove,
                isChecked = isChecked,
                isNotFound = isNotFound,
                isSyncing = isSyncing,
                onCheckStatus = onCheckStatus,
                onRetry = onRetry,
                onRemove = { confirmDiscard = true },
                onReviewConflict = onReviewConflict,
                onReviewRejected = onReviewRejected,
                onDone = onDone,
            )
        }
    }
    if (confirmDiscard && operation != null) {
        DestructiveConfirmationDialog(
            title = stringResource(Res.string.sync_rejected_remove_title),
            message = uncertainWriteRemovalWarning(operationPayee, operationAmountText),
            confirmLabel = stringResource(Res.string.sync_remove_edit),
            dismissLabel = stringResource(Res.string.sync_keep_edit),
            enabled = !state.readOnlyMode && !isSyncing,
            dismissEnabled = !isSyncing,
            onDismissRequest = { if (!isSyncing) confirmDiscard = false },
            onConfirm = {
                confirmDiscard = false
                onDiscard()
            },
        )
    }
}

@Composable
private fun uncertainWriteHeading(
    status: String,
    checkError: String?,
    isNotFound: Boolean,
    isChecked: Boolean,
    isSyncing: Boolean,
): String =
    stringResource(
        when {
            checkError != null -> Res.string.sync_uncertain_heading_check_failed
            status == COMMITTED_STATUS -> Res.string.sync_uncertain_heading_committed
            status == CONFLICT_STATUS -> Res.string.sync_needs_review
            status == REJECTED_STATUS -> Res.string.sync_rejected_title
            status == DISCARDED_STATUS -> Res.string.sync_uncertain_heading_discarded
            status == QUEUED_STATUS -> Res.string.sync_uncertain_heading_queued
            status == SENDING_STATUS -> Res.string.sync_uncertain_heading_sending
            isNotFound -> Res.string.sync_uncertain_heading_not_found
            isChecked -> Res.string.sync_uncertain_heading_unknown
            status == UNCERTAIN_STATUS -> Res.string.sync_uncertain_heading_unknown
            isSyncing -> Res.string.sync_uncertain_heading_checking
            else -> Res.string.sync_uncertain_heading_unknown
        },
    )

@Composable
private fun uncertainWriteMessage(
    status: String,
    checkError: String?,
    isNotFound: Boolean,
    isChecked: Boolean,
    isSyncing: Boolean,
): String =
    checkError
        ?: stringResource(uncertainStatusMessage(status, isChecked, isSyncing) ?: uncertainCheckMessage(isNotFound, isChecked, isSyncing))

private fun uncertainStatusMessage(
    status: String,
    isChecked: Boolean,
    isSyncing: Boolean,
): StringResource? =
    when {
        status == COMMITTED_STATUS -> Res.string.sync_uncertain_message_committed
        status == CONFLICT_STATUS -> Res.string.sync_uncertain_message_conflict
        status == REJECTED_STATUS -> Res.string.sync_uncertain_message_rejected
        status == DISCARDED_STATUS -> Res.string.sync_uncertain_message_discarded
        status == QUEUED_STATUS && isChecked -> Res.string.sync_uncertain_message_queued_checked
        status == QUEUED_STATUS -> Res.string.sync_uncertain_message_queued
        status == SENDING_STATUS && isSyncing -> Res.string.sync_uncertain_message_sending_now
        status == SENDING_STATUS -> Res.string.sync_uncertain_message_sending
        else -> null
    }

private fun uncertainCheckMessage(
    isNotFound: Boolean,
    isChecked: Boolean,
    isSyncing: Boolean,
): StringResource =
    when {
        isNotFound -> Res.string.sync_uncertain_message_not_found
        isChecked -> Res.string.sync_uncertain_message_checked
        isSyncing -> Res.string.sync_uncertain_message_checking
        else -> Res.string.sync_uncertain_message_unknown
    }

/** The transaction's payee, date and the amount this device saved. */
@Composable
private fun UncertainWriteAmountCard(
    state: AppState,
    operation: OutboxOperationEntity,
    transaction: TransactionItem?,
) {
    SectionCard(
        transaction?.payee?.let { maskedName(it) } ?: stringResource(Res.string.sync_transaction_fallback),
        transaction?.dateLabel ?: stringResource(Res.string.sync_saved_on_this_device),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.large),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(Res.string.sync_field_amount), color = tandemPalette.muted, fontSize = TandemTypography.body)
            Text(
                operation.optimisticAmountMinor?.let {
                    state.maskedSignedCurrency(
                        it,
                    )
                } ?: stringResource(Res.string.sync_value_unavailable),
                color = tandemPalette.text,
                fontSize = TandemTypography.cardTitle,
                fontWeight = FontWeight.SemiBold,
                style = tabularTextStyle,
            )
        }
    }
}

@Composable
private fun UncertainWriteFollowUp(
    status: String,
    onReviewConflict: () -> Unit,
    onReviewRejected: () -> Unit,
    onDone: () -> Unit,
) {
    when {
        status == CONFLICT_STATUS -> {
            TandemActionButton(
                stringResource(Res.string.sync_review),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                onClick = onReviewConflict,
            )
        }

        status == REJECTED_STATUS -> {
            TandemActionButton(
                stringResource(Res.string.sync_review_change),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                onClick = onReviewRejected,
            )
        }

        else -> {
            TandemActionButton(
                stringResource(Res.string.sync_done),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                onClick = onDone,
            )
        }
    }
}

/** The recovery or follow-up buttons that fit the edit's current status. */
@Composable
private fun UncertainWriteActions(
    state: AppState,
    status: String,
    hasCheckError: Boolean,
    canRetryOrRemove: Boolean,
    isChecked: Boolean,
    isNotFound: Boolean,
    isSyncing: Boolean,
    onCheckStatus: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onReviewConflict: () -> Unit,
    onReviewRejected: () -> Unit,
    onDone: () -> Unit,
) {
    when {
        hasCheckError || canRetryOrRemove -> {
            UncertainWriteRecoveryActions(
                showCheckAgain = hasCheckError || isNotFound,
                showRetryAndRemove = canRetryOrRemove,
                isSyncing = isSyncing,
                readOnly = state.readOnlyMode,
                onCheckAgain = onCheckStatus,
                onRetry = onRetry,
                onRemove = onRemove,
            )
        }

        status == UNCERTAIN_STATUS -> {
            TandemActionButton(
                stringResource(if (isChecked) Res.string.sync_check_again else Res.string.sync_check_status),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                enabled = !isSyncing,
                loading = isSyncing,
            ) { onCheckStatus() }
        }

        status == QUEUED_STATUS -> {
            Spacer(Modifier.height(72.dp))
        }

        status == SENDING_STATUS -> {
            TandemActionButton(
                stringResource(if (isSyncing) Res.string.sync_uncertain_heading_sending else Res.string.sync_check_status),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                enabled = !isSyncing,
                loading = isSyncing,
            ) {
                if (!isSyncing) onCheckStatus()
            }
        }

        else -> {
            UncertainWriteFollowUp(status, onReviewConflict, onReviewRejected, onDone)
        }
    }
}
