@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.AMOUNT_KEYPAD_TAG
import app.tandemforactual.ui.core.format.DecimalSeparators
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.transactions.components.keypadActions
import app.tandemforactual.ui.pressNumber
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The keypad measures inside any parent that scrolls, as a card on a scrolling page, a list item or a tall sheet body does. */
@RunWith(RobolectricTestRunner::class)
class KeypadInScrollingParentsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Composable
    private fun FieldWithKeypad() {
        var value by remember { mutableStateOf<String?>(null) }
        ProvideNumberKeypad(DecimalSeparators('.', ',')) {
            Column {
                Text("Above the field")
                FormNumberField("amount", "Extra payment", planMoneySpec(), value, { value = it })
                NumberKeypadSlot()
            }
        }
    }

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent { TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() } }
        composeTestRule.waitForIdle()
    }

    private fun assertKeypadReachable() {
        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).assertIsDisplayed()
        "0123456789".forEach {
            composeTestRule.onNode(hasText(it.toString()) and hasAnyAncestor(hasTestTag(AMOUNT_KEYPAD_TAG))).assertIsDisplayed()
        }
    }

    @Test
    fun aCardOnAScrollingPageOpensItsKeypad() {
        show { Column(Modifier.verticalScroll(rememberScrollState())) { FieldWithKeypad() } }

        composeTestRule.pressNumber("Extra payment", "5")

        assertKeypadReachable()
    }

    @Test
    fun aListItemOpensItsKeypad() {
        show { LazyColumn { item { FieldWithKeypad() } } }

        composeTestRule.pressNumber("Extra payment", "5")

        assertKeypadReachable()
    }

    @Test
    fun aKeypadWithAHeightInAScrollingParentKeepsThatHeight() {
        val entry = AmountEntryState(keypadVisible = true)
        show {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Above the keypad")
                AmountKeypad(entry.keypadActions(AppState(), editing = false) {}, height = 300.dp)
            }
        }

        assertKeypadReachable()
    }
}
