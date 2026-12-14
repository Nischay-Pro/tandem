package app.tandemforactual.wear.link

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.core.content.edit
import app.tandemforactual.watch.link.LinkConnection
import app.tandemforactual.watch.link.LinkTransport
import app.tandemforactual.wear.DEBUG_LINK_FILE
import app.tandemforactual.wear.DEBUG_LINK_HOST
import app.tandemforactual.wear.DEBUG_LINK_LOG_TAG
import app.tandemforactual.wear.DEBUG_LINK_MAX_PORT
import app.tandemforactual.wear.DEBUG_LINK_MIN_PORT
import app.tandemforactual.wear.DEBUG_LINK_PORT
import java.net.InetSocketAddress
import java.net.Socket

/** Debug builds reach a phone at a TCP address when one is set, so two emulators can link without Bluetooth. */
internal val debugLinkTransport: ((Context) -> LinkTransport?)? = { DebugTcpTransport.configured(it) }

/** A plain TCP socket to [host] and [port]; the link's own encryption is all that protects it, as on RFCOMM. */
internal class DebugTcpTransport(
    private val host: String,
    private val port: Int,
) : LinkTransport {
    override suspend fun open(): LinkConnection {
        Log.w(DEBUG_LINK_LOG_TAG, "Linking over TCP to $host:$port, not Bluetooth. Send DebugLinkReceiver no host to clear.")
        return connectedOrClosed(Socket(), { socket -> blockingOn(socket) { socket.connect(InetSocketAddress(host, port)) } }) {
            SocketConnection(it, it.getInputStream(), it.getOutputStream())
        }
    }

    companion object {
        fun configured(context: Context): DebugTcpTransport? {
            val preferences = context.applicationContext.getSharedPreferences(DEBUG_LINK_FILE, Context.MODE_PRIVATE)
            val host = preferences.getString(DEBUG_LINK_HOST, null) ?: return null
            val port = preferences.getInt(DEBUG_LINK_PORT, 0)
            return if (port in DEBUG_LINK_MIN_PORT..DEBUG_LINK_MAX_PORT) DebugTcpTransport(host, port) else null
        }
    }
}

/**
 * Sets the phone's TCP address from adb, which alone holds the permission this receiver requires:
 * `adb shell am broadcast -n PACKAGE/app.tandemforactual.wear.link.DebugLinkReceiver --es host 10.0.2.2 --ei port 7470`.
 * The same broadcast without a host clears it and goes back to Bluetooth:
 * `adb shell am broadcast -n PACKAGE/app.tandemforactual.wear.link.DebugLinkReceiver`.
 * A port outside 1 to 65535 is ignored. Each change shows a toast, and every TCP link logs a warning.
 */
class DebugLinkReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val host = intent.getStringExtra(DEBUG_LINK_HOST)
        val port = intent.getIntExtra(DEBUG_LINK_PORT, 0)
        val preferences = context.applicationContext.getSharedPreferences(DEBUG_LINK_FILE, Context.MODE_PRIVATE)
        val note =
            when {
                host == null -> {
                    preferences.edit { clear() }
                    "Debug link: back to Bluetooth."
                }

                port !in DEBUG_LINK_MIN_PORT..DEBUG_LINK_MAX_PORT -> {
                    "Debug link: ignored port $port. Use 1 to 65535."
                }

                else -> {
                    preferences.edit {
                        putString(DEBUG_LINK_HOST, host)
                        putInt(DEBUG_LINK_PORT, port)
                    }
                    "Debug link: TCP to $host:$port, not Bluetooth."
                }
            }
        Log.w(DEBUG_LINK_LOG_TAG, note)
        Toast.makeText(context, note, Toast.LENGTH_LONG).show()
    }
}
