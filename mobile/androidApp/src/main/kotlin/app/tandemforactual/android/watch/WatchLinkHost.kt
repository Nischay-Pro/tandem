package app.tandemforactual.android.watch

import android.bluetooth.BluetoothManager
import android.content.Context
import androidx.annotation.VisibleForTesting
import app.tandemforactual.android.AndroidDeviceCredentialStore
import app.tandemforactual.android.R
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.watch.WatchPairing
import app.tandemforactual.watch.link.LinkServer
import app.tandemforactual.watch.link.PairingMethod
import app.tandemforactual.watch.link.PairingWindow
import app.tandemforactual.watch.link.SystemLinkEntropy
import app.tandemforactual.watch.link.currentLinkVersions
import app.tandemforactual.watch.link.linkServiceUuid
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What keeps the phone listening for watches: one nearby, the fallback service, or Settings pairing a new one. */
internal enum class WatchLinkHolder {
    NEARBY_WATCH,
    FOREGROUND,
    PAIRING,
}

/** The link store, the Bluetooth link and its server for one process. */
internal class WatchLinkParts(
    context: Context,
    secrets: DeviceCredentialStore,
    newName: () -> String,
) {
    val store = WatchLinkStore(secrets, System::currentTimeMillis, newName)
    val link: BluetoothWatchLink = BluetoothWatchLink(store) { server.summaryChanged() }
    val server: LinkServer =
        LinkServer(
            BluetoothLinkHandler(
                link,
                store,
                refresh = { PhoneWatch.publish(context, afterUnlock = WatchPairing.phoneBudgetOpen.value) },
                add = { PhoneWatch.quickAdd(context, it) },
                unlinked = { WatchLinkHost.stopWhenUnlinked(context) },
            ),
            store,
            SystemLinkEntropy,
            currentLinkVersions,
        )
    val serviceUuid = linkServiceUuid(context.packageName)
}

/**
 * Runs the RFCOMM listener while anything holds it, retrying while Bluetooth is off. When it can't listen at all, with
 * no adapter, no grant or a platform failure, it stops [WatchLinkService] too.
 */
internal object WatchLinkHost {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val holders = mutableSetOf<WatchLinkHolder>()
    private var listener: Job? = null

    @Volatile private var parts: WatchLinkParts? = null

    @Volatile private var pairingName: String? = null

    fun parts(context: Context): WatchLinkParts =
        parts ?: synchronized(this) {
            parts ?: create(context.applicationContext).also { parts = it }
        }

    fun hold(
        context: Context,
        holder: WatchLinkHolder,
    ) {
        val appContext = context.applicationContext
        synchronized(this) {
            holders += holder
            if (listener?.isActive != true) listener = scope.launch { serve(appContext) }
        }
    }

    fun release(holder: WatchLinkHolder) {
        synchronized(this) {
            holders -= holder
            if (holders.isEmpty()) {
                listener?.cancel()
                listener = null
            }
        }
    }

    /** Lets one new watch link while the caller holds [WatchLinkHolder.PAIRING]; it is listed as [name]. */
    fun openPairing(
        context: Context,
        name: String,
        proof: suspend (PairingMethod) -> String?,
    ): PairingWindow {
        pairingName = name
        return parts(context).server.openPairing(proof)
    }

    /** Forgets [linkId] and tells the watch if it is connected. */
    suspend fun unlink(
        context: Context,
        linkId: String,
    ) {
        val parts = parts(context)
        if (parts.store.remove(linkId)) parts.server.unlinked(linkId)
        stopWhenUnlinked(context)
    }

    /** Keeps serving linked watches while Tandem is in the background, through [WatchLinkService]. */
    fun keepServing(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            if (hasLinks(parts(appContext))) startWatchLinkService(appContext)
        }
    }

    /** Stops [WatchLinkService] unless a watch is linked, after a last watch's goodbye has had time to go out. */
    fun stopWhenUnlinked(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            delay(UNLINK_GRACE_MS)
            if (!hasLinks(parts(appContext))) stopWatchLinkService(appContext)
        }
    }

    /** Forgets this process's listener, holders and parts; the next use builds [replacement] or fresh parts. */
    @VisibleForTesting
    fun reset(replacement: WatchLinkParts?) {
        synchronized(this) {
            listener?.cancel()
            listener = null
            holders.clear()
            pairingName = null
            parts = replacement
        }
    }

    private fun create(context: Context) =
        WatchLinkParts(context, AndroidDeviceCredentialStore(context, STORE_NAME)) {
            pairingName ?: context.getString(R.string.watch_link_default_name)
        }

    private suspend fun serve(context: Context) {
        var again = true
        while (again) {
            again = listenOnce(context)
            if (again) delay(LISTEN_RETRY_MS)
        }
        stopWatchLinkService(context)
    }

    private suspend fun listenOnce(context: Context): Boolean {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return false
        val parts = parts(context)
        val transport = RfcommServerTransport(adapter, parts.serviceUuid)
        return try {
            coroutineScope {
                val connections = transport.connections(context, this)
                connections?.let { parts.server.accept(it) }
                connections != null
            }
        } catch (_: IOException) {
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IllegalStateException) {
            false
        }
    }
}

private suspend fun hasLinks(parts: WatchLinkParts): Boolean =
    try {
        parts.store.watches().isNotEmpty()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: IllegalStateException) {
        false
    } catch (_: IOException) {
        false
    }

private const val STORE_NAME = "watch_links"
private const val LISTEN_RETRY_MS = 30_000L
private const val UNLINK_GRACE_MS = 2_000L
