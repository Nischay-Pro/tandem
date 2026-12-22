package app.tandemforactual.ui.core.platform

import java.io.IOException
import java.net.BindException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class LoopbackServerTest {
    private val addresses = listOf("127.0.0.1", "::1").filter(::canListen)

    @Test
    fun answersOnEveryAddressOfLocalhostUntilTheLastReply() =
        withServer { server, serving ->
            val listeners = listeningSockets(server.port)
            assertEquals(addresses.size, listeners.size)
            addresses.forEach { assertEquals("again", ask(it, server.port, "hello")) }

            assertEquals("done", ask(addresses.last(), server.port, "last"))

            assertEquals(emptySet(), listeningSockets(server.port) intersect listeners)
            withTimeout(TEST_MILLIS) { serving.join() }
        }

    @Test
    fun noOtherSocketCanTakeThePortOnEitherAddress() =
        withServer { server, _ ->
            (addresses + "0.0.0.0").forEach { address ->
                assertFailsWith<BindException>(address) { ServerSocket(server.port, 1, InetAddress.getByName(address)).close() }
            }
        }

    @Test
    fun connectionsThatSayNothingOrTooMuchDontHoldUpTheRealOne() =
        withServer { server, _ ->
            val silent = List(3) { Socket("127.0.0.1", server.port) }
            assertEquals("", ask("127.0.0.1", server.port, "x".repeat(2 * LOOPBACK_REQUEST_BYTES)))

            assertEquals("again", ask("127.0.0.1", server.port, "hello"))

            silent.forEach { it.close() }
        }

    @Test
    fun closesItsPortWhenCancelled() =
        withServer { server, serving ->
            val listeners = listeningSockets(server.port)
            assertEquals("again", ask("127.0.0.1", server.port, "hello"))

            serving.cancelAndJoin()

            assertEquals(emptySet(), listeningSockets(server.port) intersect listeners)
        }

    private fun withServer(block: suspend CoroutineScope.(LoopbackServer, Job) -> Unit) =
        runBlocking {
            val server = assertNotNull(openLoopbackServer())
            val serving =
                launch(Dispatchers.Default) {
                    server.serve { request ->
                        val last = request.startsWith("last")
                        assertTrue(request.endsWith(LOOPBACK_REQUEST_END))
                        LoopbackReply(if (last) "done" else "again", last)
                    }
                }
            block(server, serving)
            server.close()
            serving.join()
        }

    /** What the server answers, or nothing when it hangs up. */
    private fun ask(
        address: String,
        port: Int,
        request: String,
    ): String =
        Socket(address, port).use { socket ->
            try {
                socket.soTimeout = TEST_MILLIS.toInt()
                socket.getOutputStream().write((request + LOOPBACK_REQUEST_END).encodeToByteArray())
                socket.getInputStream().readBytes().decodeToString()
            } catch (_: IOException) {
                ""
            }
        }

    private fun canListen(address: String): Boolean =
        try {
            ServerSocket(0, 1, InetAddress.getByName(address)).close()
            true
        } catch (_: IOException) {
            false
        }

    private companion object {
        const val TEST_MILLIS = 10_000L
    }
}
