package app.tandemforactual.android

import kotlin.math.ceil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetRowsTest {
    private val usual = FixedWidthMeasure(1f)
    private val large = FixedWidthMeasure(1.3f)
    private val short = "Fuel" to "$84.00"
    private val wraps = "Household cleaning supplies" to "$181.70"
    private val tall = "Weekly groceries and household supplies for the whole family and the dog" to "$181.70"

    @Test
    fun aNameThatWrapsLeavesLaterRowsOut() {
        val oneLine = rowsThatFit(usual, List(6) { short }, 180f, 112f) { it }
        val wrapped = rowsThatFit(usual, listOf(wraps) + List(5) { short }, 180f, 112f) { it }

        assertEquals(4, oneLine.size)
        assertEquals(2, wrapped.size)
        assertEquals(wraps, wrapped.first().item)
    }

    @Test
    fun aWiderWidgetWrapsLessSoMoreRowsFit() {
        val rows = listOf(tall) + List(5) { short }

        assertTrue(rowsThatFit(usual, rows, 320f, 140f) { it }.size > rowsThatFit(usual, rows, 180f, 140f) { it }.size)
    }

    @Test
    fun noRowShowsWhenEvenTheFirstIsTooTallSoTheWidgetCanSummariseInstead() {
        assertEquals(0, rowsThatFit(usual, listOf(tall, short), 180f, 40f) { it }.size)
        assertEquals(0, rowsThatFit(usual, emptyList<Pair<String, String>>(), 180f, 40f) { it }.size)
        assertEquals(1, rowsThatFit(usual, listOf(short), 180f, 40f) { it }.size)
    }

    @Test
    fun aLargeFontFitsFewerRows() {
        val rows = List(6) { short }

        assertTrue(rowsThatFit(large, rows, 180f, 100f) { it }.size < rowsThatFit(usual, rows, 180f, 100f) { it }.size)
    }

    @Test
    fun anAmountThatFitsKeepsItsSize() {
        val amount = fitAmount(usual, "$84.00", 24f, 100f)

        assertEquals(24f, amount.sp)
        assertEquals("$84.00", amount.text)
    }

    @Test
    fun aLongAmountShrinksToFitTheCompactWidget() {
        assertFits(usual, fitAmount(usual, "$1,234.56", 24f, 90f), 24f, 90f)
    }

    @Test
    fun anAmountTooLongEvenAtTheSmallestSizeBreaksAfterASeparatorAndKeepsEveryDigit() {
        val amount = fitAmount(usual, "-$1,234,567.89", 24f, 90f)

        assertEquals(24f * AMOUNT_FLOOR, amount.sp)
        assertEquals("-$1,234,567.89", amount.spoken)
        assertEquals("-$1,\u200B234,\u200B567.\u200B89", amount.text)
        assertTrue(amount.heightDp > fitAmount(usual, "$84.00", 24f * AMOUNT_FLOOR, 90f).heightDp)
    }

    @Test
    fun aLargeFontShrinksAnAmountThatFitsAtTheUsualSize() {
        assertEquals(24f, fitAmount(usual, "$12,345.67", 24f, 160f).sp)
        assertFits(large, fitAmount(large, "$12,345.67", 24f, 160f), 24f, 160f)
    }

    @Test
    fun anAmountThatWouldSqueezeTheNameGoesUnderIt() {
        val narrow = planRow(usual, "Joint everyday checking", "$12,345.67", 110f)
        val wide = planRow(usual, "Joint everyday checking", "$12,345.67", 250f)

        assertTrue(narrow.stacked)
        assertFalse(wide.stacked)
        assertEquals(14f, wide.amount.sp)
    }

    @Test
    fun oneCategoryInAShortWidgetLeavesRoomForTheAddButtonAndDropsItsNameFirst() {
        listOf(usual, large).forEach { measure ->
            val room = 110f - WIDGET_ENDS_DP - categoryHeaderDp(measure, "Left to spend", 250f, compact = false)
            val plan = planSingle(measure, "-$1,234.56", listOf("Rent · overspent", "Rent"), 250f, room)

            assertTrue(room <= 110f - WIDGET_ENDS_DP - ADD_BUTTON_DP)
            assertTrue(plan.heightDp <= room)
            assertEquals(null, plan.caption)
        }
    }

    @Test
    fun theCompactWidgetKeepsItsTitleAndShrinksTheAmountAtALargeFont() {
        listOf(usual, large).forEach { measure ->
            val header = categoryHeaderDp(measure, "Left to spend", 110f, compact = true)
            val room = 110f - WIDGET_ENDS_DP - header
            val plan = planSingle(measure, "-$1,234,567.89", listOf("Rent and household bills · overspent"), 110f, room)

            assertTrue(header > 0f)
            assertTrue(plan.heightDp <= room)
            assertEquals("-$1,234,567.89", plan.amount.spoken)
        }
    }

    @Test
    fun theMediumBudgetLeavesAGapBetweenItsTwoAmounts() {
        val column = budgetColumnDp(BudgetWidgetSize.MEDIUM)
        val ready = fitAmount(usual, "$987,654.32", BudgetWidgetSize.MEDIUM.readySp, column)

        assertEquals(250f - 30f, column * 2 + BUDGET_COLUMN_GAP_DP)
        assertTrue(usual.widthDp(ready.text, ready.sp, bold = true) <= column)
    }

    @Test
    fun talkBackStillReadsTextTheWidgetHadNoRoomToShow() {
        assertEquals("-$1,234.56, Rent · overspent", spokenWith("-$1,234.56", listOf("Rent · overspent")))
        assertEquals("$84.00", spokenWith("$84.00", listOf("")))
        assertEquals(
            "2 accounts: Joint checking, $12,345.67; Phone bill",
            rowsSpoken("2 accounts", listOf("Joint checking" to "$12,345.67", "Phone bill" to "")),
        )
    }

    @Test
    fun theLastRowReadsOutTheRowsLeftOff() {
        val items = listOf("Fuel" to "$84.00", "Mortgage" to "-$250,000.00", "Savings" to "$5,000.00")
        val lead = { count: Int -> "and $count more" }

        assertEquals("and 2 more: Mortgage, -$250,000.00; Savings, $5,000.00", moreSpoken(items.drop(1), lead))
        assertEquals(null, moreSpoken(items.drop(3), lead))
    }

    @Test
    fun widgetsLayOutForSixteenSizes() {
        assertEquals(16, listWidgetSizes.size)
    }

    private fun assertFits(
        measure: WidgetTextMeasure,
        amount: FittedAmount,
        maxSp: Float,
        widthDp: Float,
    ) {
        assertEquals(amount.spoken, amount.text)
        assertTrue(amount.sp < maxSp)
        assertTrue(amount.sp >= maxSp * AMOUNT_FLOOR)
        assertTrue(measure.widthDp(amount.text, amount.sp, bold = true) <= widthDp)
    }

    /** Every character is 0.6 em wide and every line 1.2 em tall, scaled like a font size setting. */
    private class FixedWidthMeasure(
        private val fontScale: Float,
    ) : WidgetTextMeasure {
        override fun widthDp(
            text: String,
            sp: Float,
            bold: Boolean,
        ): Float = text.length * sp * fontScale * 0.6f

        override fun heightDp(
            text: String,
            sp: Float,
            bold: Boolean,
            widthDp: Float,
        ): Float = maxOf(1f, ceil(widthDp(text, sp, bold) / widthDp)) * sp * fontScale * 1.2f
    }
}
