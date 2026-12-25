@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.schedules.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.EDIT_ACTION
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.ui.ScheduleActionMenu
import app.tandemforactual.ui.core.ui.ScheduleDeleteHint
import app.tandemforactual.ui.core.ui.ScheduleSheetHeader
import app.tandemforactual.ui.design.rows.rowsAmongFields
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.sheets.rememberDiscardChangesGuard
import app.tandemforactual.ui.design.templates.KeypadBesideWhenShort
import app.tandemforactual.ui.design.templates.LocalKeypadBeside
import app.tandemforactual.ui.design.theme.TandemSpacing
import kotlinx.coroutines.CoroutineScope

/** The selected schedule's sheet: its actions, the edit form, or a pointer to the delete alert. */
@Composable
internal fun ScheduleDetailSheet(
    state: AppState,
    mobileSession: TandemMobileSession,
    selection: ScheduleSelectionState,
    dialog: ScheduleDialogState,
    selectedSchedule: LiveScheduleSummary?,
    scope: CoroutineScope,
    editChanged: Boolean,
    editForm: ScheduleFormSlots,
) {
    val cancelEdit = rememberDiscardChangesGuard(dialog.dialogMode == EDIT_ACTION && editChanged) { dialog.dialogMode = "menu" }
    val dismiss =
        rememberDiscardChangesGuard(dialog.dialogMode == EDIT_ACTION && editChanged) {
            selection.showScheduleEditor = false
            dialog.showDeleteScheduleConfirmation = false
            selection.selectedScheduleId = null
            dialog.dialogMode = "menu"
            state.pendingScheduleToOpenId = null
        }
    TandemTaskSheet(
        visible = selection.showScheduleEditor && selectedSchedule != null,
        onDismissRequest = { if (!mobileSession.isPerformingBudgetAction) dismiss() },
        onDismissed = {
            dialog.showDeleteScheduleConfirmation = false
            selection.selectedScheduleId = null
            dialog.dialogMode = "menu"
            state.pendingScheduleToOpenId = null
        },
    ) {
        if (selectedSchedule != null) {
            editForm.provide {
                SheetCard(
                    maxWidth = 480.dp,
                    header = {
                        ScheduleDetailHeader(mobileSession, dialog, selectedSchedule, dismiss)
                    },
                    actions = if (dialog.dialogMode == EDIT_ACTION) ({ editForm.footer(cancelEdit) }) else null,
                ) {
                    ScheduleDetailBody(state, mobileSession, selection, dialog, selectedSchedule, scope, editForm)
                }
            }
        }
    }
}

/** The selected schedule's actions in the pane beside the list of upcoming bills. */
@Composable
internal fun ScheduleDetailPane(
    state: AppState,
    mobileSession: TandemMobileSession,
    selection: ScheduleSelectionState,
    dialog: ScheduleDialogState,
    selectedSchedule: LiveScheduleSummary,
    scope: CoroutineScope,
    editChanged: Boolean,
    editForm: ScheduleFormSlots,
) {
    val cancelEdit = rememberDiscardChangesGuard(dialog.dialogMode == EDIT_ACTION && editChanged) { dialog.dialogMode = "menu" }
    val close =
        rememberDiscardChangesGuard(dialog.dialogMode == EDIT_ACTION && editChanged) {
            selection.showScheduleEditor = false
            state.pendingScheduleToOpenId = null
            dialog.dialogMode = "menu"
        }
    editForm.provide {
        KeypadBesideWhenShort(
            Modifier.fillMaxSize(),
            side = if (dialog.dialogMode == EDIT_ACTION) ({ editForm.footer(cancelEdit) }) else null,
        ) {
            Column(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = TandemSpacing.screen, vertical = TandemSpacing.large),
                    verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
                ) {
                    ScheduleDetailHeader(mobileSession, dialog, selectedSchedule, close)
                    CompositionLocalProvider(*rowsAmongFields) {
                        ScheduleDetailBody(state, mobileSession, selection, dialog, selectedSchedule, scope, editForm)
                    }
                }
                if (dialog.dialogMode == EDIT_ACTION && !LocalKeypadBeside.current) {
                    Column(
                        Modifier.padding(horizontal = TandemSpacing.screen, vertical = TandemSpacing.medium),
                    ) { editForm.footer(cancelEdit) }
                }
            }
        }
    }
}

@Composable
private fun ScheduleDetailBody(
    state: AppState,
    mobileSession: TandemMobileSession,
    selection: ScheduleSelectionState,
    dialog: ScheduleDialogState,
    selectedSchedule: LiveScheduleSummary,
    scope: CoroutineScope,
    editForm: ScheduleFormSlots,
) {
    when (dialog.dialogMode) {
        DELETE_ACTION -> {
            ScheduleDeleteHint()
        }

        EDIT_ACTION -> {
            editForm.body()
        }

        else -> {
            ScheduleActionMenu(
                state,
                mobileSession,
                selectedSchedule,
                scope,
                onPosted = { selection.showScheduleEditor = false },
                onEdit = { selection.startEditing(dialog) },
                onDelete = {
                    dialog.dialogMode = DELETE_ACTION
                    dialog.showDeleteScheduleConfirmation = true
                },
            )
        }
    }
}

@Composable
private fun ScheduleDetailHeader(
    mobileSession: TandemMobileSession,
    dialog: ScheduleDialogState,
    selectedSchedule: LiveScheduleSummary,
    onClose: () -> Unit,
) {
    ScheduleSheetHeader(mobileSession, selectedSchedule.name, editing = dialog.dialogMode == EDIT_ACTION, onClose = onClose)
}
