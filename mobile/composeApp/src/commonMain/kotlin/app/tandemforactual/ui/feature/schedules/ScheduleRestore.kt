@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.schedules

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.showsBudget
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.scheduleCategoryId
import app.tandemforactual.ui.core.ui.ClosedWhenSubmitted
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.feature.schedules.components.ScheduleDialogState
import app.tandemforactual.ui.feature.schedules.components.ScheduleEditDraft
import app.tandemforactual.ui.feature.schedules.components.ScheduleSelectionState
import app.tandemforactual.ui.feature.schedules.components.scheduleDraftValues
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.schedules_changed_elsewhere
import kotlinx.serialization.json.JsonElement

internal const val SCHEDULE_SHEET_FORM = "schedule-sheet"

/** Keeps the open sheet for the system to restore after the process ends, and drops it once its schedule is gone. */
@Composable
internal fun ScheduleSheetSnapshotEffect(
    state: AppState,
    mobileSession: TandemMobileSession,
    selection: ScheduleSelectionState,
    dialog: ScheduleDialogState,
) {
    val budgetId = state.selectedBudgetId
    val scheduleId = selection.selectedScheduleId
    val known = mobileSession.scheduleRecords.any { it.recordId == scheduleId }
    val gone = scheduleId != null && mobileSession.showsBudget(budgetId) && !known
    ClosedWhenSubmitted(state, mobileSession, SCHEDULE_SHEET_FORM) {
        selection.showScheduleEditor = false
        selection.creating = false
    }
    LaunchedEffect(gone) {
        if (gone) {
            selection.selectedScheduleId = null
            selection.showScheduleEditor = false
        }
    }
    LaunchedEffect(selection, dialog, budgetId) {
        snapshotFlow { if (selection.isOpen) selection.snapshot(dialog.dialogMode) else null }.collect { values ->
            if (values == null) {
                state.formSnapshots.drop(SCHEDULE_SHEET_FORM)
            } else {
                state.formSnapshots.put(SCHEDULE_SHEET_FORM, budgetId, values)
            }
        }
    }
    DisposableEffect(selection) { onDispose { state.formSnapshots.drop(SCHEDULE_SHEET_FORM) } }
}

/**
 * Once the schedule is read, starts a restored edit afresh when the schedule changed on another device since the form
 * opened, so that device's edits are never written over.
 */
@Composable
internal fun DropEditOfChangedSchedule(
    state: AppState,
    mobileSession: TandemMobileSession,
    selection: ScheduleSelectionState,
    dialog: ScheduleDialogState,
    draft: ScheduleEditDraft,
    schedule: LiveScheduleSummary?,
    dateValue: JsonElement?,
) {
    LaunchedEffect(draft, schedule?.id, dateValue) {
        if (schedule == null || !draft.restoredUnchecked) return@LaunchedEffect
        draft.restoredUnchecked = false
        val categoryId = scheduleCategoryId(mobileSession.ruleRecords, schedule.ruleId)
        if (scheduleDraftValues(schedule, dateValue, categoryId, state::formatAmount) != draft.startedFrom()) {
            selection.startEditing(dialog)
            mobileSession.feedback.setBudgetActionMessage(uiText(Res.string.schedules_changed_elsewhere), InlineMessageKind.INFO)
        }
    }
}
