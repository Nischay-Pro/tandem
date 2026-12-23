package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppState
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BudgetChooserBackTest {
    private fun entries(vararg routes: AppRoute) = routes.mapIndexed { index, route -> AppRouteEntry(route, index + 1L) }

    private fun shellAt(vararg routes: AppRoute) =
        AppShellState(mutableStateListOf(*entries(*routes).toTypedArray()), mutableStateOf(9L), mutableStateOf(""), mutableStateOf(false))

    @Test
    fun backStaysInTheAppFromTheBudgetListInSetupAndFromAnyPageWithOneBefore() {
        assertTrue(backStaysInApp(entries(AppRoute.BUDGET_CHOOSER), transactionSheetActive = false))
        assertTrue(backStaysInApp(entries(AppRoute.SIGN_IN, AppRoute.BUDGET_CHOOSER), transactionSheetActive = false))
        assertFalse(backStaysInApp(entries(AppRoute.SIGN_IN), transactionSheetActive = false))
        assertFalse(backStaysInApp(entries(AppRoute.HOME), transactionSheetActive = false))
        assertFalse(backStaysInApp(entries(AppRoute.BUDGET_CHOOSER), transactionSheetActive = true))
        assertFalse(backStaysInApp(emptyList(), transactionSheetActive = false))
    }

    @Test
    fun backFromTheOnlyBudgetListGoesToSignInLikeTheArrowAndKeepsTheSession() {
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        val shell = shellAt(AppRoute.BUDGET_CHOOSER)
        val navigator = ShellNavigator(shell, state, CoroutineScope(Dispatchers.Unconfined), reduceMotion = true)

        navigator.handleCurrentRouteBack()

        assertEquals(listOf(AppRoute.SIGN_IN), shell.backStack.map { it.route })
        assertEquals("budget-1", state.selectedBudgetId)
        assertEquals(0f, shell.backGestureProgress)
        assertFalse(shell.skipNextRouteTransition)
    }

    @Test
    fun aBackGestureCommittedOnTheOnlyBudgetListAlsoGoesToSignIn() {
        val state = AppState()
        val shell = shellAt(AppRoute.BUDGET_CHOOSER)
        val navigator = ShellNavigator(shell, state, CoroutineScope(Dispatchers.Unconfined), reduceMotion = true)

        navigator.updateBackGesture(1f, 1f)
        navigator.handleCurrentRouteBack()

        assertEquals(listOf(AppRoute.SIGN_IN), shell.backStack.map { it.route })
        assertFalse(shell.backGestureCommitPending)
        assertEquals(1f, shell.backGestureProgress)
        assertTrue(shell.skipNextRouteTransition)
    }

    @Test
    fun backFromAnotherOnlyPageDoesNothing() {
        val state = AppState()
        val shell = shellAt(AppRoute.SIGN_IN)
        val navigator = ShellNavigator(shell, state, CoroutineScope(Dispatchers.Unconfined), reduceMotion = true)

        navigator.handleCurrentRouteBack()

        assertEquals(listOf(AppRoute.SIGN_IN), shell.backStack.map { it.route })
    }

    @Test
    fun openingAnAddressOrSignInStepAlreadyBelowGoesBackToItInsteadOfStackingAnother() {
        val stack = entries(AppRoute.SERVER_ADDRESS, AppRoute.SIGN_IN)

        assertTrue(setupPageBelow(stack, AppRoute.SERVER_ADDRESS))
        assertFalse(setupPageBelow(stack, AppRoute.SIGN_IN))
        assertFalse(setupPageBelow(entries(AppRoute.SIGN_IN), AppRoute.SERVER_ADDRESS))
        assertFalse(setupPageBelow(entries(AppRoute.HOME, AppRoute.ACTIVITY, AppRoute.HOME), AppRoute.HOME))
    }
}
