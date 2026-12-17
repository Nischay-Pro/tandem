package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BudgetPeriodQuestionsTest {
    @Test
    fun periodsCoverMonthsRangesAndYearsUpToToday() {
        assertEquals(QuestionPeriod.Month("2026-11", current = true), questionPeriod(null, TODAY))
        assertEquals(QuestionPeriod.Month("2026-11", current = true), questionPeriod(" this ", TODAY))
        assertEquals(QuestionPeriod.Month("2026-10", current = false), questionPeriod("Last", TODAY))
        assertEquals(QuestionPeriod.Month("2025-12", current = false), questionPeriod("last", "2026-01-04"))
        assertEquals(QuestionPeriod.Month("2025-03", current = false), questionPeriod("2025-03", TODAY))
        assertEquals(QuestionPeriod.Month("2026-11", current = true), questionPeriod("2026-11", TODAY))
        assertEquals(QuestionPeriod.Month("2026-11", current = true), questionPeriod("2027-01", TODAY))
        assertEquals(QuestionPeriod.Month("2026-11", current = true), questionPeriod("someday", TODAY))
        assertEquals(listOf("2026-09", "2026-10", "2026-11"), questionPeriod("last 3 months", TODAY).months)
        assertEquals(6, questionPeriod("last-6", TODAY).months.size)
        assertEquals(listOf("2025-12", "2026-01"), questionPeriod("last-2-month", "2026-01-10").months)
        assertEquals(QuestionPeriod.Month("2026-11", current = true), questionPeriod("last-1", TODAY))
        assertEquals(QuestionPeriod.Month("2026-11", current = true), questionPeriod("last-25", TODAY))
        val thisYear = questionPeriod("year", TODAY) as QuestionPeriod.Year
        assertEquals(2026, thisYear.year)
        assertTrue(thisYear.current)
        assertEquals((1..11).map { "2026-${it.toString().padStart(2, '0')}" }, thisYear.months)
        assertEquals(thisYear, questionPeriod("This year", TODAY))
        assertEquals(thisYear, questionPeriod("2026", TODAY))
        val lastYear = questionPeriod("last year", TODAY) as QuestionPeriod.Year
        assertEquals(QuestionPeriod.Year(2025, current = false, (1..12).map { "2025-${it.toString().padStart(2, '0')}" }), lastYear)
        assertEquals(lastYear, questionPeriod("2025", TODAY))
        assertEquals(QuestionPeriod.Month("2026-11", current = true), questionPeriod("2027", TODAY))
        assertEquals(listOf("2026-08", "2026-09", "2026-10"), monthsBefore("2026-11", 3))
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
            val read = readPeriodMonths(repository, "budget", listOf("2026-10", "2026-11"), counting, "2026-11-30")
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
