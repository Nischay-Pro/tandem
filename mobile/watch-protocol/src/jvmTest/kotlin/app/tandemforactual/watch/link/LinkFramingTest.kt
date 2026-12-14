package app.tandemforactual.watch.link

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest

class LinkFramingTest {
    /** Hands out [bytes] one at a time, as a slow socket might. */
    private class TrickleInput(
        private val bytes: ByteArray,
    ) : LinkInput {
        private var at = 0

        override suspend fun read(
            buffer: ByteArray,
            offset: Int,
            length: Int,
        ): Int {
            if (at == bytes.size) return -1
            buffer[offset] = bytes[at++]
            return 1
        }
    }

    private suspend fun failureOf(bytes: ByteArray): LinkFailure =
        assertFailsWith<LinkException> { FrameReader(TrickleInput(bytes)).read() }.failure

    @Test
    fun framesSurviveShortReads() =
        runTest {
            val reader = FrameReader(TrickleInput(frameOf("one".encodeToByteArray()) + frameOf(ByteArray(MAX_FRAME_BYTES) { 7 })))

            assertEquals("one", reader.read().decodeToString())
            assertEquals(MAX_FRAME_BYTES, reader.read().size)
            assertEquals(LinkFailure.CLOSED, assertFailsWith<LinkException> { reader.read() }.failure)
        }

    @Test
    fun emptyOversizedAndCutFramesAreMalformed() =
        runTest {
            assertEquals(LinkFailure.MALFORMED, failureOf(byteArrayOf(0, 0)))
            assertEquals(LinkFailure.MALFORMED, failureOf(byteArrayOf(0x40, 1) + ByteArray(MAX_FRAME_BYTES + 1)))
            assertEquals(LinkFailure.MALFORMED, failureOf(byteArrayOf(0)))
            assertEquals(LinkFailure.MALFORMED, failureOf(byteArrayOf(0, 5, 1, 2)))
            assertEquals(LinkFailure.CLOSED, failureOf(ByteArray(0)))
        }

    @Test
    fun writingRefusesFramesTheReaderWouldReject() =
        runTest {
            val written = mutableListOf<ByteArray>()
            val output =
                object : LinkOutput {
                    override suspend fun write(bytes: ByteArray) {
                        written += bytes
                    }
                }

            output.writeFrame(byteArrayOf(1, 2, 3))
            assertContentEquals(byteArrayOf(0, 3, 1, 2, 3), written.single())
            assertEquals(LinkFailure.MALFORMED, assertFailsWith<LinkException> { output.writeFrame(ByteArray(0)) }.failure)
            assertEquals(
                LinkFailure.MALFORMED,
                assertFailsWith<LinkException> { output.writeFrame(ByteArray(MAX_FRAME_BYTES + 1)) }.failure,
            )
        }

    @Test
    fun aLoopbackConnectionCarriesBytesBothWaysUntilClosed() =
        runTest {
            val loopback = LoopbackTransport()
            val watch = loopback.open()
            val phone = loopback.incoming.receive()

            watch.output.writeFrame("hi".encodeToByteArray())
            phone.output.writeFrame("there".encodeToByteArray())
            assertEquals("hi", FrameReader(phone.input).read().decodeToString())
            assertEquals("there", FrameReader(watch.input).read().decodeToString())

            watch.close()
            assertEquals(LinkFailure.CLOSED, assertFailsWith<LinkException> { FrameReader(phone.input).read() }.failure)
            assertEquals(LinkFailure.CLOSED, assertFailsWith<LinkException> { phone.output.write(byteArrayOf(1)) }.failure)
        }
}
