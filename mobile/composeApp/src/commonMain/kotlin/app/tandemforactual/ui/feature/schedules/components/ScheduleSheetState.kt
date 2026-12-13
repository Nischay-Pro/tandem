package app.tandemforactual.ui.feature.schedules.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.EDIT_ACTION

/** Which schedule's action sheet is open, or the new schedule being made and the transaction it came from. */
internal class ScheduleSelectionState {
    var selectedScheduleId by mutableStateOf<String?>(null)
    var showScheduleEditor by mutableStateOf(false)
    var creating by mutableStateOf(false)
    var createKey by mutableIntStateOf(0)
    var createValues by mutableStateOf(ScheduleDraftValues())
    var linkTransactionId by mutableStateOf<String?>(null)
    var editKey by mutableIntStateOf(0)
    var editOnOpen by mutableStateOf(false)

    fun startCreating(
        values: ScheduleDraftValues,
        transactionId: String? = null,
    ) {
        showScheduleEditor = false
        createValues = values
        linkTransactionId = transactionId
        createKey += 1
        creating = true
    }

    /** Opens the edit form afresh from the schedule as it is now, dropping whatever an earlier edit left in it. */
    fun startEditing(dialog: ScheduleDialogState) {
        editKey += 1
        dialog.dialogMode = EDIT_ACTION
    }
}

/** The open sheet's mode ("menu", "edit" or "delete") for one schedule, and whether the delete alert shows. */
internal class ScheduleDialogState(
    val scheduleId: String?,
) {
    var showDeleteScheduleConfirmation by mutableStateOf(false)
    var dialogMode by mutableStateOf("menu")
}
