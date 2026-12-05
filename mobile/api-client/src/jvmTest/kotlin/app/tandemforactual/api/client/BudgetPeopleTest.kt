package app.tandemforactual.api.client

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.runBlocking

class BudgetPeopleTest {
    private val url = "https://budget.example"

    @Test
    fun listsThePeopleActualLetsOpenTheBudgetOwnerFirst(): Unit =
        runBlocking {
            val server = FakeActualServer()
            server.files =
                """
                {"status":"ok","data":[
                  {"fileId":"gone","groupId":"group","deleted":1,"name":"Old",
                   "usersWithAccess":[{"userId":"x","displayName":"Ghost","owner":true}]},
                  {"fileId":"file","groupId":"group","name":"Home","owner":"u2","usersWithAccess":[
                    {"userId":"u1","displayName":"zoe","userName":"zoe@example.com","owner":false},
                    {"userId":"u3","displayName":"","userName":"alex@example.com","owner":false},
                    {"userId":"u2","displayName":"Sam","userName":"sam","owner":true},
                    {"userId":"u2","displayName":"Sam","userName":"sam","owner":true},
                    {"userId":"u4","displayName":" ","userName":""},
                    {"displayName":"No id"},
                    "not a user"
                  ]},
                  {"fileId":"solo","groupId":"solo","name":"Solo"}
                ]}
                """.trimIndent()
            val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { "2026-11-21" })
            assertEquals("sign_in_required", assertFailsWith<TandemApiException> { client.budgetPeople("group") }.errorCode)
            client.signInWithPassword(url, "test", "Phone")
            assertEquals(
                listOf(
                    BudgetPerson("u2", "Sam", owner = true),
                    BudgetPerson("u3", "alex@example.com", owner = false),
                    BudgetPerson("u1", "zoe", owner = false),
                ),
                client.budgetPeople("group"),
            )
            assertEquals(emptyList(), client.budgetPeople("solo"))
            assertEquals(emptyList(), client.budgetPeople("missing"))
        }
}
