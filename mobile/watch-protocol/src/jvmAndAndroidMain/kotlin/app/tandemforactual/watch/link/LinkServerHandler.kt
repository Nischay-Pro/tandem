package app.tandemforactual.watch.link

import app.tandemforactual.watch.WatchQuickAdd
import app.tandemforactual.watch.WatchQuickAddResult
import app.tandemforactual.watch.WatchSummary

/** What both sides keep after pairing: the link's id and its 32-byte key. */
class LinkCredentials(
    val linkId: String,
    val key: ByteArray,
)

/**
 * The phone's answers to a linked watch; the link itself never decides anything about the budget. Throw an IOException
 * or IllegalStateException on failure: it ends only that watch's connection.
 */
interface LinkServerHandler {
    /** The summary the watch should show, or null when there's nothing to show. */
    suspend fun summary(): WatchSummary?

    /** Adds [entry] once, answering a resend of the same entry with [app.tandemforactual.watch.WatchQuickAddStatus.REPEATED]. */
    suspend fun quickAdd(entry: WatchQuickAdd): WatchQuickAddResult

    /** [linkId]'s watch passed the handshake; called once per session, before any request. */
    suspend fun connected(linkId: String)

    /** The watch unlinked itself; forget [linkId]'s key. */
    suspend fun unlink(linkId: String)

    /** A new watch linked as [linkId]: its key is stored and the pairing window shows it linked. */
    fun paired(linkId: String)
}

/**
 * Where the phone keeps link keys. Throw an IOException or IllegalStateException on failure: it ends only that watch's
 * connection, and a failed store doesn't link the watch.
 */
interface LinkKeyStore {
    suspend fun key(linkId: String): ByteArray?

    suspend fun store(credentials: LinkCredentials)
}
