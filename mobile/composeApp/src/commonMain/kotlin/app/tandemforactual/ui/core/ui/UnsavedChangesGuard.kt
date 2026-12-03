@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.markUnsavedChanges

/** While [hasChanges], back from the editor at [route] asks "Discard changes?" before leaving. */
@Composable
internal fun UnsavedChangesGuard(
    state: AppState,
    route: AppRoute,
    hasChanges: Boolean,
) {
    SideEffect { state.markUnsavedChanges(route, hasChanges) }
    DisposableEffect(state, route) { onDispose { state.markUnsavedChanges(route, false) } }
}
