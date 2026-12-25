package app.tandemforactual.wear.data

import android.content.SharedPreferences
import androidx.core.content.edit
import app.tandemforactual.wear.MAX_REFUSALS
import app.tandemforactual.wear.STORE_REFUSALS
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the phone said when it turned an entry down, newest last, kept across restarts until the person dismisses it. */
class Refusals {
    private var preferences: SharedPreferences? = null
    private val state = MutableStateFlow<List<String>>(emptyList())
    val messages: StateFlow<List<String>> = state.asStateFlow()

    internal fun load(stored: SharedPreferences) {
        preferences = stored
        state.value =
            stored
                .getString(STORE_REFUSALS, null)
                ?.lines()
                ?.filter { it.isNotBlank() }
                .orEmpty()
    }

    /** Keeps [message], once, among the newest few. */
    fun add(message: String) {
        val flat = message.replace('\n', ' ').trim()
        if (flat.isEmpty()) return
        state.value = ((state.value - flat) + flat).takeLast(MAX_REFUSALS)
        preferences?.edit { putString(STORE_REFUSALS, state.value.joinToString("\n")) }
    }

    fun dismiss() {
        state.value = emptyList()
        preferences?.edit { remove(STORE_REFUSALS) }
    }
}
