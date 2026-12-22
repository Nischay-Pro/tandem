package app.tandemforactual.android.watch

import android.bluetooth.BluetoothManager
import android.content.Context
import androidx.annotation.VisibleForTesting
import app.tandemforactual.android.AndroidDeviceCredentialStore
import app.tandemforactual.android.R
import app.tandemforactual.android.WATCH_UNLINK_NOTICE_MS
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.watch.WatchPairing
import app.tandemforactual.watch.link.LinkServer
import app.tandemforactual.watch.link.PairingMethod
import app.tandemforactual.watch.link.PairingWindow
import app.tandemforactual.watch.link.SystemLinkEntropy
import app.tandemforactual.watch.link.currentLinkVersions
import app.tandemforactual.watch.link.linkServiceUuid
import java.io.IOException
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** What keeps the phone listening for watches: one nearby, the fallback service, or Settings pairing a new one. */
internal enum class WatchLinkHolder {
    NEARBY_WATCH,
    FOREGROUND,
    PAIRING,
}

/** The link store, the Bluetooth link and its server for one process; [numberedName] names the nth watch. */
internal class WatchLinkParts(
    context: Context,
    secrets: DeviceCredentialStore,
    io: CoroutineContext,
    val clock: () -> Long = System::currentTimeMillis,
    numberedName: (Int) -> String,
) {
    val store = WatchLinkStore(secrets, clock, numberedName, io)
    val link: BluetoothWatchLink = BluetoothWatchLink { server.summaryChanged() }
    val server: LinkServer =
        LinkServer(
            BluetoothLinkHandler(
                link,
                store,
                refresh = { PhoneWatch.publish(context, afterUnlock = WatchPairing.phoneBudgetOpen.value) },
                add = { PhoneWatch.quickAdd(context, it) },
                unlinked = { WatchLinkHost.stopWhenUnlinked(context) },
                paired = {
                    WatchLinkHost.linked(context)
                    PhoneWatch.refresh(context)
                },
            ),
            store,
            SystemLinkEntropy,
            currentLinkVersions,
        )
    val serviceUuid = linkServiceUuid(context.packageName)
}

/**
 * How many watches are linked, how many have yet to hear the phone unlinked them, and in how long the first such notice
 * runs out, or null when none is waiting.
 */
internal class LinkCounts(
    val linked: Int,
    val unlinking: Int,
    val noticeLeftMs: Long?,
) {
    /** How many watches the phone listens for. */
    val listened: Int get() = linked + unlinking
}

/** How many watches are linked, as last read, and whether the phone listens only to tell unlinked ones. */
internal object LinkedWatchCount {
    private val count = MutableStateFlow(0)
    private val waiting = MutableStateFlow(false)

    val linked: StateFlow<Int> = count.asStateFlow()

    /** True while no watch is linked but one has yet to hear the phone unlinked it. */
    val onlyUnlinking: StateFlow<Boolean> = waiting.asStateFlow()

    fun counted(
        linked: Int,
        unlinking: Int = 0,
    ) {
        count.value = linked
        waiting.value = linked == 0 && unlinking > 0
        WatchPairing.available.value = linked > 0
    }
}

/**
 * Runs the RFCOMM listener while anything holds it, retrying while Bluetooth is off. When it can't listen at all, with
 * no adapter, no grant or a platform failure, it stops [WatchLinkService] too. Every start and stop of the service, and
 * every read of [LinkedWatchCount], is decided in turn by [decisions], so a stop can never land after a later start.
 */
internal object WatchLinkHost {
    @Volatile private var scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var decisions = ServiceDecisions(Dispatchers.IO)

    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val holders = mutableSetOf<WatchLinkHolder>()
    private var pairings = 0
    private var listener: Job? = null

    @Volatile private var parts: WatchLinkParts? = null

    /** Listens once, returning whether to try again after a wait; reset puts the RFCOMM listener back. */
    @VisibleForTesting
    @Volatile
    var listen: suspend (Context) -> Boolean = ::listenOnce

    /** Whether the listener runs. */
    @VisibleForTesting
    val listening: Boolean get() = synchronized(this) { listener?.isActive == true }

    fun parts(context: Context): WatchLinkParts =
        parts ?: synchronized(this) {
            parts ?: newParts(context.applicationContext).also { parts = it }
        }

    /** Keeps the listener running for [holder]; pairing also cuts short a wait for Bluetooth to come back. */
    fun hold(
        context: Context,
        holder: WatchLinkHolder,
    ) {
        val appContext = context.applicationContext
        synchronized(this) {
            holders += holder
            if (holder == WatchLinkHolder.PAIRING) {
                pairings++
                wake.trySend(Unit)
            }
            if (listener?.isActive != true) listener = scope.launch { serve(appContext) }
        }
    }

