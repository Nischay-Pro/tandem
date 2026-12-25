package app.tandemforactual.ui

import app.tandemforactual.ui.core.session.activity.SelectAllRows
import app.tandemforactual.ui.feature.activity.components.ActivitySelectionState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class ActivitySelectAllRaceTest {
    private val everyRow = SelectAllRows(linkedSetOf("rent-1", "rent-2", "grocery-1"), 3)

    private fun leavingByUntickingTheLastRow(selection: ActivitySelectionState) = selection.toggle("grocery-1")

    private fun leavingByClose(selection: ActivitySelectionState) = selection.clear()

    private fun leavingBySelectAllToggledOff(selection: ActivitySelectionState) = selection.selectAll(emptySet())

    private fun leavingByKeepOnlyNothing(selection: ActivitySelectionState) = selection.keepOnly(emptySet(), selection.generation)

    @Test
    fun aSelectAllReadFinishingAfterTheModeWasLeftLeavesTheNextSelectionAlone() =
        runTest {
            val ways =
                listOf(
                    this@ActivitySelectAllRaceTest::leavingByUntickingTheLastRow,
                    this@ActivitySelectAllRaceTest::leavingByClose,
                    this@ActivitySelectAllRaceTest::leavingBySelectAllToggledOff,
                    this@ActivitySelectAllRaceTest::leavingByKeepOnlyNothing,
                )
            for (leave in ways) {
                val selection = ActivitySelectionState()
                val read = CompletableDeferred<SelectAllRows?>()
                val scope = TestScope(StandardTestDispatcher(testScheduler))
                selection.startSelecting("grocery-1")
                selection.selectEvery(scope) { read.await() }
                advanceUntilIdle()
                assertTrue(selection.isSelectingAll)

                leave(selection)
                assertFalse(selection.selectionMode)
                assertTrue(selection.selectedTransactionIds.isEmpty())
                selection.startSelecting("rent-1")
                read.complete(everyRow)
                advanceUntilIdle()

                assertEquals(setOf("rent-1"), selection.selectedTransactionIds)
                assertTrue(selection.everyId.isEmpty())
                assertFalse(selection.isSelectingAll)
            }
        }

    @Test
    fun aSelectAllReadThatIsStillCurrentPicksEveryRow() =
        runTest {
            val selection = ActivitySelectionState()
            val scope = TestScope(StandardTestDispatcher(testScheduler))
            selection.startSelecting("rent-1")
            selection.selectEvery(scope) { SelectAllRows(linkedSetOf("rent-1", "grocery-1"), 2) }
            advanceUntilIdle()
            assertEquals(setOf("rent-1", "grocery-1"), selection.selectedTransactionIds)
            assertEquals(2L, selection.everyTotal)
            assertFalse(selection.isSelectingAll)
        }

    @Test
    fun theIdsAreHeldOnlyWhileTheModeIsOnAndTheDeleteQuestionNeverOpensAfterAClear() {
        val selection = ActivitySelectionState()
        selection.selectAll(setOf("rent-1"))
        assertTrue(selection.selectedTransactionIds.isEmpty())

        selection.startSelecting("rent-1")
        val started = selection.generation
        selection.clear()
        selection.askToDelete(started)
        assertFalse(selection.askingToDelete)

        selection.startSelecting("rent-1")
        selection.askToDelete()
        assertTrue(selection.askingToDelete)
        selection.answerDelete(confirmed = true)
        val running = selection.generation
        selection.clear()
        selection.endDelete(running, setOf("rent-1"))
        assertTrue(selection.selectedTransactionIds.isEmpty())
        assertFalse(selection.selectionMode)
        assertFalse(selection.isDeletingSelection)
    }

    @Test
    fun aPruneFromBeforeTheSelectionChangedIsIgnored() {
        val selection = ActivitySelectionState()
        selection.startSelecting("rent-1")
        val stale = selection.generation
        selection.clear()
        selection.startSelecting("grocery-1")
        selection.keepOnly(emptySet(), stale)
        assertEquals(setOf("grocery-1"), selection.selectedTransactionIds)
    }
}
