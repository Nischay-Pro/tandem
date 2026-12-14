package app.tandemforactual.wear.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import app.tandemforactual.watch.QuickAddQueue
import app.tandemforactual.watch.WatchCodec
import app.tandemforactual.watch.WatchSummary
import app.tandemforactual.wear.STORE_COMPLICATION
import app.tandemforactual.wear.STORE_FILE
import app.tandemforactual.wear.STORE_LAST_CONTACT
import app.tandemforactual.wear.STORE_LINK_STATUS
import app.tandemforactual.wear.STORE_QUEUE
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

/**
 * The phone's last summary, the quick adds it hasn't confirmed and the state of the link, kept on the watch across
 * restarts. The watch holds a summary only while it has a link.
 */
object WatchStore {
    private var preferences: SharedPreferences? = null
    private val summaryState = MutableStateFlow<WatchSummary?>(null)
    private val queueState = MutableStateFlow(QuickAddQueue())
    private val statusState = MutableStateFlow(LinkStatus.UNLINKED)
    private val contactState = MutableStateFlow<Long?>(null)
    private val connectedState = MutableStateFlow(false)
    private var tag: ByteArray? = null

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
        if (preferences == null) {
            val stored = context.applicationContext.getSharedPreferences(STORE_FILE, Context.MODE_PRIVATE)
            preferences = stored
            val status = stored.getString(STORE_LINK_STATUS, null)
            statusState.value = LinkStatus.entries.firstOrNull { it.name == status } ?: LinkStatus.UNLINKED
            if (statusState.value != LinkStatus.UNLINKED) {
                summaryState.value = stored.getString(STORE_SUMMARY, null)?.let { WatchCodec.decodeSummary(it.encodeToByteArray()) }
                tag = stored.getString(STORE_SUMMARY_TAG, null)?.let { Base64.getDecoder().decode(it) }
                contactState.value = stored.getLong(STORE_LAST_CONTACT, 0).takeIf { it > 0 }
            }
            queueState.value = QuickAddQueue(WatchCodec.decodeQueue(stored.getString(STORE_QUEUE, null)))
        }
        return this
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
        preferences?.edit {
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

    @Synchronized
    fun updateQueue(change: (QuickAddQueue) -> QuickAddQueue): QuickAddQueue {
        val updated = change(queueState.value)
        queueState.value = updated
        preferences?.edit { putString(STORE_QUEUE, WatchCodec.encodeQueue(updated.items)) }
        return updated
    }

    /** A pairing just finished: the watch has a link, and fetches a fresh summary rather than trusting an old one. */
    @Synchronized
    fun linked(nowEpochMs: Long) {
        setStatus(LinkStatus.LINKED)
        saveSummary(null, null)
        contacted(nowEpochMs)
    }

    /** The phone answered that it doesn't know this watch; the watch keeps its link and asks to link again. */
    @Synchronized
    fun linkAgain() {
        if (statusState.value == LinkStatus.LINKED) setStatus(LinkStatus.LINK_AGAIN)
    }

    /** The link is gone: the watch drops the summary and every quick add, which have nowhere to go. */
    @Synchronized
    fun unlinked() {
        saveSummary(null, null)
        setStatus(LinkStatus.UNLINKED)
        updateQueue { QuickAddQueue() }
        contactState.value = null
        preferences?.edit { remove(STORE_LAST_CONTACT) }
    }

    /** The phone answered an authenticated request, which also proves it still knows this watch. */
    @Synchronized
    fun contacted(nowEpochMs: Long) {
        if (statusState.value == LinkStatus.UNLINKED) return
        setStatus(LinkStatus.LINKED)
        contactState.value = nowEpochMs
        preferences?.edit { putLong(STORE_LAST_CONTACT, nowEpochMs) }
    }

    fun complicationCategory(complicationId: Int): String? = preferences?.getString(STORE_COMPLICATION + complicationId, null)

    fun setComplicationCategory(
        complicationId: Int,
        categoryId: String?,
    ) {
        preferences?.edit {
            if (categoryId ==
                null
            ) {
                remove(STORE_COMPLICATION + complicationId)
            } else {
                putString(STORE_COMPLICATION + complicationId, categoryId)
            }
        }
    }

    private fun setStatus(status: LinkStatus) {
        if (statusState.value == status) return
        statusState.value = status
        preferences?.edit { putString(STORE_LINK_STATUS, status.name) }
    }
}
