package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Whether Tandem is on screen. The platform calls [update] on the main thread as the app comes and goes, and listeners run
 * right then, before the returning app draws anything.
 */
class AppPresence(
    onScreen: Boolean = true,
) {
    var onScreen by mutableStateOf(onScreen)
        private set
    private var listeners = emptyList<(Boolean) -> Unit>()

    fun update(onScreen: Boolean) {
        listeners.forEach { it(onScreen) }
        this.onScreen = onScreen
    }

    /** Runs [listener] on every change, and returns what stops it. */
    internal fun listen(listener: (Boolean) -> Unit): () -> Unit {
        listeners = listeners + listener
        return { listeners = listeners - listener }
    }
}

/** Whether Tandem is on screen, for screens that poll only while it is. */
internal val LocalAppOnScreen = compositionLocalOf { true }
