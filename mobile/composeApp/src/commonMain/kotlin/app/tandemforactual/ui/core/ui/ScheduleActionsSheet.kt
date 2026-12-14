@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import kotlinx.coroutines.launch

/** Posts, skips or deletes a schedule right over the current screen; editing opens it on the Schedules screen. */
@Composable
internal fun ScheduleActionsSheet(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    schedules: List<LiveScheduleSummary>,
    sheet: ScheduleActionsSheetState,
) {
    val scope = rememberCoroutineScope()
    val schedule = schedules.firstOrNull { it.id == sheet.scheduleId }
    val busy = mobileSession.isPerformingBudgetAction
    LaunchedEffect(sheet.visible) {
        if (sheet.visible) mobileSession.feedback.clearBudgetActionMessage()
    }
    TandemTaskSheet(
        visible = sheet.visible && schedule != null,
        onDismissRequest = { if (!busy) sheet.close() },
        onDismissed = sheet::dismissed,
    ) {
        if (schedule != null) {
            SheetCard(
                maxWidth = 480.dp,
                header = { ScheduleSheetHeader(mobileSession, schedule.name, editing = false, onClose = sheet::close) },
            ) {
                if (sheet.confirmingDelete) {
                    ScheduleDeleteHint()
                } else {
                    ScheduleActionMenu(
                        state,
                        mobileSession,
                        schedule,
                        scope,
                        onPosted = sheet::close,
                        onEdit = {
                            sheet.close()
                            openScheduleEditor(state, navigation, schedule.id)
                        },
                        onDelete = { sheet.confirmingDelete = true },
                    )
                }
            }
        }
    }
    if (sheet.confirmingDelete && schedule != null) {
        ScheduleDeleteConfirmationDialog(
            mobileSession,
            schedule,
            onDismissRequest = { if (!busy) sheet.confirmingDelete = false },
            onConfirm = {
                scope.launch {
                    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
                    val deleted = mobileSession.deleteScheduleWithUndo(state.selectedBudgetId, schedule, password)
                    sheet.confirmingDelete = false
                    if (deleted) sheet.close()
                }
            },
        )
    }
}

private fun openScheduleEditor(
    state: AppState,
    navigation: AppNavigation,
    scheduleId: String,
) {
    state.pendingScheduleEditId = scheduleId
    if (!navigation.openSchedule(scheduleId)) state.pendingScheduleEditId = null
}
