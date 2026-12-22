package app.tandemforactual.ui.core.platform

import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext

private val IPV4_LOOPBACK = byteArrayOf(127, 0, 0, 1)
private val IPV6_LOOPBACK = ByteArray(16).also { it[it.lastIndex] = 1 }

/** IPv6 goes first: when ::1 can't give any port the device has no IPv6, so no other app can hold that side either. */
internal actual fun openLoopbackServer(): LoopbackServer? {
    repeat(LOOPBACK_PORT_ATTEMPTS) {
        val six = listenOn(IPV6_LOOPBACK, 0)
        val four = listenOn(IPV4_LOOPBACK, six?.localPort ?: 0)
        if (four != null) return SocketLoopbackServer(listOfNotNull(four, six))
        six?.close()
    }
    return null
}

private fun listenOn(
    address: ByteArray,
    port: Int,
): ServerSocket? =
    try {
        ServerSocket(port, LOOPBACK_BACKLOG, InetAddress.getByAddress(address)).apply { soTimeout = LOOPBACK_POLL_MILLIS }
    } catch (_: IOException) {
        null
    }

private class SocketLoopbackServer(
    private val listeners: List<ServerSocket>,
) : LoopbackServer {
    override val port: Int = listeners.first().localPort
    private val slots = Semaphore(LOOPBACK_CONNECTIONS)

    override suspend fun serve(reply: (String) -> LoopbackReply) =
        try {
            withContext(Dispatchers.IO) { listeners.forEach { launch { accept(it, reply) } } }
        } finally {
            close()
        }

    private fun CoroutineScope.accept(
        listener: ServerSocket,
        reply: (String) -> LoopbackReply,
    ) {
        while (isActive && !listener.isClosed) {
            val connection = listener.next() ?: continue
            if (slots.tryAcquire()) {
                launch {
                    try {
                        connection.use { answer(it, reply) }
                    } finally {
                        slots.release()
                    }
                }
            } else {
                connection.close()
            }
        }
    }

    /** The next connection, or null when none came yet or the listener closed. */
    private fun ServerSocket.next(): Socket? =
        try {
            accept()
        } catch (_: SocketTimeoutException) {
            null
        } catch (_: IOException) {
            close()
            null
        }

    private fun answer(
        connection: Socket,
        reply: (String) -> LoopbackReply,
    ) {
        val request = connection.request() ?: return
        val answer = reply(request)
        try {
            connection.getOutputStream().write(answer.response.encodeToByteArray())
            connection.shutdownOutput()
        } catch (_: IOException) {
            return
        } finally {
            if (answer.last) close()
        }
    }

    override fun close() = listeners.forEach { it.close() }
}

/** The request line and headers, or null when they don't come whole and in time. */
private fun Socket.request(): String? {
    val started = TimeSource.Monotonic.markNow()
    val buffer = ByteArray(LOOPBACK_REQUEST_BYTES)
    var length = 0
    return try {
        soTimeout = LOOPBACK_REQUEST_MILLIS.toInt()
        while (length < buffer.size && started.elapsedNow().inWholeMilliseconds < LOOPBACK_REQUEST_MILLIS) {
            val read = getInputStream().read(buffer, length, buffer.size - length)
            if (read < 0) return null
            length += read
            val text = buffer.decodeToString(0, length)
            if (text.endsWith(LOOPBACK_REQUEST_END)) return text
        }
        null
    } catch (_: IOException) {
        null
    }
}
