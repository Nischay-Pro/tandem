package app.tandemforactual.ui.feature.transactions

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.app.routes.CategoryPickerModel
import app.tandemforactual.ui.core.AMOUNT_KEYPAD_TAG
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LocalRouteScrollState
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.design.sheets.FormShortcutHost
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.transactions.components.NewTransactionForm
import app.tandemforactual.ui.feature.transactions.components.TransactionFormPickerState
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class TransactionFormKeyboardTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var escapes = 0

    private fun splitState() =
        AppState().apply {
            newTransactionAccountId = "checking"
            transactionAccount = "Checking"
            transactionAmount = "50.00"
            transactionSplit =
                TransactionSplitDraft(listOf(SplitLine(1, "30.00", "food", "Food"), SplitLine(2, "", "home", "Home")))
        }

    private fun showForm(state: AppState) {
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalRouteScrollState provides ScrollState(0)) {
                    FormShortcutHost(onEscape = { escapes++ }) {
                        NewTransactionForm(
                            state,
                            navigation,
                            TandemMobileSession(TandemApiClient(), null, { 0L }),
                            emptyList(),
                            TransactionFormPickerState(),
                            receiptCategories = { CategoryPickerModel(emptyList(), emptyList(), emptyList(), emptyList()) },
                            onCreateTransaction = { _, _ -> },
                        )
                    }
                }
            }
        }
    }

    private fun openHomePart() {
        composeTestRule
            .onNode(hasContentDescription("Amount for Home", substring = true) and hasClickAction())
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun aPartsKeypadOpensBesideTheFormInALandscapeWindow() {
        showForm(splitState())

        openHomePart()

        val keypad = composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).assertIsDisplayed().getBoundsInRoot()
        val cancel = composeTestRule.onNodeWithText("Cancel").assertIsDisplayed().getBoundsInRoot()
        assertTrue(
            cancel.top >= keypad.bottom - 1.dp && cancel.left >= keypad.left - 1.dp,
            "the buttons $cancel are not under the keypad $keypad",
        )
        val left = composeTestRule.onNodeWithText("Left to split").getBoundsInRoot()
        assertTrue(left.right <= keypad.left, "the totals $left sit under the keypad $keypad")
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun escapeClosesAPartsKeypadBeforeTheForm() {
        showForm(splitState())
        openHomePart()

        composeTestRule.onRoot().performKeyInput { pressKey(Key.Escape) }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).assertDoesNotExist()
        assertEquals(0, escapes)
        composeTestRule.onRoot().performKeyInput { pressKey(Key.Escape) }
        assertEquals(1, escapes)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun theClickAwayAreaOfTheFormTakesNoFocus() {
        showForm(splitState())
        val clickAway =
            SemanticsMatcher("the page's click-away area") {
                it.config.getOrNull(SemanticsProperties.Focused) != null &&
                    it.config.getOrNull(SemanticsProperties.Role) == null &&
                    it.config.getOrNull(SemanticsActions.OnClick) != null &&
                    it.size.height > CLICK_AWAY_MIN_HEIGHT
            }
        val areas = composeTestRule.onAllNodes(clickAway)
        val count = areas.fetchSemanticsNodes().size
        assertTrue(count > 0, "the click-away area is missing")

        repeat(count) { areas[it].performSemanticsAction(SemanticsActions.RequestFocus) }
        composeTestRule.waitForIdle()

        val focused = composeTestRule.onAllNodes(clickAway and SemanticsMatcher.expectValue(SemanticsProperties.Focused, true))
        assertTrue(focused.fetchSemanticsNodes().isEmpty(), "the click-away area took focus without showing it")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun escapeHidesTheAmountKeypadOnceAnAmountIsTypedThenClosesTheForm() {
        showForm(splitState())
        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).assertIsDisplayed()

        composeTestRule.onRoot().performKeyInput { pressKey(Key.Escape) }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).assertDoesNotExist()
        assertEquals(0, escapes)
        composeTestRule.onRoot().performKeyInput { pressKey(Key.Escape) }
        assertEquals(1, escapes)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun escapeClosesAnEmptyFormAtOnceEvenWithItsKeypadOpen() {
        showForm(AppState())
        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).assertIsDisplayed()

        composeTestRule.onRoot().performKeyInput { pressKey(Key.Escape) }

        assertEquals(1, escapes)
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun escapeClosesAPartsKeypadWhenFocusIsOnAnotherControl() {
        showForm(splitState())
        openHomePart()
        composeTestRule.onNodeWithText("Cancel").performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.waitForIdle()

        composeTestRule.onRoot().performKeyInput { pressKey(Key.Escape) }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).assertDoesNotExist()
        assertEquals(0, escapes)
    }

    private companion object {
        const val CLICK_AWAY_MIN_HEIGHT = 300
    }
}
