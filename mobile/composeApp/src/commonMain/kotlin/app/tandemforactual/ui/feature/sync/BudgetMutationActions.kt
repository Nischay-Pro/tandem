@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.clearBudgetMutationCorrectionMessage
import app.tandemforactual.ui.core.session.budget.correctRejectedCategoryRename
import app.tandemforactual.ui.core.session.budget.retryBudgetMutation
import app.tandemforactual.ui.core.session.budget.sendBudgetMutationAgain
import app.tandemforactual.ui.core.session.budget.waitingDiscardBlock
import app.tandemforactual.ui.core.session.budgetMutationCanRetry
import app.tandemforactual.ui.core.session.budgetMutationNeedsRefresh
import app.tandemforactual.ui.core.session.heldMoves
import app.tandemforactual.ui.core.session.waitsForNewerChoice
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_read_only_mode
import app.tandemforactual.ui.generated.resources.sync_mutation_cancel_correction
import app.tandemforactual.ui.generated.resources.sync_mutation_category_name
import app.tandemforactual.ui.generated.resources.sync_mutation_check_actual
import app.tandemforactual.ui.generated.resources.sync_mutation_correct_name
import app.tandemforactual.ui.generated.resources.sync_mutation_discard_confirm
import app.tandemforactual.ui.generated.resources.sync_mutation_held
import app.tandemforactual.ui.generated.resources.sync_mutation_refresh_budget
import app.tandemforactual.ui.generated.resources.sync_mutation_save_correction
import app.tandemforactual.ui.generated.resources.sync_mutation_saving_correction
import app.tandemforactual.ui.generated.resources.sync_mutation_send_again
import app.tandemforactual.ui.generated.resources.sync_try_again
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Offered once a check found no answer, until the page is left: the person has looked in the budget and chooses. */
@Composable
private fun SendAgainWhenNothingWasFound(
    operation: OutboxOperationEntity,
    enabled: Boolean,
    mobileSession: TandemMobileSession,
) {
    val queue = mobileSession.budgetQueue
    DisposableEffect(operation.operationId) {
        queue.reviewedOperationIds += operation.operationId
        onDispose {
            queue.reviewedOperationIds -= operation.operationId
            queue.cannotTellOperationIds -= operation.operationId
        }
    }
    if (operation.status == UNCERTAIN_STATUS && operation.operationId in queue.cannotTellOperationIds) {
        TandemActionButton(
            stringResource(Res.string.sync_mutation_send_again),
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
            enabled = enabled,
        ) { queue.sendBudgetMutationAgain(operation.operationId) }
    }
}

/** Retry or check in Actual, and discard when retrying can't help, for a change whose outcome isn't settled. */
@Composable
private fun UnsettledMutationActions(
    operation: OutboxOperationEntity,
    retryEnabled: Boolean,
    readOnly: Boolean,
    mobileSession: TandemMobileSession,
    onDiscard: () -> Unit,
) {
    TandemActionButton(
        if (budgetMutationNeedsRefresh(operation.lastErrorCode)) {
            stringResource(Res.string.sync_mutation_refresh_budget)
        } else if (budgetMutationCanRetry(operation.lastErrorCode)) {
            stringResource(Res.string.sync_try_again)
        } else {
            stringResource(Res.string.sync_mutation_check_actual)
        },
        TandemActionButtonTone.PRIMARY,
        Modifier.fillMaxWidth(),
        enabled = retryEnabled,
    ) { mobileSession.budgetQueue.retryBudgetMutation(operation.operationId) }
    SendAgainWhenNothingWasFound(operation, retryEnabled, mobileSession)
    if (!budgetMutationNeedsRefresh(operation.lastErrorCode) && !budgetMutationCanRetry(operation.lastErrorCode)) {
        TandemActionButton(
            stringResource(Res.string.sync_mutation_discard_confirm),
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
            enabled = !readOnly,
            onClick = onDiscard,
        )
    }
    if (budgetMutationCanRetry(operation.lastErrorCode)) {
        TandemActionButton(
            stringResource(Res.string.sync_mutation_discard_confirm),
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
            enabled = !readOnly,
            onClick = onDiscard,
        )
    }
}

