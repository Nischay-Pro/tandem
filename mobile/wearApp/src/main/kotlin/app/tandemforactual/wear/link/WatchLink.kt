package app.tandemforactual.wear.link

import android.content.Context
import app.tandemforactual.watch.link.LinkClient
import app.tandemforactual.watch.link.LinkCredentials
import app.tandemforactual.watch.link.LinkEntropy
import app.tandemforactual.watch.link.LinkException
import app.tandemforactual.watch.link.LinkFailure
import app.tandemforactual.watch.link.LinkSession
import app.tandemforactual.watch.link.LinkTransport
import app.tandemforactual.watch.link.PairingMethod
import app.tandemforactual.watch.link.SummaryReply
import app.tandemforactual.watch.link.SystemLinkEntropy
import app.tandemforactual.watch.link.currentLinkVersions
import app.tandemforactual.wear.FIRST_RETRY_MS
import app.tandemforactual.wear.FIRST_SUMMARY_RETRIES
import app.tandemforactual.wear.FIRST_SUMMARY_RETRY_MS
import app.tandemforactual.wear.LONGEST_RETRY_MS
import app.tandemforactual.wear.MAX_RETRY_DOUBLINGS
import app.tandemforactual.wear.UNLINK_WAIT_MS
import app.tandemforactual.wear.WatchSurfaces
import app.tandemforactual.wear.data.LinkStatus
import app.tandemforactual.wear.data.WatchStore
import java.io.IOException
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Where the link gets its keys, its way to the phone, its randomness and the time, and where its key arithmetic runs
 * so it never holds up the screen; tests swap in their own.
 */
internal class LinkEnvironment(
    val keys: (Context) -> WatchLinkStore = WatchLinkStore::of,
    val transport: (Context, WatchLinkStore) -> LinkTransport = ::phoneTransport,
    val entropy: LinkEntropy = SystemLinkEntropy,
    val now: () -> Long = System::currentTimeMillis,
    val work: CoroutineContext = Dispatchers.Default,
)

/** The phone over Bluetooth, or in a debug build the address set for an emulator. */
internal fun phoneTransport(
    context: Context,
    keys: WatchLinkStore,
): LinkTransport = debugLinkTransport?.invoke(context) ?: RfcommClientTransport.of(context, keys)

/** How long to wait before the next attempt after [failures] failed ones in a row. */
internal fun retryDelayMs(failures: Int): Long =
    if (failures <= 0) 0 else (FIRST_RETRY_MS shl (failures - 1).coerceAtMost(MAX_RETRY_DOUBLINGS)).coerceAtMost(LONGEST_RETRY_MS)

/** [retryDelayMs], cut short for the first few failures while a new link waits for its first summary. */
internal fun connectDelayMs(
    failures: Int,
    firstSummaryDue: Boolean,
): Long =
    if (firstSummaryDue && failures <= FIRST_SUMMARY_RETRIES) {
        retryDelayMs(failures).coerceAtMost(FIRST_SUMMARY_RETRY_MS)
    } else {
        retryDelayMs(failures)
    }

/**
 * The watch's link to Tandem on the phone: pairing, summary pulls, the live connection while the app is open, and the
 * connection quick adds go out on. The phone's unauthenticated "unknown link" answer never deletes the watch's
 * credentials; it only asks the person to link again.
 */
object WatchLink {
    internal var environment = LinkEnvironment()
    private val pulling = Mutex()

    @Volatile private var live: LinkSession? = null

    @Volatile private var failures = 0

    @Volatile private var retryAt = 0L

    @Volatile private var firstSummaryDue = false

    private val pairings = MutableStateFlow(0)

    /** Pairs by [method], putting up the QR code's text or the code with [show], and keeps the new link. */
    suspend fun pair(
        context: Context,
        method: PairingMethod,
        show: (String) -> Unit,
    ): LinkCredentials {
        val keys = environment.keys(context)
        val transport = environment.transport(context, keys)
        val credentials = withContext(environment.work) { client(transport).pair(method, show) }
        keys.save(credentials, (transport as? RfcommClientTransport)?.reached)
        failures = 0
        retryAt = 0
        firstSummaryDue = true
        pairings.update { it + 1 }
        withContext(environment.work) { WatchStore.load(context).linked(environment.now()) }
        SummaryPulls.schedule(context)
        return credentials
    }

