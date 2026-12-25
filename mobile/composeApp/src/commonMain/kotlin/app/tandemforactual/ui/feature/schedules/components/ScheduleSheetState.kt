package app.tandemforactual.ui.feature.schedules.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.EDIT_ACTION
import app.tandemforactual.ui.core.state.readSaved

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

    /** The open sheet as plain values, for the system to restore after it ends the process. */
    fun snapshot(mode: String): List<Any?> =
        listOf(selectedScheduleId, showScheduleEditor, creating, createKey, createValues.encode(), linkTransactionId, editKey, mode)

    private var restoredMode: String? = null

    /** The mode a restored sheet was in, handed over once to the dialog state made for it. */
    fun takeRestoredMode(): String = restoredMode.also { restoredMode = null } ?: "menu"

    /** Opens what [saved] held, unless it isn't what [snapshot] makes. */
    fun restore(saved: List<Any?>) {
        val read =
            readSaved(saved) {
                val scheduleId = nullableString()
                val showEditor = bool()
                val isCreating = bool()
                val newKey = int()
                val values = ScheduleDraftValues.decode(nullableAny())
                val link = nullableString()
                val newEditKey = int()
                val mode = string()
                values?.let { { applyRestored(scheduleId, showEditor, isCreating, newKey, it, link, newEditKey, mode) } }
            }
        read?.invoke()
    }

    private fun applyRestored(
        scheduleId: String?,
        showEditor: Boolean,
        isCreating: Boolean,
        newKey: Int,
        values: ScheduleDraftValues,
        link: String?,
        newEditKey: Int,
        mode: String,
    ) {
        selectedScheduleId = scheduleId
        showScheduleEditor = showEditor
        creating = isCreating
        createKey = newKey
        createValues = values
        linkTransactionId = link
        editKey = newEditKey
        restoredMode = mode
    }

    val isOpen: Boolean get() = creating || (showScheduleEditor && selectedScheduleId != null)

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
    mode: String = "menu",
) {
    var showDeleteScheduleConfirmation by mutableStateOf(false)
    var dialogMode by mutableStateOf(mode)
}
