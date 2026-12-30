package app.tandemforactual.ui.feature.insights

import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.ui.core.state.CountingRecordSet
import app.tandemforactual.ui.core.state.CountingSetup
import app.tandemforactual.ui.core.state.RecordNameFallbacks
import app.tandemforactual.ui.core.state.RecordNames
import app.tandemforactual.ui.core.state.appCounting
import app.tandemforactual.ui.core.state.record
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class YearReviewFiguresTest {
    @Test
    fun currentYearCountsNetSpendingAndComparesTheSameDates() {
        val counting =
            appCounting(
                listOf(
                    row("income", 100_000, "salary", date = "2026-01-02"),
                    row("large", -12_000, "food", "market", "2026-03-04"),
                    row("small", -5_000, "food", "market", "2026-03-04"),
                    row("refund", 4_000, "food", "market", "2026-03-04"),
                    row("transfer", -20_000, payee = "toSavings", date = "2026-03-05"),
                    row("uncategorized", -7_000, date = "2026-03-06"),
                    row("previous-january", -1_000, "food", "market", "2025-01-10"),
                    row("previous-february", -2_000, "food", "market", "2025-02-10"),
                    row("previous-in", -10_000, "food", "market", "2025-03-15"),
                    row("previous-out", -20_000, "food", "market", "2025-03-16"),
                    row("future", -30_000, "food", "market", "2026-12-28"),
                ),
                CountingRecordSet(
                    listOf(
                        record("category", "salary", json = """{"cat_group":"income"}"""),
                        record("category", "food", json = """{"cat_group":"living"}"""),
                    ),
                    listOf(record("category_group", "income", json = """{"is_income":true}""")),
                    listOf(record("payee", "toSavings", json = """{"transfer_acct":"savings"}""")),
                    listOf(record("account", "checking", json = "{}"), record("account", "savings", json = "{}")),
                ),
                emptyMap(),
                "USD",
                emptyList(),
                MonthStart(1, previousWorkingDay = false),
            )
        val names =
            RecordNames(
                categories = mapOf("food" to "Food", "salary" to "Salary"),
                payees = mapOf("market" to "Market"),
                accounts = emptyMap(),
                fallbacks =
                    RecordNameFallbacks(
                        "Uncategorized",
                        "Deleted category",
                        "No payee",
                        "Deleted payee",
                        "No account",
                        "Deleted account",
                    ),
            )

        val figures = counting.yearReviewFigures(2026, "2026-03-15", names)

        assertEquals(100_000, figures.incomeMinor)
        assertEquals(13_000, figures.spendingMinor)
        assertEquals(2, figures.purchaseCount)
        assertEquals(13_000, figures.months.single { it.month == 3 }.spendingMinor)
        assertEquals(listOf(YearReviewCategory("food", "Food", 13_000)), figures.categories)
        assertEquals("Market", figures.biggestPurchase?.payee)
        assertEquals(12_000, figures.biggestPurchase?.amountMinor)
        assertEquals(YearReviewBusiestDay("2026-03-04", 13_000, 2), figures.busiestDay)
        assertEquals(YearReviewComparison(13_000), figures.previousYear)
    }

    @Test
    fun splitTransactionsAreOnePurchaseAndUseTheirCombinedAmount() {
        val counting =
            appCounting(
                listOf(
                    row("split-food", -6_000, "food", "market", parentId = "split"),
                    row("split-dining", -4_000, "dining", "market", parentId = "split"),
                    row("single", -8_000, "food", "market"),
                ),
                CountingRecordSet(
                    listOf(
                        record("category", "food", json = """{"cat_group":"living"}"""),
                        record("category", "dining", json = """{"cat_group":"living"}"""),
                    ),
                    emptyList(),
                    emptyList(),
                    listOf(record("account", "checking", json = "{}")),
                ),
                emptyMap(),
                "USD",
                emptyList(),
                MonthStart(1, previousWorkingDay = false),
            )
        val names =
            RecordNames(
                categories = mapOf("food" to "Food", "dining" to "Dining"),
                payees = mapOf("market" to "Market"),
                accounts = emptyMap(),
                fallbacks =
                    RecordNameFallbacks(
                        "Uncategorized",
                        "Deleted category",
                        "No payee",
                        "Deleted payee",
                        "No account",
                        "Deleted account",
                    ),
            )

        val figures = counting.yearReviewFigures(2026, "2026-12-31", names)

        assertEquals(2, figures.purchaseCount)
        assertEquals(10_000, figures.biggestPurchase?.amountMinor)
        assertEquals(listOf("split", "single"), figures.largestPurchases.map { it.id })
        assertTrue(figures.biggestPurchase?.multipleCategories == true)
        assertEquals(2, figures.busiestDay?.purchaseCount)
        assertEquals(18_000, figures.busiestDay?.amountMinor)
    }

    @Test
    fun purchasesAreCountedByWeekdayFromMondayAndTheEarliestTiedDayLeads() {
        val figures =
            figures(
                row("monday", -1_000, "food", "market", "2026-03-02"),
                row("sunday", -1_000, "food", "market", "2026-03-08"),
                row("second-sunday", -1_000, "food", "market", "2026-03-15"),
                row("second-monday", -1_000, "food", "market", "2026-03-09"),
                row("refund", 500, "food", "market", "2026-03-11"),
            )

        assertEquals(listOf(2, 0, 0, 0, 0, 0, 2), figures.weekdayPurchaseCounts)
        assertEquals(1, figures.mostTransactionsWeekday)
        assertEquals(2, figures.mostTransactionsWeekdayCount)
    }

    @Test
    fun aRefundLargerThanThePurchaseDropsTheCategoryAndThatDaysSpendingButNotTheDayOfPurchase() {
        val figures =
            figures(
                row("bought", -1_000, "food", "market", "2026-04-02"),
                row("refunded", 3_000, "food", "market", "2026-04-02"),
                row("rent", -5_000, "home", "market", "2026-05-01"),
            )

        assertEquals(3_000, figures.spendingMinor)
        assertEquals(listOf("home"), figures.categories.map { it.id })
        assertEquals("2026-05-01", figures.mostExpensiveDay?.date)
        assertEquals(2, figures.purchaseDayCount)
    }

    @Test
    fun aTransferBetweenBudgetAccountsIsNotSpendingAndOneLeavingTheBudgetIsNotAPurchase() {
        val figures =
            figures(
                row("moved", -20_000, payee = "toSavings"),
                row("invested", -4_000, "food", "toBrokerage"),
                row("bought", -1_000, "food", "market"),
            )

        assertEquals(5_000, figures.spendingMinor)
        assertEquals(1, figures.purchaseCount)
        assertEquals(1_000, figures.biggestPurchase?.amountMinor)
        assertEquals(listOf("market"), figures.payees.map { it.id })
    }

    @Test
    fun aPartialYearStopsAtTodayAndALeapDayComparesThroughTheTwentyEighthOfFebruary() {
        val figures =
            figures(
                row("january", -1_000, "food", "market", "2027-01-05"),
                row("february", -2_000, "food", "market", "2027-02-28"),
                row("leap", -3_000, "food", "market", "2028-02-29"),
                row("later", -9_000, "food", "market", "2028-03-01"),
                year = 2028,
                today = "2028-02-29",
            )

        assertEquals("2028-02-29", figures.throughDate)
        assertEquals(3_000, figures.spendingMinor)
        assertEquals(YearReviewComparison(3_000), figures.previousYear)
    }

    @Test
    fun noComparisonWhenTheEarlierYearOnlyHasDecember() {
        val figures =
            figures(
                row("earlier", -1_000, "food", "market", "2025-12-20"),
                row("now", -2_000, "food", "market", "2026-01-05"),
                today = "2026-12-28",
            )

        assertNull(figures.previousYear)
    }

    @Test
    fun noComparisonWhenAMonthOfTheEarlierPeriodHasNothingCounted() {
        val figures =
            figures(
                row("january", -1_000, "food", "market", "2025-01-10"),
                row("march", -1_000, "food", "market", "2025-03-10"),
                today = "2026-03-15",
            )

        assertNull(figures.previousYear)
    }

    @Test
    fun theLastComparedMonthCountsAsCoveredByActivityAfterTheSameDate() {
        val figures =
            figures(
                row("january", -1_000, "food", "market", "2025-01-10"),
                row("late-february", -4_000, "food", "market", "2025-02-20"),
                today = "2026-02-02",
            )

        assertEquals(YearReviewComparison(1_000), figures.previousYear)
    }

    @Test
    fun aLoanPaidOffAndClosedThisYearKeepsItsChangeAndAddsUpToNetWorth() {
        val figures = figuresWithClosedLoan(today = "2026-06-30", paidOn = "2026-03-01")

        assertEquals(
            listOf(YearReviewAccountClassChange(AccountClass.DEBT, 5_000)),
            figures.accountClassChanges,
        )
        assertEquals(5_000L, figures.netWorthChangeMinor)
        assertEquals(5_000L, figures.debtBalanceReductionMinor)
    }

    @Test
    fun aLoanClosedBeforeTheYearIsNotListed() {
        val figures = figuresWithClosedLoan(today = "2026-06-30", paidOn = "2025-11-01")

        assertEquals(emptyList(), figures.accountClassChanges)
        assertNull(figures.debtBalanceReductionMinor)
    }

    @Test
    fun anOldLoanAddedDuringTheYearShowsOnlyWhatWasPaidOff() {
        val figures =
            figuresWithBalances(
                row("owed", -200_000, payee = "start", date = "2026-05-01").copy(accountId = "loan"),
                row("payment", -10_000, payee = "toLoan", date = "2026-06-01"),
                row("paid", 10_000, payee = "toChecking", date = "2026-06-01").copy(accountId = "loan"),
            )

        assertEquals(10_000L, figures.change(AccountClass.DEBT))
        assertEquals(0L, figures.netWorthChangeMinor)
        assertEquals(10_000L, figures.debtBalanceReductionMinor)
    }

    @Test
    fun aLoanDrawnAsATransferDuringTheYearIsNewDebt() {
        val figures =
            figuresWithBalances(
                row("drawn", -30_000, payee = "toChecking", date = "2026-05-01").copy(accountId = "loan"),
                row("received", 30_000, payee = "toLoan", date = "2026-05-01"),
            )

        assertEquals(-30_000L, figures.change(AccountClass.DEBT))
        assertEquals(0L, figures.netWorthChangeMinor)
        assertNull(figures.debtBalanceReductionMinor)
    }

    /** A starting balance says nothing about when the money was borrowed, so it is always taken as already owed. */
    @Test
    fun aLoanEnteredOnlyAsAStartingBalanceIsTakenAsAlreadyOwed() {
        val figures = figuresWithBalances(row("owed", -30_000, payee = "start", date = "2026-05-01").copy(accountId = "loan"))

        assertEquals(0L, figures.change(AccountClass.DEBT))
        assertEquals(0L, figures.netWorthChangeMinor)
    }

    @Test
    fun anAccountAddedInAnEarlierYearCountsItsWholeChange() {
        val figures =
            figuresWithBalances(
                row("owed", -200_000, payee = "start", date = "2025-05-01").copy(accountId = "loan"),
                row("payment", -10_000, payee = "toLoan", date = "2026-06-01"),
                row("paid", 10_000, payee = "toChecking", date = "2026-06-01").copy(accountId = "loan"),
            )

        assertEquals(10_000L, figures.change(AccountClass.DEBT))
        assertEquals(0L, figures.netWorthChangeMinor)
    }

    @Test
    fun anInvestmentAccountAddedDuringTheYearShowsOnlyWhatItGained() {
        val figures =
            figuresWithBalances(
                row("held", 500_000, payee = "start", date = "2026-05-01").copy(accountId = "brokerage"),
                row("gain", 20_000, date = "2026-09-01").copy(accountId = "brokerage"),
            )

        assertEquals(20_000L, figures.change(AccountClass.INVESTMENT))
        assertEquals(20_000L, figures.netWorthChangeMinor)
    }

    @Test
    fun theBudgetShareComparesOnlyMonthsWithBothABudgetAndSpending() {
        val performance = yearReviewBudgetPerformance(mapOf(1 to 10_000L, 3 to 10_000L), listOf(0L, 3_000L, 4_000L))

        assertEquals(YearReviewBudgetPerformance(10_000, 4_000, 1), performance)
        assertNull(yearReviewBudgetPerformance(mapOf(1 to 10_000L), listOf(0L)))
    }

    @Test
    fun cardDebtThatGrowingSavingsHideStillHasItsOwnChange() {
        val figures = figuresWithCards(row("saved", 500_000), card("bought", -30_000))

        assertEquals(470_000L, figures.netWorthChangeMinor)
        assertEquals(YearReviewCardChange(-30_000, 30_000), figures.cardChange)
    }

    @Test
    fun aCardPaidOffOwesLess() {
        val figures = figuresWithCards(card("owed", -20_000, "2025-10-01"), card("paid", 20_000))

        assertEquals(YearReviewCardChange(20_000, -20_000), figures.cardChange)
    }

    @Test
    fun aCardInCreditIsNotDebt() {
        val change = figuresWithCards(card("refund", 5_000)).cardChange

        assertEquals(YearReviewCardChange(5_000, 0), change)
        assertEquals(false, change?.let(::yearReviewCardReadsAsDebt))
    }

    @Test
    fun aCardClassedAsDebtIsCountedWithTheLoansOnly() {
        val figures = figuresWithCards(card("bought", -30_000), cardKind = AccountKind.LOAN)

        assertEquals(YearReviewCardChange(0, 0), figures.cardChange)
        assertEquals(-30_000L, figures.change(AccountClass.DEBT))
    }

    @Test
    fun aCardAddedDuringTheYearShowsOnlyWhatWasSpentSince() {
        val figures =
            figuresWithCards(card("opening", -40_000, "2026-05-01", "start"), card("bought", -1_000, "2026-06-01"))

        assertEquals(YearReviewCardChange(-1_000, 1_000), figures.cardChange)
    }

    @Test
    fun payingALoanDownIsNotCalledOwingLessWhenCardDebtRoseAsMuch() {
        val owed = card("owed", -50_000, "2025-10-01").copy(accountId = "loan")
        val paid = card("paid", 10_000).copy(accountId = "loan")

        assertNull(figuresWithCards(owed, paid, card("bought", -10_000)).debtBalanceReductionMinor)
        assertEquals(10_000L, figuresWithCards(owed, paid, card("bought", -9_999)).debtBalanceReductionMinor)
    }

    @Test
    fun cardDebtGrewOnlyWhenTheCardsOweMoreThanBefore() {
        assertEquals(true, figuresWithCards(card("bought", -30_000)).cardDebtGrew)
        assertEquals(false, figuresWithCards(card("owed", -20_000, "2025-10-01"), card("paid", 20_000)).cardDebtGrew)
        assertEquals(false, figuresWithCards(row("saved", 500_000)).cardDebtGrew)
    }

    @Test
    fun aCardClassedAsDebtStillCountsAsCardDebt() {
        val figures = figuresWithCards(card("bought", -30_000), cardKind = AccountKind.LOAN)

        assertEquals(true, figures.cardDebtGrew)
    }

    @Test
    fun aNewLoanIsNotCardDebt() {
        val borrowed = row("borrowed", -900_000, date = "2026-02-01").copy(accountId = "loan")

        assertEquals(false, figuresWithCards(borrowed).cardDebtGrew)
    }

    private fun YearReviewFigures.change(accountClass: AccountClass): Long? =
        accountClassChanges.singleOrNull { it.accountClass == accountClass }?.changeMinor

    private fun figuresWithBalances(vararg rows: SearchableBudgetTransaction): YearReviewFigures =
        appCounting(
            rows.toList(),
            CountingRecordSet(
                emptyList(),
                emptyList(),
                listOf(
                    record("payee", "start", json = """{"name":"Starting Balance"}"""),
                    record("payee", "toLoan", json = """{"transfer_acct":"loan"}"""),
                    record("payee", "toChecking", json = """{"transfer_acct":"checking"}"""),
                ),
                listOf(
                    record("account", "checking", json = "{}"),
                    record("account", "loan", json = """{"offbudget":true}"""),
                    record("account", "brokerage", json = """{"offbudget":true}"""),
                ),
            ),
            emptyMap(),
            "USD",
            emptyList(),
            MonthStart(1, previousWorkingDay = false),
            CountingSetup(CountingOptions(), mapOf("loan" to AccountKind.LOAN, "brokerage" to AccountKind.INVESTMENT), emptyMap()),
        ).yearReviewFigures(
            2026,
            "2026-12-31",
            RecordNames(
                categories = emptyMap(),
                payees = emptyMap(),
                accounts = emptyMap(),
                fallbacks =
                    RecordNameFallbacks(
                        "Uncategorized",
                        "Deleted category",
                        "No payee",
                        "Deleted payee",
                        "No account",
                        "Deleted account",
                    ),
            ),
        )

    private fun figuresWithCards(
        vararg rows: SearchableBudgetTransaction,
        cardKind: AccountKind = AccountKind.CREDIT_CARD,
    ): YearReviewFigures =
        appCounting(
            rows.toList(),
            CountingRecordSet(
                emptyList(),
                emptyList(),
                listOf(record("payee", "start", json = """{"name":"Starting Balance"}""")),
                listOf(
                    record("account", "checking", json = "{}"),
                    record("account", "card", json = "{}"),
                    record("account", "loan", json = """{"offbudget":true}"""),
                ),
            ),
            emptyMap(),
            "USD",
            emptyList(),
            MonthStart(1, previousWorkingDay = false),
            CountingSetup(CountingOptions(), mapOf("card" to cardKind, "loan" to AccountKind.LOAN), emptyMap()),
        ).yearReviewFigures(
            2026,
            "2026-12-31",
            RecordNames(
                categories = emptyMap(),
                payees = emptyMap(),
                accounts = emptyMap(),
                fallbacks =
                    RecordNameFallbacks(
                        "Uncategorized",
                        "Deleted category",
                        "No payee",
                        "Deleted payee",
                        "No account",
                        "Deleted account",
                    ),
            ),
            setOf("card"),
        )

    private fun card(
        id: String,
        amount: Long,
        date: String = "2026-03-04",
        payee: String? = null,
    ) = row(id, amount, payee = payee, date = date).copy(accountId = "card")

    private fun figuresWithClosedLoan(
        today: String,
        paidOn: String,
    ): YearReviewFigures =
        appCounting(
            listOf(
                row("owed", -5_000, date = "2025-10-01").copy(accountId = "loan"),
                row("paid", 5_000, date = paidOn).copy(accountId = "loan"),
            ),
            CountingRecordSet(
                emptyList(),
                emptyList(),
                emptyList(),
                listOf(record("account", "loan", json = """{"offbudget":true,"closed":true}""")),
            ),
            emptyMap(),
            "USD",
            emptyList(),
            MonthStart(1, previousWorkingDay = false),
            CountingSetup(CountingOptions(), mapOf("loan" to AccountKind.LOAN), emptyMap()),
        ).yearReviewFigures(
            2026,
            today,
            RecordNames(
                categories = emptyMap(),
                payees = emptyMap(),
                accounts = emptyMap(),
                fallbacks =
                    RecordNameFallbacks(
                        "Uncategorized",
                        "Deleted category",
                        "No payee",
                        "Deleted payee",
                        "No account",
                        "Deleted account",
                    ),
            ),
        )

    private fun figures(
        vararg rows: SearchableBudgetTransaction,
        year: Int = 2026,
        today: String = "2026-12-31",
    ): YearReviewFigures =
        appCounting(
            rows.toList(),
            CountingRecordSet(
                listOf(
                    record("category", "food", json = """{"cat_group":"living"}"""),
                    record("category", "home", json = """{"cat_group":"living"}"""),
                ),
                emptyList(),
                listOf(
                    record("payee", "toSavings", json = """{"transfer_acct":"savings"}"""),
                    record("payee", "toBrokerage", json = """{"transfer_acct":"brokerage"}"""),
                ),
                listOf(
                    record("account", "checking", json = "{}"),
                    record("account", "savings", json = "{}"),
                    record("account", "brokerage", json = """{"offbudget":true}"""),
                ),
            ),
            emptyMap(),
            "USD",
            emptyList(),
            MonthStart(1, previousWorkingDay = false),
        ).yearReviewFigures(
            year,
            today,
            RecordNames(
                categories = mapOf("food" to "Food", "home" to "Home"),
                payees = mapOf("market" to "Market"),
                accounts = emptyMap(),
                fallbacks =
                    RecordNameFallbacks(
                        "Uncategorized",
                        "Deleted category",
                        "No payee",
                        "Deleted payee",
                        "No account",
                        "Deleted account",
                    ),
            ),
        )

    private fun row(
        id: String,
        amount: Long,
        category: String? = null,
        payee: String? = null,
        date: String = "2026-03-04",
        parentId: String? = null,
    ) = SearchableBudgetTransaction(
        id,
        date,
        "checking",
        category,
        payee,
        amount,
        null,
        null,
        null,
        null,
        null,
        payee != null,
        parentId = parentId,
    )
}
