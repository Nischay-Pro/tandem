package app.tandemforactual.ui.feature.schedules.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.actual.DiscoveredSchedule
import app.tandemforactual.ui.core.state.LiveScheduleSummary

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
        val search = attempt
        val created = selected.sorted().filter { index -> found.getOrNull(index)?.let { create(it) } == true }
        // A search opened meanwhile has its own list, which these positions don't belong to.
        if (attempt != search) return
        selected = selected - created.toSet()
        added = added + created
        if (selected.isEmpty()) visible = false
    }
}

/** Whether a schedule already pays this payee from this account, so finding it again would add a duplicate. */
internal fun DiscoveredSchedule.isScheduledBy(schedules: List<LiveScheduleSummary>): Boolean =
    schedules.any { it.payeeId == payeeId && it.accountId == accountId }
