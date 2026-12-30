package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualTimestamp
import app.tandemforactual.data.actual.ChangeSet
import app.tandemforactual.data.actual.UndoResult
import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.store.BudgetReadOnlyException
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.WriteLock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class UndoneChangeTest {
    private fun stamp(
        second: Int,
        node: String = PHONE,
        counter: Int = 0,
    ) = ActualTimestamp(1_800_000_000_000L + second * 1_000L, counter, node).toString()

    private fun set(
        second: Int,
        node: String = PHONE,
        counter: Int = 0,
        extension: Boolean = false,
    ) = ChangeSet(
        stamp(second, node, counter),
        1_800_000_000_000L + second * 1_000L,
        node,
        emptyList(),
        extension,
    )

    /** An undo at [second] of the change made at [of]. */
    private fun undo(
        of: Int,
        second: Int,
        partly: Boolean = false,
        node: String = PHONE,
    ) = UndoneChange(stamp(of), stamp(second - 1, node), stamp(second, node, 3), partly, extension = false)

    @Test
    fun aChangeShowsAsUndoneWholeOrPartly() {
        assertEquals(Undone.WHOLE, UndoneChange.stateOf(listOf(undo(1, 5)), set(1)))
        assertEquals(Undone.PARTLY, UndoneChange.stateOf(listOf(undo(1, 5, partly = true)), set(1)))
        assertNull(UndoneChange.stateOf(listOf(undo(1, 5)), set(2)))
        assertNull(UndoneChange.stateOf(listOf(undo(1, 5)), set(1, node = TABLET)))
        assertNull(UndoneChange.stateOf(listOf(undo(1, 5)), set(1, extension = true)))
    }

    @Test
    fun aChangeListedFromALaterMessageOfTheSameMomentIsStillFound() {
        assertEquals(Undone.WHOLE, UndoneChange.stateOf(listOf(undo(1, 5)), set(1, counter = 2)))
    }

    @Test
    fun anUndoKnowsWhatItWrote() {
        val mark = undo(1, 5)

        assertTrue(mark.wrote(set(5)))
        assertTrue(!mark.wrote(set(1)) && !mark.wrote(set(6)) && !mark.wrote(set(5, node = TABLET)))
    }

    @Test
    fun undoingAnUndoRemovesTheMarkAndUndoingThatOneBringsItBack() {
        val first = undo(1, 5)
        val back = undo(5, 8)
        val again = undo(8, 11)

        assertNull(UndoneChange.stateOf(listOf(first, back), set(1)))
        assertEquals(Undone.WHOLE, UndoneChange.stateOf(listOf(first, back), set(5)))
        assertEquals(Undone.WHOLE, UndoneChange.stateOf(listOf(first, back, again), set(1)))
        assertEquals(Undone.PARTLY, UndoneChange.stateOf(listOf(first, undo(5, 8, partly = true)), set(1)))
    }

    @Test
    fun twoDevicesUndoingTheSameChangeShowOneMark() {
        val marks = listOf(undo(1, 5, partly = true), undo(1, 6, node = TABLET))

        assertEquals(Undone.WHOLE, UndoneChange.stateOf(marks, set(1)))
    }

    @Test
    fun aMarkHoldsIdentifiersOnlyAndABrokenOneIsIgnored() {
        val mark = undo(1, 5, partly = true)

        assertEquals(setOf("change", "after", "upTo", "partly", "extension"), mark.toJson().keys)
        assertEquals(mark, UndoneChange.fromJson(mark.toJson()))
        listOf("change", "after", "upTo").forEach { name ->
            assertNull(UndoneChange.fromJson(JsonObject(mark.toJson() + (name to JsonPrimitive("soon")))))
            assertNull(UndoneChange.fromJson(JsonObject(mark.toJson() - name)))
        }
    }

    @Test
    fun marksReachTheOtherDeviceAndAreNeitherHistoryNorWaiting() =
        devices(2) { _, (phone, tablet) ->
            val mark = undo(1, 5)
            phone.store.save(mark)

            assertTrue(
                phone.store
                    .pendingChanges()
                    .first()
                    .isEmpty(),
            )
            assertTrue(phone.dao.deviceOnlyPlanningRecords().isEmpty())
            assertEquals(listOf(UndoneChange.TYPE), phone.store.backupRecords().map { it.second })
            phone.sync()
            tablet.sync()

            assertEquals(listOf(mark), tablet.store.undoneChanges().first())
            assertTrue(
                tablet.store
                    .history(10)
                    .changes
                    .isEmpty(),
            )
            tablet.store.save(undo(5, 8))
            tablet.sync()
            phone.sync()
            assertNull(UndoneChange.stateOf(phone.store.undoneChanges().first(), set(1)))
        }

    @Test
    fun onlyTheNewestMarksOfEachKindAreKept() =
        devices(1) { _, (phone) ->
            val extension = undo(1, 2).copy(extension = true)
            phone.store.save(extension)
            (1..KEPT_UNDO_MARKS + 2).forEach { phone.store.save(undo(1, it + 10)) }

            val kept = phone.store.undoneChanges().first()

            assertEquals(KEPT_UNDO_MARKS + 1, kept.size)
            assertEquals(extension, kept.first())
            assertEquals(stamp(13, counter = 3), kept[1].upTo)
        }

    @Test
    fun aReadOnlyBudgetShowsMarksButTakesNone() {
        var locked = false
        val lock = WriteLock { if (locked) ReadOnlyReason.entries.first() else null }
        runBlocking {
            val phone = Device(FakeServer(), PlanningCipher.newKey(), 1_000, lock)
            phone.store.save(undo(1, 5))
            locked = true

            assertFailsWith<BudgetReadOnlyException> { phone.store.save(undo(2, 6)) }
            assertEquals(
                1,
                phone.store
                    .undoneChanges()
                    .first()
                    .size,
            )
            phone.db.closeDatabase()
        }
    }

    @Test
    fun aPlanningUndoSaysWhatItWrote() =
        devices(1) { _, (phone) ->
            phone.store.put("check:a", IgnoredCheck.TYPE, IgnoredCheck.toJson("a"))
            val change =
                phone.store
                    .history(10)
                    .changes
                    .single()
            phone.time += 1_000

            val result: UndoResult = phone.store.undo(change.id)

            val (after, upTo) = result.wrote!!
            val undoing =
                phone.store
                    .history(10)
                    .changes
                    .first()
            assertTrue(UndoneChange(change.id, after, upTo, partly = false, extension = true).wrote(undoing))
        }

    private companion object {
        const val PHONE = "00000000000000AA"
        const val TABLET = "00000000000000BB"
    }
}
