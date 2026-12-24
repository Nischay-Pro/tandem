@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.WithNumberKeypad
import app.tandemforactual.ui.core.AMOUNT_KEYPAD_TAG
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.transactions.components.TransactionSplitCard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val LOW_FIELD = "Low field"

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp")
class NumberFieldInViewTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent { TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = false) { content() } }
        composeTestRule.waitForIdle()
    }

    private fun openField(label: String) {
        val target = composeTestRule.onAllNodes(hasContentDescription(label, substring = true) and hasClickAction())[0]
        target.performScrollTo()
        composeTestRule.mainClock.autoAdvance = false
        target.performClick()
        repeat(120) { composeTestRule.mainClock.advanceTimeByFrame() }
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()
    }

    private fun assertOpensInView(label: String) {
        openField(label)
        val keypad = composeTestRule.onNode(hasTestTag(AMOUNT_KEYPAD_TAG)).getUnclippedBoundsInRoot()
        val field =
            composeTestRule
                .onAllNodes(
                    hasContentDescription(label, substring = true) and hasClickAction(),
                )[0]
                .getUnclippedBoundsInRoot()
        assertTrue(field.top >= 0.dp && field.bottom <= keypad.top, "the field $field is above the keypad $keypad")
    }

    @Composable
    private fun LowField() {
        var value by remember { mutableStateOf<String?>(null) }
        Spacer(Modifier.height(330.dp))
        FormNumberField("low", LOW_FIELD, wholeSpec(4), value, { value = it })
        Spacer(Modifier.height(600.dp))
    }

    @Test
    fun aFieldLowInASheetComesIntoViewWhileTheKeypadOpens() {
        show {
            ProvideNumberKeypad(null.numberSeparators()) {
                TandemTaskSheet(visible = true, onDismissRequest = {}, onDismissed = {}) {
                    SheetCard(header = { Text("Title") }, actions = { NumberKeypadSlot() }) { LowField() }
                }
            }
        }
        assertOpensInView(LOW_FIELD)
    }

    @Test
    fun aFieldLowOnAPageComesIntoViewWhileTheKeypadOpens() {
        show {
            NumberKeypadPage(null.numberSeparators()) {
                Column(Modifier.verticalScroll(rememberScrollState())) { LowField() }
            }
        }
        assertOpensInView(LOW_FIELD)
    }

    @Test
    fun aSplitPartLowInTheFormComesIntoViewWhileTheKeypadOpens() {
        showSplit()
        assertOpensInView("Amount for Part 4")
    }

    private fun showSplit(vararg amounts: String) {
        val state =
            AppState().apply {
                transactionSplit =
                    TransactionSplitDraft(
                        (1..6).map { SplitLine(it, amounts.getOrElse(it - 1) { "" }, "c$it", "Part $it") },
                    )
            }
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        show {
            WithNumberKeypad(
                state.budgetDisplaySettings,
            ) { TransactionSplitCard(state, navigation, totalMinor = 5_000, onDismissKeypad = {}) }
        }
    }

    private fun settle() {
        composeTestRule.mainClock.autoAdvance = false
        repeat(120) { composeTestRule.mainClock.advanceTimeByFrame() }
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()
    }

    private fun splitBounds() =
        listOf(
            composeTestRule
                .onAllNodes(hasContentDescription("Amount for Part 4", substring = true) and hasClickAction())[0]
                .getUnclippedBoundsInRoot(),
            composeTestRule.onNode(hasText("Use remaining", substring = true)).getUnclippedBoundsInRoot(),
        )

    private fun assertButtonAboveKeypad() {
        val keypad = composeTestRule.onNode(hasTestTag(AMOUNT_KEYPAD_TAG)).getUnclippedBoundsInRoot()
        val button = composeTestRule.onNode(hasText("Use remaining", substring = true)).getUnclippedBoundsInRoot()
        assertTrue(button.top >= 0.dp && button.bottom <= keypad.top, "the button $button is above the keypad $keypad")
    }

    @Test
    fun theUseRemainingButtonComesIntoViewWithTheSplitPartField() {
        showSplit()
        assertOpensInView("Amount for Part 4")
        assertButtonAboveKeypad()
    }

    @Test
    fun aUseRemainingButtonThatAppearsAfterTypingComesIntoView() {
        showSplit("50.00")
        assertOpensInView("Amount for Part 4")
        assertTrue(composeTestRule.onAllNodes(hasText("Use remaining", substring = true)).fetchSemanticsNodes().isEmpty())
        composeTestRule.onNode(hasContentDescription("1") and hasClickAction()).performClick()
        settle()
        assertButtonAboveKeypad()
    }

    @Test
    fun theSplitFormSettlesAfterTheButtonAppears() {
        showSplit("50.00")
        openField("Amount for Part 4")
        composeTestRule.onNode(hasContentDescription("1") and hasClickAction()).performClick()
        settle()
        val before = splitBounds()
        settle()
        val after = splitBounds()
        assertEquals(before, after, "nothing keeps scrolling once the form has settled")
    }

    @Test
    fun aFieldScrolledAwayByHandStaysAwayWhileTheKeypadStaysOpen() {
        val scroll = ScrollState(0)
        show {
            ProvideNumberKeypad(null.numberSeparators()) {
                Column(Modifier.fillMaxSize().verticalScroll(scroll).testTag("page")) {
                    LowField()
                    Box(Modifier.height(300.dp)) { NumberKeypadSlot() }
                    Spacer(Modifier.height(800.dp))
                }
            }
        }
        openField(LOW_FIELD)
        val before = scroll.value
        composeTestRule.onNodeWithTag("page").performTouchInput { swipeUp() }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.autoAdvance = false
        repeat(120) { composeTestRule.mainClock.advanceTimeByFrame() }
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()
        assertTrue(scroll.value > before, "the field is not pulled back (was $before, now ${scroll.value})")
    }
}
