package app.tandemforactual.data.store

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/** The English the app's string resources hold, for tests of text built from them. */
internal val englishWidgetText =
    WidgetSnapshotText(
        budget = "Budget",
        savedThisMonth = "Saved this month",
        spentThisMonth = "Spent this month",
        moreThanLastMonth = { "$it more than this time last month" },
        lessThanLastMonth = { "$it less than this time last month" },
        over = { "$it over" },
        missingRates = { "Leaves out $it until you add a rate" },
    )

class WidgetSnapshotTest {
    private val format = { minor: Long, settings: BudgetDisplaySettings? -> "${settings?.currencySymbol ?: "?"}$minor" }

    @Test
    fun spendingIsComparedWithLastMonth() =
        runBlocking {
            val text = englishWidgetText
            assertEquals("90 more than this time last month", text.compared(610, 520) { "$it" })
            assertEquals("120 less than this time last month", text.compared(400, 520) { "$it" })
            assertEquals("Spent this month", text.compared(400, 400) { "$it" })
            assertEquals("Spent this month", text.compared(400, null) { "$it" })
            assertEquals("Spent this month", text.compared(null, 520) { "$it" })
            assertEquals(-120L, spendingChangeMinor(400, 520))
        }

    private val monthRecords =
        listOf(
            record("budget-month", "2026-11", MONTH),
            record("budget-month", "2026-12", """{"categoryGroups":[]}"""),
            record("budget-settings", "display", DISPLAY),
        )

    private val open = mapOf("selectedBudgetId" to "budget", "selectedBudget" to "Home")

    @Test
    fun aClosedOrHiddenBudgetLeavesOnlyItsName() =
        withStoredBudget(monthRecords.map { it.copy(generation = "g") }) { repository ->
            suspend fun json(preferences: Map<String, String>) =
                widgetSnapshotJson(repository, preferences, "2026-11-26", ACTUAL_PLAN, englishWidgetText, format)
            assertEquals("""{"version":1,"month":"2026-11","state":"none"}""", json(emptyMap()))
            assertEquals(
                """{"version":1,"month":"2026-11","state":"hidden","budgetName":"Home"}""",
                json(open + ("privacyModeEnabled" to "true")),
            )
            assertEquals(
                """{"version":1,"month":"2026-11","state":"locked","budgetName":"Home"}""",
                json(open + ("selectedBudgetEncrypted" to "true")),
            )
        }

    @Test
    fun snapshotHoldsOnlyThisMonthsTotalsAndCategories() =
        withStoredBudget(monthRecords.map { it.copy(generation = "g") }) { repository ->
            assertEquals(
                """{"version":1,"month":"2026-11","state":"ready","budgetName":"Home","readyToAssign":"E-50",""" +
                    """"readyToAssignNegative":true,"spent":"E2500","categories":[{"id":"food","name":"Food","group":"Living",""" +
                    """"amount":"E-1240","text":"E1240 over","overspent":true},{"id":"rent","name":"Rent","group":"Living",""" +
                    """"amount":"E300","text":"E300","overspent":false}]""" +
                    ""","netWorth":{"total":"E0","negative":false,"assets":"E0","debts":"E0"}""" +
                    ""","bills":[],"spending":{"compared":"Spent this month","top":[]},"accounts":[]}""",
                widgetSnapshotJson(repository, open, "2026-11-26", ACTUAL_PLAN, englishWidgetText, format),
            )
            assertEquals(
                """{"version":1,"month":"2026-12","state":"ready","budgetName":"Home","categories":[]""" +
                    ""","netWorth":{"total":"E0","negative":false,"assets":"E0","debts":"E0"}""" +
                    ""","bills":[],"spending":{"compared":"Spent this month","top":[]},"accounts":[]}""",
                widgetSnapshotJson(repository, open, "2026-12-01", ACTUAL_PLAN, englishWidgetText, format),
            )
            assertEquals(
                """{"version":1,"month":"2027-01","state":"ready","budgetName":"Home","categories":[]""" +
                    ""","netWorth":{"total":"E0","negative":false,"assets":"E0","debts":"E0"}""" +
                    ""","bills":[],"spending":{"compared":"Spent this month","top":[]},"accounts":[]}""",
                widgetSnapshotJson(repository, open, "2027-01-01", ACTUAL_PLAN, englishWidgetText, format),
            )
        }

