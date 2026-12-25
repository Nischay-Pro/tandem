package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

private const val NOW = 1_795_254_060_000L
private const val LIMIT = 20_000
private const val MESSAGES = 5_000

/** A budget's whole message log goes up a page at a time, so the log's size never decides how much is held. */
class UploadPagesTest {
    private val events = mutableListOf<String>()
    private val received = HashSet<String>()
    private var merkle = MerkleTrie()
    private val requestSizes = mutableListOf<Int>()

    private val guard =
        object : ActualStoreGuard {
            override suspend fun <T> locked(block: suspend () -> T): T {
                events += "read"
                return block()
            }
        }

    private val transport =
        ActualSyncTransport { request ->
            if (request.messages.isNotEmpty()) {
                events += "send"
                requestSizes += request.messages.sumOf { it.content.size + it.timestamp.length + 16 }
            }
            request.messages.forEach { envelope ->
                if (received.add(envelope.timestamp)) merkle = merkle.insert(checkNotNull(ActualTimestamp.parse(envelope.timestamp)))
            }
            SyncResponse(emptyList(), merkle.prune().toJson().toString())
        }

    @Test
    fun everyRequestIsReadAndSentBeforeTheNextPageOfTheLogIsRead() {
        val store = crdtDb()
        try {
            val clock = store.loadClock()
            store.apply(
                (1..MESSAGES).map { CrdtMessage(clock.clock.send(NOW), "payees", "p$it", "name", CrdtValue.Text("Payee $it")) },
                clock,
                false,
            )
            events.clear()

            runBlocking { ActualSyncEngine(store, transport, "group", "file", null, LIMIT, guard) { NOW }.fullSync(clock, null) }

            assertEquals(MESSAGES, received.size)
            assertTrue(requestSizes.all { it <= LIMIT }, "$requestSizes")
            val sends = events.indices.filter { events[it] == "send" }
            assertTrue(sends.size > 1)
            assertTrue(
                (sends.first()..sends.last()).any { events[it] == "read" },
                "The log was read whole before the first request went out",
            )
        } finally {
            store.db.close()
        }
    }

    @Test
    fun aPageIsReadThroughTheTimestampIndexWithoutSorting() {
        val store = crdtDb()
        try {
            val plan =
                store.db
                    .query(
                        "EXPLAIN QUERY PLAN SELECT timestamp, dataset, row, column, value FROM messages_crdt " +
                            "WHERE timestamp > ? ORDER BY timestamp LIMIT ?",
                        "0",
                        10,
                    ).joinToString { it["detail"] as String }
            assertTrue("USING INDEX" in plan.uppercase() || "USING COVERING INDEX" in plan.uppercase(), plan)
            assertTrue("TEMP B-TREE" !in plan.uppercase(), plan)
        } finally {
            store.db.close()
        }
    }

    @Test
    fun aRowStoredInAnotherFormAtAPageEdgeIsNeitherSkippedNorRepeated() {
        val store = crdtDb()
        try {
            val stamps =
                listOf(
                    "2026-12-01T10:00:00.000Z-0001-A1B2C3D4E5F60718",
                    "2026-12-01T10:00:00.000Z-00ab-A1B2C3D4E5F60718",
                    "2026-12-01T10:00:00.000Z-00ac-A1B2C3D4E5F60718",
                )
            stamps.forEachIndexed { index, stamp ->
                store.db.execute(
                    "INSERT INTO messages_crdt (timestamp, dataset, row, column, value) VALUES (?, 'payees', ?, 'name', ?)",
                    stamp,
                    "p$index",
                    CrdtValue.Text("Payee $index").serialize(),
                )
            }
            val first = store.messagePage("0", 2)
            val second = store.messagePage(first.last().first, 2)
            assertEquals(listOf("p0", "p1"), first.map { it.second.row })
            assertEquals(listOf("p2"), second.map { it.second.row })
        } finally {
            store.db.close()
        }
    }
}
