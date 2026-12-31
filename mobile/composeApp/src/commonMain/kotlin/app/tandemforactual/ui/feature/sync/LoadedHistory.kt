package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.api.client.BudgetChangeHistory
import app.tandemforactual.data.planning.PlanningHistory
import app.tandemforactual.ui.core.automation.automatedTransactionSources
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.planning.changeHistory
import app.tandemforactual.ui.core.session.transactions.waitingBulkGroups
import app.tandemforactual.ui.core.state.AppState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch

/** What the screen has loaded so far. [waiting] is what was unsent when [history] was read. */
internal data class LoadedHistory(
    val history: BudgetChangeHistory? = null,
    val extension: PlanningHistory? = null,
    val waiting: WaitingChanges = WaitingChanges(),
    val sources: Map<String, String> = emptyMap(),
    val loading: Boolean = true,
    val unreachable: Boolean = false,
)

/**
 * Loads the history, and reads the device's copy again whenever what waits to be sent changes, so a change leaves the
 * waiting list only as it appears in the history.
 */
@Composable
internal fun rememberLoadedHistory(
    state: AppState,
    mobileSession: TandemMobileSession,
    reload: Int,
): LoadedHistory {
    var loaded by remember(state.selectedBudgetId) { mutableStateOf(LoadedHistory()) }
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    LaunchedEffect(state.selectedBudgetId, reload) {
        val budgetId = state.selectedBudgetId
        var reached by mutableStateOf<Boolean?>(null)
        // Beside the load, so the waiting list fills as soon as the stored queue is read.
        launch { mobileSession.budgetQueue.restoreBudgetReorderQueue() }

        suspend fun read(
            waiting: WaitingChanges,
            answered: Boolean?,
        ) {
            // Groups first: one sent in between then shows twice until the next read rather than nowhere.
            val groups = mobileSession.transactions.waitingBulkGroups(budgetId)
            val history = mobileSession.insights.loadDeviceChangeHistory(budgetId, password)
            // A group doesn't count a write being sent, which the history may not hold yet, so the groups stay.
            val settled = !waiting.isSending && waiting == waitingChanges(state, mobileSession)
            val shown = if (settled) groups else loaded.waiting.groups
            loaded =
                loaded.copy(
                    history = history ?: loaded.history,
                    waiting = if (history == null) loaded.waiting else waiting.copy(groups = shown),
                    loading = answered == null,
                    unreachable = answered?.not() ?: loaded.unreachable,
                )
        }

        loaded =
            loaded.copy(
                extension = mobileSession.planning.changeHistory(budgetId),
                waiting = loaded.waiting.copy(groups = mobileSession.transactions.waitingBulkGroups(budgetId)),
                sources = mobileSession.automationSources(budgetId),
                loading = true,
            )
        // What the device holds shows first; Actual can take long to answer, or never do.
        var last = waitingChanges(state, mobileSession) to reached
        read(last.first, last.second)
        launch { reached = mobileSession.insights.fetchNewerChanges(budgetId, password) }
        snapshotFlow { waitingChanges(state, mobileSession) to reached }
            .conflate()
            .collect { next ->
                if (next != last) {
                    last = next
                    read(next.first, next.second)
                    // Sending a long queue changes it many times a second.
                    delay(REREAD_GAP_MILLIS)
                }
            }
    }
    return loaded
}

private suspend fun TandemMobileSession.automationSources(budgetId: String): Map<String, String> =
    storage?.database?.let { automatedTransactionSources(it, budgetId) }.orEmpty()

private const val REREAD_GAP_MILLIS = 500L
