package app.tandemforactual.wear.link

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.tandemforactual.watch.WatchQuickAdd
import app.tandemforactual.watch.WatchQuickAddStatus
import app.tandemforactual.watch.WatchState
import app.tandemforactual.watch.link.LinkSession
import app.tandemforactual.wear.QUICK_ADD_WORK
import app.tandemforactual.wear.data.LinkStatus
import app.tandemforactual.wear.data.QuickAddDelivery
import app.tandemforactual.wear.data.WatchStore
import app.tandemforactual.wear.data.enqueueIfLinked
import app.tandemforactual.wear.data.markSent
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Quick adds go into the watch's queue first and leave it only when the phone answers over the link. */
object QuickAdds {
    /** Queues a new entry and tries to send it now. */
    suspend fun add(
        context: Context,
        amountMinor: Long,
        categoryId: String?,
        payee: String?,
        budgetTag: String?,
    ): QuickAddDelivery {
        val known = WatchStore.load(context)
        if (budgetTag == null && known.summary.value == null &&
            known.linkStatus.value != LinkStatus.UNLINKED
        ) {
            return QuickAddDelivery.NOT_READY
        }
        val entry = WatchQuickAdd(UUID.randomUUID().toString(), amountMinor, categoryId, payee, System.currentTimeMillis(), budgetTag)
        val store = WatchStore.load(context)
        val queue = store.enqueueIfLinked(entry) ?: return QuickAddDelivery.UNLINKED
        if (queue.items.none { it.entry.entryId == entry.entryId }) return QuickAddDelivery.FULL
        send(context)
        return if (store.queue.value.items
                .any { it.entry.entryId == entry.entryId }
        ) {
            if (store.linkStatus.value == LinkStatus.LINK_AGAIN) QuickAddDelivery.HELD else QuickAddDelivery.SAVED
        } else {
            QuickAddDelivery.SENT
        }
    }

    /** Sends every entry that's due, and plans the next attempt for the rest; returns how many the phone answered. */
    suspend fun send(context: Context): Int {
        val store = WatchStore.load(context)
        val due = store.queue.value.due(System.currentTimeMillis())
        val delivered =
            if (due.isEmpty() || store.linkStatus.value == LinkStatus.UNLINKED) {
                0
            } else {
                try {
                    WatchLink.session(context) { sendOn(this, context) }
                } catch (_: IOException) {
                    0
                }
            }
        schedule(context)
        return delivered
    }

    /** Sends every due entry on [session], each counted as an attempt before it leaves; returns how many the phone answered. */
    internal suspend fun sendOn(
        session: LinkSession,
        context: Context,
    ): Int {
        val store = WatchStore.load(context)
        var delivered = 0
        for (entry in store.queue.value.due(System.currentTimeMillis())) {
            if (!store.markSent(entry.entryId, System.currentTimeMillis())) continue
            val result = session.quickAdd(entry)
            store.updateQueue { it.resolved(result) }
            if (result.status == WatchQuickAddStatus.REFUSED) result.message?.let(store.refusals::add)
            delivered++
        }
        return delivered
    }

    /** Sends every waiting entry now, including ones held for an unlock, and asks the phone for a fresh summary. */
    suspend fun sendNow(context: Context) {
        WatchStore.load(context).updateQueue { it.unlocked() }
        WatchLink.pull(context, force = true)
    }

    internal fun unlockIfOpen(context: Context) {
        val store = WatchStore.load(context)
        val state = store.summary.value?.state ?: return
        if (state != WatchState.LOCKED && store.queue.value.waitingForUnlock > 0) store.updateQueue { it.unlocked() }
    }

    internal fun schedule(context: Context) {
        val next =
            WatchStore
                .load(context)
                .queue.value
                .nextAttemptAt() ?: return
        val delay = (next - System.currentTimeMillis()).coerceAtLeast(0)
        val request =
            OneTimeWorkRequestBuilder<QuickAddWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .setConstraints(Constraints.NONE)
                .build()
        WorkManager.getInstance(context).enqueueUniqueWork(QUICK_ADD_WORK, ExistingWorkPolicy.REPLACE, request)
    }
}

/** Sends quick adds that are due once the pause after a failed attempt is over. */
class QuickAddWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        QuickAdds.send(applicationContext)
        return Result.success()
    }
}
