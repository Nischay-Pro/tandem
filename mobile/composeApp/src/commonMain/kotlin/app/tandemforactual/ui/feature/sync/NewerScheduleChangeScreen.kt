@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_mutation_changed_elsewhere
import app.tandemforactual.ui.generated.resources.sync_conflict_actual
import app.tandemforactual.ui.generated.resources.sync_conflict_keep_actual
import app.tandemforactual.ui.generated.resources.sync_mutation_discard_confirm
import app.tandemforactual.ui.generated.resources.sync_mutation_discard_dismiss
import app.tandemforactual.ui.generated.resources.sync_mutation_discard_title
import app.tandemforactual.ui.generated.resources.sync_mutation_outcome_rejected_on_device
import app.tandemforactual.ui.generated.resources.sync_mutation_what_happened
import app.tandemforactual.ui.generated.resources.sync_needs_review
import app.tandemforactual.ui.generated.resources.sync_newer_use_mine
import app.tandemforactual.ui.generated.resources.sync_schedule_discard_message
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** A schedule change that stopped because another device changed the schedule later: send it anyway, or keep that one. */
@Composable
internal fun NewerScheduleChangeScreen(
    operation: OutboxOperationEntity,
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    liveSchedules: List<LiveScheduleSummary>,
    onDiscard: (String) -> Unit,
) {
    var confirming by rememberSaveable(operation.operationId) { mutableStateOf(false) }
    var answering by remember(operation.operationId) { mutableStateOf(false) }
    val actual = liveSchedules.firstOrNull { it.id == operation.recordId }
    PageColumn {
        ReviewOutcomeCard(
            title = stringResource(Res.string.sync_needs_review),
            explanation = stringResource(Res.string.sync_mutation_outcome_rejected_on_device),
            isRejected = false,
        )
        BudgetMutationChangeDetails(
            scheduleActionTitle(operation.action, actual?.name),
            detail = null,
        )
        val versions = newerScheduleVersions(operation, actual, state, mobileSession)
        if (versions.isNotEmpty()) ConflictCompareTable(versions, stringResource(Res.string.sync_conflict_actual))
        BudgetMutationReasonCard(
            title = stringResource(Res.string.sync_mutation_what_happened),
            explanation = stringResource(Res.string.session_mutation_changed_elsewhere),
        )
        NewerChangeChoice(
            useEnabled = !state.readOnlyMode,
            keepEnabled = !state.readOnlyMode,
            answering = answering,
            onUse = {
                answering = true
                val page = mobileSession.feedback.currentBudgetActionMessageOwner
                mobileSession.sessionScope.launch {
                    val queued = mobileSession.schedules.useOverNewerChange(operation)
                    answering = false
                    withContext(Dispatchers.Main) {
                        if (queued && mobileSession.feedback.currentBudgetActionMessageOwner == page) navigation.back()
                    }
                }
            },
            onKeep = { confirming = true },
        )
    }
    if (confirming) {
        DestructiveConfirmationDialog(
            title = stringResource(Res.string.sync_mutation_discard_title),
            message = stringResource(Res.string.sync_schedule_discard_message),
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

/** The two ways out when another device changed the same thing later; both wait while [answering]. */
@Composable
internal fun NewerChangeChoice(
    useEnabled: Boolean,
    keepEnabled: Boolean,
    answering: Boolean,
    onUse: () -> Unit,
    onKeep: () -> Unit,
) {
    TandemActionButton(
        stringResource(Res.string.sync_newer_use_mine),
        TandemActionButtonTone.PRIMARY,
        Modifier.fillMaxWidth(),
        enabled = useEnabled && !answering,
        loading = answering,
        onClick = onUse,
    )
    TandemActionButton(
        stringResource(Res.string.sync_conflict_keep_actual),
        TandemActionButtonTone.NEUTRAL,
        Modifier.fillMaxWidth(),
        enabled = keepEnabled && !answering,
        onClick = onKeep,
    )
}
