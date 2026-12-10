package app.tandemforactual.ui.app.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TransactionSheetPagesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val home = AppRouteEntry(AppRoute.HOME, 1)
    private val form = AppRouteEntry(AppRoute.NEW_TRANSACTION, 2)
    private val payees = AppRouteEntry(AppRoute.CHOOSE_PAYEE, 3)
    private val previews = mutableListOf<AppRouteEntry>()

    private fun show(
        reduceMotion: Boolean,
        vararg entries: AppRouteEntry,
    ): AppShellState {
        val shell = AppShellState(mutableStateListOf(*entries), mutableStateOf(10L), mutableStateOf(""), mutableStateOf(false))
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = reduceMotion) {
                Box(Modifier.fillMaxSize()) {
                    TransactionSheetPages(shell, shell.backStack.last(), reduceMotion, InterfaceMode.MINIMAL) { entry, modifier, current ->
                        if (!current) previews += entry
                        Box(modifier) { BasicText(entry.route.name) }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.autoAdvance = false
        return shell
    }

    private fun shown(entry: AppRouteEntry) = composeTestRule.onNodeWithText(entry.route.name)

    private fun midTransition() = composeTestRule.mainClock.advanceTimeBy(TandemMotion.ROUTE_MILLIS / 2L)

    private fun afterTransition() = composeTestRule.mainClock.advanceTimeBy(TandemMotion.ROUTE_MILLIS * 2L)

    private fun fewFrames() = composeTestRule.mainClock.advanceTimeBy(64L)

    private fun change(block: () -> Unit) =
        composeTestRule.runOnUiThread {
            block()
            Snapshot.sendApplyNotifications()
        }

    @Test
    fun pushingAPageSlidesItOverTheEditor() {
        val shell = show(false, home, form)

        change {
            shell.routeTransitionDirection = 1f
            shell.backStack.add(payees)
        }
        midTransition()

        shown(form).assertExists()
        shown(payees).assertExists()
        afterTransition()
        shown(form).assertDoesNotExist()
    }

    @Test
    fun poppingAPageSlidesItAway() {
        val shell = show(false, home, form, payees)

        change {
            shell.routeTransitionDirection = -1f
            shell.backStack.removeAt(shell.backStack.lastIndex)
        }
        midTransition()

        shown(form).assertExists()
        shown(payees).assertExists()
        afterTransition()
        shown(payees).assertDoesNotExist()
    }

    @Test
    fun closingTheSheetSwapsPagesAtOnce() {
        val closing = show(false, home, form, payees)

        change {
            closing.transactionSheetClosing = true
            closing.routeTransitionDirection = -1f
            closing.backStack.removeAt(closing.backStack.lastIndex)
        }
        fewFrames()

        shown(payees).assertDoesNotExist()
        shown(form).assertExists()
    }

    @Test
    fun reducedMotionSwapsPagesAtOnce() {
        val shell = show(true, home, form)

        change {
            shell.routeTransitionDirection = 1f
            shell.backStack.add(payees)
        }
        fewFrames()

        shown(form).assertDoesNotExist()
        shown(payees).assertExists()
    }

    @Test
    fun aBackGestureDragsThePageOffTheOneUnderIt() {
        val shell = show(false, home, form, payees)

        change {
            shell.backGestureOutgoingEntry = payees
            shell.backPreviewRoute = form
            shell.backGestureDirection = 1f
            shell.backGestureProgress = 0.5f
        }
        fewFrames()

        assertTrue(form in previews)
        assertTrue(shown(payees).getBoundsInRoot().left > 0.dp)
    }

    @Test
    fun aBackGestureOnTheEditorLeavesItForTheSheetToClose() {
        val shell = show(false, home, form)

        change {
            shell.backGestureOutgoingEntry = form
            shell.backPreviewRoute = home
            shell.backGestureDirection = 1f
            shell.backGestureProgress = 0.5f
        }
        fewFrames()

        assertTrue(previews.isEmpty())
        assertEquals(0.dp, shown(form).getBoundsInRoot().left)
    }
}
