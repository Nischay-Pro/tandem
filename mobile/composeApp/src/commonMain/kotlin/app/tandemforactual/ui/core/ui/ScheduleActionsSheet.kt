@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet

/** Which schedule's actions are open over the current screen, and whether its delete alert shows. */
internal class ScheduleActionsSheetState {
    var scheduleId by mutableStateOf<String?>(null)
        private set
    var visible by mutableStateOf(false)
        private set
    var confirmingDelete by mutableStateOf(false)

    fun open(id: String) {
        scheduleId = id
        confirmingDelete = false
        visible = true
    }

    fun close() {
        visible = false
    }

    fun dismissed() {
        scheduleId = null
        confirmingDelete = false
    }
}

@Composable
internal fun rememberScheduleActionsSheetState(budgetId: String): ScheduleActionsSheetState =
    remember(budgetId) { ScheduleActionsSheetState() }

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
                runScheduleAction(state, mobileSession, scope, schedule, "delete") { deleted ->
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
