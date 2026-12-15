package app.tandemforactual.android.watch

import app.tandemforactual.watch.WatchLink
import app.tandemforactual.watch.WatchQuickAdd
import app.tandemforactual.watch.WatchQuickAddResult
import app.tandemforactual.watch.WatchSummary
import app.tandemforactual.watch.link.LinkServerHandler
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException

/** A summary the phone published; [summary] null means the watch should show nothing. */
internal class PublishedSummary(
    val summary: WatchSummary?,
)

/** Hands linked watches the latest summary; it lives only in memory, and [changed] pushes it to subscribed watches. */
internal class BluetoothWatchLink(
    private val changed: () -> Unit,
) : WatchLink {
    private val latest = AtomicReference<PublishedSummary?>(null)

    /** The last summary published in this process, or null when none was. */
    val published: PublishedSummary? get() = latest.get()

    override suspend fun publish(summary: WatchSummary?) {
        latest.set(PublishedSummary(summary))
        changed()
    }
}

/**
 * Answers linked watches: [refresh] publishes a fresh summary when none was published in this process, and [add] adds
 * a quick add. [unlinked] runs once a watch's key is forgotten, after it unlinked itself or heard the phone unlinked it,
 * and [paired] after a new one linked. Platform failures
 * surface as IllegalStateException.
 */
internal class BluetoothLinkHandler(
    private val link: BluetoothWatchLink,
    private val store: WatchLinkStore,
    private val refresh: suspend () -> Unit,
    private val add: suspend (WatchQuickAdd) -> WatchQuickAddResult,
    private val unlinked: () -> Unit,
    private val paired: () -> Unit,
) : LinkServerHandler {
    override fun paired(linkId: String) = paired()

    /** Records the connection, best effort: a failed write never turns the watch away. */
    override suspend fun connected(linkId: String) {
        try {
            store.connected(linkId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IllegalStateException) {
            return
        } catch (_: IOException) {
            return
        }
    }

    override suspend fun summary(): WatchSummary? =
        phoneFailures {
            val published = link.published ?: refreshed()
            checkNotNull(published) { "Tandem has no summary it may share yet." }.summary
        }

    override suspend fun quickAdd(entry: WatchQuickAdd): WatchQuickAddResult = phoneFailures { add(entry) }

    override suspend fun unlink(linkId: String) {
        store.remove(linkId)
        unlinked()
    }

    private suspend fun refreshed(): PublishedSummary? {
        refresh()
        return link.published
    }
}