/**
 * Retry, refresh, correct or discard actions for the budget change, depending on its status. Only discard is left once
 * the server no longer has its budget.
 */
@Composable
internal fun BudgetMutationActions(
    operation: OutboxOperationEntity,
    mutation: QueuedBudgetReorder?,
    itemName: String,
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    scope: CoroutineScope,
    onDiscard: () -> Unit,
) {
    if (operation.budgetId in mobileSession.replacedBudgets && operation.status !in setOf(QUEUED_STATUS, SENDING_STATUS)) {
        TandemActionButton(
            stringResource(Res.string.sync_mutation_discard_confirm),
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
            enabled = !state.readOnlyMode,
            onClick = onDiscard,
        )
        return
    }
    val retryEnabled = !state.readOnlyMode && !(mutation?.requiresEncryptionPassword == true && state.encryptedPassword.isBlank())
    when (operation.status) {
        UNCERTAIN_STATUS, CONFLICT_STATUS -> {
            UnsettledMutationActions(operation, retryEnabled, state.readOnlyMode, mobileSession, onDiscard)
        }

        REJECTED_STATUS -> {
            if (operation.waitsForNewerChoice()) {
                val answering = operation.operationId in mobileSession.budgetQueue.retryingOperationIds
                NewerChangeChoice(
                    useEnabled = retryEnabled,
                    keepEnabled = !state.readOnlyMode,
                    answering = answering,
                    onUse = { mobileSession.budgetQueue.retryBudgetMutation(operation.operationId) },
                    onKeep = onDiscard,
                )
            } else if (operation.action == BudgetReorderKind.RENAME_CATEGORY.name && mutation != null) {
                CategoryRenameCorrection(operation, mutation, itemName, state, mobileSession, navigation, scope, onDiscard)
            } else {
                RejectedMutationActions(operation, retryEnabled, state.readOnlyMode, mobileSession, onDiscard)
            }
        }

        QUEUED_STATUS, SENDING_STATUS -> {
            WaitingMutationActions(operation, state, mobileSession, onDiscard)
        }

        else -> {
            Spacer(Modifier.height(72.dp))
        }
    }
}

/** Send a rejected change again, refresh or check Actual first when that's needed, or discard it. */
@Composable
private fun RejectedMutationActions(
    operation: OutboxOperationEntity,
    retryEnabled: Boolean,
    readOnly: Boolean,
    mobileSession: TandemMobileSession,
    onDiscard: () -> Unit,
) {
    TandemActionButton(
        stringResource(
            when {
                budgetMutationCanRetry(operation.lastErrorCode) -> Res.string.sync_try_again
                budgetMutationNeedsRefresh(operation.lastErrorCode) -> Res.string.sync_mutation_refresh_budget
                else -> Res.string.sync_mutation_check_actual
            },
        ),
        TandemActionButtonTone.PRIMARY,
        Modifier.fillMaxWidth(),
        enabled = retryEnabled,
    ) { mobileSession.budgetQueue.retryBudgetMutation(operation.operationId) }
    TandemActionButton(
        stringResource(Res.string.sync_mutation_discard_confirm),
        TandemActionButtonTone.NEUTRAL,
        Modifier.fillMaxWidth(),
        enabled = !readOnly,
        onClick = onDiscard,
    )
}

/** Discard for a change waiting to sync, with why it's turned off when it is. */
@Composable
private fun WaitingMutationActions(
    operation: OutboxOperationEntity,
    state: AppState,
    mobileSession: TandemMobileSession,
    onDiscard: () -> Unit,
) {
    val offReason = discardOffReason(operation, state, mobileSession)
    if (mobileSession.budgetQueue.budgetReorderQueue
            .heldMoves()
            .any { it.operationId == operation.operationId }
    ) {
        InlineMessage(stringResource(Res.string.sync_mutation_held), InlineMessageKind.INFO)
    }
    offReason?.let { InlineMessage(stringResource(it), InlineMessageKind.INFO) }
    TandemActionButton(
        stringResource(Res.string.sync_mutation_discard_confirm),
        TandemActionButtonTone.NEUTRAL,
        Modifier.fillMaxWidth(),
        enabled = offReason == null,
        onClick = onDiscard,
    )
    Spacer(Modifier.height(72.dp))
}

