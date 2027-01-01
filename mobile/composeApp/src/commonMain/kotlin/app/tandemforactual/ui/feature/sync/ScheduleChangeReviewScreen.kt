@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budgetMutationStatusLabel
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_check_again
import app.tandemforactual.ui.generated.resources.sync_mutation_discard_confirm
import app.tandemforactual.ui.generated.resources.sync_mutation_discard_dismiss
import app.tandemforactual.ui.generated.resources.sync_mutation_discard_message
import app.tandemforactual.ui.generated.resources.sync_mutation_discard_title
import app.tandemforactual.ui.generated.resources.sync_mutation_discard_uncertain
import app.tandemforactual.ui.generated.resources.sync_mutation_what_happened
import app.tandemforactual.ui.generated.resources.sync_rejected_why
import app.tandemforactual.ui.generated.resources.sync_schedule_fallback_name
import org.jetbrains.compose.resources.stringResource

/** A schedule change Actual refused, or whose result is unknown: what happened, and the way to discard it. */
@Composable
internal fun ScheduleChangeReviewScreen(
    operation: OutboxOperationEntity,
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    onDiscard: (String) -> Unit,
) {
    var confirming by rememberSaveable(operation.operationId) { mutableStateOf(false) }
    val name = scheduleName(operation, mobileSession)
    val fallback = stringResource(Res.string.sync_schedule_fallback_name)
    val replaced = operation.budgetId in mobileSession.replacedBudgets
    val rejected = operation.status == REJECTED_STATUS
    PageColumn {
        ReviewOutcomeCard(
            stringResource(budgetMutationStatusLabel(operation)),
            budgetMutationOutcomeExplanation(operation, null, replaced),
            isRejected = rejected,
        )
        BudgetMutationChangeDetails(
            scheduleActionTitle(operation.action, name),
            detail = savedScheduleDetail(operation, state, mobileSession),
        )
        BudgetMutationReasonCard(
            title = stringResource(if (rejected) Res.string.sync_rejected_why else Res.string.sync_mutation_what_happened),
            explanation = budgetMutationReason(operation, null, name ?: fallback, replaced, mobileSession),
        )
        if (operation.status == UNCERTAIN_STATUS) {
            TandemActionButton(
                stringResource(Res.string.sync_check_again),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                enabled = !state.readOnlyMode && !mobileSession.isSyncing,
            ) { mobileSession.schedules.retryScheduleActionStatus(operation.operationId) }
        }
        TandemActionButton(
            stringResource(Res.string.sync_mutation_discard_confirm),
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
            enabled = !state.readOnlyMode,
        ) { confirming = true }
    }
    if (confirming) {
        DestructiveConfirmationDialog(
            title = stringResource(Res.string.sync_mutation_discard_title),
            message =
                if (operation.status == UNCERTAIN_STATUS) {
                    stringResource(Res.string.sync_mutation_discard_uncertain, name ?: fallback)
                } else {
                    stringResource(Res.string.sync_mutation_discard_message)
                },
            confirmLabel = stringResource(Res.string.sync_mutation_discard_confirm),
            dismissLabel = stringResource(Res.string.sync_mutation_discard_dismiss),
            enabled = !state.readOnlyMode,
            onDismissRequest = { confirming = false },
            onConfirm = {
                confirming = false
                onDiscard(operation.operationId)
                navigation.back()
            },
        )
    }
}

@Composable
private fun scheduleName(
    operation: OutboxOperationEntity,
    mobileSession: TandemMobileSession,
): String? {
    val schedule = mobileSession.scheduleRecords.firstOrNull { it.recordId == operation.recordId }
    return (schedule?.recordName() ?: savedScheduleName(operation))?.let { maskedName(it) }
}
