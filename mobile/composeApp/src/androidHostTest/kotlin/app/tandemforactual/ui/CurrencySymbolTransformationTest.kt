package app.tandemforactual.ui

import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextRange
import app.tandemforactual.ui.design.templates.currencySymbolTransformation
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CurrencySymbolTransformationTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun transformedText(
        input: String,
        transformation: OutputTransformation,
        selection: TextRange = TextRange(0),
    ): Pair<String, TextRange> {
        var rendered = ""
        val state = TextFieldState(initialText = input, initialSelection = selection)
        composeTestRule.setContent {
            BasicTextField(
                state = state,
                outputTransformation = transformation,
                onTextLayout = { getResult -> rendered = getResult()?.layoutInput?.text?.text.orEmpty() },
            )
        }
        composeTestRule.waitForIdle()
        return rendered to state.selection
    }

    @Test
    fun negativeCurrencyKeepsMinusBeforePrefixSymbolAndMapsCaret() {
        val (text, selection) =
            transformedText(
                "-1,234.50",
                currencySymbolTransformation("$", afterAmount = false, addSpace = false),
                selection = TextRange(1),
            )

        assertEquals("-$1,234.50", text)
        assertEquals(TextRange(1), selection)
    }

    @Test
    fun suffixCurrencyKeepsTheSignAndLocaleSpacing() {
        val (text, selection) =
            transformedText(
                "-42.00",
                currencySymbolTransformation("CA$", afterAmount = true, addSpace = true),
                selection = TextRange(6),
            )

        assertEquals("-42.00\u202FCA$", text)
        assertEquals(TextRange(6), selection)
    }
}
