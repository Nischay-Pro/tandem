@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LocalRouteScrollState
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.templates.DashboardCard
import app.tandemforactual.ui.design.templates.PageGrid
import app.tandemforactual.ui.design.templates.SearchFieldRoom
import app.tandemforactual.ui.design.templates.SearchFieldSlot
import app.tandemforactual.ui.design.templates.SearchPage
import app.tandemforactual.ui.design.templates.dashboardColumnCount
import app.tandemforactual.ui.design.templates.dashboardPadding
import app.tandemforactual.ui.design.templates.searchPageCompacts
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.currentWindowSizeInfo
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.setup_try_again
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/** The search field over the settings cards, or over what matches it; it scrolls with them unless the window is low. */
@Composable
internal fun SettingsPage(
    state: AppState,
    query: String,
    onQueryChange: (String) -> Unit,
    results: @Composable () -> Unit,
    cards: List<DashboardCard>,
) {
    var focused by remember { mutableStateOf(false) }
    val compact = searchPageCompacts(focused)
    val above = currentWindowSizeInfo().compactHeight
    val searching = query.isNotBlank()
    val scroll = LocalRouteScrollState.current ?: rememberScrollState()
    val widthClass = currentWindowSizeInfo().widthClass
    val slot =
        remember(widthClass, scroll) {
            SearchFieldSlot(scroll, { scroll.animateScrollTo(0) }) { width ->
                val columns = dashboardColumnCount(widthClass, width - TandemSpacing.screen * 2, TandemSpacing.large)
                dashboardPadding(width, TandemSpacing.screen, columns)
            }
        }
    slot.top = { slot.roomTop?.let { (it - scroll.value).roundToInt() } }
    // Placed as well as positioned: the field needs its place in the frame that first shows the page.
    val place = { room: LayoutCoordinates -> slot.roomTop = room.positionInRoot().y - slot.pageTop + scroll.value }
    val room = Modifier.onPlaced(place).onGloballyPositioned(place)
    val shown =
        listOfNotNull(
            DashboardCard("settings-storage-error", fullWidth = true) { SettingsStorageError(state) }.takeUnless { compact },
            DashboardCard("settings-search", fullWidth = true) { SearchFieldRoom(slot, room) }.takeUnless { above },
            DashboardCard("settings-search-results", fullWidth = true) { results() }.takeIf { searching },
        ) + if (searching) emptyList() else cards
    SearchPage(compact, { focused = it }, { SettingsSearchField(query, onQueryChange) }, scrollingSlot = slot, query = query) {
        CompositionLocalProvider(LocalRouteScrollState provides scroll) {
            PageGrid(shown, horizontalPadding = if (above) 0.dp else TandemSpacing.screen)
        }
    }
}

@Composable
private fun SettingsStorageError(state: AppState) {
    AnimatedReveal(visible = state.settingsStorageError != null) {
        Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
            InlineMessage(state.settingsStorageError.orEmpty(), InlineMessageKind.ERROR)
            TandemActionButton(
                stringResource(Res.string.setup_try_again),
                TandemActionButtonTone.NEUTRAL,
                Modifier.fillMaxWidth(),
            ) { state.settingsStorageRetry += 1 }
        }
    }
}
