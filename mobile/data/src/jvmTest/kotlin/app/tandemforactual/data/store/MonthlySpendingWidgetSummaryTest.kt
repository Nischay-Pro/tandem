package app.tandemforactual.data.store

import app.tandemforactual.data.counting.CountedFlows
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.counting.CountingWindow
import app.tandemforactual.data.counting.UncategorizedOutflow
import app.tandemforactual.data.planning.MonthStart
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MonthlySpendingWidgetSummaryTest {
    private val records =
        listOf(
            storedRecord("account", "checking", """{"id":"checking","name":"Checking"}""", "Checking"),
            storedRecord("category", "rent", """{"id":"rent"}""", "Rent"),
            storedRecord("category", "food", """{"id":"food"}""", "Food"),
            storedRecord("category", "fun", """{"id":"fun","hidden":true}""", "Fun"),
            storedRecord("category", "phone", """{"id":"phone"}""", "Phone"),
            storedRecord("transaction", "rent", """{"date":"2026-11-01","account":"checking","category":"rent","amount":-40000}"""),
            storedRecord("transaction", "food", """{"date":"2026-11-10","account":"checking","category":"food","amount":-15000}"""),
            storedRecord("transaction", "fun", """{"date":"2026-11-12","account":"checking","category":"fun","amount":-5000}"""),
            storedRecord("transaction", "phone", """{"date":"2026-11-14","account":"checking","category":"phone","amount":-1000}"""),
            storedRecord("transaction", "stray", """{"date":"2026-11-15","account":"checking","amount":-9000}"""),
            storedRecord("transaction", "late", """{"date":"2026-11-29","account":"checking","category":"food","amount":-2000}"""),
            storedRecord("transaction", "october", """{"date":"2026-10-20","account":"checking","category":"food","amount":-52000}"""),
        )

    private val open = mapOf("selectedBudgetId" to "budget", "selectedBudget" to "Home")

    @Test
    fun theBiggestSpendingCategoriesComeFirst() {
        val flows =
            CountedFlows(
                CountingWindow("2026-11-01", "2026-11-30", soFar = false),
                mapOf("rent" to 40_000L, "food" to 15_000L, "fun" to 5_000L, "phone" to 1_000L, "refund" to -300L, "gone" to 99L),
                emptyMap(),
                0L,
                UncategorizedOutflow(0, 0L),
                emptyMap(),
                approximate = false,
            )
        val names = mapOf("rent" to "Rent", "food" to "Food", "fun" to "Fun", "phone" to "Phone", "refund" to "Refund")
        assertEquals(listOf("Rent", "Food", "Fun"), topSpendingCategories(flows, names).map { it.name })
        assertEquals(40_000L, topSpendingCategories(flows, names).first().spentMinor)
    }

    @Test
    fun thisMonthSoFarIsComparedWithLastMonthThroughTheSameDay() =
        withStoredBudget(records) { repository ->
            val summary = monthlySpendingWidgetSummary(repository, open, "2026-11-28", ACTUAL_PLAN)!!
            assertEquals(61_000L, summary.spentMinor, "uncategorized and later rows don't count")
            assertEquals(52_000L, summary.lastMonthSpentMinor)
            assertEquals(listOf("Rent", "Food", "Fun"), summary.topCategories.map { it.name })
            val midMonth = monthlySpendingWidgetSummary(repository, open, "2026-11-15", ACTUAL_PLAN)!!
            assertEquals(61_000L, midMonth.spentMinor)
            assertEquals(0L, midMonth.lastMonthSpentMinor, "October's spending came after the 15th")
            val early = monthlySpendingWidgetSummary(repository, open, "2026-09-02", ACTUAL_PLAN)!!
            assertNull(early.spentMinor)
            assertNull(early.lastMonthSpentMinor)
            assertTrue(early.topCategories.isEmpty())
            val first = monthlySpendingWidgetSummary(repository, open, "2026-10-25", ACTUAL_PLAN)!!
            assertEquals(52_000L, first.spentMinor)
            assertNull(first.lastMonthSpentMinor, "nothing to compare before the first transaction")
            assertTrue(
                monthlySpendingWidgetSummary(
                    repository,
                    open + ("privacyModeEnabled" to "true"),
                    "2026-11-28",
                    ACTUAL_PLAN,
                )!!.amountsHidden,
            )
            assertNull(monthlySpendingWidgetSummary(repository, emptyMap(), "2026-11-28", ACTUAL_PLAN))
        }

    @Test
    fun theSwitchesAndMonthStartApply() =
        withStoredBudget(records) { repository ->
            val plan = ACTUAL_PLAN.copy(options = CountingOptions(hiddenCategoriesInSpending = false), monthStart = MonthStart(11, false))
            val summary = monthlySpendingWidgetSummary(repository, open, "2026-11-28", plan)!!
            assertEquals(1_000L, summary.spentMinor, "from the 11th, without the hidden category")
            assertEquals(52_000L, summary.lastMonthSpentMinor, "through the 18th day of each period, as Spending trends compares")
            assertEquals(listOf("Phone"), summary.topCategories.map { it.name })
        }
}
