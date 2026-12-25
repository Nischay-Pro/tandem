package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.state.MainCloudStatus
import kotlinx.coroutines.delay

internal const val CLOUD_TROUBLE_SETTLE_MILLIS = 2_000L

/**
 * The status to show for the cloud icon: trouble appears only once it has lasted [settleMillis]. A sync passes through
 * short failed or needs-full-sync states on its way to done, and a first read has no sync result yet, none of which is a
 * problem to show. Anything else, and the end of trouble, shows at once; until trouble is real, the icon keeps what it showed, or reads as syncing when it has shown nothing yet.
 */
@Composable
internal fun rememberSettledCloudStatus(
    status: MainCloudStatus,
    settleMillis: Long = CLOUD_TROUBLE_SETTLE_MILLIS,
): MainCloudStatus {
    var shown by remember { mutableStateOf(if (status == MainCloudStatus.ERROR) MainCloudStatus.SYNCING else status) }
    LaunchedEffect(status) {
        if (status == MainCloudStatus.ERROR && shown != MainCloudStatus.ERROR) {
            delay(settleMillis)
        }
        shown = status
    }
    return shown
}
