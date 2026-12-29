package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

private const val NOW = 1_795_254_060_000L
private const val BYTES = 4_000
private const val FETCH_FIRST = 100
private const val MESSAGES = 400

/** A large log is not sent before the server has been asked what it holds, and what it holds is never sent again. */
class FetchFirstTest {
    private fun envelope(message: CrdtMessage) =
        MessageEnvelope(
            message.timestamp.toString(),
            false,
            SyncProtocol.encode(ActualMessage(message.dataset, message.row, message.column, message.value.serialize())),
        )

    private fun logged(store: ActualMessageStore) =
        store.db
            .query("SELECT timestamp FROM messages_crdt")
            .map {
                it["timestamp"] as String
            }.toSet()

    private fun engine(
        store: ActualMessageStore,
        server: FakeActualServer,
    ) = ActualSyncEngine(store, server, "group", "file", null, maxUploadBytes = BYTES, fetchFirstMessages = FETCH_FIRST) { NOW }

    @Test
    fun aLogTheServerAlreadyHoldsIsNeverSent() {
        val store = crdtDb()
        try {
            val clock = store.loadClock()
            val old =
                (0 until MESSAGES).map {
                    CrdtMessage(
                        clock.clock.send(NOW - DAY),
                        "payees",
                        "p$it",
                        "name",
                        CrdtValue.Text("Payee $it"),
                    )
                }
            store.apply(old, clock, false)
            val newer = CrdtMessage(ActualTimestamp(NOW - HOUR, 0, "0f0f0f0f0f0f0f01"), "payees", "pn", "name", CrdtValue.Text("New"))
            val server = FakeActualServer((old + newer).map(::envelope))

            runBlocking { engine(store, server).fullSync(clock, beforeTheLog) }

            assertEquals(0L, server.sentBytes)
            assertEquals(MESSAGES + 1, logged(store).size)
            assertTrue(server.calls.size <= 3, "${server.calls.size} requests")
        } finally {
            store.db.close()
        }
    }

    @Test
    fun aLogOnlyThePhoneHoldsIsSentOnceAndEveryUploadAsksForNothingOlderThanTheSnapshot() {
        val store = crdtDb()
        try {
            val clock = store.loadClock()
            val mine =
                (0 until MESSAGES).map {
                    CrdtMessage(
                        clock.clock.send(NOW - DAY),
                        "payees",
                        "p$it",
                        "name",
                        CrdtValue.Text("Payee $it"),
                    )
                }
            store.apply(mine, clock, false)
            val server = FakeActualServer()

            runBlocking { engine(store, server).fullSync(clock, beforeTheLog) }

            assertEquals(mine.map { it.timestamp.toString() }.toSet(), server.timestamps)
            assertEquals(0, server.calls.first().sent)
            val uploads = server.calls.filter { it.sent > 0 }
            assertTrue(uploads.size > 1)
            assertEquals(MESSAGES, uploads.sumOf { it.sent })
            assertTrue(
                uploads.dropLast(1).all { it.received == 0 },
                "earlier uploads were answered with the log: ${uploads.map { it.received }}",
            )
        } finally {
            store.db.close()
        }
    }

    @Test
    fun aSmallLogGoesUpInOneRequestWithoutAskingFirst() {
        val store = crdtDb()
        try {
            val clock = store.loadClock()
            val mine =
                (0 until FETCH_FIRST).map {
                    CrdtMessage(
                        clock.clock.send(NOW - DAY),
                        "payees",
                        "p$it",
                        "name",
                        CrdtValue.Text("Payee $it"),
                    )
                }
            store.apply(mine, clock, false)
            val server = FakeActualServer()

            runBlocking { engine(store, server).fullSync(clock, beforeTheLog) }

            assertEquals(mine.map { it.timestamp.toString() }.toSet(), server.timestamps)
            assertTrue(server.calls.first().sent > 0)
        } finally {
            store.db.close()
        }
    }

    @Test
    fun theLogLooksUpWhichTimestampsItHoldsInBatches() {
        val store = crdtDb()
        try {
            val clock = store.loadClock()
            val held =
                (0 until 1_200).map {
                    CrdtMessage(
                        clock.clock.send(NOW - DAY),
                        "payees",
                        "p$it",
                        "name",
                        CrdtValue.Text("Payee $it"),
                    )
                }
            store.apply(held, clock, false)
            val asked = held.map { it.timestamp.toString() } + "2026-01-01T00:00:00.000Z-0000-0000000000000000"

            assertEquals(held.map { it.timestamp.toString() }.toSet(), store.loggedAmong(asked))
            assertEquals(emptySet(), store.loggedAmong(emptyList()))
            assertEquals(1_200, store.countAfter(ActualTimestamp.zero.toString()))
            assertEquals(0, store.countAfter("9999"))
        } finally {
            store.db.close()
        }
    }

    private val beforeTheLog = ActualTimestamp(NOW - 2 * DAY, 0, "0").toString()

    private companion object {
        const val DAY = 86_400_000L
        const val HOUR = 3_600_000L
    }
}
