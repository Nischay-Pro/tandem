package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.ui.core.format.DecimalSeparators
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.LocalKeyboardInsetOverride
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.keyboardCrampsPage
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val KEYBOARD_PX = 400

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w923dp-h411dp-land")
class FieldLabelsWithKeyboardTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var cramped = false

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalKeyboardInsetOverride provides KEYBOARD_PX) {
                TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                    cramped = keyboardCrampsPage()
                    content()
                }
            }
        }
        composeTestRule.waitForIdle()
        assertTrue(cramped, "the window should count as cramped with the keyboard up")
    }

    @Test
    fun aNumberFieldKeepsItsLabel() {
        show {
            ProvideNumberKeypad(DecimalSeparators('.', ',')) {
                FormNumberField("amount", "Amount", NumberFieldSpec(NumberKind.MONEY, 2), null, {})
            }
        }

        composeTestRule.onNodeWithText("Amount", useUnmergedTree = true).assertExists()
    }

    @Test
    fun aTextFieldWithAnExamplePlaceholderKeepsItsLabelAndExample() {
        show { Column { TextFieldCard("Tag", "", {}, TextFieldOptions(placeholder = "work")) } }

        composeTestRule.onNodeWithText("Tag", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText("work", useUnmergedTree = true).assertExists()
    }

    @Test
    fun aSearchFieldShowsItsLabelAsThePlaceholder() {
        show { TextFieldCard("Find", "", {}, TextFieldOptions(searchField = true)) }

        composeTestRule.onAllNodesWithText("Find", useUnmergedTree = true).assertCountEquals(1)
    }
}
