package app.tandemforactual.ui

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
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
                modifier = Modifier.width(300.dp),
                lineLimits = TextFieldLineLimits.SingleLine,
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
        assertEquals(1, layout.lineCount)
        val r0 = layout.getCursorRect(0)
        val r1 = layout.getCursorRect(1)
        val r2 = layout.getCursorRect(2)
        assertTrue(r0.left < r1.left && r1.left < r2.left, "r0=$r0 r1=$r1 r2=$r2 lineCount=${layout.lineCount}")
    }

    @Test
    fun suffixCurrencyKeepsTheSignAndLocaleSpacing() {
        val layout =
            transformedLayout(
                "-42.00",
                currencySymbolTransformation("CA$", afterAmount = true, addSpace = true),
            )

        assertEquals("-42.00\u202FCA$", layout.layoutInput.text.text)
        assertEquals(1, layout.lineCount)
        val r0 = layout.getCursorRect(0)
        val r6 = layout.getCursorRect(6)
        val r10 = layout.getCursorRect(10)
        assertTrue(r6.left < r10.left, "r0=$r0 r6=$r6 r10=$r10 lineCount=${layout.lineCount}")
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
