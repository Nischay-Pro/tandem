package app.tandemforactual.data.actual

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.runBlocking

private const val NOW = 1_795_254_060_000L

class ReplyFileSyncTest {
    private fun envelope(
        index: Int,
        cipher: ActualMessageCipher? = null,
    ): MessageEnvelope {
        val binary = SyncProtocol.encode(ActualMessage("payees", "p$index", "name", CrdtValue.Text("Payee $index").serialize()))
        val at = ActualTimestamp(NOW - 100_000 + index, 0, "0123456789abcdef").toString()
        return cipher?.let { MessageEnvelope(at, true, SyncProtocol.encode(it.encrypt(binary))) } ?: MessageEnvelope(at, false, binary)
    }

    private fun merkleOf(envelopes: List<MessageEnvelope>) =
        MerkleTrie()
            .insertAll(envelopes.map { checkNotNull(ActualTimestamp.parse(it.timestamp)) })
            .prune()
            .toJson()
            .toString()

    private fun replyFile(
        envelopes: List<MessageEnvelope>,
        merkle: String,
    ): SyncResponse {
        val file = File.createTempFile("sync-reply-test", ".bin")
        file.writeBytes(SyncProtocol.encode(SyncResponse(envelopes, merkle)))
        return SyncProtocol.decodeResponseFile(file.path)
    }

    private class Device {
        val store = crdtDb()
        val clock = store.loadClock().also { it.clock.timestamp = it.clock.timestamp.copy(node = "0123456789abcdef") }

        fun state() =
            listOf(
                store.db.query("SELECT id, name FROM payees ORDER BY id"),
                store.db.query("SELECT timestamp FROM messages_crdt ORDER BY timestamp"),
                clock.clock.timestamp.toString(),
                clock.merkle.toJson(),
            )
    }

    private fun failsWithNothingApplied(cipher: ActualMessageCipher?) {
        val good = List(60) { envelope(it, cipher) }
        val broken =
            MessageEnvelope(ActualTimestamp(NOW - 50_000, 0, "0123456789abcdef").toString(), cipher != null, byteArrayOf(0x0a, 0x7f))
        val all = good.take(45) + broken + good.drop(45)
        val device = Device()
        val before = device.state()
        val engine =
            ActualSyncEngine(device.store, {
                replyFile(all, merkleOf(good))
            }, "group", "file", cipher) { NOW }

        assertFailsWith<Exception> { runBlocking { engine.fullSync(device.clock, null) } }

        assertEquals(before, device.state())
        assertEquals(
            0L,
            device.store.db
                .first("SELECT count(*) AS n FROM payees")
                ?.get("n"),
        )
    }

    @Test
    fun aCorruptMessageInTheMiddleAppliesNothingAndRestoresTheClock() = failsWithNothingApplied(null)

    @Test
    fun aCorruptEncryptedMessageInTheMiddleAppliesNothingAndRestoresTheClock() = failsWithNothingApplied(CipherForTest())

    private fun replay(count: Int): Device {
        val envelopes = List(count) { envelope(it) }
        val device = Device()
        val engine =
            ActualSyncEngine(device.store, {
                replyFile(envelopes, merkleOf(envelopes))
            }, "group", "file") { NOW }
        assertEquals(count, runBlocking { engine.fullSync(device.clock, null) }.received)
        return device
    }

    @Test
    fun theDefaultBatchSizeHoldsOnEitherSideOfItsBorder() {
        listOf(1_999, 2_000, 2_001, 4_000, 4_001).forEach { count ->
            val device = replay(count)
            assertEquals(
                count.toLong(),
                device.store.db
                    .first("SELECT count(*) AS n FROM payees")
                    ?.get("n"),
                "$count",
            )
            assertEquals(
                count.toLong(),
                device.store.db
                    .first("SELECT count(*) AS n FROM messages_crdt")
                    ?.get("n"),
                "$count",
            )
        }
    }

    private class CipherForTest : ActualMessageCipher {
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
}
