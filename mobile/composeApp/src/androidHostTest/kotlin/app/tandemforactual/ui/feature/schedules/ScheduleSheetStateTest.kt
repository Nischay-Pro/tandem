package app.tandemforactual.ui.feature.schedules

import app.tandemforactual.ui.feature.schedules.components.ScheduleDialogState
import app.tandemforactual.ui.feature.schedules.components.ScheduleSelectionState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class ScheduleSheetStateTest {
    @Test
    fun everyEditStartsAFreshForm() {
        val selection = ScheduleSelectionState()
        val dialog = ScheduleDialogState("rent")
        selection.startEditing(dialog)
        val first = selection.editKey
        assertEquals("edit", dialog.dialogMode)
        dialog.dialogMode = "menu"
        selection.startEditing(dialog)
        assertNotEquals(first, selection.editKey)
        assertEquals("edit", dialog.dialogMode)
    }
}
