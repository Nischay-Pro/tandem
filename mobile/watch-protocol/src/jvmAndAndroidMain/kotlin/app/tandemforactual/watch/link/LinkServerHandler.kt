package app.tandemforactual.watch.link

import app.tandemforactual.watch.WatchQuickAdd
import app.tandemforactual.watch.WatchQuickAddResult
import app.tandemforactual.watch.WatchSummary

/** The phone's answer when a watch asks what to show. */
sealed interface SummaryAnswer {
    /** Show [summary], or clear the watch when it's null. */
    class Show(
        val summary: WatchSummary?,
    ) : SummaryAnswer

    /** The watch keeps what it shows, such as while app lock holds back new numbers. */
    object Keep : SummaryAnswer
}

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
    /** What the watch should show, or [SummaryAnswer.Keep] when the phone has nothing new it may share. */
    suspend fun summary(): SummaryAnswer

    /** Adds [entry] once, answering a resend of the same entry with [app.tandemforactual.watch.WatchQuickAddStatus.REPEATED]. */
    suspend fun quickAdd(entry: WatchQuickAdd): WatchQuickAddResult

    /** [linkId]'s watch passed the handshake; called once per session, before any request. */
    suspend fun connected(linkId: String)

    /** Forget [linkId]'s key: the watch unlinked itself, or heard that the phone unlinked it. */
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

    /** Whether the phone unlinked [linkId] and its watch has yet to hear it; such a watch is told and served nothing else. */
    suspend fun unlinking(linkId: String): Boolean

    suspend fun store(credentials: LinkCredentials)

    /** Forgets [linkId] again because the watch never received its confirmation, so the link is kept on both sides or on neither. */
    suspend fun discard(linkId: String)
}
