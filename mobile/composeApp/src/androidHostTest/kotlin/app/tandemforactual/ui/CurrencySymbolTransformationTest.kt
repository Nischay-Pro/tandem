package app.tandemforactual.ui

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.templates.currencySymbolTransformation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CurrencySymbolTransformationTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun renderField(
        state: TextFieldState,
        transformation: OutputTransformation,
        onLayout: (TextLayoutResult) -> Unit,
    ) {
        composeTestRule.setContent {
            BasicTextField(
                state = state,
                modifier = Modifier.width(300.dp).testTag("amount"),
                lineLimits = TextFieldLineLimits.SingleLine,
                outputTransformation = transformation,
                onTextLayout = { getResult ->
                    getResult()?.let(onLayout)
                },
            )
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun negativeCurrencyKeepsMinusBeforePrefixSymbolAndMapsEdits() {
        var layout: TextLayoutResult? = null
        val state = TextFieldState(initialText = "-1,234.50", initialSelection = TextRange(1))
        renderField(state, currencySymbolTransformation("$", afterAmount = false, addSpace = false)) { layout = it }

        assertEquals("-$1,234.50", assertNotNull(layout).layoutInput.text.text)

        composeTestRule.onNodeWithTag("amount").requestFocus()
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { state.edit { selection = TextRange(1) } }
        composeTestRule.onNodeWithTag("amount").performTextInput("9")
        composeTestRule.waitForIdle()

        assertEquals("-91,234.50", state.text.toString())
        assertEquals("-$91,234.50", assertNotNull(layout).layoutInput.text.text)
        assertEquals(TextRange(2), state.selection)
    }

    @Test
    fun suffixCurrencyKeepsTheSignAndLocaleSpacing() {
        var layout: TextLayoutResult? = null
        val state = TextFieldState(initialText = "-42.00", initialSelection = TextRange(6))
        renderField(state, currencySymbolTransformation("CA$", afterAmount = true, addSpace = true)) { layout = it }

        assertEquals("-42.00\u202FCA$", assertNotNull(layout).layoutInput.text.text)

        composeTestRule.onNodeWithTag("amount").requestFocus()
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { state.edit { selection = TextRange(6) } }
        composeTestRule.onNodeWithTag("amount").performTextInput("5")
        composeTestRule.waitForIdle()

        assertEquals("-42.005", state.text.toString())
        assertEquals("-42.005\u202FCA$", assertNotNull(layout).layoutInput.text.text)
        assertEquals(TextRange(7), state.selection)
    }

    @Test
    fun prefixCurrencyStylesOnlyFractionDigits() {
        var layout: TextLayoutResult? = null
        val state = TextFieldState(initialText = "-1,234.50")
        renderField(state, currencySymbolTransformation("$", afterAmount = false, addSpace = false, fractionDigits = 2)) { layout = it }

        val text = assertNotNull(layout).layoutInput.text
        assertEquals("-$1,234.50", text.text)
        val spans = text.spanStyles
        assertEquals(1, spans.size)
        assertEquals(8, spans.single().start)
        assertEquals(10, spans.single().end)
    }
}
