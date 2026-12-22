package app.tandemforactual.ui.core.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import kotlin.time.DurationUnit
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlin.time.toDuration

/**
 * What an open detail holds, such as a sheet and the text typed in it, while a rotation or fold moves the detail between
 * its own page and the pane beside the list. It is only handed over within one budget, and a value nothing shows any more
 * is forgotten after [HANDOVER].
 */
internal class PaneMemory(
    private val clock: TimeSource = TimeSource.Monotonic,
    val budgetId: () -> String = { "" },
) {
    private class Held(
        val inputs: List<Any?>,
        val content: Any,
    ) {
        var users = 0
        var expiry: TimeMark? = null
        val expired get() = expiry?.hasPassedNow() == true
    }

    private val held = mutableMapOf<String, Held>()

    fun find(
        id: String,
        inputs: List<Any?>,
    ): Any? = held[id]?.takeIf { it.inputs == inputs && !it.expired }?.content

    fun hold(
        id: String,
        inputs: List<Any?>,
        content: Any,
    ) {
        held.entries.removeAll { it.value.expired }
        val entry = held[id]?.takeIf { it.content === content } ?: Held(inputs, content).also { held[id] = it }
        entry.users += 1
        entry.expiry = null
    }

    fun release(
        id: String,
        content: Any,
    ) {
        val entry = held[id]?.takeIf { it.content === content } ?: return
        entry.users -= 1
        if (entry.users == 0) entry.expiry = clock.markNow() + HANDOVER
    }

    fun clear() = held.clear()

    /** Lets go of a form that was closed, so opening it again starts afresh. */
    fun forget(id: String) {
        held.remove(id)
    }

    private companion object {
        val HANDOVER = 3.toDuration(DurationUnit.SECONDS)
    }
}

/**
 * Remembers what [init] makes for these [inputs], and hands the same value over when the detail moves between its page and
 * the pane beside the list. With a [saver] it also outlives the app's process.
 */
@Composable
internal inline fun <reified T : Any> PaneMemory.rememberAcrossPanes(
    id: String,
    vararg inputs: Any?,
    saver: Saver<T, out Any>? = null,
    crossinline init: () -> T,
): T {
    val key = listOf<Any?>(budgetId()) + inputs
    val make = { find(id, key) as? T ?: init() }
    val content = if (saver == null) remember(key) { make() } else rememberSaveable(key, saver = saver) { make() }
    DisposableEffect(this, id, content) {
        hold(id, key, content)
        onDispose { release(id, content) }
    }
    return content
}

/** Saves a state's value the way this saver saves the value itself. */
internal fun <T : Any> Saver<T, Any>.ofState(): Saver<MutableState<T>, Any> {
    val inner = this
    return Saver(
        save = { state -> with(inner) { save(state.value) } },
        restore = { saved -> inner.restore(saved)?.let { mutableStateOf(it) } },
    )
}
