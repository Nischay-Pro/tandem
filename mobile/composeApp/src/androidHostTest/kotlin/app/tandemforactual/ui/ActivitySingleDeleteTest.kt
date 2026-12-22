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
        val selection = ActivitySelectionState().apply { openedRowId = "part" }
        assertTrue(selection.isOpen("part", "whole", rows))
        assertFalse(selection.isOpen("other", "whole", rows))
        assertTrue(selection.isOpen("other", "other", rows))
        assertFalse(selection.isOpen("part", "other", rows))
        assertFalse(selection.isOpen("part", "", rows))
        assertFalse(selection.isOpen(null, "whole", rows))
    }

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

    @Test
    fun cancellingLetsTheSwipedRowGoRightAway() {
        val selection = ActivitySelectionState()
        selection.deleteOne("settled", reconciled = true) {}
        assertTrue(selection.holdsSwipe("settled"))
        assertFalse(selection.holdsSwipe("other"))

        selection.keepReconciled()

        assertNull(selection.reconciledDeleteId)
        assertFalse(selection.holdsSwipe("settled"))
    }

    @Test
    fun aConfirmedDeleteKeepsTheRowAwayUnlessItFails() =
        runBlocking {
            val selection = ActivitySelectionState()
            val asked = mutableListOf<String>()
            val delete: suspend (String) -> Boolean = { asked.add(it) }
            selection.confirmReconciled(delete)
            assertTrue(asked.isEmpty())

            selection.deleteOne("settled", reconciled = true) {}
            selection.confirmReconciled(delete)
            assertEquals(listOf("settled"), asked)
            assertNull(selection.reconciledDeleteId)
            assertTrue(selection.holdsSwipe("settled"))

            selection.deleteOne("settled", reconciled = true) {}
            selection.confirmReconciled { false }
            assertFalse(selection.holdsSwipe("settled"))

            selection.deleteOne("settled", reconciled = true) {}
            selection.confirmReconciled {
                selection.deleteOne("next", reconciled = true) {}
                false
            }
            assertTrue(selection.holdsSwipe("next"))
        }
}
