@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.state
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf

internal val LocalRouteScrollState = staticCompositionLocalOf<ScrollState?> { null }

internal val LocalRouteLazyListState = staticCompositionLocalOf<LazyListState?> { null }

/** The route shown in the detail pane beside a list, so the list can mark its row. */
internal val LocalPaneDetailRoute = compositionLocalOf<AppRoute?> { null }
