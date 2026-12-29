package app.tandemforactual.ui.feature.insights

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** One export at a time, remembering whether the last one failed. */
internal class YearReviewExport {
    var running by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)

    fun start(
        scope: CoroutineScope,
        export: suspend () -> Unit,
    ) {
        if (running) return
        running = true
        failed = false
        scope.launch {
            try {
                runCatching { export() }.onFailure {
                    if (it is CancellationException) throw it
                    failed = true
                }
            } finally {
                running = false
            }
        }
    }
}
