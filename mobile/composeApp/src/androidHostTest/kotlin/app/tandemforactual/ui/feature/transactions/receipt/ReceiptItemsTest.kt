package app.tandemforactual.ui.feature.transactions.receipt

import app.tandemforactual.data.orders.spreadProportionally
import app.tandemforactual.ui.core.state.SplitLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReceiptItemsTest {
    private val grocery =
        listOf(
            "FRESH MARKET",
            "123 Main St  Tel 555-0100",
            "2026-11-20 14:32",
            "4011  BANANAS  1.29",
            "2 x 3.50  ORANGE JUICE  7.00",
            "Sourdough Bread 2 @ 2.25  4.50",
            "COUPON  -1.00",
            "Paper Towels  5.99 T",
            "Store savings  0.50-",
            "SUBTOTAL  17.78",
            "TAX  0.48",
            "TOTAL  18.26",
            "VISA  18.26",
            "Gift Wrap  3.00",
        )

    @Test
    fun aDateLineInAnyLanguageIsNotAnItem() {
        val lines =
            listOf(
                "REWE Markt",
                "Datum: 24.12.2026 12.34",
                "Fecha 24/12/2026 12.34",
                "Brot  2.49",
                "24.12.2026 12.34",
                "Käse 3.99",
                "SUMME 6.48",
            )

        assertEquals(listOf(ReceiptLineItem("Brot", 249), ReceiptLineItem("Käse", 399)), parseReceiptItems(lines))
    }

    @Test
    fun anItemWithADateInItsNameOrNamedLikeADateWordStays() {
        val lines = listOf("Corner Market", "Milk 12.12. 2.49", "Data cable 5.99", "Ora Juice 1.20", "TOTAL 9.68")

        assertEquals(
            listOf(ReceiptLineItem("Milk 12.12", 249), ReceiptLineItem("Data cable", 599), ReceiptLineItem("Ora Juice", 120)),
            parseReceiptItems(lines),
        )
    }

    @Test
    fun aLineOfOnlyADateAndATimeOrAmountIsNotAnItemWhateverTheDateFormat() {
        val lines =
            listOf(
                "Corner Market",
                "03/04/2025 14.32",
                "2025-04-03 14:32",
                "03.04.2025 14.32",
                "3-4-25 9.15",
                "Milk 12.12.26 2.49",
                "TOTAL 2.49",
            )

        assertEquals(listOf(ReceiptLineItem("Milk 12.12.26", 249)), parseReceiptItems(lines))
    }

    @Test
    fun readsTheItemsUpToTheSubtotalAndLeavesOutDiscountsAndTax() {
        assertEquals(
            listOf(
                ReceiptLineItem("Bananas", 129),
                ReceiptLineItem("Orange Juice", 700),
                ReceiptLineItem("Sourdough Bread", 450),
                ReceiptLineItem("Paper Towels", 599),
            ),
            parseReceiptItems(grocery),
        )
    }

    @Test
    fun skipsLinesThatArentItems() {
        assertEquals(
            listOf(ReceiptLineItem("Tea", 250)),
            parseReceiptItems(
                listOf(
                    "TOTAL 0.00",
                    "12 34.00",
                    "Tea 2.50",
                    "Refund (1.00)",
                    "A 1.00",
                    "Free sample 0.00",
                    "Big order 99999999999999999999.00",
                    "no price here",
                ),
            ),
        )
        assertEquals(emptyList(), parseReceiptItems(emptyList()))
    }

    @Test
    fun spreadsTaxAndDiscountsByPriceAndKeepsTheExactTotal() {
        assertEquals(listOf(334L, 333L, 333L), spreadProportionally(listOf(100, 100, 100), 1_000))
        assertEquals(listOf(150L, 300L), spreadProportionally(listOf(100, 200), 450))
        assertEquals(listOf(90L, 180L), spreadProportionally(listOf(100, 200), 270))
        assertEquals(listOf(0L, 0L), spreadProportionally(listOf(0, 0), 500))
        assertEquals(1_826L, spreadProportionally(listOf(129, 700, 450, 599), 1_826).sum())
    }

    @Test
    fun groupsItemsByCategoryIntoASplitThatCoversTheTotal() {
        val items = parseReceiptItems(grocery)
        val food = ReceiptItemChoice("food", "Groceries")
        val home = ReceiptItemChoice("home", "Household")
        val split = receiptItemSplit(items, listOf(food, food, food, home), 1_826) { it.toString() }

        assertEquals(listOf(SplitLine(1, "1244", "food", "Groceries"), SplitLine(2, "582", "home", "Household")), split?.lines)
        assertEquals(
            listOf(SplitLine(1, "898", "food", "Groceries"), SplitLine(2, "928", "home", "Household")),
            receiptItemSplit(items, listOf(food, ReceiptItemChoice(leftOut = true), food, home), 1_826) { it.toString() }?.lines,
        )
    }

    @Test
    fun waitsUntilEveryKeptItemHasACategoryAcrossAtLeastTwo() {
        val items = listOf(ReceiptLineItem("Tea", 250), ReceiptLineItem("Mug", 750))
        val tea = ReceiptItemChoice("food", "Groceries")
        val mug = ReceiptItemChoice("home", "Household")
        val format = { minor: Long -> minor.toString() }

        assertNull(receiptItemSplit(items, listOf(tea, ReceiptItemChoice()), 1_000, format))
        assertNull(receiptItemSplit(items, listOf(tea, tea), 1_000, format))
        assertNull(receiptItemSplit(items, listOf(tea, ReceiptItemChoice(leftOut = true)), 1_000, format))
        assertNull(receiptItemSplit(items, listOf(ReceiptItemChoice(leftOut = true), ReceiptItemChoice(leftOut = true)), 1_000, format))
        assertNull(receiptItemSplit(items, listOf(tea, mug), 0, format))
        assertNull(receiptItemSplit(listOf(ReceiptLineItem("Tea", 1), ReceiptLineItem("Mug", 999)), listOf(tea, mug), 1, format))
        assertEquals(listOf("250", "750"), receiptItemSplit(items, listOf(tea, mug), 1_000, format)?.lines?.map { it.amountText })
    }
}
