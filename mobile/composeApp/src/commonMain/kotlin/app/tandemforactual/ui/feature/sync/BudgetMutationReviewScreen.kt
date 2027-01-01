@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.BUDGET_MUTATION_RECORD
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.INVALID_REQUEST_ERROR_CODE
import app.tandemforactual.ui.core.MONTH_FIELD
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.REPLACED_BUDGET_ERROR_CODES
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.discardedWith
import app.tandemforactual.ui.core.session.budget.mayBeInActual
import app.tandemforactual.ui.core.session.budgetMutationStatusLabel
import app.tandemforactual.ui.core.session.decodeBudgetReorderQueue
import app.tandemforactual.ui.core.session.isRefusedOnDevice
import app.tandemforactual.ui.core.session.isRejectedBudgetOrderRequest
import app.tandemforactual.ui.core.session.waitsForNewerChoice
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.templates.Heading
import app.tandemforactual.ui.design.templates.InfoBubble
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_conflict_actual
import app.tandemforactual.ui.generated.resources.sync_mutation_budget_change
import app.tandemforactual.ui.generated.resources.sync_mutation_encrypted
import app.tandemforactual.ui.generated.resources.sync_mutation_next_assign_again
import app.tandemforactual.ui.generated.resources.sync_mutation_next_reorder_again
import app.tandemforactual.ui.generated.resources.sync_mutation_outcome_conflict
import app.tandemforactual.ui.generated.resources.sync_mutation_outcome_may_be_in_actual
import app.tandemforactual.ui.generated.resources.sync_mutation_outcome_not_received
import app.tandemforactual.ui.generated.resources.sync_mutation_outcome_other
import app.tandemforactual.ui.generated.resources.sync_mutation_outcome_rejected
import app.tandemforactual.ui.generated.resources.sync_mutation_outcome_rejected_on_device
import app.tandemforactual.ui.generated.resources.sync_mutation_outcome_reorder_rejected
import app.tandemforactual.ui.generated.resources.sync_mutation_outcome_replaced
import app.tandemforactual.ui.generated.resources.sync_mutation_outcome_sending
import app.tandemforactual.ui.generated.resources.sync_mutation_outcome_uncertain
import app.tandemforactual.ui.generated.resources.sync_mutation_pending
import app.tandemforactual.ui.generated.resources.sync_mutation_settled
import app.tandemforactual.ui.generated.resources.sync_mutation_unlock_first
import app.tandemforactual.ui.generated.resources.sync_mutation_what_happened
import app.tandemforactual.ui.generated.resources.sync_mutation_what_next
import app.tandemforactual.ui.generated.resources.sync_needs_review
import app.tandemforactual.ui.generated.resources.sync_rejected_why
import app.tandemforactual.ui.generated.resources.sync_saved_on_this_device
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_queued
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_sending
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_unknown
import app.tandemforactual.ui.generated.resources.sync_uncertain_message_queued
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private fun reviewedBudgetMutation(
    state: AppState,
    mobileSession: TandemMobileSession,
): OutboxOperationEntity? =
    mobileSession.pendingWrites.firstOrNull {
        it.operationId == state.selectedConflictOperationId &&
            it.recordType == BUDGET_MUTATION_RECORD &&
            isBudgetMutationReviewable(it.status)
    }

@Composable
private fun reviewChangeTitle(
    operation: OutboxOperationEntity?,
    mutation: QueuedBudgetReorder?,
    itemName: String,
    state: AppState,
    mobileSession: TandemMobileSession,
): String =
    mutation?.let { budgetMutationChangeTitle(it, itemName, state, mobileSession) }
        ?: operation?.let { budgetMutationTitle(it.action, itemName) }
        ?: stringResource(Res.string.sync_mutation_budget_change)

