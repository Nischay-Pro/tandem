@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.ui.core.state.AppState

/**
 * Keeps what [values] gives, while it is not null, for the system to restore after the app's process ends. A form that
 * closes or leaves the screen is forgotten.
 */
@Composable
internal fun FormSnapshotEffect(
    state: AppState,
    id: String,
    values: () -> List<Any?>?,
) {
    val budgetId = state.selectedBudgetId
    val current = rememberUpdatedState(values)
    LaunchedEffect(id, budgetId) {
        snapshotFlow { current.value() }.collect { held ->
            if (held == null) state.formSnapshots.drop(id) else state.formSnapshots.put(id, budgetId, held)
        }
    }
    DisposableEffect(id) { onDispose { state.formSnapshots.drop(id) } }
}
