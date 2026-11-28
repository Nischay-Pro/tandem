package app.tandemforactual.data.store

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class MonthlySpendingWidgetSummaryTest {
    private val november =
        """{"totalSpent":-61000,"categoryGroups":[{"name":"Living","categories":[""" +
            """{"name":"Rent","spent":-40000},{"name":"Food","spent":-15000},{"name":"Fun","spent":-5000},""" +
            """{"name":"Phone","spent":-1000},{"name":"Refund","spent":300},{"spent":-99}]},"x"]}"""

    @Test
    fun theBiggestSpendingCategoriesComeFirst() {
        assertEquals(listOf("Rent", "Food", "Fun"), topSpendingCategories(november).map { it.name })
        assertEquals(40_000L, topSpendingCategories(november).first().spentMinor)
        assertTrue(topSpendingCategories("not json").isEmpty())
        assertTrue(topSpendingCategories("""{"categoryGroups":[{"categories":["x"]}]}""").isEmpty())
    }

    @Test
    fun thisMonthIsComparedWithLastMonth() =
        runBlocking {
            val database = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val repository = LocalBudgetRepository(database) { 1L }
                repository.applyFullSnapshot(
                    budgetId = "budget",
                    generation = "g",
                    cursor = "1",
                    expectedCheckpoint = null,
                    records =
                        listOf(
                            RemoteBudgetRecord("budget", "budget-month", "2026-11", "r1", november, "g"),
                            RemoteBudgetRecord("budget", "budget-month", "2026-10", "r2", """{"totalSpent":-52000}""", "g"),
                        ),
                )
                val open = mapOf("selectedBudgetId" to "budget", "selectedBudget" to "Home")
                val summary = monthlySpendingWidgetSummary(repository, open, "2026-11-28")!!
                assertEquals(61_000L, summary.spentMinor)
                assertEquals(52_000L, summary.lastMonthSpentMinor)
                assertEquals(3, summary.topCategories.size)
                val early = monthlySpendingWidgetSummary(repository, open, "2026-09-02")!!
                assertNull(early.spentMinor)
                assertTrue(early.topCategories.isEmpty())
                assertTrue(monthlySpendingWidgetSummary(repository, open + ("privacyModeEnabled" to "true"), "2026-11-28")!!.amountsHidden)
                assertNull(monthlySpendingWidgetSummary(repository, emptyMap(), "2026-11-28"))
            } finally {
                database.close()
            }
        }
}
