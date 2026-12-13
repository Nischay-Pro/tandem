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

/**
 * Runs one save at a time. [launch] is for a save that ends by leaving the screen: later taps are ignored unless it
 * fails. [attempt] is for a save that may keep the form open: taps are ignored only while it runs.
 */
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
            var succeeded = false
            try {
                block()
                succeeded = true
            } finally {
                if (!succeeded) running = false
            }
        }
    }

    fun attempt(block: suspend () -> Unit) {
        if (running) return
        running = true
        scope.launch {
            try {
                block()
            } finally {
                running = false
            }
        }
    }
}

@Composable
internal fun rememberSubmitOnce(): SubmitOnce {
    val scope = rememberCoroutineScope()
    return remember(scope) { SubmitOnce(scope) }
}
