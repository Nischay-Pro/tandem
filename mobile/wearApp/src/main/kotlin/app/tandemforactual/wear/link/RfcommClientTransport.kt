package app.tandemforactual.wear.link

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import app.tandemforactual.watch.link.LinkConnection
import app.tandemforactual.watch.link.LinkException
import app.tandemforactual.watch.link.LinkFailure
import app.tandemforactual.watch.link.LinkTransport
import app.tandemforactual.watch.link.linkServiceUuid
import app.tandemforactual.wear.PHONE_CONNECT_MS
import java.io.IOException
import java.util.UUID

/**
 * Reaches the phone over an encrypted, authenticated RFCOMM socket: the phone it last reached first, then the other
 * bonded phones, taking turns across attempts. It never scans, so the phone must already be paired with the watch in the
 * system's Bluetooth settings.
 */
internal class RfcommClientTransport(
    private val adapter: BluetoothAdapter?,
    private val serviceUuid: UUID,
    private val lastPhone: () -> String?,
    private val nextTurn: () -> Int,
) : LinkTransport {
    /** The address of the phone the last [open] reached; the caller keeps it once the link proves to be Tandem's. */
    @Volatile var reached: String? = null
        private set

    override suspend fun open(): LinkConnection {
        val bluetooth = adapter?.takeIf { it.isEnabled } ?: throw NoPhoneException(PairingProblem.BLUETOOTH_OFF)
        val phones = candidates(bluetooth)
        if (phones.isEmpty()) throw NoPhoneException(PairingProblem.NO_PHONE)
        return firstReached(phones, PHONE_CONNECT_MS, ::connect)
    }

    private fun candidates(bluetooth: BluetoothAdapter): List<BluetoothDevice> {
        val last = lastPhone()?.takeIf { BluetoothAdapter.checkBluetoothAddress(it) }
        try {
            val others =
                bluetooth.bondedDevices.orEmpty().filter {
                    it.address != last && it.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.PHONE
                }
            return attemptOrder(last?.let(bluetooth::getRemoteDevice), others.sortedBy { it.address }, nextTurn())
        } catch (error: SecurityException) {
            closed(error)
        }
    }

    private suspend fun connect(phone: BluetoothDevice): LinkConnection {
        val socket =
            try {
                phone.createRfcommSocketToServiceRecord(serviceUuid)
            } catch (error: IOException) {
                closed(error)
            } catch (error: SecurityException) {
                closed(error)
            }
        val connection =
            connectedOrClosed(socket, { blockingOn(it) { connectSecure(it) } }) {
                SocketConnection(it, it.inputStream, it.outputStream)
            }
        reached = phone.address
        return connection
    }

    private fun connectSecure(socket: BluetoothSocket) {
        try {
            socket.connect()
        } catch (error: SecurityException) {
            closed(error)
        }
    }

    companion object {
        /** The transport for this build's own service id, on the system's Bluetooth adapter. */
        fun of(
            context: Context,
            keys: WatchLinkStore,
        ): RfcommClientTransport =
            RfcommClientTransport(
                context.getSystemService(BluetoothManager::class.java)?.adapter,
                linkServiceUuid(context.packageName),
                { keys.phone },
                keys::takeTurn,
            )
    }
}

/** A link that couldn't open, or dropped, as the IOException its callers expect. */
internal fun closed(cause: Throwable?): Nothing = throw cause as? LinkException ?: LinkException(LinkFailure.CLOSED, cause)
