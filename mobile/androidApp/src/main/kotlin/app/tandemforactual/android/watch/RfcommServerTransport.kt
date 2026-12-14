package app.tandemforactual.android.watch

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import app.tandemforactual.watch.link.LinkConnection
import app.tandemforactual.watch.link.LinkException
import app.tandemforactual.watch.link.LinkFailure
import app.tandemforactual.watch.link.LinkInput
import app.tandemforactual.watch.link.LinkOutput
import java.io.Closeable
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** The service record the watch looks up; each build of Tandem gets its own, so they never answer for each other. */
internal fun watchLinkServiceUuid(applicationId: String): UUID =
    UUID.nameUUIDFromBytes("$SERVICE_UUID_PREFIX$applicationId".encodeToByteArray())

/** Accepts the watch's secure RFCOMM connections; only bonded devices can open one, and the link is encrypted. */
internal class RfcommServerTransport(
    private val adapter: BluetoothAdapter,
    private val serviceUuid: UUID,
) {
    /**
     * Listens until [scope] ends, or returns null without the Bluetooth permission. Failing to listen throws at once, and
     * a listener that breaks fails the channel with an IOException or IllegalStateException.
     */
    fun connections(
        context: Context,
        scope: CoroutineScope,
    ): ReceiveChannel<LinkConnection>? {
        if (!hasBluetoothConnectPermission(context)) return null
        val server =
            try {
                adapter.listenUsingRfcommWithServiceRecord(SERVICE_NAME, serviceUuid)
            } catch (_: SecurityException) {
                return null
            }
        val connections = Channel<LinkConnection>()
        scope
            .launch(Dispatchers.IO) {
                server.use { listening ->
                    while (true) handOver(connections, closingOnCancel(listening) { phoneFailures { listening.accept() } })
                }
            }.invokeOnCompletion { connections.close(it) }
        return connections
    }
}

private suspend fun handOver(
    connections: Channel<LinkConnection>,
    socket: BluetoothSocket,
) {
    try {
        connections.send(RfcommConnection(socket))
    } catch (cancelled: CancellationException) {
        closeQuietly(socket)
        throw cancelled
    }
}

/** Whether Android lets Tandem connect to a bonded watch; before Android 12 the install-time grant covers it. */
internal fun hasBluetoothConnectPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

/** One watch's socket; a dropped socket fails reads and writes with [LinkException], and cancelling either closes it. */
private class RfcommConnection(
    private val socket: BluetoothSocket,
) : LinkConnection {
    override val input =
        object : LinkInput {
            override suspend fun read(
                buffer: ByteArray,
                offset: Int,
                length: Int,
            ): Int = closedOnFailure { socket.inputStream.read(buffer, offset, length) }
        }

    override val output =
        object : LinkOutput {
            override suspend fun write(bytes: ByteArray) =
                closedOnFailure {
                    socket.outputStream.write(bytes)
                    socket.outputStream.flush()
                }
        }

    override fun close() {
        closeQuietly(socket)
    }

    private suspend fun <T> closedOnFailure(block: () -> T): T =
        try {
            closingOnCancel(socket, block)
        } catch (error: IOException) {
            throw LinkException(LinkFailure.CLOSED, error)
        }
}

/** Runs the blocking [block] off the caller's thread; cancelling closes [resource], which is what unblocks it. */
private suspend fun <T> closingOnCancel(
    resource: Closeable,
    block: () -> T,
): T =
    coroutineScope {
        val work = async(Dispatchers.IO) { block() }
        try {
            work.await()
        } catch (cancelled: CancellationException) {
            closeQuietly(resource)
            throw cancelled
        }
    }

private fun closeQuietly(resource: Closeable) {
    try {
        resource.close()
    } catch (_: IOException) {
        return
    }
}

private const val SERVICE_NAME = "Tandem watch link"
private const val SERVICE_UUID_PREFIX = "tandem-watch-link:"
