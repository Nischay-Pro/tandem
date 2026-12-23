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
        val setup = AppState()
        val signedUp = AppState().apply { selectedBudgetId = "budget-1" }.also { it.hasCompletedSyncOnboarding = true }
        assertTrue(backStaysInApp(entries(AppRoute.BUDGET_CHOOSER), transactionSheetActive = false, setup))
        assertTrue(backStaysInApp(entries(AppRoute.SIGN_IN, AppRoute.BUDGET_CHOOSER), transactionSheetActive = false, setup))
        assertTrue(backStaysInApp(entries(AppRoute.SIGN_IN), transactionSheetActive = false, setup))
        assertFalse(backStaysInApp(entries(AppRoute.SIGN_IN), transactionSheetActive = false, signedUp))
        assertFalse(backStaysInApp(entries(AppRoute.HOME), transactionSheetActive = false, setup))
        assertFalse(backStaysInApp(entries(AppRoute.BUDGET_CHOOSER), transactionSheetActive = true, setup))
        assertFalse(backStaysInApp(emptyList(), transactionSheetActive = false, setup))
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
    fun backFromTheOnlySignInPageOfASetupGoesToTheServerAddress() {
        val shell = shellAt(AppRoute.SIGN_IN)
        val navigator = ShellNavigator(shell, AppState(), CoroutineScope(Dispatchers.Unconfined), reduceMotion = true)

        navigator.handleCurrentRouteBack()

        assertEquals(listOf(AppRoute.SERVER_ADDRESS), shell.backStack.map { it.route })
    }

    @Test
    fun backFromTheOnlyFirstSyncPageOfAnOwnBudgetLeavesSetupAndAsksNoMore() {
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        val shell = shellAt(AppRoute.FIRST_SYNC)
        val navigator = ShellNavigator(shell, state, CoroutineScope(Dispatchers.Unconfined), reduceMotion = true)

        assertTrue(backStaysInApp(shell.backStack, transactionSheetActive = false, state))
        navigator.handleCurrentRouteBack()

        assertEquals(listOf(AppRoute.HOME), shell.backStack.map { it.route })
        assertTrue(state.connectionsAsked)
    }

    @Test
    fun backFromTheOnlySignInPageOfAnExistingBudgetDoesNothing() {
        val state = AppState().apply { selectedBudgetId = "budget-1" }.also { it.hasCompletedSyncOnboarding = true }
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
