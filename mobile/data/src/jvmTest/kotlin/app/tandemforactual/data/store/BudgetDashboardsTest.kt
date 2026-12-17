package app.tandemforactual.data.store

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class BudgetDashboardsTest {
    @Test
    fun pagesHoldTheirCardsInLayoutOrderWithNamesAndText() =
        withRepository { repository ->
            load(
                repository,
                page("p2", "Trips"),
                page("p1", "Main"),
                card("worth", "p1", "net-worth-card", y = 2, meta = """{"name":"Everything"}"""),
                card("note", "p1", "markdown-card", y = 0, x = 4, meta = """{"content":"# Hello"}"""),
                card("flow", "p1", "cash-flow-card", y = 0, x = 0, meta = """{"name":""}"""),
                card("lost", "gone", "sankey-card", y = 9, meta = "not json"),
                card("trip", "p2", "spending-card", meta = null),
                card("sum", "p2", "formula-card", y = 1, meta = """{"formula":"=1"}"""),
                card("total", "p2", "summary-card", y = 2, meta = """{"name":""}"""),
                card("plan", "p2", "budget-analysis-card", y = 3, meta = null),
                card("days", "p2", "calendar-card", y = 4, meta = null),
                card("age", "p2", "age-of-money-card", y = 5, meta = """{"granularity":"weekly"}"""),
                card("free", "p2", "crossover-card", y = 6, meta = """{"safeWithdrawalRate":0.03}"""),
                card("ahead", "p2", "balance-forecast-card", y = 7, meta = """{"granularity":"Daily"}"""),
            )
            val pages = repository.readDashboards("budget")
            assertEquals(listOf("Main", "Trips"), pages.map { it.name })
            val main = pages.first().cards
            assertEquals(listOf("flow", "note", "worth", "lost"), main.map { it.id })
            assertEquals(listOf("Cash flow", "Text", "Everything", "Sankey"), main.map { it.title })
            assertEquals(15, main.last().sankey?.topN)
            assertNull(main.first().sankey)
            assertEquals("# Hello", main[1].text)
            assertNull(main[0].text)
            assertEquals(6L, main[0].width)
            val trips = pages[1].cards
            assertEquals(
                listOf(
                    "Monthly spending",
                    "Formula",
                    "Summary",
                    "Budget analysis",
                    "Calendar",
                    "Age of Money",
                    "Crossover point",
                    "Balance Forecast",
                ),
                trips.map { it.title },
            )
            assertNull(trips.first().formula)
            assertEquals("=1", trips[1].formula?.formula)
            assertNull(trips[1].summary)
            assertEquals(SummaryKind.SUM, trips[2].summary?.kind)
            assertNull(trips[2].report)
            assertEquals(AgeOfMoneyGranularity.MONTHLY, trips[4].report?.granularity)
            assertEquals(AgeOfMoneyGranularity.WEEKLY, trips[5].report?.granularity)
            assertNull(trips[5].crossover)
            assertEquals(0.03, trips[6].crossover?.safeWithdrawalRate)
            assertNull(trips[6].balanceForecast)
            assertEquals(true, trips[7].balanceForecast?.daily)
        }

    @Test
    fun cardsWithoutPagesGoOnOneDashboard() =
        withRepository { repository ->
            assertEquals(listOf(BudgetDashboardPage("", "Dashboard", emptyList())), repository.readDashboards("budget"))
            load(repository, card("worth", null, "net-worth-card", meta = null), """{"page":"elsewhere"}""")
            val cards = repository.readDashboards("budget").single().cards
            assertEquals(listOf("", "worth"), cards.map { it.id })
            assertEquals(listOf("Card", "Net worth"), cards.map { it.title })
            assertEquals(0L, cards.first().width)
        }

    private fun withRepository(block: suspend (LocalBudgetRepository) -> Unit) =
        runBlocking {
            val database = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                block(LocalBudgetRepository(database) { 1L })
            } finally {
                database.close()
            }
        }

    private suspend fun load(
        repository: LocalBudgetRepository,
        vararg bodies: String,
    ) {
        repository.applyFullSnapshot(
            budgetId = "budget",
            generation = "g",
            cursor = "1",
            expectedCheckpoint = null,
            records =
                bodies.mapIndexed { index, body ->
                    val type = if (body.contains("\"page\"")) "dashboard-card" else "dashboard-page"
                    RemoteBudgetRecord("budget", type, "r$index", "v$index", body, "g")
                },
        )
    }

    private fun page(
        id: String,
        name: String,
    ) = """{"id":"$id","name":"$name"}"""

    private fun card(
        id: String,
        page: String?,
        type: String,
        x: Int = 0,
        y: Int = 0,
        meta: String?,
    ): String {
        val pageJson = page?.let { "\"$it\"" } ?: "null"
        val metaJson = meta?.let { "\"" + it.replace("\"", "\\\"") + "\"" } ?: "null"
        return """{"id":"$id","page":$pageJson,"type":"$type","x":$x,"y":$y,"width":6,"height":2,"meta":$metaJson}"""
    }
}