    /** Lets go of [holder]; pairing is let go of once every window that held it has. */
    fun release(holder: WatchLinkHolder) {
        synchronized(this) {
            if (holder == WatchLinkHolder.PAIRING && --pairings > 0) return
            holders -= holder
            if (holders.isEmpty()) {
                listener?.cancel()
                listener = null
            }
        }
    }

    /** Lets one new watch link while the caller holds [WatchLinkHolder.PAIRING]. */
    fun openPairing(
        context: Context,
        proof: suspend (PairingMethod) -> String?,
    ): PairingWindow = parts(context).server.openPairing(proof)

    /**
     * Unlinks [linkId] and tells its watch, now if it is connected or else when it next connects, finishing even if the
     * caller is cancelled meanwhile. Tandem keeps listening for that watch until it has heard, or the notice runs out.
     */
    suspend fun unlink(
        context: Context,
        linkId: String,
    ) = withContext(NonCancellable) {
        val parts = parts(context)
        if (parts.store.unlink(linkId)) parts.server.unlinked(linkId)
        stopWhenUnlinked(context)
    }

    /** Reads how many watches are linked into [LinkedWatchCount], in turn with the service decisions. */
    fun recount(context: Context) {
        val appContext = context.applicationContext
        decisions.decide { countLinks(appContext) }
    }

    /** Keeps serving linked watches while Tandem is in the background, through [WatchLinkService]. */
    fun keepServing(context: Context) {
        val appContext = context.applicationContext
        decisions.decide { if ((countLinks(appContext)?.listened ?: 0) > 0) startWatchLinkService(appContext) }
    }

    /** A new watch finished linking: serve it from now on and watch for it nearby. */
    fun linked(context: Context) {
        keepServing(context)
        observeNearbyWatches(context.applicationContext)
    }

    /**
     * Stops [WatchLinkService] after [afterMs] unless a watch is linked or has yet to hear it was unlinked; by default
     * once a last watch's goodbye has had time to go out. While only such notices keep it, it checks again when the
     * first one runs out, from the stored time, so a restarted process stops it too.
     */
    fun stopWhenUnlinked(
        context: Context,
        afterMs: Long = UNLINK_GRACE_MS,
    ) {
        val appContext = context.applicationContext
        recount(appContext)
        decisions.decide(afterMs) {
            val counts = countLinks(appContext)
            val noticeLeftMs = counts?.noticeLeftMs
            when {
                (counts?.listened ?: 0) == 0 -> stopWatchLinkService(appContext)
                noticeLeftMs != null -> stopWhenUnlinked(appContext, noticeLeftMs)
            }
        }
    }

    /**
     * Forgets this process's listener, holders, pending service decisions, count and parts; the next use builds
     * [replacement] or fresh parts, and runs its work on [work].
     */
    @VisibleForTesting
    fun reset(
        replacement: WatchLinkParts?,
        work: CoroutineContext,
    ) {
        decisions.cancelPending()
        synchronized(this) {
            scope.cancel()
            scope = CoroutineScope(SupervisorJob() + work)
            decisions = ServiceDecisions(work)
            listener?.cancel()
            listener = null
            holders.clear()
            pairings = 0
            wake.tryReceive()
            parts = replacement
            listen = ::listenOnce
            LinkedWatchCount.counted(0)
        }
    }

    private suspend fun serve(context: Context) {
        var again = true
        while (again) {
            wake.tryReceive()
            again = listen(context)
            if (again) withTimeoutOrNull(LISTEN_RETRY_MS) { wake.receive() }
        }
        decisions.decide { stopWatchLinkService(context) }
    }
}

private fun newParts(context: Context) =
    WatchLinkParts(context, AndroidDeviceCredentialStore(context, WATCH_LINK_STORE), Dispatchers.IO) { number ->
        context.getString(R.string.watch_link_numbered_name, number)
    }

private suspend fun listenOnce(context: Context): Boolean {
    val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return false
    val parts = WatchLinkHost.parts(context)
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

/** Counts the watches into [LinkedWatchCount]; a store that can't be read keeps the last counts and gives null. */
private suspend fun countLinks(context: Context): LinkCounts? =
    readCounts(context)?.also {
        LinkedWatchCount.counted(it.linked, it.unlinking)
    }

private suspend fun readCounts(context: Context): LinkCounts? =
    try {
        val parts = WatchLinkHost.parts(context)
        val watches = parts.store.watches()
        val unlinkedAt = watches.mapNotNull { it.unlinkedAtEpochMs }
        val noticeLeftMs = unlinkedAt.minOrNull()?.let { it + WATCH_UNLINK_NOTICE_MS - parts.clock() }
        LinkCounts(watches.size - unlinkedAt.size, unlinkedAt.size, noticeLeftMs)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: IllegalStateException) {
        null
    } catch (_: IOException) {
        null
    }

internal const val WATCH_LINK_STORE = "watch_links"
internal const val LISTEN_RETRY_MS = 30_000L
private const val UNLINK_GRACE_MS = 2_000L
