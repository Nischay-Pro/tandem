package app.tandemforactual.ui

import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.feature.activity.components.ActivitySelectionState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class ActivitySingleDeleteTest {
    @Test
    fun aSplitPartStaysTheOpenRowWhileItsWholeSplitIsShown() {
        val rows = listOf("part", "other").map { TransactionItem("Market", "Food", "Today", -1, "M", recordId = it) }
        val selection = ActivitySelectionState().apply { row.openedRowId = "part" }
        assertTrue(selection.row.isOpen("part", "whole", rows))
        assertFalse(selection.row.isOpen("other", "whole", rows))
        assertTrue(selection.row.isOpen("other", "other", rows))
        assertFalse(selection.row.isOpen("part", "other", rows))
        assertFalse(selection.row.isOpen("part", "", rows))
        assertFalse(selection.row.isOpen(null, "whole", rows))
    }

    @Test
    fun aReconciledRowAsksBeforeDeletingAndOthersDeleteRightAway() {
        val selection = ActivitySelectionState()
        var deleted = 0
        selection.row.deleteOne("plain", reconciled = false) { deleted++ }
        assertEquals(1, deleted)
        assertNull(selection.row.reconciledDeleteId)

        selection.row.deleteOne("settled", reconciled = true) { deleted++ }
        assertEquals(1, deleted)
        assertEquals("settled", selection.row.reconciledDeleteId)
    }

    @Test
    fun cancellingLetsTheSwipedRowGoRightAway() {
        val selection = ActivitySelectionState()
        selection.row.deleteOne("settled", reconciled = true) {}
        assertTrue(selection.row.holdsSwipe("settled"))
        assertFalse(selection.row.holdsSwipe("other"))

        selection.row.keepReconciled()

        assertNull(selection.row.reconciledDeleteId)
        assertFalse(selection.row.holdsSwipe("settled"))
    }

    @Test
    fun aConfirmedDeleteKeepsTheRowAwayUnlessItFails() =
        runBlocking {
            val selection = ActivitySelectionState()
            val asked = mutableListOf<String>()
            val delete: suspend (String) -> Boolean = { asked.add(it) }
            selection.row.confirmReconciled(delete)
            assertTrue(asked.isEmpty())

            selection.row.deleteOne("settled", reconciled = true) {}
            selection.row.confirmReconciled(delete)
            assertEquals(listOf("settled"), asked)
            assertNull(selection.row.reconciledDeleteId)
            assertTrue(selection.row.holdsSwipe("settled"))

            selection.row.deleteOne("settled", reconciled = true) {}
            selection.row.confirmReconciled { false }
            assertFalse(selection.row.holdsSwipe("settled"))

            selection.row.deleteOne("settled", reconciled = true) {}
            selection.row.confirmReconciled {
                selection.row.deleteOne("next", reconciled = true) {}
                false
            }
            assertTrue(selection.row.holdsSwipe("next"))
        }
}