/**
 * Why [operation] can't be discarded now: read-only mode, or for a change waiting to sync, that Actual may already
 * have it or other changes need it. Null when it can.
 */
internal fun discardOffReason(
    operation: OutboxOperationEntity,
    state: AppState,
    mobileSession: TandemMobileSession,
): StringResource? =
    when {
        state.readOnlyMode -> Res.string.session_read_only_mode
        operation.status !in setOf(QUEUED_STATUS, SENDING_STATUS) -> null
        else -> mobileSession.budgetQueue.waitingDiscardBlock(operation, mobileSession.pendingWrites)?.message
    }

private suspend fun saveCorrectedName(
    operation: OutboxOperationEntity,
    correctedName: String,
    state: AppState,
    mobileSession: TandemMobileSession,
): Boolean =
    mobileSession.budgetQueue.correctRejectedCategoryRename(
        budgetId = operation.budgetId,
        operationId = operation.operationId,
        correctedName = correctedName,
        encryptionPassword = state.encryptedPassword.takeIf(String::isNotBlank),
    )

/** Correction flow for a rejected category rename: edit the name and save, or discard the change. */
@Composable
private fun CategoryRenameCorrection(
    operation: OutboxOperationEntity,
    mutation: QueuedBudgetReorder,
    itemName: String,
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    scope: CoroutineScope,
    onDiscard: () -> Unit,
) {
    var showRenameCorrection by rememberSaveable(operation.operationId) { mutableStateOf(false) }
    var correctedName by rememberSaveable(operation.operationId) { mutableStateOf(mutation.name.orEmpty()) }
    if (showRenameCorrection) {
        TextFieldCard(
            stringResource(Res.string.sync_mutation_category_name),
            correctedName,
            { correctedName = it },
            TextFieldOptions(placeholder = itemName),
        )
        mobileSession.budgetQueue.budgetMutationCorrectionMessage?.let {
            InlineMessage(it.resolve(), InlineMessageKind.ERROR)
        }
        TandemActionButton(
            stringResource(
                if (mobileSession.budgetQueue.isCorrectingBudgetMutation) {
                    Res.string.sync_mutation_saving_correction
                } else {
                    Res.string.sync_mutation_save_correction
                },
            ),
            TandemActionButtonTone.PRIMARY,
            Modifier.fillMaxWidth(),
            enabled = canSaveCorrection(state, mobileSession, mutation, correctedName),
            loading = mobileSession.budgetQueue.isCorrectingBudgetMutation,
        ) {
            scope.launch { if (saveCorrectedName(operation, correctedName, state, mobileSession)) navigation.back() }
        }
        TandemActionButton(
            stringResource(Res.string.sync_mutation_cancel_correction),
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
            enabled = !mobileSession.budgetQueue.isCorrectingBudgetMutation,
            onClick = {
                showRenameCorrection = false
                mobileSession.budgetQueue.clearBudgetMutationCorrectionMessage()
            },
        )
    } else {
        TandemActionButton(
            stringResource(Res.string.sync_mutation_correct_name),
            TandemActionButtonTone.PRIMARY,
            Modifier.fillMaxWidth(),
            enabled =
                !state.readOnlyMode &&
                    (!mutation.requiresEncryptionPassword || state.encryptedPassword.isNotBlank()),
        ) {
            correctedName = mutation.name.orEmpty()
            mobileSession.budgetQueue.clearBudgetMutationCorrectionMessage()
            showRenameCorrection = true
        }
        TandemActionButton(
            stringResource(Res.string.sync_mutation_discard_confirm),
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
            enabled = !state.readOnlyMode,
            onClick = onDiscard,
        )
    }
}

private fun canSaveCorrection(
    state: AppState,
    mobileSession: TandemMobileSession,
    mutation: QueuedBudgetReorder,
    correctedName: String,
): Boolean =
    !state.readOnlyMode &&
        !mobileSession.budgetQueue.isCorrectingBudgetMutation &&
        correctedName.trim().isNotBlank() &&
        correctedName.trim() != mutation.name &&
        (mutation.requiresEncryptionPassword.not() || state.encryptedPassword.isNotBlank())
