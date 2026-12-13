package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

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