@Composable
internal fun BudgetMutationReviewScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    onDiscard: (String) -> Unit,
) {
    val operation = reviewedBudgetMutation(state, mobileSession)
    val mutation = operation?.let { decodeBudgetReorderQueue(it.patchJson).moves.singleOrNull() }
    val itemName = budgetMutationItemName(mutation, operation, mobileSession)
    val changeTitle = reviewChangeTitle(operation, mutation, itemName, state, mobileSession)
    val statusLabel = stringResource(operation?.let { budgetMutationStatusLabel(it) } ?: Res.string.sync_mutation_pending)
    val scope = rememberCoroutineScope()
    var confirmDiscard by rememberSaveable(operation?.operationId) { mutableStateOf(false) }
    var requestedDiscardOperationId by rememberSaveable(state.selectedConflictOperationId) { mutableStateOf<String?>(null) }

    LaunchedEffect(state.selectedConflictOperationId) {
        mobileSession.clearTransactionWriteMessage()
    }
    LaunchedEffect(requestedDiscardOperationId, operation?.operationId) {
        if (requestedDiscardOperationId != null && operation?.operationId != requestedDiscardOperationId) {
            navigation.back()
        }
    }

    PageColumn {
        if (operation == null) {
            Heading(stringResource(Res.string.sync_mutation_settled))
            mobileSession.transactionWriteMessage?.resolve()?.let { InfoBubble(it) }
        } else {
            BudgetMutationReviewContent(operation, mutation, itemName, changeTitle, statusLabel, state, mobileSession)
            BudgetMutationActions(operation, mutation, itemName, state, mobileSession, navigation, scope) { confirmDiscard = true }
        }
    }

    if (confirmDiscard && operation != null) {
        DiscardBudgetMutationDialog(
            operation = operation,
            itemName = itemName,
            mayBeInActual = mobileSession.budgetQueue.mayBeInActual(operation, mobileSession.pendingWrites),
            dropped = discardedChangeTitles(operation, state, mobileSession),
            offReason = discardOffReason(operation, state, mobileSession),
            onDismiss = { confirmDiscard = false },
            onConfirm = {
                confirmDiscard = false
                requestedDiscardOperationId = operation.operationId
                onDiscard(operation.operationId)
            },
        )
    }
}

/** What discarding [operation] takes out of the queue, described as each change's review shows it. */
@Composable
private fun discardedChangeTitles(
    operation: OutboxOperationEntity,
    state: AppState,
    mobileSession: TandemMobileSession,
): List<String> =
    mobileSession.budgetQueue.discardedWith(operation.operationId).map { move ->
        budgetMutationChangeTitle(move, budgetMutationItemName(move, null, mobileSession), state, mobileSession)
    }

/** Outcome, change details, reason and next-step cards for the budget change under review. */
@Composable
private fun BudgetMutationReviewContent(
    operation: OutboxOperationEntity,
    mutation: QueuedBudgetReorder?,
    itemName: String,
    changeTitle: String,
    statusLabel: String,
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val budgetReplaced = operation.budgetId in mobileSession.replacedBudgets
    ReviewOutcomeCard(
        budgetMutationOutcome(operation, statusLabel),
        budgetMutationOutcomeExplanation(operation, mutation, budgetReplaced),
        isRejected = operation.status == REJECTED_STATUS && !operation.waitsForNewerChoice(),
    )
    BudgetMutationChangeDetails(
        changeTitle,
        budgetMutationLastSyncedAssignment(mutation, operation, state, mobileSession),
        reviewedAmountChanges(operation, mutation, state, mobileSession),
        toBudgetCapNote(mutation),
        month = reviewedMonth(mutation),
    )
    if (operation.waitsForNewerChoice()) {
        val versions = newerBudgetVersions(mutation, state, mobileSession)
        if (versions.isNotEmpty()) ConflictCompareTable(versions, stringResource(Res.string.sync_conflict_actual))
    }
    BudgetMutationReasonCard(
        title =
            stringResource(
                if (operation.status == REJECTED_STATUS && !operation.waitsForNewerChoice()) {
                    Res.string.sync_rejected_why
                } else {
                    Res.string.sync_mutation_what_happened
                },
            ),
        explanation = budgetMutationReason(operation, mutation, itemName, budgetReplaced, mobileSession),
    )
    if (operation.status == REJECTED_STATUS &&
        operation.lastErrorCode == INVALID_REQUEST_ERROR_CODE &&
        mutation?.kind == BudgetReorderKind.SET_CATEGORY_AMOUNT
    ) {
        BudgetMutationReasonCard(
            title = stringResource(Res.string.sync_mutation_what_next),
            explanation = stringResource(Res.string.sync_mutation_next_assign_again),
        )
    }
    if (operation.status == REJECTED_STATUS && isRejectedBudgetOrderRequest(operation.lastErrorCode, mutation?.kind)) {
        BudgetMutationReasonCard(
            title = stringResource(Res.string.sync_mutation_what_next),
            explanation = stringResource(Res.string.sync_mutation_next_reorder_again),
        )
    }
    if (mutation?.requiresEncryptionPassword == true && state.encryptedPassword.isBlank()) {
        BudgetMutationReasonCard(
            title = stringResource(Res.string.sync_mutation_encrypted),
            explanation = stringResource(Res.string.sync_mutation_unlock_first),
        )
    }
    mobileSession.transactionWriteMessage?.let { InlineMessage(it.resolve(), InlineMessageKind.ERROR) }
}

