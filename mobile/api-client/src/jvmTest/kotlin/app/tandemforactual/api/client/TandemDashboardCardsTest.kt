package app.tandemforactual.api.client

import app.tandemforactual.data.store.FormulaCardDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive

class TandemDashboardCardsTest {
    @Test
    fun formulaCardsAreAddedEditedRemovedAndBroughtBack(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { "2026-11-21" })
            client.signInWithPassword("https://budget.example", "test", "Phone")
            val budget = client.budget("group")
            budget.sync()
            val page =
                budget
                    .snapshot("2026-11-21")
                    .records
                    .first { it.type == "dashboard-page" }
                    .id
            val id = client.addBudgetFormulaCard("group", page, FormulaCardDraft("Spent", "=1", emptyList()), null)

            suspend fun meta() =
                budget
                    .snapshot("2026-11-21")
                    .records
                    .firstOrNull { it.type == "dashboard-card" && it.id == id }
                    ?.body
                    ?.get("meta")

            assertEquals(JsonPrimitive("""{"name":"Spent","formula":"=1","queries":{}}"""), meta())
            val previous = client.saveBudgetFormulaCard("group", id, FormulaCardDraft("", "=2", emptyList()), null)
            assertEquals(JsonPrimitive("""{"formula":"=2","queries":{}}"""), meta())
            client.restoreBudgetDashboardCardMeta("group", id, previous, null)
            assertEquals(JsonPrimitive(previous), meta())
            client.deleteBudgetDashboardCard("group", id, null)
            assertNull(meta())
            client.restoreBudgetDashboardCard("group", id, null)
            assertEquals(JsonPrimitive(previous), meta())
            assertFailsWith<TandemApiException> { client.restoreBudgetDashboardCard("group", id, null) }
        }
}
