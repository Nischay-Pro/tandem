package app.tandemforactual.wear.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import app.tandemforactual.watch.QuickAddQueue
import app.tandemforactual.watch.WatchCodec
import app.tandemforactual.watch.WatchSummary
import app.tandemforactual.wear.STORE_FILE
import app.tandemforactual.wear.STORE_LAST_CONTACT
import app.tandemforactual.wear.STORE_LINK_STATUS
import app.tandemforactual.wear.STORE_LOST_COUNT
import app.tandemforactual.wear.STORE_LOST_MAYBE
import app.tandemforactual.wear.STORE_QUEUE
import app.tandemforactual.wear.STORE_RELINK_PENDING
import app.tandemforactual.wear.STORE_SUMMARY
import app.tandemforactual.wear.STORE_SUMMARY_TAG
import java.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Whether the watch has a link to the phone, and whether the phone still knows it. */
enum class LinkStatus {
    UNLINKED,
    LINKED,

    /** The phone answered that it doesn't know this watch. That answer isn't authenticated, so the watch keeps its link. */
    LINK_AGAIN,
}

/** Entries an unlink cleared before the phone confirmed them; [maybeSent] when one may have reached the phone anyway. */
data class LostEntries(
    val count: Int,
    val maybeSent: Boolean,
)

/** What unlinks cleared from the queue, kept across restarts until the person dismisses it. */
class UnlinkLosses(
    private val lock: Any,
) {
    private var preferences: SharedPreferences? = null
    private val lostState = MutableStateFlow<LostEntries?>(null)
    val lost: StateFlow<LostEntries?> = lostState.asStateFlow()

    internal fun load(stored: SharedPreferences) =
        synchronized(lock) {
            preferences = stored
            lostState.value =
                stored.getInt(STORE_LOST_COUNT, 0).takeIf { it > 0 }?.let { LostEntries(it, stored.getBoolean(STORE_LOST_MAYBE, false)) }
        }

    /** Counts what [cleared] held, writing it with the rest of the change into [editor]; an entry once sent may have been added. */
    internal fun record(
        cleared: QuickAddQueue,
        editor: SharedPreferences.Editor,
    ) {
        if (cleared.items.isEmpty()) return
        val before = lostState.value
        val lost =
            LostEntries((before?.count ?: 0) + cleared.items.size, before?.maybeSent == true || cleared.items.any { it.attempts > 0 })
        lostState.value = lost
        editor.putInt(STORE_LOST_COUNT, lost.count)
        editor.putBoolean(STORE_LOST_MAYBE, lost.maybeSent)
    }

    /** The person has seen what an unlink cleared. */
    fun dismiss() =
        synchronized(lock) {
            lostState.value = null
            preferences?.edit {
                remove(STORE_LOST_COUNT)
                remove(STORE_LOST_MAYBE)
            }
        }
}

/**
 * The phone's last summary, the quick adds it hasn't confirmed and the state of the link, kept on the watch across
 * restarts. The watch holds a summary only while it has a link.
 */
object WatchStore {
    internal var preferences: SharedPreferences? = null
        private set
    private val summaryState = MutableStateFlow<WatchSummary?>(null)
    private val queueState = MutableStateFlow(QuickAddQueue())
    private val statusState = MutableStateFlow(LinkStatus.UNLINKED)
    private val contactState = MutableStateFlow<Long?>(null)
    private val connectedState = MutableStateFlow(false)
    val unlinkLosses = UnlinkLosses(this)
    val refusals = Refusals()
    private var tag: ByteArray? = null
    private var relinkPending = false

    val summary: StateFlow<WatchSummary?> = summaryState.asStateFlow()
    val queue: StateFlow<QuickAddQueue> = queueState.asStateFlow()
    val linkStatus: StateFlow<LinkStatus> = statusState.asStateFlow()

    /** When the phone last answered over the link, in epoch milliseconds. */
    val lastContactAt: StateFlow<Long?> = contactState.asStateFlow()

    /** True while the open app holds a live connection to the phone. */
    val connected: StateFlow<Boolean> = connectedState.asStateFlow()

    var isConnected: Boolean
        get() = connectedState.value
        set(live) {
            connectedState.value = live
        }

    /** The phone's tag for the summary the watch holds, sent back so an unchanged summary isn't sent again. */
    val summaryTag: ByteArray? get() = tag

    /** Reads what the watch kept, once per process. */
    @Synchronized
    fun load(context: Context): WatchStore {
        if (preferences == null) restoreFrom(context.applicationContext.getSharedPreferences(STORE_FILE, Context.MODE_PRIVATE))
        return this
    }

    /** Takes what [stored] holds as the watch's state; entries left from before an unlink are counted as lost, never carried on. */
    @Synchronized
    internal fun restoreFrom(stored: SharedPreferences) {
        preferences = stored
        val status = stored.getString(STORE_LINK_STATUS, null)
        statusState.value = LinkStatus.entries.firstOrNull { it.name == status } ?: LinkStatus.UNLINKED
        summaryState.value = null
        tag = null
        contactState.value = null
        if (statusState.value != LinkStatus.UNLINKED) {
            summaryState.value = stored.getString(STORE_SUMMARY, null)?.let { WatchCodec.decodeSummary(it.encodeToByteArray()) }
            tag = stored.getString(STORE_SUMMARY_TAG, null)?.let { Base64.getDecoder().decode(it) }
            contactState.value = stored.getLong(STORE_LAST_CONTACT, 0).takeIf { it > 0 }
        }
        queueState.value = QuickAddQueue(WatchCodec.decodeQueue(stored.getString(STORE_QUEUE, null)))
        relinkPending = stored.getBoolean(STORE_RELINK_PENDING, false) && statusState.value != LinkStatus.UNLINKED
        unlinkLosses.load(stored)
        refusals.load(stored)
        if (statusState.value == LinkStatus.UNLINKED && queueState.value.items.isNotEmpty()) {
            val left = queueState.value
            queueState.value = QuickAddQueue()
            stored.edit {
                putString(STORE_QUEUE, WatchCodec.encodeQueue(emptyList()))
                unlinkLosses.record(left, this)
            }
        }
    }

