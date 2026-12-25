package app.tandemforactual.wear.link

import android.content.Context
import app.tandemforactual.watch.WatchQuickAdd
import app.tandemforactual.watch.WatchQuickAddResult
import app.tandemforactual.watch.WatchQuickAddStatus
import app.tandemforactual.watch.WatchState
import app.tandemforactual.watch.WatchSummary
import app.tandemforactual.watch.link.LinkConnection
import app.tandemforactual.watch.link.LinkCredentials
import app.tandemforactual.watch.link.LinkKeyStore
import app.tandemforactual.watch.link.LinkServer
import app.tandemforactual.watch.link.LinkServerHandler
import app.tandemforactual.watch.link.LinkTransport
import app.tandemforactual.watch.link.LoopbackTransport
import app.tandemforactual.watch.link.PairingMethod
import app.tandemforactual.watch.link.PairingWindow
import app.tandemforactual.watch.link.SummaryAnswer
import app.tandemforactual.watch.link.SystemLinkEntropy
import app.tandemforactual.watch.link.currentLinkVersions
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope

fun summaryNamed(name: String) =
    WatchSummary(version = WatchSummary.VERSION, state = WatchState.VISIBLE, budgetName = name, sentAtEpochMs = 1)

/** Seals nothing, so tests run without the Android Keystore. */
internal class PlainWrapper : KeyWrapper {
    override fun wrap(key: ByteArray): ByteArray = key.copyOf()

    override fun unwrap(sealed: ByteArray): ByteArray = sealed.copyOf()
}

/** Tandem on a phone over a loopback link, with its server, its keys and what the watch asked of it. */
class TestPhone(
    scope: TestScope,
) : LinkServerHandler,
    LinkKeyStore {
    val loopback = LoopbackTransport()
    val keys = ConcurrentHashMap<String, ByteArray>()
    val unlinking: MutableSet<String> = ConcurrentHashMap.newKeySet()
    val added = mutableListOf<String>()
    val unlinked = mutableListOf<String>()
    val opened = AtomicInteger()
    var summary: WatchSummary? = summaryNamed("Home")
    var summaryMissing = false
    val server = LinkServer(this, this, SystemLinkEntropy, currentLinkVersions, EmptyCoroutineContext)
    val transport =
        object : LinkTransport {
            override suspend fun open(): LinkConnection {
                opened.incrementAndGet()
                return loopback.open()
            }
        }

    init {
        scope.backgroundScope.launch { server.accept(loopback.incoming) }
    }

    /** Opens pairing and answers with whatever the watch shows. */
    fun openPairing(): Pair<PairingWindow, CompletableDeferred<String>> {
        val shown = CompletableDeferred<String>()
        return server.openPairing { shown.await() } to shown
    }

    override suspend fun summary(): SummaryAnswer =
        if (summaryMissing) throw IllegalStateException("not published yet") else SummaryAnswer.Show(summary)

    override suspend fun quickAdd(entry: WatchQuickAdd): WatchQuickAddResult {
        val own = summary?.budgetTag
        if (entry.budgetTag != null && own != null && entry.budgetTag != own) {
            return WatchQuickAddResult(entry.entryId, WatchQuickAddStatus.REFUSED, "Not added: another budget is open here.")
        }
        added += entry.entryId
        return WatchQuickAddResult(entry.entryId, WatchQuickAddStatus.ADDED)
    }

    override suspend fun connected(linkId: String) = Unit

    override fun paired(linkId: String) = Unit

    override suspend fun unlink(linkId: String) {
        unlinked += linkId
        keys.remove(linkId)
    }

    override suspend fun key(linkId: String): ByteArray? = keys[linkId]

    override suspend fun unlinking(linkId: String): Boolean = linkId in unlinking

    override suspend fun store(credentials: LinkCredentials) {
        keys[credentials.linkId] = credentials.key
    }

    override suspend fun discard(linkId: String) {
        keys.remove(linkId)
    }

    /** Points the watch's link at this phone, with keys kept in [context]'s preferences unsealed. */
    internal fun environment(
        context: Context,
        work: CoroutineContext = EmptyCoroutineContext,
        now: () -> Long,
    ): LinkEnvironment {
        val store = WatchLinkStore(context.getSharedPreferences("test-link", Context.MODE_PRIVATE), PlainWrapper())
        return LinkEnvironment(keys = { store }, transport = { _, _ -> transport }, now = now, work = work)
    }

    suspend fun pairWatch(
        context: Context,
        method: PairingMethod = PairingMethod.QR_CODE,
    ): LinkCredentials {
        val (_, shown) = openPairing()
        return WatchLink.pair(context, method) { shown.complete(it) }
    }
}
