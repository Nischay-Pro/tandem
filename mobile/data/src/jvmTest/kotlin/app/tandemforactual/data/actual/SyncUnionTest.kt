package app.tandemforactual.data.actual

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

private const val NOW = 1_795_254_060_000L
private const val LOCAL_NODE = "b41921fa0ca00e7f"
private const val OTHER_NODE = "0f0f0f0f0f0f0f01"
private const val SEEDS = 60

/** Whatever the order of requests, devices and lost connections, both logs end up holding every message anyone wrote. */
class SyncUnionTest {
    private object FakeCipher : ActualMessageCipher {
        override val keyId = "key-1"

        override fun encrypt(plaintext: ByteArray) =
            EncryptedData(
                ByteArray(12) { 1 },
                ByteArray(16) { 2 },
                plaintext
                    .map {
                        (
                            it.toInt() xor
                                MASK
                        ).toByte()
                    }.toByteArray(),
            )

        override fun decrypt(data: EncryptedData) = data.data.map { (it.toInt() xor MASK).toByte() }.toByteArray()

        private const val MASK = 0x5A
    }

    private fun envelope(
        message: CrdtMessage,
        cipher: ActualMessageCipher?,
    ): MessageEnvelope {
        val binary = SyncProtocol.encode(ActualMessage(message.dataset, message.row, message.column, message.value.serialize()))
        if (cipher == null) return MessageEnvelope(message.timestamp.toString(), false, binary)
        return MessageEnvelope(message.timestamp.toString(), true, SyncProtocol.encode(cipher.encrypt(binary)))
    }

    private fun message(
        random: Random,
        index: Int,
        node: String,
    ) = CrdtMessage(
        ActualTimestamp(NOW - random.nextLong(1, 40) * MINUTE + index, random.nextInt(0, 3), node),
        "payees",
        "p${random.nextInt(0, 12)}",
        "name",
        CrdtValue.Text("Payee $index $node"),
    )

    private fun run(
        seed: Int,
        cipher: ActualMessageCipher?,
    ) {
        val random = Random(seed)
        var index = 0
        val shared = (0 until random.nextInt(0, 30)).map { message(random, index++, OTHER_NODE) }
        val localOnly = (0 until random.nextInt(0, 40)).map { message(random, index++, LOCAL_NODE) }
        val serverOnly = (0 until random.nextInt(0, 40)).map { message(random, index++, OTHER_NODE) }
        val late = (0 until LATE).map { message(random, index++, OTHER_NODE) }
        val written = (shared + localOnly + serverOnly).toMutableList()
        val server = FakeActualServer((shared + serverOnly).map { envelope(it, cipher) })
        server.otherDevices = { request ->
            if (request < LATE && random.nextInt(0, 3) == 0) {
                written += late[request]
                listOf(envelope(late[request], cipher))
            } else {
                emptyList()
            }
        }
        server.lostReplies = (0 until LATE).filter { random.nextInt(0, 4) == 0 }.toSet()
        server.lostRequests = (0 until LATE).filter { random.nextInt(0, 5) == 0 }.toSet()
        val lastSynced = if (random.nextBoolean()) null else ActualTimestamp(NOW - HOUR, 0, "0").toString()
        val store = crdtDb()
        try {
            val clock = store.loadClock()
            store.apply(shared + localOnly, clock, false)
            var result: ActualSyncResult? = null
            repeat(ATTEMPTS) { if (result == null) result = attempt(store, server, cipher, lastSynced) }
            assertTrue(result != null, "seed $seed never finished")
            val local =
                store.db
                    .query("SELECT timestamp FROM messages_crdt")
                    .map { it["timestamp"] as String }
                    .toSet()
            val everything = written.map { it.timestamp.toString() }.toSet()
            assertEquals(everything, server.timestamps, "server, seed $seed")
            assertEquals(everything, local, "phone, seed $seed")
            assertEquals(newestNames(written), names(store), "payees, seed $seed")
        } finally {
            store.db.close()
        }
    }

    /** One sync by an app that has just started, so only what reached the database survives an earlier failure. */
    private fun attempt(
        store: ActualMessageStore,
        server: FakeActualServer,
        cipher: ActualMessageCipher?,
        lastSynced: String?,
    ): ActualSyncResult? {
        val engine =
            ActualSyncEngine(store, server, "group", "file", cipher, maxUploadBytes = BYTES, fetchFirstMessages = FETCH_FIRST) { NOW }
        return runCatching { runBlocking { engine.fullSync(store.loadClock(), lastSynced) } }.getOrNull()
    }

    private fun newestNames(written: List<CrdtMessage>): Map<String, String> =
        written
            .sortedBy { it.timestamp.toString() }
            .associate { it.row to (it.value as CrdtValue.Text).value }

    private fun names(store: ActualMessageStore): Map<String, String> =
        store.db.query("SELECT id, name FROM payees").associate { it["id"] as String to it["name"] as String }

    @Test
    fun everySeedEndsWithBothLogsHoldingEverything() = (0 until SEEDS).forEach { run(it, null) }

    @Test
    fun everySeedEndsWithBothLogsHoldingEverythingWhenEncrypted() = (0 until SEEDS).forEach { run(it, FakeCipher) }

    private companion object {
        const val MINUTE = 60_000L
        const val HOUR = 3_600_000L
        const val LATE = 6
        const val BYTES = 400
        const val FETCH_FIRST = 8
        const val ATTEMPTS = 40
    }
}