private fun reviewedMonth(mutation: QueuedBudgetReorder?): String? =
    mutation?.let { budgetMutationMonthLabel(mutationPayload(it)?.stringValue(MONTH_FIELD)) }

/** Before and after for each amount, unless Actual may already have the change: the last synced amount can include it. */
@Composable
internal fun reviewedAmountChanges(
    operation: OutboxOperationEntity?,
    mutation: QueuedBudgetReorder?,
    state: AppState,
    mobileSession: TandemMobileSession,
): List<BudgetAmountChange> =
    if (operation?.status == UNCERTAIN_STATUS) emptyList() else budgetMutationAmountChanges(mutation, state, mobileSession)

@Composable
private fun budgetMutationOutcome(
    operation: OutboxOperationEntity,
    statusLabel: String,
): String =
    when (operation.status) {
        REJECTED_STATUS -> stringResource(budgetMutationStatusLabel(operation))
        UNCERTAIN_STATUS -> stringResource(Res.string.sync_uncertain_heading_unknown)
        CONFLICT_STATUS -> stringResource(Res.string.sync_needs_review)
        QUEUED_STATUS -> stringResource(Res.string.sync_uncertain_heading_queued)
        SENDING_STATUS -> stringResource(Res.string.sync_uncertain_heading_sending)
        else -> statusLabel
    }

@Composable
internal fun budgetMutationOutcomeExplanation(
    operation: OutboxOperationEntity,
    mutation: QueuedBudgetReorder?,
    budgetReplaced: Boolean,
): String =
    when {
        operation.mayAlreadyBeInActual() -> {
            stringResource(Res.string.sync_mutation_outcome_may_be_in_actual)
        }

        operation.status == REJECTED_STATUS -> {
            stringResource(rejectedOutcome(operation.lastErrorCode, mutation?.kind))
        }

        operation.status == UNCERTAIN_STATUS -> {
            stringResource(Res.string.sync_mutation_outcome_uncertain)
        }

        operation.status == CONFLICT_STATUS -> {
            stringResource(Res.string.sync_mutation_outcome_conflict)
        }

        operation.status == QUEUED_STATUS -> {
            stringResource(if (budgetReplaced) Res.string.sync_saved_on_this_device else Res.string.sync_uncertain_message_queued)
        }

        operation.status == SENDING_STATUS -> {
            stringResource(Res.string.sync_mutation_outcome_sending)
        }

        else -> {
            stringResource(Res.string.sync_mutation_outcome_other)
        }
    }

private fun rejectedOutcome(
    errorCode: String?,
    kind: BudgetReorderKind?,
): StringResource =
    when {
        errorCode == INVALID_REQUEST_ERROR_CODE && kind == BudgetReorderKind.SET_CATEGORY_AMOUNT -> {
            Res.string.sync_mutation_outcome_not_received
        }

        isRejectedBudgetOrderRequest(errorCode, kind) -> {
            Res.string.sync_mutation_outcome_reorder_rejected
        }

        isRefusedOnDevice(errorCode) -> {
            Res.string.sync_mutation_outcome_rejected_on_device
        }

        errorCode in REPLACED_BUDGET_ERROR_CODES -> {
            Res.string.sync_mutation_outcome_replaced
        }

        else -> {
            Res.string.sync_mutation_outcome_rejected
        }
    }
