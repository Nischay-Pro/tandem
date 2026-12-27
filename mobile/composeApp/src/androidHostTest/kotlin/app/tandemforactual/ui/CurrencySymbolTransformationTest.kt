package app.tandemforactual.ui

import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import app.tandemforactual.ui.design.templates.currencySymbolTransformation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CurrencySymbolTransformationTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun transformedLayout(
        input: String,
        transformation: OutputTransformation,
    ): TextLayoutResult {
        var layout: TextLayoutResult? = null
        val state = TextFieldState(initialText = input)
        composeTestRule.setContent {
            BasicTextField(
                state = state,
                outputTransformation = transformation,
                onTextLayout = { getResult ->
                    layout = getResult()
                },
            )
        }
        composeTestRule.waitForIdle()
        return assertNotNull(layout)
    }

    @Test
    fun negativeCurrencyKeepsMinusBeforePrefixSymbolAndMapsCaret() {
        val layout =
            transformedLayout(
                "-1,234.50",
                currencySymbolTransformation("$", afterAmount = false, addSpace = false),
            )

        assertEquals("-$1,234.50", layout.layoutInput.text.text)
        assertTrue(layout.getCursorRect(0).left < layout.getCursorRect(1).left)
        assertTrue(layout.getCursorRect(1).left < layout.getCursorRect(2).left)
    }

    @Test
    fun suffixCurrencyKeepsTheSignAndLocaleSpacing() {
        val layout =
            transformedLayout(
                "-42.00",
                currencySymbolTransformation("CA$", afterAmount = true, addSpace = true),
            )

        assertEquals("-42.00\u202FCA$", layout.layoutInput.text.text)
        assertTrue(layout.getCursorRect(6).left < layout.getCursorRect(10).left)
    }

    @Test
    fun prefixCurrencyStylesOnlyFractionDigits() {
        val layout =
            transformedLayout(
                "-1,234.50",
                currencySymbolTransformation("$", afterAmount = false, addSpace = false, fractionDigits = 2),
            )

        assertEquals("-$1,234.50", layout.layoutInput.text.text)
        val spans = layout.layoutInput.text.spanStyles
        assertEquals(1, spans.size)
        assertEquals(8, spans.single().start)
        assertEquals(10, spans.single().end)
    }
}
