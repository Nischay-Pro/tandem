package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.state.MainCloudStatus
import kotlin.time.DurationUnit
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlin.time.toDuration
import kotlinx.coroutines.delay

internal const val CLOUD_TROUBLE_SETTLE_MILLIS = 2_000L

private class TroubleStart {
    var mark: TimeMark? = null
}

/**
 * The status to show for the cloud icon: trouble appears only once it has lasted [settleMillis], counted from the first
 * trouble since the last success, so a sync that keeps failing shows even when it passes through syncing between
 * failures, while a single pass through a failed or needs-full-sync state on the way to done never does. A first read
 * has no sync result yet, which is no problem to show either. Anything else, and the end of trouble, shows at once; until
 * trouble is real, the icon keeps what it showed, or reads as syncing when it has shown nothing yet.
 */
@Composable
internal fun rememberSettledCloudStatus(
    status: MainCloudStatus,
    settleMillis: Long = CLOUD_TROUBLE_SETTLE_MILLIS,
    clock: TimeSource = TimeSource.Monotonic,
): MainCloudStatus {
    var shown by remember { mutableStateOf(if (status == MainCloudStatus.ERROR) MainCloudStatus.SYNCING else status) }
    val trouble = remember { TroubleStart() }
    LaunchedEffect(status) {
        when (status) {
            MainCloudStatus.ERROR -> {
                val since = trouble.mark ?: clock.markNow().also { trouble.mark = it }
                val left = settleMillis.toDuration(DurationUnit.MILLISECONDS) - since.elapsedNow()
                if (shown != MainCloudStatus.ERROR && left.isPositive()) delay(left)
            }

            MainCloudStatus.SYNCED, MainCloudStatus.OFF -> {
                trouble.mark = null
            }

            else -> {
                Unit
            }
        }
        shown = status
    }
    return shown
}
