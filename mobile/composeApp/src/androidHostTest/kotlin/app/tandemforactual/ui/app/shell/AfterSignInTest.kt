package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

class AfterSignInTest {
    private val state =
        AppState().apply {
            selectedBudgetId = "open"
            hasCompletedSyncOnboarding = true
        }

    private fun routesAfterSignIn(
        vararg routes: AppRoute,
        budgets: Set<String> = setOf("open"),
        added: Boolean = false,
    ): List<AppRoute> {
        val shell =
            AppShellState(
                mutableStateListOf(*routes.mapIndexed { index, route -> AppRouteEntry(route, index.toLong()) }.toTypedArray()),
                mutableStateOf(routes.size.toLong()),
                mutableStateOf(""),
                mutableStateOf(false),
            )
        val navigator = ShellNavigator(shell, state, CoroutineScope(Dispatchers.Unconfined), reduceMotion = true)
        finishSignIn(state, latestNavigation { navigator.appNavigation { it in budgets } }, added)
        return shell.backStack.map { it.route }
    }

    @Test
    fun signingInAgainReturnsToThePageItWasOpenedFrom() {
        assertEquals(
            listOf(AppRoute.HOME, AppRoute.SYNC_CENTER),
            routesAfterSignIn(AppRoute.HOME, AppRoute.SYNC_CENTER, AppRoute.SIGN_IN),
        )
        assertEquals(
            listOf(AppRoute.HOME, AppRoute.BUDGET),
            routesAfterSignIn(AppRoute.HOME, AppRoute.BUDGET, AppRoute.SIGN_IN, AppRoute.SERVER_ADDRESS, AppRoute.SIGN_IN),
        )
    }

    @Test
    fun aBudgetThatCannotOpenAnyMoreGoesOnToChooseOne() {
        val chooser = listOf(AppRoute.BUDGET_CHOOSER)
        assertEquals(chooser, routesAfterSignIn(AppRoute.HOME, AppRoute.SYNC_CENTER, AppRoute.SIGN_IN, budgets = setOf("other")))
        assertEquals(chooser, routesAfterSignIn(AppRoute.WELCOME, AppRoute.SERVER_ADDRESS, AppRoute.SIGN_IN))
        state.hasCompletedSyncOnboarding = false
        assertEquals(chooser, routesAfterSignIn(AppRoute.HOME, AppRoute.SIGN_IN))
    }

    @Test
    fun addingAServerStillGoesBackToSwitchBudget() {
        assertEquals(
            listOf(AppRoute.HOME, AppRoute.SWITCH_BUDGET),
            routesAfterSignIn(AppRoute.HOME, AppRoute.SWITCH_BUDGET, AppRoute.SERVER_ADDRESS, AppRoute.SIGN_IN, added = true),
        )
    }
}
