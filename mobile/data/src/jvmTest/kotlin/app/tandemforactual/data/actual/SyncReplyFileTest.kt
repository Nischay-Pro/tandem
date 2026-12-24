package app.tandemforactual.data.actual

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.io.write

class SyncReplyFileTest {
    private val messages =
        List(3) { index ->
            MessageEnvelope(
                timestamp = "2026-12-24T10:00:0$index.000Z-0000-aaaaaaaaaaaaaaaa",
                isEncrypted = index == 1,
                content = ByteArray(index * 100) { it.toByte() },
            )
        }
    private val onlyMessages = SyncProtocol.encode(SyncResponse(messages, ""))
    private val onlyMerkle = SyncProtocol.encode(SyncResponse(emptyList(), """{"hash":7}"""))
    private val written = mutableListOf<Path>()

    private fun reply(body: ByteArray): String {
        val path = Path(SystemTemporaryDirectory, "sync-reply-test-${written.size}-${body.size}-${body.contentHashCode()}")
        SystemFileSystem.sink(path).buffered().use { it.write(body) }
        written += path
        return path.toString()
    }

    @AfterTest
    fun removeFiles() = written.forEach { SystemFileSystem.delete(it, mustExist = false) }

    @Test
    fun aReplyInAFileReadsTheSameMessagesAndMerkleWhereverTheMerkleStands() {
        for (body in listOf(onlyMessages + onlyMerkle, onlyMerkle + onlyMessages)) {
            val eager = SyncProtocol.decodeResponse(body)
            val response = SyncProtocol.decodeResponseFile(reply(body))

            assertEquals(messages, eager.messages)
            assertEquals(eager.merkle, response.merkle)
            assertEquals(messages, response.envelopes.toList())
            assertEquals(messages, response.envelopes.toList(), "it can be read again")
        }
    }

    @Test
    fun releasingAReplyDeletesItsFile() {
        val path = reply(onlyMessages + onlyMerkle)
        val response = SyncProtocol.decodeResponseFile(path)

        assertTrue(SystemFileSystem.exists(Path(path)))
        response.release()
        assertFalse(SystemFileSystem.exists(Path(path)))
        response.release()
    }

    @Test
    fun theMessagesOfAReplyInAFileAreNotReadThroughTheList() {
        val response = SyncProtocol.decodeResponseFile(reply(onlyMessages))

        assertFailsWith<IllegalStateException> { response.messages.size }
        assertFailsWith<IllegalStateException> { response.messages[0] }
        assertEquals("in a file", response.messages.toString())
        assertEquals(response.messages, response.messages)
        assertFalse(response.messages == emptyList<MessageEnvelope>())
        assertEquals(0, response.messages.hashCode())
    }

    @Test
    fun anEmptyReplyHasNoMessages() {
        val response = SyncProtocol.decodeResponseFile(reply(ByteArray(0)))

        assertEquals("", response.merkle)
        assertTrue(response.envelopes.none())
    }

    @Test
    fun fieldsThatAreNotTheServersAreSkipped() {
        val unknown =
            byteArrayOf(0x48, 5) + byteArrayOf(0x51) + ByteArray(8) + byteArrayOf(0x5D) + ByteArray(4) +
                byteArrayOf(0x1A, 2, 9, 9)
        val response = SyncProtocol.decodeResponseFile(reply(unknown + onlyMessages + unknown + onlyMerkle))

        assertEquals("""{"hash":7}""", response.merkle)
        assertEquals(messages, response.envelopes.toList())
    }

    @Test
    fun aReplyThatEndsEarlyFails() {
        for (body in listOf(onlyMessages, onlyMessages + onlyMerkle, onlyMerkle + onlyMessages)) {
            for (cut in listOf(1, 2, 150)) {
                assertFailsWith<ProtocolException>("cut $cut") {
                    SyncProtocol.decodeResponseFile(reply(body.copyOf(body.size - cut))).envelopes.toList()
                }
            }
        }
    }

    @Test
    fun aReplyThatIsNotProtobufFails() {
        val bodies =
            listOf(
                byteArrayOf(0x0B),
                byteArrayOf(0x80.toByte()),
                ByteArray(11) { 0x80.toByte() },
                byteArrayOf(0x0A, 100, 1, 2),
                byteArrayOf(0x0A) + ByteArray(9) { 0xFF.toByte() } + byteArrayOf(1),
                byteArrayOf(0x51, 1),
                byteArrayOf(0x5D, 1),
            )
        bodies.forEachIndexed { index, body ->
            assertFailsWith<ProtocolException>("body $index") { SyncProtocol.decodeResponseFile(reply(body)).envelopes.toList() }
        }
    }

    @Test
    fun aMessageLargerThanTheCapIsRefusedButAnythingElseIsNot() {
        val big = SyncProtocol.encode(SyncResponse(listOf(messages[2]), """{"hash":7}"""))
        val reason =
            assertFailsWith<ActualSyncException> {
                SyncProtocol.decodeResponseFile(reply(big), maxMessageBytes = 50).envelopes.toList()
            }.reason

        assertEquals("invalid-sync-reply", reason)
        assertEquals(messages[2], SyncProtocol.decodeResponseFile(reply(big), maxMessageBytes = 400).envelopes.single())
        assertEquals("""{"hash":7}""", SyncProtocol.decodeResponseFile(reply(big), maxMessageBytes = 20).merkle)
    }

    @Test
    fun aReplyWhoseFileIsGoneFails() {
        assertFailsWith<ProtocolException> {
            SyncProtocol.decodeResponseFile(
                Path(SystemTemporaryDirectory, "sync-reply-test-none").toString(),
            )
        }
    }
}
