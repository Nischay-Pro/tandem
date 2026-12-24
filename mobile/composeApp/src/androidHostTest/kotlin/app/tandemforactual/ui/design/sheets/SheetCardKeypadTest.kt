package app.tandemforactual.ui.design.sheets

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.AMOUNT_KEYPAD_TAG
import app.tandemforactual.ui.core.format.DecimalSeparators
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.NumberFieldSpec
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.NumberKeypadState
import app.tandemforactual.ui.design.templates.NumberKind
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val WINDOW_HEIGHT = 520
private const val MINIMUM_KEYS = 12

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w320dp-h520dp")
class SheetCardKeypadTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var keypad: NumberKeypadState

    @Test
    fun theKeypadInASheetCardKeepsEveryKeyAndTheFieldInTheSmallestWindow() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                var amount by remember { mutableStateOf<String?>(null) }
                ProvideNumberKeypad(DecimalSeparators('.', ',')) { shared ->
                    keypad = shared
                    Box(Modifier.fillMaxSize()) {
                        SheetCard(
                            header = { TandemModalHeader("Payment", onClose = {}) },
                            actions = {
                                NumberKeypadSlot()
                                SheetActions("Save", {})
                            },
                        ) {
                            FormNumberField("amount", "Amount", NumberFieldSpec(NumberKind.MONEY, 2), amount, { amount = it })
                        }
                    }
                }
            }
        }
        composeTestRule.runOnIdle { keypad.open("amount") }
        composeTestRule.waitForIdle()

        val pad = composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).getUnclippedBoundsInRoot()
        val keys = composeTestRule.onAllNodes(hasClickAction() and hasAnyAncestor(hasTestTag(AMOUNT_KEYPAD_TAG)))
        val count = keys.fetchSemanticsNodes().size
        assertTrue(count >= MINIMUM_KEYS, "the keypad has its keys, found $count")
        repeat(count) { index ->
            val key = keys[index].getUnclippedBoundsInRoot()
            assertTrue(key.top >= pad.top && key.bottom <= pad.bottom, "key $index $key lies inside the keypad $pad")
            assertTrue(key.top >= 0.dp && key.bottom <= WINDOW_HEIGHT.dp, "key $index $key lies inside the window")
        }
        val field = composeTestRule.onAllNodesWithText("Amount")[0].getUnclippedBoundsInRoot()
        assertTrue(field.top >= 0.dp && field.bottom <= pad.top, "the field $field is visible above the keypad $pad")
    }
}
