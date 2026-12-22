@file:OptIn(ExperimentalForeignApi::class)

package app.tandemforactual.ui.core.platform

import kotlin.concurrent.Volatile
import kotlin.time.TimeSource
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.convert
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.set
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import platform.Foundation.NSLock
import platform.Foundation.NSNotificationCenter
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.posix.AF_INET
import platform.posix.AF_INET6
import platform.posix.F_SETFL
import platform.posix.O_NONBLOCK
import platform.posix.POLLIN
import platform.posix.SOCK_STREAM
import platform.posix.SOL_SOCKET
import platform.posix.SO_NOSIGPIPE
import platform.posix.SO_REUSEADDR
import platform.posix.accept
import platform.posix.bind
import platform.posix.close
import platform.posix.connect
import platform.posix.fcntl
import platform.posix.getpeername
import platform.posix.getsockname
import platform.posix.listen
import platform.posix.memset
import platform.posix.poll
import platform.posix.pollfd
import platform.posix.recv
import platform.posix.send
import platform.posix.setsockopt
import platform.posix.sockaddr
import platform.posix.sockaddr_in
import platform.posix.sockaddr_in6
import platform.posix.socket
import platform.posix.socklen_tVar

private const val IPV4_FIRST_BYTE: Byte = 127
private const val IPV4_LAST_INDEX = 3
private const val IPV6_LAST_INDEX = 15
private const val PORT_HIGH_INDEX = 2
private const val PORT_LOW_INDEX = 3
private const val LOW_BYTE = 0xFF

/** How long a connection of our own may take to reach a listener that still works. */
private const val PROBE_MILLIS = 250

/** IPv6 goes first: when ::1 can't give any port the device has no IPv6, so no other app can hold that side either. */
internal actual fun openLoopbackServer(): LoopbackServer? {
    repeat(LOOPBACK_PORT_ATTEMPTS) {
        val six = openListener(AF_INET6, 0)
        val four = openListener(AF_INET, six?.port ?: 0)
        if (four != null) return PosixLoopbackServer(listOfNotNull(four, six))
        six?.close()
    }
    return null
}

private class PosixLoopbackServer(
    private var listeners: List<Listener>,
) : LoopbackServer {
    override val port: Int = listeners.first().port
    private val connections = mutableListOf<Connection>()

    /** Held for each turn and to close: a socket stays open while any thread is still using it, even after its close returns. */
    private val turnLock = NSLock()

    @Volatile private var closed = false

    @Volatile private var checkListeners = false

    override suspend fun serve(reply: (String) -> LoopbackReply) {
        val center = NSNotificationCenter.defaultCenter
        val observer = center.addObserverForName(UIApplicationWillEnterForegroundNotification, null, null) { checkListeners = true }
        try {
            withContext(Dispatchers.IO) {
                while (isActive && !closed) {
                    if (!locked { takeTurn(reply) }) delay(LOOPBACK_POLL_MILLIS)
                }
            }
        } finally {
            center.removeObserver(observer)
            close()
        }
    }

    override fun close() = locked { closeAll() }

    private inline fun <T> locked(block: () -> T): T {
        turnLock.lock()
        try {
            return block()
        } finally {
            turnLock.unlock()
        }
    }

    private fun closeAll() {
        closed = true
        listeners.forEach { it.close() }
        listeners = emptyList()
        connections.forEach { close(it.descriptor) }
        connections.clear()
    }

    /** Handles what has arrived; false when nothing had. */
    private fun takeTurn(reply: (String) -> LoopbackReply): Boolean {
        if (checkListeners) {
            checkListeners = false
            reopenLostListeners()
        }
        val ready = readyDescriptors(listeners.map { it.descriptor } + connections.map { it.descriptor }, waitMillis = 0)
        listeners.filter { it.descriptor in ready }.forEach(::acceptFrom)
        for (connection in connections.filter { it.descriptor in ready || it.isExpired }) {
            if (closed) break
            if (connection.isExpired || !connection.read()) {
                drop(connection)
            } else {
                connection.request?.let { answer(connection, reply(it)) }
            }
        }
        return ready.isNotEmpty()
    }

    /** iOS may take a listening socket from a suspended app without a word, so each is tried out and put back on its port. */
    private fun reopenLostListeners() {
        val kept =
            listeners.map { listener ->
                if (listener.answers(::keep)) {
                    listener
                } else {
                    listener.close()
                    openListener(listener.family, listener.port)
                }
            }
        listeners = kept.filterNotNull()
        if (null in kept) closeAll()
    }

    private fun acceptFrom(listener: Listener) {
        val descriptor = accept(listener.descriptor, null, null)
        if (descriptor < 0) checkListeners = true else keep(descriptor)
    }

    private fun keep(descriptor: Int) {
        if (connections.size < LOOPBACK_CONNECTIONS) {
            connections += Connection(descriptor.also(::prepare))
        } else {
            close(descriptor)
        }
    }

    private fun answer(
        connection: Connection,
        reply: LoopbackReply,
    ) {
        connections -= connection
        if (reply.last) closeAll()
        val bytes = reply.response.encodeToByteArray()
        bytes.usePinned { send(connection.descriptor, it.addressOf(0), bytes.size.convert(), 0) }
        close(connection.descriptor)
    }

    private fun drop(connection: Connection) {
        close(connection.descriptor)
        connections -= connection
    }
}

