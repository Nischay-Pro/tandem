package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.Button
import androidx.compose.material.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.AMOUNT_KEYPAD_TAG
import app.tandemforactual.ui.core.format.DecimalSeparators
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.numberFieldText
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The on-screen keypad folds away when keys are typed on a real keyboard, and comes back on a touch. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h891dp")
class KeypadFoldTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(reduceMotion: Boolean = true) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = reduceMotion) {
                ProvideNumberKeypad(DecimalSeparators('.', ',')) {
                    Column(Modifier.fillMaxSize()) {
                        var rent by rememberSaveable { mutableStateOf<String?>(null) }
                        var fee by rememberSaveable { mutableStateOf<String?>(null) }
                        val note = rememberTextFieldState()
                        Column(Modifier.weight(1f)) {
                            FormNumberField("rent", "Rent", NumberFieldSpec(NumberKind.MONEY, 2), rent, { rent = it })
                            FormNumberField("fee", "Fee", NumberFieldSpec(NumberKind.MONEY, 2), fee, { fee = it })
                            BasicTextField(note, Modifier.fillMaxWidth().heightIn(min = 48.dp))
                            Button(onClick = {}) { Text("Save") }
                        }
                        NumberKeypadSlot()
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun open(label: String) {
        composeTestRule.onAllNodes(hasContentDescription(label, substring = true) and hasClickAction())[0].performClick()
        composeTestRule.waitForIdle()
    }

    private fun press(keys: List<Key>) {
        val target = if (keypadShown()) composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG) else composeTestRule.onRoot()
        target.performKeyInput { keys.forEach { pressKey(it) } }
        composeTestRule.waitForIdle()
    }

    private fun press(key: Key) = press(listOf(key))

    private fun keypadShown() =
        composeTestRule
            .onAllNodes(
                androidx.compose.ui.test
                    .hasTestTag(AMOUNT_KEYPAD_TAG),
            ).fetchSemanticsNodes()
            .any { it.size.height > 0 }

    @Test
    fun theFirstDigitFromAKeyboardFoldsTheKeypadAndIsKept() {
        show()
        open("Rent")
        assertEquals(true, keypadShown())

        press(Key.Four)

        assertEquals("Rent: 0.04", composeTestRule.numberFieldText("Rent"), "the digit was typed")
        composeTestRule.mainClock.advanceTimeBy(2_000)
        composeTestRule.waitForIdle()
        val sizes =
            composeTestRule
                .onAllNodes(
                    androidx.compose.ui.test
                        .hasTestTag(AMOUNT_KEYPAD_TAG),
                ).fetchSemanticsNodes()
                .map { it.size }
        assertEquals(false, keypadShown(), "the keypad folded, tagged nodes: $sizes")
        assertEquals("Rent: 0.04", composeTestRule.numberFieldText("Rent"))
        press(Key.Two)
        assertEquals("Rent: 0.42", composeTestRule.numberFieldText("Rent"))
    }

    @Test
    fun aTapOnAFieldBringsTheKeypadBack() {
        show()
        open("Rent")
        press(Key.Four)

        open("Rent")

        assertEquals(true, keypadShown())
    }

    @Test
    fun tabMovesToTheNextFieldAndKeepsTheKeypadFolded() {
        show()
        open("Rent")
        press(Key.Four)

        press(Key.Tab)
        press(Key.Seven)

        assertEquals(false, keypadShown())
        assertEquals("Rent: 0.04", composeTestRule.numberFieldText("Rent"))
        assertEquals("Fee: 0.07", composeTestRule.numberFieldText("Fee"))
    }

    @Test
    fun enterDoesWhatTheArrowKeyDoes() {
        show()
        open("Rent")
        press(Key.Four)

        press(Key.Enter)
        press(Key.Nine)

        assertEquals("Fee: 0.09", composeTestRule.numberFieldText("Fee"))
        assertEquals(false, keypadShown())
    }

    @Test
    fun keysThatEditNothingLeaveTheKeypadOpen() {
        show()
        open("Rent")

        press(listOf(Key.DirectionDown, Key.DirectionRight, Key.A))
        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).performKeyInput {
            keyDown(Key.CtrlLeft)
            pressKey(Key.Four)
            keyUp(Key.CtrlLeft)
        }
        composeTestRule.waitForIdle()

        assertEquals(true, keypadShown())
        assertEquals("Rent: Empty (0.00)", composeTestRule.numberFieldText("Rent"))
    }

    @Test
    fun softwareKeyboardTextDoesNotFoldTheKeypad() {
        show()
        open("Rent")

        composeTestRule.onAllNodes(hasSetTextAction())[0].performTextInput("12")

        assertEquals(true, keypadShown())
    }

    @Test
    fun theFoldedKeypadLeavesTheButtonsInPlaceAndTheFieldActive() {
        show()
        open("Rent")
        press(Key.Four)

        composeTestRule.onNodeWithText("Save").assertIsDisplayed()
        composeTestRule.onAllNodes(hasContentDescription("Rent", substring = true) and isSelected()).fetchSemanticsNodes().size.also {
            assertEquals(1, it)
        }
    }

    @Test
    fun theKeypadFoldsWithMotionStillRunningWhenMotionIsAllowed() {
        show(reduceMotion = false)
        open("Rent")
        composeTestRule.mainClock.autoAdvance = false

        press(Key.Four)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(true, keypadShown())

        composeTestRule.mainClock.advanceTimeBy(1_000)
        composeTestRule.waitForIdle()
        assertEquals(false, keypadShown())
    }

    @Test
    fun theKeypadFoldsAtOnceWithReducedMotion() {
        show(reduceMotion = true)
        open("Rent")
        composeTestRule.mainClock.autoAdvance = false

        press(Key.Four)
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeByFrame()

        assertEquals(false, keypadShown())
    }
}
