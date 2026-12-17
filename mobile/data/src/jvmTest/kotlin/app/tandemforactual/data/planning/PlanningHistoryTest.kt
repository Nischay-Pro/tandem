package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.CrdtValue
import app.tandemforactual.data.actual.FieldChange
import app.tandemforactual.data.actual.UndoResult
import app.tandemforactual.data.database.closeDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class PlanningHistoryTest {
    private val house = SavingsGoal("g", "House", 1_000_000, "EUR")

    private suspend fun Device.targets() = goals().map { it.targetMinor }

    @Test
    fun undoAndRedoAreSyncedChangesThatConvergeOnAnotherDevice() =
        devices(2) { server, (phone, tablet) ->
            phone.store.save(house)
            phone.sync()
            tablet.sync()
            phone.time = 2_000
            val beforeEdit = phone.store.changeMark()
            phone.store.save(house.copy(targetMinor = 1_200_000))
            phone.sync()
            tablet.sync()
            val sent = server.cells.values.maxOf { it.message.timestamp }

            phone.time = 3_000
            val beforeUndo = phone.store.changeMark()
            assertEquals(UndoResult(1, 0), phone.store.undoSince(beforeEdit))
            assertEquals(listOf(1_000_000L), phone.targets())
            assertEquals(1, phone.dao.pendingMessages("b").size)
            phone.sync()
            tablet.sync()
            assertEquals(listOf(1_000_000L), tablet.targets())
            assertTrue(server.cells.values.maxOf { it.message.timestamp } > sent)

            phone.time = 4_000
            assertEquals(UndoResult(1, 0), phone.store.undoSince(beforeUndo))
            phone.sync()
            tablet.sync()
            assertEquals(listOf(1_200_000L), phone.targets())
            assertEquals(listOf(1_200_000L), tablet.targets())
            assertEquals(
                4,
                phone.store
                    .history(50)
                    .changes.size,
            )
        }

    @Test
    fun historyShowsEachFieldBeforeAndAfterOnEveryDevice() =
        devices(2) { _, (phone, tablet) ->
            phone.store.save(house)
            phone.sync()
            tablet.sync()
            phone.time = 2_000
            phone.store.save(house.copy(targetMinor = 1_200_000))
            phone.sync()
            tablet.sync()

            val history = phone.store.history(50)
            val (edit, created) = history.changes
            assertTrue(edit.extension)
            assertEquals(history.node, edit.node)
            assertEquals(2_000, edit.millis)
            val row = edit.rows.single()
            assertEquals(SavingsGoal.TYPE, row.dataset)
            assertEquals("g", row.row)
            assertEquals("House", row.current["name"])
            assertEquals(
                listOf(FieldChange("targetMinor", CrdtValue.Text("1000000"), CrdtValue.Text("1200000"), edit.id)),
                row.fields,
            )
            val fields =
                created.rows
                    .single()
                    .fields
                    .associateBy { it.column }
            assertEquals(CrdtValue.Null, fields.getValue("name").before)
            assertEquals(CrdtValue.Text("\"House\""), fields.getValue("name").after)
            assertEquals(CrdtValue.Number(0.0), fields.getValue(TOMBSTONE).after)

            val seen = tablet.store.history(50)
            assertNotEquals(seen.node, seen.changes.first().node)
            assertEquals(history.node, seen.changes.first().node)
            assertEquals(
                CrdtValue.Text("1000000"),
                seen.changes
                    .first()
                    .rows
                    .single()
                    .fields
                    .single()
                    .before,
            )
            assertEquals(
                1,
                phone.store
                    .history(1)
                    .changes.size,
            )
        }

    @Test
    fun undoLeavesAFieldANewerRemoteEditChanged() =
        devices(2) { _, (phone, tablet) ->
            phone.store.save(house)
            phone.sync()
            tablet.sync()
            phone.time = 2_000
            val mark = phone.store.changeMark()
            phone.store.save(house.copy(targetMinor = 1_200_000, name = "Flat"))
            phone.sync()
            tablet.sync()
            tablet.time = 3_000
            tablet.store.save(house.copy(targetMinor = 1_500_000, name = "Flat"))
            tablet.sync()
            phone.sync()

            phone.time = 4_000
            assertEquals(UndoResult(1, 1), phone.store.undoSince(mark))
            phone.sync()
            tablet.sync()
            val merged = SavingsGoal("g", "House", 1_500_000, "EUR")
            assertEquals(listOf(merged), phone.goals())
            assertEquals(listOf(merged), tablet.goals())
            assertEquals(UndoResult(0, 0), tablet.store.undoSince(tablet.store.changeMark()))
        }

    @Test
    fun anOfflineUndoBeatsAnOlderRemoteEditAndLosesToANewerOne() =
        devices(2) { _, (phone, tablet) ->
            phone.store.save(house)
            phone.sync()
            tablet.sync()
            phone.time = 3_000
            val mark = phone.store.changeMark()
            phone.store.save(house.copy(targetMinor = 1_200_000))
            phone.sync()
            tablet.sync()

            tablet.time = 3_500
            tablet.store.save(house.copy(targetMinor = 1_300_000))
            phone.time = 4_000
            val beforeUndo = phone.store.changeMark()
            assertEquals(UndoResult(1, 0), phone.store.undoSince(mark))
            tablet.sync()
            phone.sync()
            tablet.sync()
            assertEquals(listOf(1_000_000L), phone.targets())
            assertEquals(listOf(1_000_000L), tablet.targets())

            phone.time = 5_000
            phone.store.undoSince(beforeUndo)
            tablet.time = 6_000
            tablet.store.save(house.copy(targetMinor = 2_000_000))
            phone.sync()
            tablet.sync()
            phone.sync()
            assertEquals(listOf(2_000_000L), phone.targets())
            assertEquals(listOf(2_000_000L), tablet.targets())
        }

    @Test
    fun undoingACreationDeletesTheRecordAndUndoingThatBringsItBack() =
        devices(2) { _, (phone, tablet) ->
            phone.store.save(house)
            phone.sync()
            tablet.sync()
            val created =
                phone.store
                    .history(50)
                    .changes
                    .single()
            phone.time = 2_000
            assertEquals(UndoResult(4, 0), phone.store.undo(created.id))
            assertEquals(emptyList(), phone.goals())
            val deletion =
                phone.store
                    .history(50)
                    .changes
                    .first()
            assertTrue(deletion.rows.single().deleted)
            phone.sync()
            tablet.sync()
            assertEquals(emptyList(), tablet.goals())

            tablet.time = 3_000
            assertEquals(
                UndoResult(4, 0),
                tablet.store.undo(
                    tablet.store
                        .history(50)
                        .changes
                        .first()
                        .id,
                ),
            )
            tablet.sync()
            phone.sync()
            assertEquals(listOf(house), phone.goals())
            assertEquals(UndoResult(0, 0), phone.store.undo("not a timestamp"))
            assertEquals(UndoResult(0, 4), phone.store.undo(created.id))
        }

    @Test
    fun undoingADeletionRestoresEveryField() =
        devices(1) { _, (phone) ->
            phone.store.save(house.copy(targetDate = "2030-01-01"))
            phone.time = 2_000
            val mark = phone.store.changeMark()
            phone.store.delete("g", SavingsGoal.TYPE)
            assertEquals(emptyList(), phone.goals())
            assertEquals(UndoResult(5, 0), phone.store.undoSince(mark))
            assertEquals(listOf(house.copy(targetDate = "2030-01-01")), phone.goals())
        }

    @Test
    fun aPrivateRecordsChangesStayOnTheDeviceAndUndoAsWell() =
        devices(1) { _, (phone) ->
            val first = phone.store.changeMark()
            assertEquals(first, phone.store.changeMark())
            phone.store.save(house.copy(shared = false))
            val change =
                phone.store
                    .history(50)
                    .changes
                    .single()
            assertEquals(
                setOf("name", "targetMinor", "currency", PRIVATE),
                change.rows
                    .single()
                    .fields
                    .map { it.column }
                    .toSet(),
            )
            assertTrue(phone.dao.allHistory("b").none { it.shared })
            phone.time = 2_000
            val mark = phone.store.changeMark()
            phone.store.save(house.copy(shared = false, name = "Cabin"))
            assertEquals(UndoResult(1, 0), phone.store.undoSince(mark))
            assertEquals(listOf("House"), phone.goals().map { it.name })
            assertEquals(UndoResult(4, 0), phone.store.undoSince(first))
            assertEquals(emptyList(), phone.goals())
            assertNull(phone.dao.find("b", "g"))
        }

    @Test
    fun undoingAChangeToARecordDeletedSinceLeavesItDeleted() =
        devices(1) { _, (phone) ->
            phone.store.save(house)
            phone.time = 2_000
            phone.store.save(house.copy(targetMinor = 1_200_000))
            val edit =
                phone.store
                    .history(50)
                    .changes
                    .first()
            phone.time = 3_000
            phone.store.delete("g", SavingsGoal.TYPE)

            assertEquals(UndoResult(0, 0, 1), phone.store.undo(edit.id))
            assertEquals(emptyList(), phone.goals())
        }

    @Test
    fun deletingAPrivateRecordIsKeptInTheHistoryAndUndoingItBringsItBack() =
        devices(1) { _, (phone) ->
            val goal = house.copy(shared = false)
            phone.store.save(goal)
            phone.time = 2_000
            phone.store.save(goal.copy(targetMinor = 1_200_000))
            val edit =
                phone.store
                    .history(50)
                    .changes
                    .first()
            phone.time = 3_000
            phone.store.delete("g", SavingsGoal.TYPE)

            val deletion =
                phone.store
                    .history(50)
                    .changes
                    .first()
            assertTrue(edit.local)
            assertTrue(deletion.local)
            val row = deletion.rows.single()
            assertTrue(row.deleted)
            assertEquals(CrdtValue.Text("\"House\""), row.fields.single { it.column == "name" }.before)
            assertNull(phone.dao.find("b", "g"))
            assertTrue(phone.dao.allHistory("b").none { it.shared })
            assertEquals(UndoResult(0, 0, 1), phone.store.undo(edit.id))

            phone.time = 4_000
            assertEquals(UndoResult(5, 0), phone.store.undo(deletion.id))
            assertEquals(listOf(goal.copy(targetMinor = 1_200_000)), phone.goals())
            assertEquals(UndoResult(0, 5), phone.store.undo(deletion.id))
            assertTrue(phone.dao.allHistory("b").none { it.shared })
        }

    @Test
    fun historyNamesRecordsWithNonTextFieldsAndKeepsOnlyTheNewestEntries() =
        runBlocking {
            val db = planningDatabase()
            try {
                val dao = db.planningRecordDao()
                val cipher = PlanningCipher(PlanningCipher.newKey())
                val log = PlanningLog(dao, "b", historyLimit = 3) { 1_000 }
                val tags = JsonArray(listOf(JsonPrimitive("a")))
                val body = JsonObject(mapOf("name" to JsonPrimitive("Food"), "tags" to tags, "note" to JsonPrimitive("n")))
                log.write(cipher, CustomReport.TYPE, "r", body, deleted = false)

                assertEquals(3, dao.allHistory("b").size)
                val undo = PlanningUndo(dao, "b", log)
                val current =
                    undo
                        .history(cipher, 10)
                        .single()
                        .rows
                        .single()
                        .current
                assertEquals(mapOf("name" to "Food", "tags" to "[\"a\"]", "note" to "n"), current)
                assertEquals(emptyList(), undo.history(PlanningCipher(PlanningCipher.newKey()), 10))
            } finally {
                db.closeDatabase()
            }
        }

    @Test
    fun replacingTheKeyKeepsTheHistoryReadable() =
        runBlocking {
            val db = planningDatabase()
            try {
                val dao = db.planningRecordDao()
                val from = PlanningCipher.newKey()
                val to = PlanningCipher.newKey()
                PlanningStore(dao, "b", PlanningCipher(from)) { 1_000 }.save(house)
                val stranger = PlanningChange(SavingsGoal.TYPE, "x", "name", CrdtValue.Text("\"Other\""))
                dao.insertHistory(
                    PlanningCipher(PlanningCipher.newKey()).sealHistory("b", "stray", stranger, CrdtValue.Null, shared = true),
                )

                PlanningSync(dao, "b", FakeServer().transport()) { 1_000 }.switchKey(from, to) {}
                val history = PlanningStore(dao, "b", PlanningCipher(to)) { 2_000 }.history(50)
                assertEquals(
                    setOf("name", "targetMinor", "currency", TOMBSTONE),
                    history.changes
                        .single()
                        .rows
                        .single()
                        .fields
                        .map { it.column }
                        .toSet(),
                )
                assertEquals(5, dao.allHistory("b").size)
            } finally {
                db.closeDatabase()
            }
        }

    @Test
    fun pendingChangesListRecordsUntilExtensionSyncStoresThem() =
        devices(1) { _, (phone) ->
            phone.store.save(house)
            val pending =
                phone.store
                    .pendingChanges()
                    .first()
                    .single()
            assertEquals(SavingsGoal.TYPE, pending.recordType)
            assertEquals("g", pending.recordId)
            assertEquals(setOf("name", "targetMinor", "currency"), pending.fields.toSet())
            assertEquals(house, SavingsGoal.fromJson("g", checkNotNull(pending.record)))

            phone.sync()
            assertEquals(emptyList(), phone.store.pendingChanges().first())
            phone.store.delete("g", SavingsGoal.TYPE)
            assertNull(
                phone.store
                    .pendingChanges()
                    .first()
                    .single()
                    .record,
            )
        }

    @Test
    fun receiptPhotosStayOutOfTheHistory() =
        devices(2) { _, (phone, tablet) ->
            phone.store.put("p", ReceiptPhotos.PART_TYPE, JsonObject(mapOf("data" to JsonPrimitive("abc"))))
            phone.sync()
            tablet.sync()
            assertTrue(phone.dao.allHistory("b").isEmpty())
            assertTrue(tablet.dao.allHistory("b").isEmpty())
            assertEquals(
                listOf("data", TOMBSTONE),
                tablet.dao
                    .allMessages("b")
                    .map { it.field }
                    .sorted(),
            )
        }

    @Test
    fun forgettingABudgetForgetsItsHistory() =
        devices(1) { _, (phone) ->
            phone.store.save(house)
            phone.dao.deleteBudget("b")
            assertTrue(phone.dao.allHistory("b").isEmpty())
            phone.store.save(house)
            phone.dao.deleteAll()
            assertTrue(phone.dao.allHistory("b").isEmpty())
        }
}
