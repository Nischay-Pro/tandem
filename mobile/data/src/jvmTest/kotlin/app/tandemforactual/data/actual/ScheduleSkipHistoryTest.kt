package app.tandemforactual.data.actual

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class ScheduleSkipHistoryTest {
    private var now = 1_800_000_000_000L

    private fun fixture(): Pair<ActualDatabase, ActualScheduleEdits> {
        val name = "parity-envelope"
        val entries = ZipArchive.read(checkNotNull(javaClass.getResource("/actual/$name/budget.zip")).readBytes())
        val file =
            File.createTempFile("skip-history", ".sqlite").apply {
                writeBytes(entries.getValue("db.sqlite"))
                deleteOnExit()
            }
        val db = ActualDatabase(BundledSQLiteDriver().open(file.path))
        val store = ActualMessageStore(db)
        val clock = store.loadClock()
        val server = SyncProtocol.decodeResponse(checkNotNull(javaClass.getResource("/actual/$name/sync-response.bin")).readBytes())
        runBlocking {
            ActualSyncEngine(
                store,
                { request -> SyncResponse(server.messages.filter { it.timestamp > request.since }, server.merkle) },
                "g",
                "f",
            ) {
                System.currentTimeMillis()
            }.fullSync(clock, null)
        }
        val writer = ActualWriter(store, clock, { now }) { UUID.randomUUID().toString() }
        return db to ActualBudgetEdits(writer, { "2026-11-21" }).schedules
    }

    private fun ActualScheduleEdits.everyOtherWeek(id: String) =
        edit(
            id,
            buildJsonObject {
                put(
                    "date",
                    buildJsonObject {
                        put("frequency", "weekly")
                        put("start", "2026-11-02")
                        put("interval", 2)
                    },
                )
            },
        )

    @Test
    fun aSkipIsItsOwnChangeAndUndoingItBringsTheDateBack() {
        val (db, schedules) = fixture()
        val id = db.first("SELECT id FROM schedules WHERE tombstone = 0")!!["id"] as String
        schedules.everyOtherWeek(id)
        now += 60_000
        schedules.skip(id, "2026-11-30")
        assertEquals("2026-12-14", schedules.nextDate(id))

        val history = ActualChangeHistory(schedules.writer)
        val skip = history.recent().first()
        val row = skip.rows.single()
        assertEquals("schedules_next_date", row.dataset)
        assertEquals(id, row.current["schedule_id"])
        assertEquals(CrdtValue.Number(20_261_214.0), row.fields.first { it.column == "local_next_date" }.after)

        now += 60_000
        assertEquals(0, history.undo(skip).skipped)
        assertEquals("2026-11-30", schedules.nextDate(id))
    }

    @Test
    fun undoingASkipLeavesADateMovedOnSinceAlone() {
        val (db, schedules) = fixture()
        val id = db.first("SELECT id FROM schedules WHERE tombstone = 0")!!["id"] as String
        schedules.everyOtherWeek(id)
        now += 60_000
        schedules.skip(id, "2026-11-30")
        val history = ActualChangeHistory(schedules.writer)
        val skip = history.recent().first()
        now += 60_000
        schedules.skip(id, "2026-12-14")

        assertEquals(UndoResult(0, 2), history.undo(skip))
        assertEquals("2026-12-28", schedules.nextDate(id))
    }
}
