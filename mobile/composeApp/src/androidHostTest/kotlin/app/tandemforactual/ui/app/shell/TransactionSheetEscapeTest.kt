package app.tandemforactual.ui.app.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class TransactionSheetEscapeTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun showSheet(vararg routes: AppRoute): AppShellState {
        val shell =
            AppShellState(
                mutableStateListOf(*routes.mapIndexed { index, route -> AppRouteEntry(route, index + 1L) }.toTypedArray()),
                mutableStateOf(10L),
                mutableStateOf(""),
                mutableStateOf(false),
            )
        val navigator = ShellNavigator(shell, AppState(), CoroutineScope(Dispatchers.Unconfined), reduceMotion = true)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TandemTaskSheet(
                    visible = !shell.transactionSheetClosing,
                    onDismissRequest = navigator::handleCurrentRouteBack,
                    onDismissed = {},
                    fullScreen = true,
                    inWindow = true,
                ) {
                    TransactionSheetPages(shell, shell.backStack.last(), true, InterfaceMode.MINIMAL) { entry, modifier, _ ->
                        Box(modifier) { BasicText(entry.route.name) }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        return shell
    }

    @Test
    fun escapeOnAPickerOverTheFormClosesOnlyThePicker() {
        val shell = showSheet(AppRoute.HOME, AppRoute.NEW_TRANSACTION, AppRoute.CHOOSE_CATEGORY)

        composeTestRule.onRoot().performKeyInput { pressKey(Key.Escape) }
        composeTestRule.waitForIdle()

        assertEquals(listOf(AppRoute.HOME, AppRoute.NEW_TRANSACTION), shell.backStack.map { it.route })
        assertFalse(shell.transactionSheetClosing)
        composeTestRule.onNodeWithText(AppRoute.NEW_TRANSACTION.name).assertExists()

        composeTestRule.onRoot().performKeyInput { pressKey(Key.Escape) }
        composeTestRule.waitForIdle()

        assertTrue(shell.transactionSheetClosing || shell.showDiscardTransactionDialog)
    }

    @Test
    fun backOnARootTabStaysWhereItIs() {
        val shell = showSheet(AppRoute.HOME)
        val navigator = ShellNavigator(shell, AppState(), CoroutineScope(Dispatchers.Unconfined), reduceMotion = true)

        navigator.handleBack()

        assertEquals(listOf(AppRoute.HOME), shell.backStack.map { it.route })
        assertFalse(shell.transactionSheetClosing)
    }
}
