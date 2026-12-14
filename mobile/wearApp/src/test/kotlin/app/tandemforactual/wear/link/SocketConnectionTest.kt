package app.tandemforactual.wear.link

import app.tandemforactual.watch.link.LinkException
import app.tandemforactual.watch.link.LinkFailure
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SocketConnectionTest {
    /** A socket whose reads block, as an RFCOMM read does, until the socket closes. */
    private class BlockingSocket : Closeable {
        val closed = CountDownLatch(1)
        val input =
            object : InputStream() {
                override fun read(): Int {
                    closed.await()
                    throw IOException("socket closed")
                }
            }

        override fun close() {
            closed.countDown()
        }
    }

    @Test
    fun aDroppedSocketFailsAsAClosedLink() =
        runBlocking {
            val socket = BlockingSocket()
            val connection = SocketConnection(socket, socket.input, ByteArrayOutputStream())
            socket.close()

            val failure =
                try {
                    connection.input.read(ByteArray(4), 0, 4)
                    null
                } catch (error: LinkException) {
                    error
                }

            assertEquals(LinkFailure.CLOSED, failure?.failure)
        }

    @Test
    fun aWriteToABrokenSocketFailsAsAClosedLink() =
        runBlocking {
            val broken =
                object : OutputStream() {
                    override fun write(b: Int) = throw IOException("broken pipe")
                }
            val socket = BlockingSocket()
            val connection = SocketConnection(socket, socket.input, broken)

            val failure =
                try {
                    connection.output.write(byteArrayOf(1))
                    null
                } catch (error: IOException) {
                    error
                }

            assertTrue(failure is LinkException)
        }

    @Test
    fun cancellingABlockedReadClosesTheSocket() =
        runBlocking {
            val socket = BlockingSocket()
            val connection = SocketConnection(socket, socket.input, ByteArrayOutputStream())
            val reader = launch(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) { connection.input.read(ByteArray(4), 0, 4) }

            reader.cancel()
            withContext(Dispatchers.IO) { assertTrue(socket.closed.await(5, TimeUnit.SECONDS)) }
            reader.join()

            assertTrue(reader.isCancelled)
        }

    @Test
    fun aCancellationAfterTheSocketConnectedClosesIt() =
        runBlocking {
            val socket = BlockingSocket()
            var connected = false

            val opener =
                launch {
                    connectedOrClosed(socket, {
                        connected = true
                        currentCoroutineContext().cancel()
                        yield()
                    }) { SocketConnection(it, it.input, ByteArrayOutputStream()) }
                }
            opener.join()

            assertTrue(connected)
            assertTrue(opener.isCancelled)
            assertEquals(0L, socket.closed.count)
        }

    @Test
    fun aSocketThatFailsToConnectIsClosedAsAClosedLink() =
        runBlocking {
            val socket = BlockingSocket()

            val failure =
                try {
                    connectedOrClosed(socket, { throw IOException("refused") }) { SocketConnection(it, it.input, ByteArrayOutputStream()) }
                    null
                } catch (error: LinkException) {
                    error.failure
                }

            assertEquals(LinkFailure.CLOSED, failure)
            assertEquals(0L, socket.closed.count)
        }
}
