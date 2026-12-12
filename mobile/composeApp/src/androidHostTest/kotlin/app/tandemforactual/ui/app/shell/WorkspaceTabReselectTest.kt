package app.tandemforactual.ui.app.shell

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppState
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WorkspaceTabReselectTest {
    private fun shellOn(vararg routes: AppRoute) =
        AppShellState(
            mutableStateListOf(*routes.mapIndexed { index, route -> AppRouteEntry(route, index + 1L) }.toTypedArray()),
            mutableStateOf(routes.size + 1L),
            mutableStateOf(""),
            mutableStateOf(false),
        )

    @Test
    fun tappingTheOpenTabInTheWorkspaceRailScrollsItToTheTop() {
        val shell = shellOn(AppRoute.HOME, AppRoute.BUDGET)
        val scroll = ScrollState(320)
        shell.routeScrollStates["tab-BUDGET"] = scroll
        val navigator = ShellNavigator(shell, AppState(), CoroutineScope(Dispatchers.Unconfined), reduceMotion = true)

        navigator.tapTabRoot(AppRoute.BUDGET)

        assertEquals(0, scroll.value)
        assertEquals(listOf(AppRoute.HOME, AppRoute.BUDGET), shell.backStack.map { it.route })
    }

    @Test
    fun tappingAnotherTabInTheWorkspaceRailOpensItAtItsRoot() {
        val shell = shellOn(AppRoute.HOME, AppRoute.BUDGET)
        val navigator = ShellNavigator(shell, AppState(), CoroutineScope(Dispatchers.Unconfined), reduceMotion = true)

        navigator.tapTabRoot(AppRoute.ACTIVITY)

        assertEquals(listOf(AppRoute.HOME, AppRoute.ACTIVITY), shell.backStack.map { it.route })
    }
}
