package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SyncProtocolLazyTest {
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

    @Test
    fun aLazyResponseReadsTheSameMessagesAndMerkleWhereverTheMerkleStands() {
        for (body in listOf(onlyMessages + onlyMerkle, onlyMerkle + onlyMessages)) {
            val eager = SyncProtocol.decodeResponse(body)
            val lazy = SyncProtocol.decodeResponseLazily(body)

            assertEquals(messages, eager.messages)
            assertEquals(eager.merkle, lazy.merkle)
            assertEquals(messages, lazy.envelopes.toList())
            assertEquals(messages, lazy.envelopes.toList(), "it can be read again")
        }
    }

    @Test
    fun anEmptyBodyHasNoMessages() {
        val lazy = SyncProtocol.decodeResponseLazily(ByteArray(0))

        assertEquals("", lazy.merkle)
        assertTrue(lazy.envelopes.none())
    }

    @Test
    fun aBodyThatEndsEarlyFailsBeforeAnyMessageIsRead() {
        for (body in listOf(onlyMessages, onlyMessages + onlyMerkle)) {
            assertFailsWith<ProtocolException> { SyncProtocol.decodeResponseLazily(body.copyOf(body.size - 1)) }
        }
    }
}
