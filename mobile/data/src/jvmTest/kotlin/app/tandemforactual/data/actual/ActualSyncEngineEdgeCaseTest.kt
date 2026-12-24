package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class ActualSyncEngineEdgeCaseTest {
    private class XorCipher : ActualMessageCipher {
        override val keyId = "key-1"

        override fun encrypt(plaintext: ByteArray) =
            EncryptedData(
                byteArrayOf(1),
                byteArrayOf(2),
                plaintext
                    .map {
                        (it.toInt() xor 0x5a).toByte()
                    }.toByteArray(),
            )

        override fun decrypt(data: EncryptedData) = data.data.map { (it.toInt() xor 0x5a).toByte() }.toByteArray()
    }

    private class FakeServer(
        val cipher: ActualMessageCipher?,
    ) {
        val store = mutableListOf<MessageEnvelope>()
        var merkle = MerkleTrie()
        val requests = mutableListOf<SyncRequest>()

        val transport =
            ActualSyncTransport { request ->
                requests += request
                request.messages.forEach { envelope ->
                    if (store.none { it.timestamp == envelope.timestamp }) {
                        store += envelope
                        merkle = merkle.insert(checkNotNull(ActualTimestamp.parse(envelope.timestamp)))
                    }
                }
                SyncResponse(
                    store.filter {
                        it.timestamp > request.since &&
                            request.messages.none { m ->
                                m.timestamp == it.timestamp
                            }
                    },
                    merkle.prune().toJson().toString(),
                )
            }
    }

    @Test
    fun aLargeUploadGoesUpInChunksUnderTheLimit() {
        val server = FakeServer(null)
        val now = 1_795_254_060_000L
        val store = crdtDb()
        try {
            val clock = store.loadClock()
            store.apply(
                (1..30).map { CrdtMessage(clock.clock.send(now), "payees", "p$it", "name", CrdtValue.Text("Payee $it")) },
                clock,
                false,
            )
            runBlocking {
                ActualSyncEngine(
                    store,
                    server.transport,
                    "group",
                    "file",
                    null,
                    maxUploadBytes = 400,
                ) { now }.fullSync(clock, null)
            }

            assertEquals(30, server.store.size)
            val uploads = server.requests.filter { it.messages.isNotEmpty() }
            assertTrue(uploads.size > 1)
            assertTrue(uploads.all { request -> request.messages.sumOf { it.content.size + it.timestamp.length + 16 } <= 400 })
        } finally {
            store.db.close()
        }
    }

    @Test
    fun twoDevicesConvergeThroughEncryptedSync() {
        val server = FakeServer(XorCipher())
        val now = 1_795_254_060_000L
        val devices =
            List(2) {
                val store = crdtDb()
                val clock = store.loadClock()
                Triple(store, clock, ActualSyncEngine(store, server.transport, "group", "file", XorCipher()) { now })
            }
        val (storeA, clockA, engineA) = devices[0]
        val (storeB, clockB, engineB) = devices[1]
        storeA.apply(listOf(CrdtMessage(clockA.clock.send(now), "payees", "p1", "name", CrdtValue.Text("From A"))), clockA, false)
        val first = runBlocking { engineA.fullSync(clockA, null) }
        assertEquals(0, first.received)
        assertTrue(server.store.single().isEncrypted)
        assertEquals("key-1", server.requests.first().keyId)
        val second = runBlocking { engineB.fullSync(clockB, null) }
        assertEquals(1, second.received)
        assertEquals("From A", storeB.db.first("SELECT name FROM payees WHERE id = 'p1'")?.get("name"))
        assertEquals(clockA.merkle.hash, clockB.merkle.hash)
    }

    @Test
    fun anUnencryptedMessageOnAnEncryptedBudgetIsRejected() {
        val now = 1_795_254_060_000L
        val store = crdtDb()
        try {
            val clock = store.loadClock()
            val timestamp = clock.clock.timestamp
            val injected =
                MessageEnvelope(
                    ActualTimestamp(now, 0, "0000000000000002").toString(),
                    false,
                    SyncProtocol.encode(ActualMessage("payees", "p1", "name", "S:Injected")),
                )
            val error =
                assertFailsWith<ActualSyncException> {
                    runBlocking {
                        ActualSyncEngine(store, { _: SyncRequest -> SyncResponse(listOf(injected), "{}") }, "g", "f", XorCipher()) { now }
                            .fullSync(clock, "x")
                    }
                }
            assertEquals("decrypt-failure", error.reason)
            assertEquals("unencrypted-message", error.message)
            assertNull(store.db.first("SELECT id FROM payees WHERE id = 'p1'"))
            assertTrue(store.messagesSince("1970-01-01T00:00:00.000Z-0000-0000000000000000").isEmpty())
            assertEquals(timestamp, clock.clock.timestamp)
        } finally {
            store.db.close()
        }
    }

    @Test
    fun writerRollbackRestoresTheClockAndMessageLog() {
        val store = crdtDb()
        try {
            val clock = store.loadClock()
            val timestamp = clock.clock.timestamp
            val merkleHash = clock.merkle.hash
            val writer = ActualWriter(store, clock, { 1_795_254_060_000L }) { "p1" }

            assertFailsWith<IllegalStateException> {
                writer.batch {
                    writer.insert("payees", mapOf("name" to "Unsaved"))
                    error("Operation journal was not saved")
                }
            }
            assertEquals(timestamp, clock.clock.timestamp)
            assertEquals(merkleHash, clock.merkle.hash)
            assertTrue(store.messagesSince(timestamp.toString()).isEmpty())
            assertNull(store.db.first("SELECT id FROM payees WHERE id = 'p1'"))
        } finally {
            store.db.close()
        }
    }

    @Test
    fun aFailedApplyRestoresTheClock() {
        val now = 1_000_000_000L
        val store = crdtDb()
        try {
            val clock = store.loadClock()
            store.apply(listOf(msg(500, "payees", "name", CrdtValue.Text("Kept"))), clock, false)
            store.db.execute("CREATE TRIGGER clock_locked BEFORE INSERT ON messages_clock BEGIN SELECT RAISE(ABORT, 'clock locked'); END")
            val timestamp = clock.clock.timestamp
            val merkle = clock.merkle
            val rejected =
                listOf("p2", "p3").mapIndexed { i, row ->
                    val message = ActualMessage("payees", row, "name", "S:x")
                    MessageEnvelope(ActualTimestamp(now + 1000 + i, 0, "0000000000000002").toString(), false, SyncProtocol.encode(message))
                }
            assertFailsWith<Exception> {
                runBlocking {
                    ActualSyncEngine(store, { _: SyncRequest -> SyncResponse(rejected, "{}") }, "g", "f") { now }
                        .fullSync(clock, "x")
                }
            }
            assertEquals(timestamp, clock.clock.timestamp)
            assertEquals(merkle, clock.merkle)
        } finally {
            store.db.close()
        }
    }

    @Test
    fun receiveOnlySyncNeverUploadsPendingChanges() {
        val server = FakeServer(XorCipher())
        val now = 1_795_254_060_000L
        val store = crdtDb()
        try {
            val clock = store.loadClock()
            val engine = ActualSyncEngine(store, server.transport, "group", "file", XorCipher()) { now }
            store.apply(listOf(CrdtMessage(clock.clock.send(now), "payees", "p1", "name", CrdtValue.Text("Pending"))), clock, false)

            runBlocking { engine.fullSync(clock, null, receiveOnly = true) }
            assertTrue(server.requests.size in 2..3)
            assertTrue(server.requests.all { it.messages.isEmpty() })
            assertTrue(server.store.isEmpty())

            runBlocking { engine.fullSync(clock, null) }
            assertEquals(1, server.store.size)
        } finally {
            store.db.close()
        }
    }

    @Test
    fun aServerThatNeverAgreesStopsTheSyncEvenWhileSendingNewMessages() {
        val now = 1_000_000_000L
        val store = crdtDb()
        try {
            val clock = store.loadClock()
            var rounds = 0
            val error =
                assertFailsWith<ActualSyncException> {
                    runBlocking {
                        ActualSyncEngine(store, { _: SyncRequest ->
                            check(++rounds < 200) { "sync never gave up" }
                            val message =
                                MessageEnvelope(
                                    ActualTimestamp(now + rounds, 0, "0000000000000002").toString(),
                                    false,
                                    SyncProtocol.encode(ActualMessage("payees", "p$rounds", "name", "S:x")),
                                )
                            SyncResponse(listOf(message), """{"hash":5,"0":{"hash":5}}""")
                        }, "g", "f") { now }.fullSync(clock, "x")
                    }
                }
            assertEquals("out-of-sync", error.reason)
            assertTrue(rounds <= 101)
        } finally {
            store.db.close()
        }
    }

    @Test
    fun syncReportsActualErrorReasons() {
        val now = 1_000_000_000L
        val store = crdtDb()
        val clock = store.loadClock()

        fun reason(
            cipher: ActualMessageCipher? = null,
            response: (SyncRequest) -> SyncResponse,
        ) = assertFailsWith<ActualSyncException> {
            runBlocking { ActualSyncEngine(store, response::invoke, "g", "f", cipher) { now }.fullSync(clock, "x") }
        }.reason
        val plain =
            MessageEnvelope(
                "1970-01-01T00:00:00.000Z-0000-0000000000000002",
                false,
                SyncProtocol.encode(ActualMessage("payees", "p9", "name", "S:x")),
            )
        val encrypted =
            MessageEnvelope(
                "1970-01-01T00:00:00.000Z-0000-0000000000000003",
                true,
                SyncProtocol.encode(EncryptedData(byteArrayOf(), byteArrayOf(), byteArrayOf())),
            )
        assertEquals("invalid-merkle", reason { SyncResponse(emptyList(), "nope") })
        assertEquals("decrypt-failure", reason { SyncResponse(listOf(encrypted), "{}") })
        val failing =
            object : ActualMessageCipher {
                override val keyId = "k"

                override fun encrypt(plaintext: ByteArray): EncryptedData = error("no key")

                override fun decrypt(data: EncryptedData): ByteArray = error("no key")
            }
        assertEquals("decrypt-failure", reason(failing) { SyncResponse(listOf(encrypted), "{}") })
        assertEquals("invalid-timestamp", reason { SyncResponse(listOf(plain.copy(timestamp = "bad")), "{}") })
        assertEquals(
            "clock-drift",
            reason {
                SyncResponse(listOf(plain.copy(timestamp = ActualTimestamp(now + 3_600_000, 0, "2").toString())), "{}")
            },
        )
        assertEquals("out-of-sync", reason { SyncResponse(emptyList(), """{"hash":5,"0":{"hash":5}}""") })
        store.apply(listOf(CrdtMessage(clock.clock.send(now), "payees", "p1", "name", CrdtValue.Text("A"))), clock, false)
        assertEquals("encrypt-failure", reason(failing) { SyncResponse(emptyList(), "{}") })
    }

    /** The replies a sync asked for and the replies it released, whatever way it ended. */
    private fun releases(
        reply: (SyncRequest) -> SyncResponse,
        sync: suspend (ActualSyncEngine, StoredClock) -> ActualSyncResult,
    ): Pair<Int, Int> {
        val store = crdtDb()
        var asked = 0
        var released = 0
        try {
            val clock = store.loadClock()
            store.apply(
                (1..3).map { CrdtMessage(clock.clock.send(1_000_000_000L), "payees", "p$it", "name", CrdtValue.Text("P$it")) },
                clock,
                false,
            )
            val transport =
                ActualSyncTransport {
                    asked++
                    reply(it).copy(release = { released++ })
                }
            runCatching {
                runBlocking {
                    sync(
                        ActualSyncEngine(store, transport, "g", "f", null, maxUploadBytes = 100) { 1_000_000_000L },
                        clock,
                    )
                }
            }
        } finally {
            store.db.close()
        }
        return asked to released
    }

    @Test
    fun everyReplyIsReleasedHoweverTheSyncEnds() {
        val plain =
            MessageEnvelope(
                "1970-01-01T00:00:00.000Z-0000-0000000000000002",
                false,
                SyncProtocol.encode(ActualMessage("payees", "p9", "name", "S:x")),
            )
        val replies =
            listOf<(SyncRequest) -> SyncResponse>(
                { SyncResponse(emptyList(), "{}") },
                { SyncResponse(emptyList(), "nope") },
                { SyncResponse(listOf(plain.copy(timestamp = "bad")), "{}") },
            )
        for (reply in replies) {
            val (asked, released) = releases(reply) { engine, clock -> engine.fullSync(clock, "x") }
            assertTrue(asked > 0)
            assertEquals(asked, released)
        }
        val (asked, released) = releases({ SyncResponse(emptyList(), "{}") }) { engine, clock -> engine.fullSync(clock, null) }
        assertTrue(asked > 3, "$asked")
        assertEquals(asked, released)
    }
}
