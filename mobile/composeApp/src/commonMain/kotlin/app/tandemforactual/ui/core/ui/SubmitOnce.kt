package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Runs a save that ends by leaving the screen once: later taps are ignored unless the save fails. */
@Stable
internal class SubmitOnce(
    private val scope: CoroutineScope,
) {
    var running by mutableStateOf(false)
        private set

    fun launch(block: suspend () -> Unit) {
        if (running) return
        running = true
        scope.launch {
            try {
                block()
            } catch (failure: Throwable) {
                running = false
                throw failure
            }
        }
    }
}

@Composable
internal fun rememberSubmitOnce(): SubmitOnce {
    val scope = rememberCoroutineScope()
    return remember(scope) { SubmitOnce(scope) }
}
