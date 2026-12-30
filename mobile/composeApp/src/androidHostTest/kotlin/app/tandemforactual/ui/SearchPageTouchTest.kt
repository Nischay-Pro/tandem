@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.design.templates.LocalSearchPageHost
import app.tandemforactual.ui.design.templates.SearchPageHost
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.settings.SettingsScreen
import app.tandemforactual.ui.feature.transactions.SelectorScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What a phone leaves a landscape page's list pane, next to its detail pane. */
private const val LIST_PANE = 420
private const val STATUS_BAR = 24
private const val KEYBOARD = 271
private const val KEYBOARD_TOP = 411 - KEYBOARD

private val PAYEES = (1..40).map { SelectorItem("Household account $it", "Household account $it") }

/** A page's search field as a finger and a two-pane window meet it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SearchPageTouchTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private var view: View? = null

    private val field get() = composeTestRule.onNode(hasSetTextAction())

    private fun show(
        pane: Modifier = Modifier.fillMaxSize(),
        content: @Composable () -> Unit,
    ) {
        composeTestRule.setContent {
            view = LocalView.current
            val hidesHeader = remember { mutableStateOf(false) }
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalSearchPageHost provides SearchPageHost(hidesHeader) {}) {
                    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                        Box(pane) { content() }
                    }
                }
            }
        }
    }

    private fun settings(pane: Modifier = Modifier.fillMaxSize()) {
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        val session = databases.track(TandemMobileSession(TandemApiClient(), databases.open(), { 0L }))
        val state = AppState().apply { selectedBudgetId = "budget" }
        show(pane) { SettingsScreen(state, navigation, session) }
    }

    private fun payees() =
        show {
            SelectorScreen(PAYEES, selected = "", searchLabel = "Search payees", searchPlaceholder = "Find a payee", onSelect = {})
        }

    private fun dragUpFromTheField(below: String) {
        composeTestRule.waitForIdle()
        val row = composeTestRule.onNode(hasText(below) and hasClickAction())
        val before = row.getUnclippedBoundsInRoot().top

        field.performTouchInput { swipe(center, center - Offset(0f, 200.dp.toPx()), durationMillis = 400) }
        composeTestRule.waitForIdle()

        val after = row.getUnclippedBoundsInRoot().top
        assertTrue(after < before - 100.dp, "the page went from $before to $after")
    }

    @Test
    @Config(qualifiers = "w400dp-h900dp")
    fun aDragFromTheSettingsSearchScrollsThePage() {
        settings()

        dragUpFromTheField("Appearance")
    }

    @Test
    @Config(qualifiers = "w400dp-h900dp")
    fun aDragFromThePayeeSearchScrollsTheList() {
        payees()

        dragUpFromTheField("Household account 12")
    }

    @Test
    @Config(qualifiers = "w400dp-h900dp")
    fun theSettingsSearchIsThereFromTheFirstFrame() {
        composeTestRule.mainClock.autoAdvance = false

        settings()

        field.assertIsDisplayed()
    }

    private fun dragThePageUp() {
        composeTestRule.onRoot().performTouchInput { swipeUp(startY = bottom * 0.8f, endY = bottom * 0.2f) }
        composeTestRule.waitForIdle()
    }

    private fun typeScrollAwayAndTypeOn(
        first: String,
        more: String,
    ) {
        field.performClick()
        field.performTextInput(first)
        composeTestRule.waitForIdle()
        dragThePageUp()
        field.assertIsNotDisplayed()

        field.performTextInput(more)
        composeTestRule.waitForIdle()

        field.assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w400dp-h500dp")
    fun typingBringsTheScrolledAwaySettingsSearchBack() {
        settings()

        typeScrollAwayAndTypeOn("e", " ")
    }

    @Test
    @Config(qualifiers = "w400dp-h500dp")
    fun typingBringsTheScrolledAwayPayeeSearchBack() {
        payees()

        typeScrollAwayAndTypeOn("Household", " account")
    }

    private fun scrollingAloneLeavesThePageThere(
        typed: String,
        row: String,
    ) {
        field.performClick()
        field.performTextInput(typed)
        composeTestRule.waitForIdle()
        dragThePageUp()
        val node = composeTestRule.onAllNodes(hasText(row, substring = true) and hasClickAction())[0]
        val left = node.getUnclippedBoundsInRoot().top

        composeTestRule.mainClock.advanceTimeBy(2_000)
        composeTestRule.waitForIdle()

        field.assertIsNotDisplayed()
        assertEquals(left, node.getUnclippedBoundsInRoot().top)
    }

    @Test
    @Config(qualifiers = "w400dp-h500dp")
    fun aScrolledSettingsSearchStaysWhereItWasPut() {
        settings()

        scrollingAloneLeavesThePageThere("e", "Appearance")
    }

    @Test
    @Config(qualifiers = "w400dp-h500dp")
    fun aScrolledPayeeSearchStaysWhereItWasPut() {
        payees()

        scrollingAloneLeavesThePageThere("Household", "Household account")
    }

    private fun showKeyboard() {
        composeTestRule.runOnUiThread {
            val insets =
                WindowInsetsCompat
                    .Builder()
                    .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, STATUS_BAR, 0, 0))
                    .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, KEYBOARD))
                    .setVisible(WindowInsetsCompat.Type.ime(), true)
                    .build()
            ViewCompat.dispatchApplyWindowInsets(checkNotNull(view).rootView, insets)
        }
        composeTestRule.waitForIdle()
    }

    private fun firstSettingsResultIsWhole(scale: Float) {
        RuntimeEnvironment.setFontScale(scale)
        settings(Modifier.width(LIST_PANE.dp).fillMaxHeight())
        field.performClick()
        showKeyboard()
        field.assertIsFocused().performTextInput("budget")
        composeTestRule.waitForIdle()

        val result = composeTestRule.onAllNodes(hasText("Budget preferences") and hasClickAction())[0]
        val whole = result.getUnclippedBoundsInRoot()
        val seen = result.getBoundsInRoot()
        val typed = field.getUnclippedBoundsInRoot()
        val place = "field ${typed.top}..${typed.bottom}, result ${whole.top}..${whole.bottom}, seen ${seen.top}..${seen.bottom}"
        assertTrue(whole.top >= typed.bottom && whole.bottom <= KEYBOARD_TOP.dp, "not above the keyboard: $place")
        assertTrue(seen.bottom - seen.top >= whole.bottom - whole.top, "cut off: $place")
    }

    @Test
    @Config(qualifiers = "w924dp-h411dp-land")
    fun theFirstSettingsResultIsWholeBesideTheDetailPane() = firstSettingsResultIsWhole(1f)

    @Test
    @Config(qualifiers = "w924dp-h411dp-land")
    fun theFirstSettingsResultIsWholeBesideTheDetailPaneAtLargeText() = firstSettingsResultIsWhole(1.3f)
}