    /**
     * Asks the phone for its summary and sends due quick adds on the same connection; true when the phone answered. A
     * pull waits out the pause after failures unless [force]d, and is skipped while another one runs.
     */
    suspend fun pull(
        context: Context,
        force: Boolean = false,
    ): Boolean {
        val store = WatchStore.load(context)
        val due = force || environment.now() >= retryAt
        if (store.linkStatus.value == LinkStatus.UNLINKED || !due || !pulling.tryLock()) return false
        return try {
            session(context) {
                received(context, summary(store.summaryTag))
                QuickAdds.sendOn(this, context)
            }
            true
        } catch (_: IOException) {
            false
        } finally {
            pulling.unlock()
            QuickAdds.schedule(context)
        }
    }

    /**
     * Holds a live connection while the app is open: the current summary, then every change, retrying with growing
     * pauses. A new link starts again at once, and retries quickly until its first summary arrives.
     */
    suspend fun stayConnected(context: Context): Nothing {
        val store = WatchStore.load(context)
        var attempts = 0
        while (true) {
            store.linkStatus.first { it == LinkStatus.LINKED }
            val pairing = pairings.value
            attempts =
                try {
                    subscribeOnce(context)
                    0
                } catch (_: IOException) {
                    attempts + 1
                }
            val relinked = withTimeoutOrNull(connectDelayMs(attempts, firstSummaryDue)) { pairings.first { it != pairing } }
            if (relinked != null) attempts = 0
        }
    }

    /**
     * Tells the phone to forget this watch when it can, then forgets the link here either way; true when the phone heard.
     * Once started it finishes even if the screen that asked is left.
     */
    suspend fun unlink(context: Context): Boolean =
        withContext(NonCancellable) {
            val told =
                try {
                    withTimeoutOrNull(UNLINK_WAIT_MS) { session(context) { unlink() } } != null
                } catch (_: IOException) {
                    false
                }
            forget(context)
            told
        }

    /** Runs [block] on the live connection when there is one, or on a new one; failures are handled, then thrown. */
    internal suspend fun <T> session(
        context: Context,
        block: suspend LinkSession.() -> T,
    ): T =
        try {
            val current = live
            val result =
                if (current != null) {
                    current.block()
                } else {
                    val keys = environment.keys(context)
                    val credentials = keys.credentials() ?: closed(null)
                    val transport = environment.transport(context, keys)
                    withContext(environment.work) { client(transport).connect(credentials, block) }.also {
                        (transport as? RfcommClientTransport)?.reached?.let(keys::rememberPhone)
                    }
                }
            failures = 0
            retryAt = 0
            result
        } catch (error: IOException) {
            failed(context, error)
            throw error
        }

    private suspend fun subscribeOnce(context: Context) {
        val store = WatchStore.load(context)
        session(context) {
            live = this
            store.isConnected = true
            try {
                QuickAdds.sendOn(this, context)
                subscribe(store.summaryTag).collect {
                    received(context, it)
                    QuickAdds.sendOn(this, context)
                }
            } finally {
                live = null
                store.isConnected = false
            }
        }
    }

    private fun received(
        context: Context,
        reply: SummaryReply,
    ) {
        val store = WatchStore.load(context)
        store.contacted(environment.now())
        firstSummaryDue = false
        if (reply is SummaryReply.Changed) {
            if (store.saveSummary(reply.summary, reply.tag)) WatchSurfaces.refresh(context)
            QuickAdds.unlockIfOpen(context)
        }
    }

    private suspend fun failed(
        context: Context,
        error: IOException,
    ) {
        failures++
        retryAt = environment.now() + retryDelayMs(failures)
        when ((error as? LinkException)?.failure) {
            LinkFailure.UNLINKED -> forget(context)
            LinkFailure.UNKNOWN_LINK -> WatchStore.load(context).linkAgain()
            else -> Unit
        }
    }

    /** Drops the link here. Credentials that fail to clear stay unused, and the next pairing replaces them. */
    private suspend fun forget(context: Context) {
        withContext(environment.work) { WatchStore.load(context).unlinked() }
        SummaryPulls.cancel(context)
        try {
            environment.keys(context).forget()
        } catch (_: IOException) {
            return
        }
    }

    private fun client(transport: LinkTransport) = LinkClient(transport, environment.entropy, currentLinkVersions, environment.work)
}
