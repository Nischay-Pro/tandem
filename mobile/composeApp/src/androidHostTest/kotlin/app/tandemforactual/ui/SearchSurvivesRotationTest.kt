package app.tandemforactual.ui

import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.design.templates.LocalSearchPageHost
import app.tandemforactual.ui.design.templates.SearchPageHost
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.LocalKeyboardInsetOverride
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.settings.SettingsScreen
import app.tandemforactual.ui.feature.transactions.SelectorScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private val PAYEES = (1..40).map { SelectorItem("Household account $it", "Household account $it") }

/** Turning the phone leaves a page's search as it was: focus, text, cursor, list position and a closed keyboard. */
@OptIn(ExperimentalComposeUiApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w924dp-h924dp")
class SearchSurvivesRotationTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private var landscape by mutableStateOf(false)
    private var keyboard by mutableStateOf(false)
    private var view: View? = null
    private var focus: FocusManager? = null

    private val field get() = composeTestRule.onNode(hasSetTextAction())

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            view = LocalView.current
            focus = LocalFocusManager.current
            val density = LocalDensity.current.density
            val width = if (landscape) 924 else 411
            val height = if (landscape) 411 else 924
            val inset = if (landscape) 271 else 320
            val info =
                object : WindowInfo {
                    override val isWindowFocused = true
                    override val containerSize = IntSize((width * density).toInt(), (height * density).toInt())
                }
            val hidesHeader = remember { mutableStateOf(false) }
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(
                    LocalWindowInfo provides info,
                    LocalSearchPageHost provides SearchPageHost(hidesHeader) {},
                    LocalKeyboardInsetOverride provides if (keyboard) (inset * density).toInt() else 0,
                ) {
                    Box(Modifier.requiredSize(width.dp, (height - if (keyboard) inset else 0).dp)) { content() }
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun payeePage() =
        show {
            SelectorScreen(PAYEES, selected = "", searchLabel = "Search payees", searchPlaceholder = "Find a payee", onSelect = {})
        }

    private fun settings() {
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        val session = databases.track(TandemMobileSession(TandemApiClient(), databases.open(), { 0L }))
        val state = AppState().apply { selectedBudgetId = "budget" }
        show { SettingsScreen(state, navigation, session) }
    }

    private fun turn() {
        composeTestRule.runOnIdle { landscape = !landscape }
        composeTestRule.waitForIdle()
    }

    private fun cursor() = field.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]

    private fun typeAndTurnTwice(fromLandscape: Boolean) {
        landscape = fromLandscape
        field.performClick()
        composeTestRule.runOnIdle { keyboard = true }
        field.performTextInput("Corner")
        field.performTextInputSelection(TextRange(3))

        repeat(2) {
            turn()
            field.assertIsFocused().assertTextContains("Corner")
            assertEquals(TextRange(3), cursor())
        }
        field.performTextInput("X")
        field.assertTextContains("CorXner")
    }

    @Test
    fun payeeSearchKeepsItsFocusAndCursorFromPortrait() {
        payeePage()
        typeAndTurnTwice(fromLandscape = false)
    }

    @Test
    fun payeeSearchKeepsItsFocusAndCursorFromLandscape() {
        landscape = true
        payeePage()
        typeAndTurnTwice(fromLandscape = true)
    }

    @Test
    fun settingsSearchKeepsItsFocusAndCursorFromPortrait() {
        settings()
        typeAndTurnTwice(fromLandscape = false)
    }

    @Test
    fun settingsSearchKeepsItsFocusAndCursorFromLandscape() {
        landscape = true
        settings()
        typeAndTurnTwice(fromLandscape = true)
    }

    @Test
    fun aScrolledPayeeListStaysWhereItWas() {
        payeePage()
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(20)
        composeTestRule.waitForIdle()

        repeat(2) {
            turn()
            composeTestRule.onNodeWithText("Household account 21").assertIsDisplayed()
        }
    }

    /** Turns from a low window to a tall one with [typed] matching more than a screen of results. */
    private fun theFieldShowsAfterTurningTall(typed: String) {
        field.performClick()
        composeTestRule.runOnIdle { keyboard = true }
        field.performTextInput(typed)
        composeTestRule.waitForIdle()

        composeTestRule.runOnIdle { keyboard = false }
        turn()
        field.assertIsDisplayed()

        turn()
        turn()
        field.assertIsDisplayed()
    }

    @Test
    fun aLongPayeeSearchShowsItsFieldAfterTurning() {
        landscape = true
        payeePage()

        theFieldShowsAfterTurningTall("Household")
    }

    @Test
    fun aLongSettingsSearchShowsItsFieldAfterTurning() {
        landscape = true
        settings()

        theFieldShowsAfterTurningTall("e")
    }

    @Test
    fun aPayeeListAtItsStartShowsItsFieldAfterTurningWithoutFocus() {
        landscape = true
        payeePage()
        composeTestRule.runOnIdle { checkNotNull(focus).clearFocus() }
        composeTestRule.waitForIdle()

        turn()

        field.assertIsDisplayed()
    }

    /** Focus stays, and nothing asks for the keyboard again. */
    private fun turnWithTheKeyboardClosed() {
        val keyboardService = RuntimeEnvironment.getApplication().getSystemService(InputMethodManager::class.java)
        field.performClick()
        composeTestRule.waitForIdle()
        assertTrue(shadowOf(keyboardService).isSoftInputVisible)
        composeTestRule.runOnIdle { keyboardService.hideSoftInputFromWindow(checkNotNull(view).windowToken, 0) }

        repeat(2) {
            turn()
            field.assertIsFocused()
            assertFalse(shadowOf(keyboardService).isSoftInputVisible)
        }
    }

    @Test
    fun aClosedPayeeKeyboardStaysClosed() {
        payeePage()
        turnWithTheKeyboardClosed()
    }

    @Test
    fun aClosedSettingsKeyboardStaysClosed() {
        settings()
        turnWithTheKeyboardClosed()
    }
}