    /** Keeps the phone's latest summary, or forgets it when the phone cleared it; true when it changed. Ignored without a link. */
    @Synchronized
    fun saveSummary(bytes: ByteArray?): Boolean {
        val summary = bytes?.let(WatchCodec::decodeSummary)
        if (bytes != null && summary == null) return false
        return saveSummary(summary, null)
    }

    /** Keeps a summary with the phone's [summaryTag] for it, which only the link sends; true when it changed. Ignored without a link. */
    @Synchronized
    fun saveSummary(
        summary: WatchSummary?,
        summaryTag: ByteArray?,
    ): Boolean {
        if (statusState.value == LinkStatus.UNLINKED) return false
        tag = summaryTag
        val left = if (relinkPending && summary != null) queueState.value.notForBudget(summary.budgetTag) else null
        if (left != null) {
            relinkPending = false
            queueState.value = queueState.value.forBudget(summary?.budgetTag)
        }
        preferences?.edit(commit = left != null) {
            if (left != null) {
                putString(STORE_QUEUE, WatchCodec.encodeQueue(queueState.value.items))
                remove(STORE_RELINK_PENDING)
                unlinkLosses.record(left, this)
            }
            if (summary == null) remove(STORE_SUMMARY) else putString(STORE_SUMMARY, WatchCodec.encode(summary).decodeToString())
            if (summaryTag == null) {
                remove(STORE_SUMMARY_TAG)
            } else {
                putString(STORE_SUMMARY_TAG, Base64.getEncoder().encodeToString(summaryTag))
            }
        }
        val changed = summaryState.value != summary
        summaryState.value = summary
        return changed
    }

    /** Changes the queue; with [onDisk] the write is finished before this returns, so call it off the main thread. */
    @Synchronized
    fun updateQueue(
        onDisk: Boolean = false,
        change: (QuickAddQueue) -> QuickAddQueue,
    ): QuickAddQueue {
        val updated = change(queueState.value)
        queueState.value = updated
        preferences?.edit(commit = onDisk) { putString(STORE_QUEUE, WatchCodec.encodeQueue(updated.items)) }
        return updated
    }

    /**
     * A pairing just finished: the watch has a link, and fetches a fresh summary rather than trusting an old one. Entries
     * left from an earlier link may belong to another phone or budget, so they are counted as lost, not carried over,
     * except after "link again": they stay until the first summary shows whether it is the budget they were entered for.
     */
    @Synchronized
    fun linked(nowEpochMs: Long) {
        replaceLink(LinkStatus.LINKED, nowEpochMs, keepWaiting = statusState.value == LinkStatus.LINK_AGAIN)
    }

    /** The phone answered that it doesn't know this watch; the watch keeps its link and asks to link again. */
    @Synchronized
    fun linkAgain() {
        if (statusState.value == LinkStatus.LINKED) setStatus(LinkStatus.LINK_AGAIN)
    }

    /** The link is gone: the watch drops the summary and every quick add, which have nowhere to go, counting them as lost. */
    @Synchronized
    fun unlinked() {
        replaceLink(LinkStatus.UNLINKED, null, keepWaiting = false)
    }

    /** Puts a new link state, with no summary and an empty queue, in place in one step and one write, on disk before this returns. */
    private fun replaceLink(
        status: LinkStatus,
        contactAt: Long?,
        keepWaiting: Boolean,
    ) {
        val cleared = if (keepWaiting) QuickAddQueue() else queueState.value
        statusState.value = status
        summaryState.value = null
        tag = null
        relinkPending = keepWaiting && queueState.value.items.isNotEmpty()
        if (!keepWaiting) queueState.value = QuickAddQueue()
        contactState.value = contactAt
        preferences?.edit(commit = true) {
            putString(STORE_LINK_STATUS, status.name)
            remove(STORE_SUMMARY)
            remove(STORE_SUMMARY_TAG)
            putString(STORE_QUEUE, WatchCodec.encodeQueue(queueState.value.items))
            putBoolean(STORE_RELINK_PENDING, relinkPending)
            if (contactAt == null) remove(STORE_LAST_CONTACT) else putLong(STORE_LAST_CONTACT, contactAt)
            unlinkLosses.record(cleared, this)
        }
    }

    /** The phone answered an authenticated request, which also proves it still knows this watch. */
    @Synchronized
    fun contacted(nowEpochMs: Long) {
        if (statusState.value == LinkStatus.UNLINKED) return
        setStatus(LinkStatus.LINKED)
        contactState.value = nowEpochMs
        preferences?.edit { putLong(STORE_LAST_CONTACT, nowEpochMs) }
    }

    private fun setStatus(status: LinkStatus) {
        if (statusState.value == status) return
        statusState.value = status
        preferences?.edit { putString(STORE_LINK_STATUS, status.name) }
    }
}
