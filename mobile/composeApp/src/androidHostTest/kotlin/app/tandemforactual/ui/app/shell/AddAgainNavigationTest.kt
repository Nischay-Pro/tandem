package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.restoreTransactionDetailUnderForm
import app.tandemforactual.ui.core.state.restoreTransactionFormBaseline
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AddAgainNavigationTest {
    private fun shown() =
        AppState().apply {
            selectedBudgetId = "budget"
            selectedTransactionRecordId = "groceries-run"
            selectedTransactionIsLive = true
            selectedTransactionAmountMinor = -1_239L
            selectedTransactionAccountId = "cash"
            selectedTransactionAccountName = "Cash wallet"
            selectedTransactionPayeeId = "corner"
            selectedTransactionPayeeName = "Corner Market"
            selectedTransactionDate = "2026-12-20"
            transactionPayee = "Corner Market"
            transactionDate = "2026-12-20"
        }

    private fun shell(vararg routes: AppRoute) =
        AppShellState(
            mutableStateListOf(*routes.mapIndexed { index, route -> AppRouteEntry(route, index + 1L) }.toTypedArray()),
            mutableStateOf(routes.size + 1L),
            mutableStateOf(""),
            mutableStateOf(false),
        )

    @Test
    fun closingANewTransactionOpenedOverDetailsReturnsToThoseDetails() {
        val state = shown()
        val shell = shell(AppRoute.ACTIVITY, AppRoute.TRANSACTION_DETAIL)
        val navigator = ShellNavigator(shell, state, CoroutineScope(Dispatchers.Unconfined), reduceMotion = true)

        navigator.newTransaction("cash")
        assertEquals("groceries-run", state.selectedTransactionRecordId)
        assertEquals("", state.transactionPayee)
        assertEquals(1, shell.transactionSheetPopCount)

        navigator.handleBack()
        assertTrue(shell.transactionSheetClosing)
        assertEquals("Corner Market", state.transactionPayee)
        assertEquals("2026-12-20", state.transactionDate)
        assertEquals(state.formatAmount(1_239), state.transactionAmount)
        shell.finishTransactionSheetClose()
        assertEquals(listOf(AppRoute.ACTIVITY, AppRoute.TRANSACTION_DETAIL), shell.backStack.map { it.route })
    }

    @Test
    fun discardingAnAddAgainPutsTheShownTransactionBack() {
        val state = shown()
        val navigator =
            ShellNavigator(shell(AppRoute.ACTIVITY, AppRoute.TRANSACTION_DETAIL), state, CoroutineScope(Dispatchers.Unconfined), true)
        navigator.newTransaction("cash")
        state.transactionPayee = "Corner Market"
        state.transactionAmount = state.formatAmount(1_239)

        restoreTransactionFormBaseline(state, AppRoute.NEW_TRANSACTION)
        restoreTransactionDetailUnderForm(state)
        assertEquals("Corner Market", state.transactionPayee)
        assertEquals("cash", state.newTransactionAccountId)
        assertEquals("2026-12-20", state.transactionDate)
    }

    @Test
    fun aNewTransactionFromAListStillStartsWithNothingSelected() {
        val state = shown()
        val shell = shell(AppRoute.ACTIVITY)
        ShellNavigator(shell, state, CoroutineScope(Dispatchers.Unconfined), reduceMotion = true).newTransaction(null)
        assertEquals("", state.selectedTransactionRecordId)
        assertEquals(false, state.selectedTransactionIsLive)

        restoreTransactionDetailUnderForm(state)
        assertEquals("", state.transactionPayee)
        assertEquals(listOf(AppRoute.ACTIVITY, AppRoute.NEW_TRANSACTION), shell.backStack.map { it.route })
    }
}
