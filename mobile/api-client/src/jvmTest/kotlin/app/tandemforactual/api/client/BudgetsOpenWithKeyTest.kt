package app.tandemforactual.api.client

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

class BudgetsOpenWithKeyTest {
    @Test
    fun onlyABudgetOpenWithItsActualKeyIsListedAndOnlyWhileOpen(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { "2026-11-21" })
            client.signInWithPassword("https://budget.example", "test", "Phone")

            client.budget("group")
            assertEquals(emptySet(), client.budgetsOpenWithKey.value)
            client.budget("locked", "secret")
            assertEquals(setOf("locked"), client.budgetsOpenWithKey.value)

            client.removeBudget("locked")
            assertEquals(emptySet(), client.budgetsOpenWithKey.value)
            client.budget("locked", "secret")
            client.retireBudget("locked")
            assertEquals(emptySet(), client.budgetsOpenWithKey.value)
            client.budget("locked", "secret")
            client.forgetSession()
            assertEquals(emptySet(), client.budgetsOpenWithKey.value)

            client.signInWithPassword("https://budget.example", "test", "Phone")
            client.budget("locked", "secret")
            client.close()
            assertEquals(emptySet(), client.budgetsOpenWithKey.value)
        }
}
