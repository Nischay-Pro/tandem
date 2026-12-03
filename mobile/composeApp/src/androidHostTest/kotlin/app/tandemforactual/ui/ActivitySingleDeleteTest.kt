package app.tandemforactual.ui

import app.tandemforactual.ui.feature.activity.components.ActivitySelectionState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ActivitySingleDeleteTest {
    @Test
    fun aReconciledRowAsksBeforeDeletingAndOthersDeleteRightAway() {
        val selection = ActivitySelectionState()
        var deleted = 0
        selection.deleteOne("plain", reconciled = false) { deleted++ }
        assertEquals(1, deleted)
        assertNull(selection.reconciledDeleteId)

        selection.deleteOne("settled", reconciled = true) { deleted++ }
        assertEquals(1, deleted)
        assertEquals("settled", selection.reconciledDeleteId)
    }
}
