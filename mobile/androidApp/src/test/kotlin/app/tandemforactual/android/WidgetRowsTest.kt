package app.tandemforactual.android

import android.content.Context
import android.content.res.Configuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetRowsTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val large: Context =
        context.createConfigurationContext(Configuration(context.resources.configuration).apply { fontScale = 1.3f })
    private val short = "Fuel" to "$84.00"
    private val wraps = "Household cleaning supplies" to "$181.70"
    private val tall = "Weekly groceries and household supplies for the whole family and the dog" to "$181.70"

    @Test
    fun aNameThatWrapsLeavesLaterRowsOut() {
        val oneLine = rowsThatFit(context, List(6) { short }, 180f, 112f) { it }
        val wrapped = rowsThatFit(context, listOf(wraps) + List(5) { short }, 180f, 112f) { it }

        assertTrue(oneLine.size in 3..5)
        assertTrue(wrapped.size < oneLine.size)
        assertEquals(wraps, wrapped.first().item)
    }

    @Test
    fun aWiderWidgetWrapsLessSoMoreRowsFit() {
        val rows = listOf(tall) + List(5) { short }

        val wide = rowsThatFit(context, rows, 320f, 140f) { it }
        val narrow = rowsThatFit(context, rows, 180f, 140f) { it }

        assertTrue(wide.size > narrow.size)
    }

    @Test
    fun noRowShowsWhenEvenTheFirstIsTooTallSoTheWidgetCanSummariseInstead() {
        assertEquals(0, rowsThatFit(context, listOf(tall, short), 180f, 40f) { it }.size)
        assertEquals(0, rowsThatFit(context, emptyList<Pair<String, String>>(), 180f, 40f) { it }.size)
        assertEquals(1, rowsThatFit(context, listOf(short), 180f, 40f) { it }.size)
    }

    @Test
    fun aLargeFontFitsFewerRows() {
        val rows = List(6) { short }

        assertTrue(rowsThatFit(large, rows, 180f, 112f) { it }.size < rowsThatFit(context, rows, 180f, 112f) { it }.size)
    }

    @Test
    fun anAmountThatFitsKeepsItsSize() {
        val amount = fitAmount(context, "$84.00", 24f, 90f)

        assertEquals(24f, amount.sp)
        assertEquals("$84.00", amount.text)
    }

    @Test
    fun aLongAmountShrinksToFitTheCompactWidget() {
        val amount = fitAmount(context, "$1,234.56", 24f, 90f)

        assertTrue(amount.sp < 24f)
        assertTrue(amount.sp >= 24f * AMOUNT_FLOOR)
        if (amount.text == amount.spoken) assertTrue(lineWidthDp(context, amount.text, amount.sp, bold = true) <= 90f)
    }

    @Test
    fun anAmountTooLongEvenAtTheSmallestSizeBreaksAfterASeparatorAndKeepsEveryDigit() {
        val amount = fitAmount(context, "-$1,234,567.89", 24f, 90f)

        assertEquals(24f * AMOUNT_FLOOR, amount.sp)
        assertNotEquals(amount.spoken, amount.text)
        assertEquals("-$1,234,567.89", amount.text.replace("\u200B", ""))
        assertEquals("-$1,234,567.89", amount.spoken)
        assertTrue(amount.heightDp > fitAmount(context, "$84.00", 24f * AMOUNT_FLOOR, 90f).heightDp)
    }

    @Test
    fun aLargeFontShrinksAnAmountThatFitsAtTheUsualSize() {
        val usual = fitAmount(context, "$12,345.67", 24f, 150f)
        val big = fitAmount(large, "$12,345.67", 24f, 150f)

        assertEquals(24f, usual.sp)
        assertTrue(big.sp < 24f)
        if (big.text == big.spoken) {
            assertTrue(lineWidthDp(large, big.text, big.sp, bold = true) <= 150f)
        } else {
            assertEquals(24f * AMOUNT_FLOOR, big.sp)
        }
    }

    @Test
    fun anAmountThatWouldSqueezeTheNameGoesUnderIt() {
        val narrow = planRow(context, "Joint everyday checking", "$12,345.67", 110f)
        val wide = planRow(context, "Joint everyday checking", "$12,345.67", 250f)

        assertTrue(narrow.stacked)
        assertFalse(wide.stacked)
        assertEquals(14f, wide.amount.sp)
    }

    @Test
    fun titlesWrapToTheWidgetsWidth() {
        val title = "Net worth · A household budget with a long name"

        assertTrue(titleHeightDp(context, title, 180f) > titleHeightDp(context, title, 600f))
        assertEquals(16, listWidgetSizes.size)
    }
}
