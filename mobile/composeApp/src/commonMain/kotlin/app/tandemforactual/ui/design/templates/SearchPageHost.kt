package app.tandemforactual.ui.design.templates

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.staticCompositionLocalOf

/** What a page with a search field can ask of the shell: hide its title bar while the keyboard leaves no room, and go back. */
internal class SearchPageHost(
    val hidesHeader: MutableState<Boolean>,
    val onBack: (() -> Unit)?,
)

internal val LocalSearchPageHost = staticCompositionLocalOf<SearchPageHost?> { null }
