package app.tandemforactual.wear.data

import androidx.core.content.edit
import app.tandemforactual.watch.QuickAddQueue
import app.tandemforactual.watch.WatchQuickAdd
import app.tandemforactual.wear.STORE_COMPLICATION

/** Queues [entry] only while the watch has a link, deciding that and queueing in one step; null when it has none. */
fun WatchStore.enqueueIfLinked(entry: WatchQuickAdd): QuickAddQueue? =
    synchronized(this) { if (linkStatus.value == LinkStatus.UNLINKED) null else updateQueue { it.enqueue(entry) } }

/** Counts a send of [entryId] as an attempt, on disk before it leaves (call off the main thread); false when it is no longer queued or the link is gone. */
fun WatchStore.markSent(
    entryId: String,
    nowEpochMs: Long,
): Boolean =
    synchronized(this) {
        val queued = linkStatus.value != LinkStatus.UNLINKED && queue.value.items.any { it.entry.entryId == entryId }
        if (queued) updateQueue(onDisk = true) { it.sent(entryId, nowEpochMs) }
        queued
    }

fun WatchStore.complicationCategory(complicationId: Int): String? = preferences?.getString(STORE_COMPLICATION + complicationId, null)

fun WatchStore.setComplicationCategory(
    complicationId: Int,
    categoryId: String?,
) {
    preferences?.edit {
        if (categoryId == null) remove(STORE_COMPLICATION + complicationId) else putString(STORE_COMPLICATION + complicationId, categoryId)
    }
}
