package app.tandemforactual.data.counting

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CountingFlowsTest {
    @Test
    fun spendingIsCategorizedOutflowsNetOfRefunds() {
        val result = flows(listOf(tx("a", -5_000, "food"), tx("b", 1_200, "food"), tx("c", -100_000, "rent")))
        assertEquals(mapOf("food" to 3_800L, "rent" to 100_000L), result.spendingByCategory)
        assertEquals(103_800, result.spendingMinor)
    }

    @Test
    fun aRefundBiggerThanTheSpendingLeavesTheCategoryNegative() {
        val result = flows(listOf(tx("a", -1_000, "food"), tx("b", 3_000, "food")))
        assertEquals(-2_000, result.spendingByCategory["food"])
    }

    @Test
    fun uncategorizedOutflowsAreReportedButNeverSpending() {
        val result = flows(listOf(tx("a", -700), tx("b", -300), tx("c", -1_000, "food")))
        assertEquals(1_000, result.spendingMinor)
        assertEquals(UncategorizedOutflow(2, 1_000), result.uncategorizedOutflow)
        assertEquals(0, result.incomeMinor)
    }

    @Test
    fun aZeroUncategorizedRowIsNeitherInNorOut() {
        val result = flows(listOf(tx("a", 0)))
        assertEquals(UncategorizedOutflow(0, 0), result.uncategorizedOutflow)
        assertEquals(0, result.incomeMinor)
    }

    @Test
    fun incomeIsIncomeCategoriesPlusUncategorizedDeposits() {
        val result = flows(listOf(tx("a", 400_000, "salary"), tx("b", -10_000, "salary"), tx("c", 2_500)))
        assertEquals(mapOf("salary" to 390_000L), result.incomeByCategory)
        assertEquals(2_500, result.uncategorizedIncomeMinor)
        assertEquals(392_500, result.incomeMinor)
        assertEquals(0, result.spendingMinor)
    }

    @Test
    fun startingBalancesNeverCountAsIncome() {
        val result =
            flows(
                listOf(
                    tx("category", 50_000, "starting"),
                    tx("flagged", 20_000, "salary", starting = true),
                    tx("uncategorized", 30_000, starting = true),
                    tx("uncategorizedOut", -30_000, starting = true),
                ),
            )
        assertEquals(0, result.incomeMinor)
        assertEquals(emptyMap(), result.incomeByCategory)
        assertEquals(UncategorizedOutflow(0, 0), result.uncategorizedOutflow)
    }

    @Test
    fun aStartingBalanceInAnExpenseCategoryIsSpendingAsInTheBudgetSheet() {
        assertEquals(4_000, flows(listOf(tx("a", -4_000, "food", starting = true))).spendingMinor)
    }

    @Test
    fun hiddenCategoriesCountUnlessTurnedOff() {
        val rows = listOf(tx("a", -900, "gifts"), tx("b", -100, "food"))
        assertEquals(1_000, flows(rows).spendingMinor)
        assertEquals(100, flows(rows, CountingOptions(hiddenCategoriesInSpending = false)).spendingMinor)
    }

    @Test
    fun offBudgetAccountsAreLeftOut() {
        val result = flows(listOf(tx("a", -5_000, "food", account = "brokerage"), tx("b", 9_000, "salary", account = "brokerage")))
        assertEquals(0, result.spendingMinor)
        assertEquals(0, result.incomeMinor)
    }

    @Test
    fun categorizedTransfersToOffBudgetAccountsAreSpendingByDefault() {
        val rows =
            listOf(
                tx("contribution", -50_000, "rent", transfer = "brokerage"),
                tx("contribution-other-side", 50_000, account = "brokerage", transfer = "checking"),
            )
        assertEquals(50_000, flows(rows).spendingMinor)
        assertEquals(0, flows(rows, CountingOptions(offBudgetTransfersAsSpending = false)).spendingMinor)
    }

    @Test
    fun transfersBetweenOnBudgetAccountsNeverCountEitherWay() {
        val result =
            flows(
                listOf(
                    tx("out", -20_000, transfer = "savings"),
                    tx("in", 20_000, account = "savings", transfer = "checking"),
                    tx("stray-category", -5_000, "food", transfer = "savings"),
                    tx("unknown-other-side", -1_000, transfer = "deleted-account"),
                ),
            )
        assertEquals(0, result.spendingMinor)
        assertEquals(0, result.incomeMinor)
        assertEquals(UncategorizedOutflow(0, 0), result.uncategorizedOutflow)
    }

    @Test
    fun uncategorizedTransfersWithOffBudgetAccountsAreInAndOutLikeAnyRow() {
        val result = flows(listOf(tx("withdrawal", 8_000, transfer = "brokerage"), tx("payment", -3_000, transfer = "mortgage")))
        assertEquals(8_000, result.uncategorizedIncomeMinor)
        assertEquals(UncategorizedOutflow(1, 3_000), result.uncategorizedOutflow)
    }

    @Test
    fun aSplitCountsByItsLinesNotItsParent() {
        val result =
            flows(
                listOf(
                    tx("parent", -10_000, parent = true),
                    tx("line1", -6_000, "food"),
                    tx("line2", -4_000, "rent"),
                ),
            )
        assertEquals(10_000, result.spendingMinor)
        assertEquals(UncategorizedOutflow(0, 0), result.uncategorizedOutflow)
    }

    @Test
    fun aRowInACategoryThatNoLongerExistsCountsNowhere() {
        val rows = listOf(tx("a", -600, "gone"), tx("b", 400, "gone"), tx("c", -100, "food"))
        val result = flows(rows)
        assertEquals(mapOf("food" to 100L), result.spendingByCategory)
        assertEquals(0, result.incomeMinor)
        assertEquals(UncategorizedOutflow(0, 0), result.uncategorizedOutflow)
    }

    @Test
    fun closedAccountsAndRowsWithoutAnAccountCountForHistory() {
        val accounts = DEFAULT_ACCOUNTS + account("old", closed = true)
        val result = flows(listOf(tx("a", -500, "food", account = "old"), tx("b", -300, "food", account = null)), accounts = accounts)
        assertEquals(800, result.spendingMinor)
    }

    @Test
    fun onlyRowsInsideTheWindowCount() {
        val window = CountingWindow("2026-12-01", "2026-12-15", soFar = true)
        val result =
            flows(
                listOf(
                    tx("before", -1, "food", date = "2026-11-30"),
                    tx("first", -10, "food", date = "2026-12-01"),
                    tx("today", -100, "food", date = "2026-12-15"),
                    tx("later", -1_000, "food", date = "2026-12-16"),
                ),
                window = window,
            )
        assertEquals(110, result.spendingMinor)
        assertEquals(window, result.window)
    }

    @Test
    fun aMissingRateIsReportedNotDroppedOrCountedOneForOne() {
        val accounts = DEFAULT_ACCOUNTS + account("euro", currency = "EUR") + account("yen", currency = "JPY")
        val currency = CountingCurrency("USD", listOf(rate("EUR", "USD", "1.5", "2026-12-01")))
        val result =
            flows(
                listOf(tx("eur", -1_000, "food", account = "euro"), tx("jpy", -5_000, "food", account = "yen"), tx("usd", -10, "food")),
                accounts = accounts,
                currency = currency,
            )
        assertEquals(1_510, result.spendingMinor)
        assertEquals(mapOf("JPY" to -5_000L), result.unconverted)
        assertTrue(result.approximate)
    }

    @Test
    fun aBudgetCurrencyOnlyBookIsExact() {
        val result = flows(listOf(tx("a", -10, "food")))
        assertFalse(result.approximate)
        assertEquals(emptyMap(), result.unconverted)
    }

    @Test
    fun rowsAreWhatFlowsAddUp() {
        val transactions =
            listOf(
                tx("a", -5_000, "food"),
                tx("b", 400_000, "salary"),
                tx("c", -700),
                tx("d", 300),
                tx("e", -20_000, transfer = "savings"),
                tx("f", -30_000, "rent", transfer = "brokerage"),
            )
        val counted = Counting.rows(book(transactions), DECEMBER, USD, CountingOptions())
        assertEquals(
            listOf(
                CountedRow(transactions[0], FlowKind.SPENDING, -5_000),
                CountedRow(transactions[1], FlowKind.INCOME, 400_000),
                CountedRow(transactions[2], FlowKind.UNCATEGORIZED_OUT, -700),
                CountedRow(transactions[3], FlowKind.UNCATEGORIZED_IN, 300),
                CountedRow(transactions[5], FlowKind.SPENDING, -30_000),
            ),
            counted.rows,
        )
        assertEquals(35_000, flows(transactions).spendingMinor)
        assertEquals(-counted.rows.filter { it.kind == FlowKind.SPENDING }.sumOf { it.amountMinor }, flows(transactions).spendingMinor)
    }

    @Test
    fun onlyPlainOnBudgetRowsWithoutACategoryNeedOne() {
        val ledger = book(emptyList())
        assertTrue(Counting.needsCategory(ledger, tx("a", -700)))
        assertFalse(Counting.needsCategory(ledger, tx("b", -700, "food")))
        assertFalse(Counting.needsCategory(ledger, tx("c", -700, transfer = "savings")))
        assertTrue(Counting.needsCategory(ledger, tx("d", -700, transfer = "brokerage")))
        assertFalse(Counting.needsCategory(ledger, tx("e", -700, account = "brokerage")))
        assertFalse(Counting.needsCategory(ledger, tx("f", 9_000, starting = true)))
        assertFalse(Counting.needsCategory(ledger, tx("g", -700, parent = true)))
    }
}
