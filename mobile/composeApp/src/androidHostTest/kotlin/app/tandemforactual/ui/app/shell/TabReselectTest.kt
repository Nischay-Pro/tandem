package app.tandemforactual.ui.app.shell

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TabReselectAction
import app.tandemforactual.ui.core.state.tabReselectAction
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TabReselectTest {
    @Test
    fun tappingTheOpenTabGoesToTheTopFirstThenToItsSearch() {
        assertEquals(TabReselectAction.SCROLL_TO_TOP, tabReselectAction(AppRoute.ACTIVITY, atTop = false))
        assertEquals(TabReselectAction.SCROLL_TO_TOP, tabReselectAction(AppRoute.HOME, atTop = false))
        assertEquals(TabReselectAction.OPEN_ACTIVITY_SEARCH, tabReselectAction(AppRoute.ACTIVITY, atTop = true))
        assertEquals(TabReselectAction.SHOW_ACCOUNT_SEARCH, tabReselectAction(AppRoute.ACCOUNTS, atTop = true))
        assertEquals(TabReselectAction.NONE, tabReselectAction(AppRoute.BUDGET, atTop = true))
    }

    @Test
    fun reselectingAccountsScrollsUpThenOpensTheAccountSearchWithoutLeavingTheTab() =
        runBlocking(Dispatchers.Unconfined) {
            val state = AppState()
            val shell =
                AppShellState(
                    mutableStateListOf(AppRouteEntry(AppRoute.HOME, 1), AppRouteEntry(AppRoute.ACCOUNTS, 2)),
                    mutableStateOf(3L),
                    mutableStateOf(""),
                    mutableStateOf(false),
                )
            val scroll = ScrollState(240)
            shell.routeScrollStates["tab-ACCOUNTS"] = scroll
            val navigator = ShellNavigator(shell, state, this, reduceMotion = true)

            navigator.selectTab(AppRoute.ACCOUNTS)

            assertEquals(0, scroll.value)
            assertFalse(state.accountsSearchExpanded)

            navigator.selectTab(AppRoute.ACCOUNTS)

            assertTrue(state.accountsSearchExpanded)
            assertEquals(listOf(AppRoute.HOME, AppRoute.ACCOUNTS), shell.backStack.map { it.route })
        }
}
