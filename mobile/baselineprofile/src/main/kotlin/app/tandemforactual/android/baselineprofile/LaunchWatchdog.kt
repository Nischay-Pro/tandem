package app.tandemforactual.android.baselineprofile

import android.util.Log
import androidx.benchmark.macro.MacrobenchmarkScope
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Starts the app like [MacrobenchmarkScope.startActivityAndWait]. The library only gives up after about eight minutes
 * without a frame and then reports an empty frame list, so a launch still undrawn after [LAUNCH_STALL_MS] saves the
 * screen and the app's thread stacks while the app is still stuck.
 */
internal fun MacrobenchmarkScope.startActivityAndWatch() {
    val watchdog = Executors.newSingleThreadScheduledExecutor { task -> Thread(task, "launch-watchdog").apply { isDaemon = true } }
    watchdog.schedule(
        { Log.w(LOG_TAG, "${Tandem.packageName} drew no frame in ${LAUNCH_STALL_MS}ms. Saved ${device.saveEvidence()}.") },
        LAUNCH_STALL_MS,
        TimeUnit.MILLISECONDS,
    )
    try {
        startActivityAndWait()
    } finally {
        watchdog.shutdownNow()
    }
}