private class Connection(
    val descriptor: Int,
) {
    private val opened = TimeSource.Monotonic.markNow()
    private var received = ""

    val isExpired: Boolean get() = opened.elapsedNow().inWholeMilliseconds > LOOPBACK_REQUEST_MILLIS

    /** The request line and headers once they have all arrived. */
    val request: String? get() = received.takeIf { it.endsWith(LOOPBACK_REQUEST_END) }

    /** Reads what has arrived; false when the browser hung up or sent too much. */
    fun read(): Boolean {
        val buffer = ByteArray(LOOPBACK_READ_BYTES)
        val count = buffer.usePinned { recv(descriptor, it.addressOf(0), LOOPBACK_READ_BYTES.convert(), 0) }.toInt()
        if (count > 0) received += buffer.decodeToString(0, count)
        return count > 0 && received.length <= LOOPBACK_REQUEST_BYTES
    }
}

private class Listener(
    val family: Int,
    val port: Int,
    val descriptor: Int,
) {
    fun close() {
        close(descriptor)
    }

    /**
     * Whether a connection of our own reaches this very socket. That something answers on the port isn't enough, as another
     * app may have taken it. Connections found waiting go to [keep].
     */
    fun answers(keep: (Int) -> Unit): Boolean {
        val probe = socket(family, SOCK_STREAM, 0)
        if (probe < 0) return false
        prepare(probe)
        withLoopback(family, port) { address, size -> connect(probe, address, size.convert()) }
        val probePort = portOf(probe)
        var reached = false
        while (!reached && descriptor in readyDescriptors(listOf(descriptor), PROBE_MILLIS)) {
            val arrived = accept(descriptor, null, null)
            if (arrived < 0) break
            reached = peerPortOf(arrived) == probePort
            if (reached) close(arrived) else keep(arrived)
        }
        close(probe)
        return reached
    }
}

private fun openListener(
    family: Int,
    port: Int,
): Listener? {
    val descriptor = socket(family, SOCK_STREAM, 0)
    if (descriptor < 0) return null
    prepare(descriptor)
    val bound = withLoopback(family, port) { address, size -> bind(descriptor, address, size.convert()) } == 0
    val chosen = if (bound && listen(descriptor, LOOPBACK_BACKLOG) == 0) portOf(descriptor) else 0
    if (chosen == 0) close(descriptor)
    return Listener(family, chosen, descriptor).takeIf { chosen != 0 }
}

/** Never blocks, reports a hang-up as an error rather than a signal, and can take its port back after a restart. */
private fun prepare(descriptor: Int) {
    fcntl(descriptor, F_SETFL, O_NONBLOCK)
    memScoped {
        val on = alloc<IntVar>()
        on.value = 1
        setsockopt(descriptor, SOL_SOCKET, SO_NOSIGPIPE, on.ptr, sizeOf<IntVar>().convert())
        setsockopt(descriptor, SOL_SOCKET, SO_REUSEADDR, on.ptr, sizeOf<IntVar>().convert())
    }
}

private fun withLoopback(
    family: Int,
    port: Int,
    use: (CPointer<sockaddr>, Long) -> Int,
): Int =
    memScoped {
        val networkPort = (((port and LOW_BYTE) shl Byte.SIZE_BITS) or (port shr Byte.SIZE_BITS)).toUShort()
        if (family == AF_INET6) {
            val size = sizeOf<sockaddr_in6>()
            val address = alloc<sockaddr_in6>()
            memset(address.ptr, 0, size.convert())
            address.sin6_len = size.convert()
            address.sin6_family = AF_INET6.convert()
            address.sin6_port = networkPort
            address.sin6_addr.ptr
                .reinterpret<ByteVar>()[IPV6_LAST_INDEX] = 1
            use(address.ptr.reinterpret(), size)
        } else {
            val size = sizeOf<sockaddr_in>()
            val address = alloc<sockaddr_in>()
            memset(address.ptr, 0, size.convert())
            address.sin_len = size.convert()
            address.sin_family = AF_INET.convert()
            address.sin_port = networkPort
            val bytes = address.sin_addr.ptr.reinterpret<ByteVar>()
            bytes[0] = IPV4_FIRST_BYTE
            bytes[IPV4_LAST_INDEX] = 1
            use(address.ptr.reinterpret(), size)
        }
    }

private fun portOf(descriptor: Int): Int = readPort { address, size -> getsockname(descriptor, address, size) }

private fun peerPortOf(descriptor: Int): Int = readPort { address, size -> getpeername(descriptor, address, size) }

/** The port in the address [ask] fills in, or 0; both address families keep it in the same two bytes. */
private fun readPort(ask: (CPointer<sockaddr>, CPointer<socklen_tVar>) -> Int): Int =
    memScoped {
        val address = alloc<sockaddr_in6>()
        val size = alloc<socklen_tVar>()
        size.value = sizeOf<sockaddr_in6>().convert()
        if (ask(address.ptr.reinterpret(), size.ptr) != 0) return 0
        val bytes = address.ptr.reinterpret<UByteVar>()
        (bytes[PORT_HIGH_INDEX].toInt() shl Byte.SIZE_BITS) or bytes[PORT_LOW_INDEX].toInt()
    }

/** Which of [descriptors] have something to accept, read or report, waiting up to [waitMillis] for the first. */
private fun readyDescriptors(
    descriptors: List<Int>,
    waitMillis: Int,
): Set<Int> =
    memScoped {
        val polled = allocArray<pollfd>(descriptors.size)
        descriptors.forEachIndexed { index, descriptor ->
            polled[index].fd = descriptor
            polled[index].events = POLLIN.convert()
        }
        poll(polled, descriptors.size.convert(), waitMillis)
        descriptors.filterIndexedTo(mutableSetOf()) { index, _ -> polled[index].revents.toInt() != 0 }
    }
