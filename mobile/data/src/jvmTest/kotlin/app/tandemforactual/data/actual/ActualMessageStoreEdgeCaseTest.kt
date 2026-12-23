package app.tandemforactual.data.actual

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ActualMessageStoreEdgeCaseTest {
    @Test
    fun aCopysOwnIdIsNeverMadeUp() {
        val db = crdtDb().db
        try {
            assertNull(db.savedNode())
            val whole = """{"timestamp":"${ActualTimestamp(1, 0, "aa")}"}"""
            for ((clock, node) in mapOf("{" to null, "{}" to null, whole to "00000000000000aa")) {
                db.execute("INSERT OR REPLACE INTO messages_clock (id, clock) VALUES (1, ?)", clock)
                assertEquals(node, db.savedNode())
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun countsOnlyThisDevicesMessagesAfterARow() {
        val store = crdtDb()
        try {
            val clock = store.loadClock()
            val own = "00000000000000aa"
            assertEquals(0L, store.db.lastLogged())

            fun save(
                millis: Long,
                node: String,
            ) = store.apply(
                listOf(CrdtMessage(ActualTimestamp(millis, 0, node), "payees", "p$millis", "name", CrdtValue.Text("x"))),
                clock,
                deferUnknownSchema = true,
            )
            save(5_000, own)
            save(6_000, "00000000000000bb")
            val confirmed = store.db.lastLogged()
            save(1_000, own)
            save(7_000, "00000000000000bb")
            save(8_000, own)

            assertEquals(3, store.db.loggedAfter(0, own))
            assertEquals(2, store.db.loggedAfter(confirmed, own))
            assertEquals(0, store.db.loggedAfter(store.db.lastLogged(), own))
        } finally {
            store.db.close()
        }
    }

    @Test
    fun countsTheMessagesOfOneEditOnce() {
        val store = crdtDb()
        try {
            val clock = store.loadClock()
            val own = "00000000000000aa"
            val cells =
                (0 until 4).map { index ->
                    CrdtMessage(ActualTimestamp(5_000, index, own), "payees", "p$index", "name", CrdtValue.Text("x"))
                }
            store.apply(cells, clock, deferUnknownSchema = true)
            store.apply(
                listOf(CrdtMessage(ActualTimestamp(6_000, 0, own), "payees", "p9", "name", CrdtValue.Text("y"))),
                clock,
                deferUnknownSchema = true,
            )

            assertEquals(2, store.db.loggedAfter(0, own))
        } finally {
            store.db.close()
        }
    }

    @Test
    fun aClockCatchesUpWithAnotherConnection() {
        val file =
            kotlin.io.path
                .createTempFile(suffix = ".sqlite")
                .toFile()
        try {
            val first = ActualMessageStore(ActualDatabase(BundledSQLiteDriver().open(file.path)))
            first.db.execute(
                "CREATE TABLE messages_crdt (id INTEGER PRIMARY KEY, timestamp TEXT NOT NULL UNIQUE, dataset TEXT, row TEXT, column TEXT, value BLOB)",
            )
            first.db.execute("CREATE TABLE messages_clock (id INTEGER PRIMARY KEY, clock TEXT)")
            first.db.execute("CREATE TABLE payees (id TEXT PRIMARY KEY, name TEXT, tombstone INTEGER DEFAULT 0)")
            val second = ActualMessageStore(ActualDatabase(BundledSQLiteDriver().open(file.path)))
            val mine = first.loadClock()
            val theirs = second.loadClock()
            theirs.clock.timestamp = mine.clock.timestamp
            second.apply(listOf(msg(5_000, "payees", "name", CrdtValue.Text("Other"))), theirs, deferUnknownSchema = false)
            first.reload(mine)
            assertEquals(theirs.merkle.toJson(), mine.merkle.toJson())
            mine.clock.send(9_000)
            val ahead = mine.clock.timestamp
            first.reload(mine)
            assertEquals(ahead, mine.clock.timestamp)
            first.db.close()
            second.db.close()
        } finally {
            file.delete()
        }
    }

    @Test
    fun messagesApplyWithLastWriterWins() {
        val store = crdtDb()
        val clock = store.loadClock()
        assertEquals(16, clock.clock.timestamp.node.length)
        val applied =
            store.apply(
                listOf(
                    msg(2000, "payees", "name", CrdtValue.Text("New")),
                    msg(1000, "payees", "name", CrdtValue.Text("Old")),
                    msg(1500, "prefs", "budgetName", CrdtValue.Text("x")),
                    msg(1600, "spreadsheet_cells", "expr", CrdtValue.Text("x")),
                ),
                clock,
                deferUnknownSchema = true,
            )
        assertEquals(4, applied.size)
        assertEquals("New", store.db.first("SELECT name FROM payees WHERE id = 'p1'")?.get("name"))
        val replay =
            store.apply(
                listOf(msg(2000, "payees", "name", CrdtValue.Text("New")), msg(1200, "payees", "name", CrdtValue.Text("Older"))),
                clock,
                true,
            )
        assertTrue(replay.isEmpty())
        assertEquals("New", store.db.first("SELECT name FROM payees WHERE id = 'p1'")?.get("name"))
        assertEquals(5, store.messagesSince(ActualTimestamp.zero.toString()).size)
        assertEquals(clock.merkle, store.loadClock().merkle)
        store.apply(
            listOf(msg(3000, "payees", "tombstone", CrdtValue.Number(1.0)), msg(3100, "payees", "name", CrdtValue.Null, row = "p2")),
            clock,
            true,
        )
        assertEquals(1L, store.db.first("SELECT tombstone FROM payees WHERE id = 'p1'")?.get("tombstone"))
        assertNull(store.db.first("SELECT name FROM payees WHERE id = 'p2'")?.get("name"))
    }

    @Test
    fun repeatedTimestampsInOneBatchApplyOnce() {
        val store = crdtDb()
        val clock = store.loadClock()
        val applied =
            store.apply(
                listOf(msg(1000, "payees", "name", CrdtValue.Text("First")), msg(1000, "payees", "name", CrdtValue.Text("First"))),
                clock,
                deferUnknownSchema = true,
            )
        assertEquals(1, applied.size)
        assertEquals(1, store.messagesSince(ActualTimestamp.zero.toString()).size)
        assertEquals("First", store.db.first("SELECT name FROM payees WHERE id = 'p1'")?.get("name"))
    }

    @Test
    fun syncedChangesNeverWriteLocalOnlyTables() {
        val store = crdtDb()
        store.db.execute("CREATE TABLE tandem_prefs (id TEXT PRIMARY KEY, value TEXT)")
        store.db.execute("INSERT INTO tandem_prefs VALUES ('keyId', 'mine')")
        val clock = store.loadClock()
        val hostile =
            listOf(
                "tandem_prefs",
                "messages_clock",
                "MESSAGES_CRDT",
                "sqlite_master",
                "v_transactions",
                "__meta__",
                "kvcache",
                "schedules_json_paths",
            ).mapIndexed { i, table -> msg(1000L + i, table, "value", CrdtValue.Text("theirs"), row = "keyId") }
        assertTrue(store.apply(hostile + msg(2000, "payees", "name", CrdtValue.Text("Ok")), clock, deferUnknownSchema = true).size == 1)
        assertEquals("mine", store.db.first("SELECT value FROM tandem_prefs WHERE id = 'keyId'")?.get("value"))
        assertEquals(1L, store.db.first("SELECT count(*) AS n FROM messages_clock")?.get("n"))
        assertEquals(hostile.size + 1, store.messagesSince(ActualTimestamp.zero.toString()).size)
        assertEquals(clock.merkle, store.loadClock().merkle)

        store.db.execute(
            "CREATE TABLE messages_pending (dataset TEXT NOT NULL, row TEXT NOT NULL, column TEXT NOT NULL, " +
                "timestamp TEXT NOT NULL, value TEXT NOT NULL, PRIMARY KEY (dataset, row, column))",
        )
        store.db.execute("INSERT INTO messages_pending VALUES ('tandem_prefs', 'keyId', 'value', 't', 'S:theirs')")
        assertEquals(0, store.replayPending())
        assertEquals("mine", store.db.first("SELECT value FROM tandem_prefs WHERE id = 'keyId'")?.get("value"))
        assertNull(store.db.first("SELECT 1 AS found FROM messages_pending"))
    }

    @Test
    fun unknownSchemaIsDeferredOrRejected() {
        val store = crdtDb()
        val clock = store.loadClock()
        val future =
            listOf(
                msg(1000, "future_table", "x", CrdtValue.Text("a")),
                msg(1100, "payees", "future_column", CrdtValue.Text("b")),
                msg(1200, "payees", "name", CrdtValue.Unknown("Z:new")),
                msg(1300, "future_table", "x", CrdtValue.Text("c")),
            )
        assertTrue(store.apply(future, clock, deferUnknownSchema = true).isEmpty())
        assertEquals(3L, store.db.first("SELECT count(*) AS n FROM messages_pending")?.get("n"))
        assertEquals("S:c", store.db.first("SELECT value FROM messages_pending WHERE dataset = 'future_table'")?.get("value"))
        assertFailsWith<ActualSchemaException> { store.apply(listOf(msg(2000, "nope", "x", CrdtValue.Text("a"))), clock, false) }
        assertFailsWith<ActualSchemaException> { store.apply(listOf(msg(2100, "payees", "name", CrdtValue.Unknown("Z:1"))), clock, false) }
        assertFailsWith<ActualSchemaException> {
            store.apply(listOf(msg(2200, "payees", "nope", CrdtValue.Text("a"))), clock, false)
        }
    }

    @Test
    fun deferredMessagesApplyOnceTheirSchemaExists() {
        val store = crdtDb()
        val clock = store.loadClock()
        store.apply(
            listOf(
                msg(1000, "future_table", "x", CrdtValue.Text("a")),
                msg(1100, "payees", "future_column", CrdtValue.Text("b")),
                msg(1200, "payees", "name", CrdtValue.Unknown("Z:new")),
                msg(1300, "payees", "strict", CrdtValue.Text("bad"), row = "p3"),
                msg(1400, "payees", "stale", CrdtValue.Text("old")),
            ),
            clock,
            deferUnknownSchema = true,
        )
        assertEquals(5L, store.db.first("SELECT count(*) AS n FROM messages_pending")?.get("n"))
        assertEquals(0, store.replayPending())
        assertEquals(5L, store.db.first("SELECT count(*) AS n FROM messages_pending")?.get("n"))

        store.db.execute("CREATE TABLE future_table (id TEXT PRIMARY KEY, x TEXT)")
        store.db.execute("ALTER TABLE payees ADD COLUMN future_column TEXT")
        store.db.execute("ALTER TABLE payees ADD COLUMN strict INTEGER CHECK (strict IS NULL OR typeof(strict) = 'integer')")
        store.db.execute("ALTER TABLE payees ADD COLUMN stale TEXT")
        store.apply(listOf(msg(1500, "payees", "stale", CrdtValue.Text("new"))), clock, deferUnknownSchema = true)

        assertEquals(2, store.replayPending())
        assertEquals("a", store.db.first("SELECT x FROM future_table WHERE id = 'p1'")?.get("x"))
        assertEquals("b", store.db.first("SELECT future_column FROM payees WHERE id = 'p1'")?.get("future_column"))
        assertEquals("new", store.db.first("SELECT stale FROM payees WHERE id = 'p1'")?.get("stale"))
        assertNull(store.db.first("SELECT 1 AS found FROM payees WHERE id = 'p3'"))
        assertEquals(
            listOf("Z:new"),
            store.db.query("SELECT value FROM messages_pending").map { it["value"] },
        )
    }

    @Test
    fun clockSurvivesBadStoredValues() {
        val store = crdtDb()
        store.db.execute("INSERT INTO messages_clock VALUES (1, 'not json')")
        assertEquals(
            0,
            store
                .loadClock()
                .clock.timestamp.millis,
        )
        store.db.execute(
            """UPDATE messages_clock SET clock = '{"timestamp":"1970-01-01T00:00:00.005Z-0000-00000000000000aa","merkle":{}}'""",
        )
        val clock = store.loadClock()
        assertEquals(5, clock.clock.timestamp.millis)
        store.resetNode(clock)
        assertEquals(
            5,
            store
                .loadClock()
                .clock.timestamp.millis,
        )
        assertTrue(
            store
                .loadClock()
                .clock.timestamp.node != "00000000000000aa",
        )
    }
}
