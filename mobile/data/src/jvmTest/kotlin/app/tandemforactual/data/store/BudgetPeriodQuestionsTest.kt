package app.tandemforactual.data.store

import app.tandemforactual.data.counting.CategoryBudgetMove
import app.tandemforactual.data.counting.PendingCategoryDeletes
import app.tandemforactual.data.planning.MonthStart
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BudgetPeriodQuestionsTest {
    @Test
    fun periodsCoverMonthsRangesAndYearsUpToToday() {
        assertEquals(QuestionPeriod.Month("2026-11", current = true), questionPeriod(null, TODAY, CALENDAR))
        assertEquals(QuestionPeriod.Month("2026-11", current = true), questionPeriod(" this ", TODAY, CALENDAR))
        assertEquals(QuestionPeriod.Month("2026-10", current = false), questionPeriod("Last", TODAY, CALENDAR))
        assertEquals(QuestionPeriod.Month("2025-12", current = false), questionPeriod("last", "2026-01-04", CALENDAR))
        assertEquals(QuestionPeriod.Month("2025-03", current = false), questionPeriod("2025-03", TODAY, CALENDAR))
        assertEquals(QuestionPeriod.Month("2026-11", current = true), questionPeriod("2026-11", TODAY, CALENDAR))
        assertEquals(QuestionPeriod.Month("2026-11", current = true), questionPeriod("2027-01", TODAY, CALENDAR))
        assertEquals(QuestionPeriod.Month("2026-11", current = true), questionPeriod("someday", TODAY, CALENDAR))
        assertEquals(listOf("2026-09", "2026-10", "2026-11"), questionPeriod("last 3 months", TODAY, CALENDAR).months)
        assertEquals(6, questionPeriod("last-6", TODAY, CALENDAR).months.size)
        assertEquals(listOf("2025-12", "2026-01"), questionPeriod("last-2-month", "2026-01-10", CALENDAR).months)
        assertEquals(QuestionPeriod.Month("2026-11", current = true), questionPeriod("last-1", TODAY, CALENDAR))
        assertEquals(QuestionPeriod.Month("2026-11", current = true), questionPeriod("last-25", TODAY, CALENDAR))
        val thisYear = questionPeriod("year", TODAY, CALENDAR) as QuestionPeriod.Year
        assertEquals(2026, thisYear.year)
        assertTrue(thisYear.current)
        assertEquals((1..11).map { "2026-${it.toString().padStart(2, '0')}" }, thisYear.months)
        assertEquals(thisYear, questionPeriod("This year", TODAY, CALENDAR))
        assertEquals(thisYear, questionPeriod("2026", TODAY, CALENDAR))
        val lastYear = questionPeriod("last year", TODAY, CALENDAR) as QuestionPeriod.Year
        val months2025 = (1..12).map { "2025-${it.toString().padStart(2, '0')}" }
        assertEquals(QuestionPeriod.Year(2025, current = false, months2025, months2025), lastYear)
        assertEquals(lastYear, questionPeriod("2025", TODAY, CALENDAR))
        assertEquals(QuestionPeriod.Month("2026-11", current = true), questionPeriod("2027", TODAY, CALENDAR))
        assertEquals(listOf("2026-08", "2026-09", "2026-10"), monthsBefore("2026-11", 3))
    }

    @Test
    fun thisMonthIsThePeriodHoldingTodayOnEitherSideOfTheStartDay() {
        val payday = MonthStart(25, previousWorkingDay = false)
        assertEquals(QuestionPeriod.Month("2026-11", current = true, budgetMonth = "2026-12"), questionPeriod(null, "2026-12-10", payday))
        assertEquals(QuestionPeriod.Month("2026-12", current = true), questionPeriod("this", "2026-12-25", payday))
        assertEquals(listOf("2026-12"), questionPeriod("2026-12", "2026-12-10", payday).budgetMonths)
        assertEquals(QuestionPeriod.Month("2026-10", current = false), questionPeriod("last", "2026-12-10", payday))
        assertEquals(QuestionPeriod.Month("2026-11", current = false), questionPeriod("last", "2026-12-25", payday))
        val recent = questionPeriod("last 3", "2026-12-10", payday)
        assertEquals(listOf("2026-09", "2026-10", "2026-11"), recent.months)
        assertEquals(listOf("2026-10", "2026-11", "2026-12"), recent.budgetMonths)
        val pulledBack = MonthStart(1, previousWorkingDay = true)
        val turn = questionPeriod("last 3", "2027-12-31", pulledBack)
        assertEquals(listOf("2027-11", "2027-12", "2028-01"), turn.months)
        assertEquals(listOf("2027-10", "2027-11", "2027-12"), turn.budgetMonths)
        val turnOfYear = questionPeriod("year", "2027-12-31", pulledBack)
        assertEquals((1..12).map { "2027-${it.toString().padStart(2, '0')}" } + "2028-01", turnOfYear.months)
        assertEquals((1..12).map { "2027-${it.toString().padStart(2, '0')}" }, turnOfYear.budgetMonths)
        val december = questionPeriod("year", "2026-12-10", payday)
        assertEquals((1..11).map { "2026-${it.toString().padStart(2, '0')}" }, december.months)
        assertEquals((1..12).map { "2026-${it.toString().padStart(2, '0')}" }, december.budgetMonths)
        assertEquals(
            QuestionPeriod.Recent(listOf("2026-11", "2026-12"), listOf("2026-11", "2026-12")),
            questionPeriod("last 2", "2026-12-25", payday),
        )
        assertEquals(QuestionPeriod.Month("2026-12", current = true, budgetMonth = "2027-01"), questionPeriod(null, "2027-01-24", payday))
        assertEquals(QuestionPeriod.Month("2026-11", current = false), questionPeriod("last", "2027-01-24", payday))
        val january = questionPeriod("year", "2027-01-24", payday)
        assertEquals(QuestionPeriod.Year(2027, current = true, listOf("2026-12"), budgetMonths = listOf("2027-01")), january)
        assertEquals(
            QuestionPeriod.Year(2027, current = true, listOf("2027-01"), listOf("2027-01")),
            questionPeriod("year", "2027-01-25", payday),
        )
        val stillDecember = QuestionPeriod.Month("2026-12", current = true, budgetMonth = "2027-01")
        assertEquals(stillDecember, lastQuestionMonth(january, "2027-01-24", payday))
        val last = MonthStart(MonthStart.MAX_DAY, previousWorkingDay = false)
        assertEquals(QuestionPeriod.Month("2028-01", current = true, budgetMonth = "2028-02"), questionPeriod(null, "2028-02-27", last))
        assertEquals(QuestionPeriod.Month("2028-02", current = true), questionPeriod(null, "2028-02-29", last))
    }

    @Test
    fun aRangeAnswersForItsLastMonth() {
        val payday = MonthStart(25, previousWorkingDay = false)
        val current = QuestionPeriod.Month("2026-11", current = true, budgetMonth = "2026-12")
        assertEquals(current, lastQuestionMonth(questionPeriod("last 3", "2026-12-10", payday), "2026-12-10", payday))
        assertEquals(current, lastQuestionMonth(questionPeriod("year", "2026-12-10", payday), "2026-12-10", payday))
        val lastYear = questionPeriod("last year", "2026-12-10", payday)
        assertEquals(QuestionPeriod.Month("2025-12", current = false), lastQuestionMonth(lastYear, "2026-12-10", payday))
        val october = questionPeriod("2026-10", "2026-12-10", payday)
        assertEquals(october, lastQuestionMonth(october, "2026-12-10", payday))
    }

    @Test
    fun monthsKeepExpenseCategoriesOnly() {
        val month = periodMonth("2026-11", NOVEMBER)!!
        assertEquals(50_000L, month.budgetedMinor)
        assertEquals(30_000L, month.spentMinor)
        assertEquals(listOf("dining", "travel", "rent", "nameless"), month.categories.map { it.id })
        assertEquals(PeriodCategory("dining", "Dining", 20_000, 32_000, -12_000), month.categories.first())
        assertEquals("nameless", month.categories.last().name)
        assertNull(periodMonth("2026-11", "not json"))
        assertEquals(PeriodMonth("2026-11", 0, 0, emptyList()), periodMonth("2026-11", """{"categoryGroups":["x",{"categories":["y"]}]}"""))
    }

    @Test
    fun totalsAndAveragesAddUpTheMonthsOnThisDevice() {
        val months = months()
        assertEquals(PeriodTotal(spentMinor = 90_000, budgetedMinor = 150_000, months = 3), periodTotal(months, null))
        assertEquals(PeriodTotal(spentMinor = 62_000, budgetedMinor = 60_000, months = 3), periodTotal(months, "dining"))
        assertEquals(PeriodTotal(spentMinor = 0, budgetedMinor = 0, months = 3), periodTotal(months, "missing"))
        val compared = averageComparison(months.last(), months.dropLast(1), "dining")!!
        assertEquals(AverageComparison(spentMinor = 32_000, averageMinor = 15_000, months = 2), compared)
        assertEquals(17_000L, compared.differenceMinor)
        assertEquals(-30_000L, averageComparison(months.first(), months.drop(1), null)!!.differenceMinor)
        assertNull(averageComparison(months.last(), emptyList(), null))
    }

    @Test
    fun theBiggestCategoriesAndOverspendingAreRanked() {
        val months = months()
        val top = topSpending(months, 2)
        assertEquals(listOf(PeriodSpending("dining", "Dining", 62_000), PeriodSpending("rent", "Rent", 30_000)), top)
        assertEquals(listOf("dining", "rent"), topSpending(months, 10).map { it.id })
        val over = overBudgetCategories(months)
        assertEquals(listOf(PeriodOverBudget("dining", "Dining", 2, 13_000), PeriodOverBudget("rent", "Rent", 1, 500)), over)
        assertTrue(overBudgetCategories(months.take(1)).isEmpty())
        assertEquals("Dining", findPeriodCategory(months, " dining ")!!.name)
        assertEquals("Dining", findPeriodCategory(months, "dining")!!.name)
        assertEquals("Rent", findPeriodCategory(months, "RENT")!!.name)
        assertNull(findPeriodCategory(months, "Holidays"))
    }

    @Test
    fun onlyMonthsSyncedToThisDeviceAreReadWithTheirSpendingCounted() =
        withStoredBudget(
            listOf(
                storedRecord("budget-month", "2026-11", NOVEMBER),
                storedRecord("account", "checking", """{"id":"checking"}"""),
                storedRecord("category", "dining", """{"id":"dining"}"""),
                storedRecord("transaction", "meal", """{"date":"2026-11-05","account":"checking","category":"dining","amount":-25000}"""),
            ),
        ) { repository ->
            val counting = storedCounting(repository, "budget", ACTUAL_PLAN)
            val read =
                readPeriodMonths(repository, "budget", listOf("2026-10", "2026-11"), listOf("2026-10", "2026-11"), counting, "2026-11-30")
            assertEquals(listOf("2026-11"), read.map { it.month })
            assertEquals(25_000L, read.single().spentMinor)
            val dining = read.single().categories.first { it.id == "dining" }
            assertEquals(25_000L to 20_000L, dining.spentMinor to dining.budgetedMinor)
            assertEquals(
                0L,
                read
                    .single()
                    .categories
                    .first { it.id == "travel" }
                    .spentMinor,
            )
        }

    @Test
    fun aQueuedDeleteMovesItsSpendingAndBudgetToTheTransferCategory() =
        withStoredBudget(
            listOf(
                storedRecord("budget-month", "2026-11", NOVEMBER),
                storedRecord("account", "checking", """{"id":"checking"}"""),
                storedRecord("category", "dining", """{"id":"dining"}""", "Dining"),
                storedRecord("category", "rent", """{"id":"rent"}""", "Rent"),
                storedRecord("transaction", "meal", """{"date":"2026-11-05","account":"checking","category":"dining","amount":-25000}"""),
                storedRecord("transaction", "lease", """{"date":"2026-11-01","account":"checking","category":"rent","amount":-30000}"""),
            ),
        ) { repository ->
            val deletes =
                PendingCategoryDeletes(
                    transfers = mapOf("rent" to "dining"),
                    categoryIds = setOf("rent"),
                    budgetMoves = listOf(CategoryBudgetMove(setOf("rent"), "dining")),
                )
            val counting = storedCounting(repository, "budget", ACTUAL_PLAN, deletes)
            val read = readPeriodMonths(repository, "budget", listOf("2026-11"), listOf("2026-11"), counting, "2026-11-30").single()
            val dining = read.categories.first { it.id == "dining" }
            assertEquals(55_000L to 50_000L, dining.spentMinor to dining.budgetedMinor)
            assertNull(read.categories.firstOrNull { it.id == "rent" })
            assertEquals(55_000L to 50_000L, read.spentMinor to read.budgetedMinor)
            assertEquals(mapOf("dining" to "Dining"), counting.categoryNames)
        }

    @Test
    fun aQueuedDeleteTakesItsOverspendingToTheTransferCategory() =
        withStoredBudget(
            listOf(
                storedRecord("budget-month", "2026-11", NOVEMBER),
                storedRecord("category", "dining", """{"id":"dining"}""", "Dining"),
                storedRecord("category", "rent", """{"id":"rent"}""", "Rent"),
            ),
        ) { repository ->
            val deletes =
                PendingCategoryDeletes(
                    transfers = mapOf("dining" to "rent"),
                    categoryIds = setOf("dining"),
                    budgetMoves = listOf(CategoryBudgetMove(setOf("dining"), "rent")),
                )
            val counting = storedCounting(repository, "budget", ACTUAL_PLAN, deletes)
            val read = readPeriodMonths(repository, "budget", listOf("2026-11"), listOf("2026-11"), counting, "2026-11-30")

            assertEquals(listOf(PeriodOverBudget("rent", "Rent", 1, 12_000L)), overBudgetCategories(read))
            assertEquals(
                50_000L,
                read
                    .single()
                    .categories
                    .first { it.id == "rent" }
                    .budgetedMinor,
            )
        }

    @Test
    fun theCurrentPeriodReadsActualsCurrentMonthForItsBudget() =
        withStoredBudget(
            listOf(
                storedRecord("budget-month", "2026-12", NOVEMBER),
                storedRecord("account", "checking", """{"id":"checking"}"""),
                storedRecord("category", "dining", """{"id":"dining"}"""),
                storedRecord("transaction", "meal", """{"date":"2026-12-05","account":"checking","category":"dining","amount":-25000}"""),
            ),
        ) { repository ->
            val plan = ACTUAL_PLAN.copy(monthStart = MonthStart(25, previousWorkingDay = false))
            val period = questionPeriod(null, "2026-12-10", plan.monthStart)
            val read =
                readPeriodMonths(
                    repository,
                    "budget",
                    period.months,
                    period.budgetMonths,
                    storedCounting(repository, "budget", plan),
                    "2026-12-10",
                )
            assertEquals(listOf("2026-11"), read.map { it.month })
            assertEquals(25_000L to 50_000L, read.single().spentMinor to read.single().budgetedMinor)
        }

    @Test
    fun longerListsCountTheirOldestExtraMonthsOnce() =
        withStoredBudget(
            listOf(
                storedRecord("budget-month", "2026-11", NOVEMBER),
                storedRecord("budget-month", "2026-12", NOVEMBER),
                storedRecord("account", "checking", """{"id":"checking"}"""),
                storedRecord("category", "dining", """{"id":"dining"}"""),
                storedRecord("transaction", "early", """{"date":"2026-10-05","account":"checking","category":"dining","amount":-1000}"""),
                storedRecord("transaction", "meal", """{"date":"2026-11-05","account":"checking","category":"dining","amount":-25000}"""),
            ),
        ) { repository ->
            val counting = storedCounting(repository, "budget", ACTUAL_PLAN)
            val budgetsLonger =
                readPeriodMonths(repository, "budget", listOf("2026-11"), listOf("2026-11", "2026-12"), counting, "2026-12-10")
            assertEquals(25_000L to 100_000L, periodTotal(budgetsLonger, null).let { it.spentMinor to it.budgetedMinor })
            assertEquals(listOf(0L, 25_000L), budgetsLonger.map { it.spentMinor })
            val periodsLonger =
                readPeriodMonths(repository, "budget", listOf("2026-10", "2026-11"), listOf("2026-11"), counting, "2026-12-10")
            assertEquals(listOf("2026-10", "2026-11"), periodsLonger.map { it.month })
            assertEquals(26_000L to 50_000L, periodTotal(periodsLonger, null).let { it.spentMinor to it.budgetedMinor })
            assertEquals(0L, periodsLonger.first().categories.sumOf { it.balanceMinor })
            assertEquals(1_000L, periodTotal(periodsLonger.take(1), "dining").spentMinor)
            assertTrue(
                readPeriodMonths(repository, "budget", listOf("2026-09", "2026-10"), listOf("2026-08"), counting, "2026-12-10").isEmpty(),
            )
            assertEquals(
                1,
                readPeriodMonths(repository, "budget", listOf("2026-11"), listOf("2026-10", "2026-11"), counting, "2026-12-10").size,
            )
        }

    private fun months() =
        listOf(
            periodMonth("2026-09", month(spent = 10_000, dining = 10_000, rent = 30_000, rentBalance = 0))!!,
            periodMonth("2026-10", month(spent = 50_000, dining = 20_000, rent = 0, rentBalance = -500, diningBalance = -1_000))!!,
            periodMonth("2026-11", NOVEMBER)!!,
        )

    private fun month(
        spent: Long,
        dining: Long,
        rent: Long,
        rentBalance: Long,
        diningBalance: Long = 0,
    ) = """{"totalBudgeted":50000,"totalSpent":-$spent,"categoryGroups":[{"categories":[""" +
        """{"id":"dining","name":"Dining","budgeted":20000,"spent":-$dining,"balance":$diningBalance},""" +
        """{"id":"rent","name":"Rent","budgeted":30000,"spent":-$rent,"balance":$rentBalance}]}]}"""

    private companion object {
        const val TODAY = "2026-11-26"
        val CALENDAR = MonthStart(1, previousWorkingDay = false)
        const val NOVEMBER =
            """{"totalBudgeted":50000,"totalSpent":-30000,"categoryGroups":[""" +
                """{"name":"Living","categories":[""" +
                """{"id":"dining","name":"Dining","budgeted":20000,"spent":-32000,"balance":-12000},""" +
                """{"id":"travel","name":"Travel","budgeted":0,"spent":500,"balance":500},""" +
                """{"id":"rent","name":"Rent","budgeted":30000,"spent":0,"balance":0},""" +
                """{"id":"salary","name":"Salary","is_income":true},{"name":"No id"},{"id":"nameless"}]},""" +
                """{"name":"Income","is_income":true,"categories":[{"id":"pay","name":"Pay"}]}]}"""
    }
}
