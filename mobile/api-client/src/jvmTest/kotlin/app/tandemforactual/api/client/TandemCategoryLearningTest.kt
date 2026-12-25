package app.tandemforactual.api.client

import app.tandemforactual.data.actual.createPayee
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class TandemCategoryLearningTest {
    @Test
    fun theBudgetAndAPayeeKeepTheirOwnLearningSwitches(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { "2026-11-21" })
            client.signInWithPassword("https://budget.example", "test", "Phone")
            val bakery = client.edit("group") { it.createPayee("Harbour Bakery") }

            assertTrue(client.budgetLearnsCategories("group", null))
            client.setBudgetLearnsCategories("group", false, null)
            assertFalse(client.budgetLearnsCategories("group", null))

            assertTrue(client.payeeLearnsCategories("group", bakery, null))
            client.setPayeeLearnsCategories("group", bakery, false, null)
            assertFalse(client.payeeLearnsCategories("group", bakery, null))
        }
}
