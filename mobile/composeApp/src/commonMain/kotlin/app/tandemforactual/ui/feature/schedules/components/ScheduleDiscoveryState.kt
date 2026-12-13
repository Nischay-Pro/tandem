package app.tandemforactual.ui.feature.schedules.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.actual.DiscoveredSchedule

/** The recurring payments found in the budget's history and which of them to add as schedules. */
internal class ScheduleDiscoveryState {
    var visible by mutableStateOf(false)
    var results by mutableStateOf<List<DiscoveredSchedule>?>(null)
    var failed by mutableStateOf(false)
    var selected by mutableStateOf(emptySet<Int>())
    var added by mutableStateOf(emptySet<Int>())
    var attempt by mutableStateOf(0)

    fun open() {
        results = null
        failed = false
        selected = emptySet()
        added = emptySet()
        attempt += 1
        visible = true
    }

    /** Adds the chosen payments; each one added leaves the list, so trying again after a failure never adds it twice. */
    suspend fun addChosen(create: suspend (DiscoveredSchedule) -> Boolean) {
        val found = results ?: return
        val created = selected.sorted().filter { index -> found.getOrNull(index)?.let { create(it) } == true }
        selected = selected - created.toSet()
        added = added + created
        if (selected.isEmpty()) visible = false
    }
}
