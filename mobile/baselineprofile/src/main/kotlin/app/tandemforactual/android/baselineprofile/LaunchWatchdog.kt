package app.tandemforactual.android.baselineprofile

import android.util.Log
import androidx.benchmark.macro.MacrobenchmarkScope
import java.util.concurrent.ExecutionException
import java.util.concurrent.Future
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Like [MacrobenchmarkScope.startActivityAndWait], and a launch still undrawn after [LAUNCH_STALL_MS] saves the app's stacks. */
internal fun MacrobenchmarkScope.startActivityAndWatch() {
    val watchdog =
        ScheduledThreadPoolExecutor(1) { task -> Thread(task, "launch-watchdog").apply { isDaemon = true } }
            .apply { executeExistingDelayedTasksAfterShutdownPolicy = false }
    val capture =
        watchdog.schedule(
            { Log.w(LOG_TAG, "${Tandem.packageName} drew no frame in ${LAUNCH_STALL_MS}ms. Saved ${device.saveEvidence("stall")}.") },
            LAUNCH_STALL_MS,
            TimeUnit.MILLISECONDS,
        )
    try {
        startActivityAndWait()
    } finally {
        watchdog.shutdown()
        if (!watchdog.awaitTermination(CAPTURE_WAIT_SECONDS, TimeUnit.SECONDS)) watchdog.shutdownNow()
        if (capture.isDone && !capture.isCancelled) reportCapture(capture)
    }
}

private fun reportCapture(capture: Future<*>) {
    try {
        capture.get()
    } catch (failure: ExecutionException) {
        Log.w(LOG_TAG, "Saving the stalled launch failed", failure.cause)
    }
}
