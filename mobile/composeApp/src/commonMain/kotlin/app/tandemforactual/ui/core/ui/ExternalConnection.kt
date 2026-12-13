package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.state.AppState
import org.jetbrains.compose.resources.StringResource

/** A feature that contacts a service other than the user's Actual server; off until the user turns it on. */
internal class ExternalConnection(
    val title: StringResource,
    val detail: StringResource,
    val shortTitle: StringResource,
    val subtitle: StringResource,
    val shared: List<StringResource>,
    val isOn: (AppState) -> Boolean,
    val turn: (AppState, Boolean) -> Unit,
    val advanced: (@Composable (AppState) -> Unit)? = null,
)
