package app.tandemforactual.wear.link

import app.tandemforactual.watch.link.LinkConnection
import app.tandemforactual.watch.link.LinkInput
import app.tandemforactual.watch.link.LinkOutput
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

/**
 * Runs blocking socket work off the main thread. A socket read or connect ignores thread interrupts, so cancelling
 * closes [socket] to end it. A dropped socket fails with an IOException, a link failure of CLOSED.
 */
internal suspend fun <T> blockingOn(
    socket: Closeable,
    block: () -> T,
): T =
    try {
        coroutineScope {
            val finished = AtomicBoolean(false)
            val closer =
                launch(start = CoroutineStart.UNDISPATCHED) {
                    try {
                        awaitCancellation()
                    } finally {
                        if (!finished.get()) closeQuietly(socket)
                    }
                }
            try {
                runInterruptible(Dispatchers.IO) { block() }
            } catch (cancelled: CancellationException) {
                closeQuietly(socket)
                throw cancelled
            } finally {
                finished.set(true)
                closer.cancel()
            }
        }
    } catch (error: IOException) {
        currentCoroutineContext().ensureActive()
        closed(error)
    }

/**
 * Connects [socket] with [connect], then opens it as a link with [open]. On a failure or a cancellation, even one that
 * lands after the socket connected, the socket is closed.
 */
internal suspend fun <S : Closeable> connectedOrClosed(
    socket: S,
    connect: suspend (S) -> Unit,
    open: (S) -> LinkConnection,
): LinkConnection =
    try {
        connect(socket)
        open(socket)
    } catch (cancelled: CancellationException) {
        closeQuietly(socket)
        throw cancelled
    } catch (error: IOException) {
        closeQuietly(socket)
        closed(error)
    }

internal fun closeQuietly(socket: Closeable) {
    try {
        socket.close()
    } catch (_: IOException) {
        return
    }
}

/** A connected stream socket, such as an RFCOMM or a TCP socket, as one link connection. */
internal class SocketConnection(
    private val socket: Closeable,
    input: InputStream,
    output: OutputStream,
) : LinkConnection {
    override val input: LinkInput =
        object : LinkInput {
            override suspend fun read(
                buffer: ByteArray,
                offset: Int,
                length: Int,
            ): Int = blockingOn(socket) { input.read(buffer, offset, length) }
        }

    override val output: LinkOutput =
        object : LinkOutput {
            override suspend fun write(bytes: ByteArray) =
                blockingOn(socket) {
                    output.write(bytes)
                    output.flush()
                }
        }

    override fun close() {
        closeQuietly(socket)
    }
}