    @Test
    fun snapshotCarriesNetWorthBillsAndSpendingForTheirWidgets() =
        runBlocking {
            val database =
                openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val repository = LocalBudgetRepository(database) { 1L }
                repository.applyFullSnapshot(
                    budgetId = "budget",
                    generation = "generation",
                    cursor = "1",
                    expectedCheckpoint = null,
                    records =
                        listOf(
                            record("budget-month", "2026-11", SPENT_MONTH),
                            record("budget-settings", "display", DISPLAY),
                            record("account", "card", """{"id":"card","name":"Card"}"""),
                            storedRecord("category", "food", """{"id":"food","name":"Food"}""", "Food").copy(generation = "generation"),
                            storedRecord(
                                "transaction",
                                "shop",
                                """{"date":"2026-11-02","account":"card","amount":-700}""",
                            ).copy(generation = "generation"),
                            storedRecord(
                                "transaction",
                                "lunch",
                                """{"date":"2026-11-05","account":"card","category":"food","amount":-1500}""",
                            ).copy(generation = "generation"),
                            storedRecord(
                                "transaction",
                                "dinner",
                                """{"date":"2026-10-05","account":"card","category":"food","amount":-1000}""",
                            ).copy(generation = "generation"),
                            record("schedule", "rent", """{"name":"Rent","next_date":"2026-11-28","amount":-30000}"""),
                            record("schedule", "gym", """{"name":"Gym","next_date":"2026-11-30"}"""),
                        ),
                )
                val json =
                    widgetSnapshotJson(
                        repository,
                        mapOf("selectedBudgetId" to "budget", "selectedBudget" to "Home"),
                        "2026-11-26",
                        ACTUAL_PLAN,
                        englishWidgetText,
                        format,
                    )
                assertTrue(""""netWorth":{"total":"E-3200","negative":true,"assets":"E0","debts":"E3200"}""" in json, json)
                assertTrue(
                    """"bills":[{"id":"rent@2026-11-28","name":"Rent","date":"2026-11-28","amount":"E30000"},""" +
                        """{"id":"gym@2026-11-30","name":"Gym","date":"2026-11-30"}]""" in json,
                    json,
                )
                assertTrue(
                    """"spending":{"spent":"E1500","compared":"E500 more than this time last month",""" +
                        """"top":[{"name":"Food","amount":"E1500"}]}""" in json,
                    json,
                )
                assertTrue(""""accounts":[{"id":"card","name":"Card","balance":"E-3200","negative":true}]""" in json, json)
            } finally {
                database.close()
            }
        }

    @Test
    fun aCurrencyWithoutARateIsNamedUnderNetWorth() =
        withStoredBudget(
            listOf(
                storedRecord("budget-month", "2026-11", SPENT_MONTH),
                storedRecord("budget-settings", "display", DISPLAY),
                storedRecord("account", "card", """{"id":"card","name":"Card"}""", "Card"),
                storedRecord("transaction", "shop", """{"date":"2026-11-02","account":"card","amount":-700}"""),
            ),
        ) { repository ->
            val unrated = ACTUAL_PLAN.copy(accountCurrencies = mapOf("card" to "GBP"))
            val json = widgetSnapshotJson(repository, open, "2026-11-26", unrated, englishWidgetText, format)
            assertTrue(""""debts":"E0","missingRates":"Leaves out GBP until you add a rate"}""" in json, json)
        }

    private fun record(
        type: String,
        id: String,
        json: String,
    ) = RemoteBudgetRecord("budget", type, id, "r-$id", json, "generation")

    private companion object {
        const val DISPLAY = """{"currencyCode":"EUR","currencySymbol":"E","currencyFractionDigits":2}"""
        const val SPENT_MONTH =
            """{"toBudget":0,"totalSpent":-1500,"categoryGroups":[{"name":"Living","categories":[{"name":"Food","spent":-1500}]}]}"""
        const val MONTH =
            """{"toBudget":-50,"totalSpent":-2500,"categoryGroups":[{"id":"living","name":"Living","categories":[""" +
                """{"id":"food","name":"Food","balance":-1240},{"id":"rent","name":"Rent","balance":300}]}]}"""
    }
}
