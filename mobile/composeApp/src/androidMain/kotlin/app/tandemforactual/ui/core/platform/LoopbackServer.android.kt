package app.tandemforactual.ui.core.platform

import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.channels.ServerSocketChannel
import java.nio.channels.UnsupportedAddressTypeException
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
        val four = listenOn(IPV4_LOOPBACK, six?.socket()?.localPort ?: 0)
        if (four != null) return SocketLoopbackServer(listOfNotNull(four, six))
        six?.close()
    }
    return null
}

private fun listenOn(
    address: ByteArray,
    port: Int,
): ServerSocketChannel? {
    var opened: ServerSocketChannel? = null
    return try {
        ServerSocketChannel.open().also { opened = it }.apply {
            configureBlocking(false)
            bind(InetSocketAddress(InetAddress.getByAddress(address), port), LOOPBACK_BACKLOG)
        }
    } catch (_: IOException) {
        opened?.close()
        null
    } catch (_: UnsupportedAddressTypeException) {
        opened?.close()
        null
    }
}

private class SocketLoopbackServer(
    private val listeners: List<ServerSocketChannel>,
) : LoopbackServer {
    override val port: Int = listeners.first().socket().localPort
    private val slots = Semaphore(LOOPBACK_CONNECTIONS)

    /** Held to accept and to close: a socket stays open while any thread is still using it, even after its close returns. */
    private val listenerLock = Any()

    override suspend fun serve(reply: (String) -> LoopbackReply) =
        try {
            withContext(Dispatchers.IO) { listeners.forEach { launch { accept(it, reply) } } }
        } finally {
            close()
        }

    private suspend fun CoroutineScope.accept(
        listener: ServerSocketChannel,
        reply: (String) -> LoopbackReply,
    ) {
        while (isActive && listener.isOpen) {
            val connection = next(listener)
            if (connection == null) {
                delay(LOOPBACK_POLL_MILLIS)
            } else if (slots.tryAcquire()) {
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
    private fun next(listener: ServerSocketChannel): Socket? =
        synchronized(listenerLock) {
            try {
                if (listener.isOpen) listener.accept()?.socket() else null
            } catch (_: IOException) {
                listener.close()
                null
            }
        }

    private fun answer(
        connection: Socket,
        reply: (String) -> LoopbackReply,
    ) {
        val request = connection.request() ?: return
        val answer = reply(request)
        if (answer.last) close()
        try {
            connection.getOutputStream().write(answer.response.encodeToByteArray())
            connection.shutdownOutput()
        } catch (_: IOException) {
            return
        }
    }

    override fun close() = synchronized(listenerLock) { listeners.forEach { it.close() } }
}

/** The request line and headers, or null when they don't come whole and in time. */
private fun Socket.request(): String? {
    val started = TimeSource.Monotonic.markNow()
    val buffer = ByteArray(LOOPBACK_READ_BYTES)
    var text = ""
    try {
        soTimeout = LOOPBACK_REQUEST_MILLIS.toInt()
        while (text.length < LOOPBACK_REQUEST_BYTES && started.elapsedNow().inWholeMilliseconds < LOOPBACK_REQUEST_MILLIS) {
            val read = getInputStream().read(buffer)
            if (read > 0) text += buffer.decodeToString(0, read)
            if (read < 0 || text.endsWith(LOOPBACK_REQUEST_END)) break
        }
    } catch (_: IOException) {
        return null
    }
    return text.takeIf { it.endsWith(LOOPBACK_REQUEST_END) }
}
