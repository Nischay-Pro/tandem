package app.tandemforactual.wear.link

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.tandemforactual.wear.PERIODIC_PULL_WORK
import app.tandemforactual.wear.PULL_INTERVAL_MINUTES
import app.tandemforactual.wear.PULL_WORK
import app.tandemforactual.wear.TILE_STALE_MS
import app.tandemforactual.wear.data.LinkStatus
import app.tandemforactual.wear.data.WatchStore
import java.util.concurrent.TimeUnit

/** Keeps the watch's summary fresh while the app is closed: a pull every half hour, and one when a tile finds it stale. */
object SummaryPulls {
    /** Plans a pull every [PULL_INTERVAL_MINUTES] minutes, keeping a plan that's already there. */
    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<SummaryPullWorker>(PULL_INTERVAL_MINUTES, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC_PULL_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancel(context: Context) {
        val work = WorkManager.getInstance(context)
        work.cancelUniqueWork(PERIODIC_PULL_WORK)
        work.cancelUniqueWork(PULL_WORK)
    }

    /** Asks for a pull in the background when the watch is linked and the phone last answered over [TILE_STALE_MS] ago. */
    fun pullIfStale(
        context: Context,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val store = WatchStore.load(context)
        if (store.linkStatus.value != LinkStatus.LINKED || !isStale(store.lastContactAt.value, nowEpochMs)) return false
        val request = OneTimeWorkRequestBuilder<SummaryPullWorker>().build()
        WorkManager.getInstance(context).enqueueUniqueWork(PULL_WORK, ExistingWorkPolicy.KEEP, request)
        return true
    }

    internal fun isStale(
        lastContactAt: Long?,
        nowEpochMs: Long,
    ): Boolean = lastContactAt == null || nowEpochMs - lastContactAt > TILE_STALE_MS
}

/** One background pull; a failed one waits for the next run, as the link keeps its own pause after failures. */
class SummaryPullWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        WatchLink.pull(applicationContext)
        return Result.success()
    }
}
