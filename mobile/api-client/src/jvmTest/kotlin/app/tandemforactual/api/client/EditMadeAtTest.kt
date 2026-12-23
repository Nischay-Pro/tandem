package app.tandemforactual.api.client

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive

class EditMadeAtTest {
    private val server = FakeActualServer()
    private val start = System.currentTimeMillis() - 5 * HOUR
    private var phoneTime = start
    private var tabletTime = start

    private suspend fun signedIn(
        name: String,
        now: () -> Long,
    ) = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { "2026-11-21" }, now = now).also {
        it.signInWithPassword("https://budget.example", "test", name)
        it.budget("group").sync()
    }

    private suspend fun TandemApiClient.category(name: String) =
        budget("group")
            .snapshot("2026-11-21")
            .records
            .first { it.type == "category" && it.body["name"] == JsonPrimitive(name) }
            .id

    private suspend fun TandemApiClient.assign(
        category: String,
        amount: Long,
        operation: String,
    ) = setBudgetCategoryAmount("group", category, "2026-11", amount, null, operation)

    private suspend fun TandemApiClient.assigned(category: String) = budgetMonthCopy("group", "2026-12", null)[category]

    @Test
    fun anEditMadeBeforeAnotherDevicesChangeIsRefusedUntilItsMadeAgain(): Unit =
        runBlocking {
            val phone = signedIn("Phone") { phoneTime }
            val tablet = signedIn("Tablet") { tabletTime }
            val groceries = phone.category("Groceries")
            tabletTime = start + 2 * HOUR
            tablet.assign(groceries, 30_000, "tablet")

            phoneTime = start + 3 * HOUR
            val refused = assertFailsWith<TandemApiException> { madeAt(start + HOUR) { phone.assign(groceries, 20_000, "phone") } }
            assertEquals("changed_on_another_device", refused.errorCode)
            assertEquals(422, refused.httpStatus)
            assertEquals(30_000L, phone.assigned(groceries))

            madeAt(phoneTime) { phone.assign(groceries, 20_000, "phone") }
            assertEquals(20_000L, phone.assigned(groceries))
            assertEquals(0, phone.unsentBudgetChanges("group", null))
            phone.close()
            tablet.close()
        }

    @Test
    fun aChangeAlreadyOnScreenIsReplacedEvenWhenItsClockRanAhead(): Unit =
        runBlocking {
            val phone = signedIn("Phone") { phoneTime }
            val tablet = signedIn("Tablet") { tabletTime }
            val groceries = phone.category("Groceries")
            tabletTime = start + 2 * MINUTE
            tablet.assign(groceries, 30_000, "tablet")
            phoneTime = start + MINUTE
            phone.budget("group").sync()

            madeAt(phoneTime + 1) { phone.assign(groceries, 20_000, "phone") }
            assertEquals(20_000L, phone.assigned(groceries))
            phone.close()
            tablet.close()
        }

    @Test
    fun anEditWithoutATimeIsNeverCompared(): Unit =
        runBlocking {
            val phone = signedIn("Phone") { phoneTime }
            val tablet = signedIn("Tablet") { tabletTime }
            val groceries = phone.category("Groceries")
            tabletTime = start + HOUR
            tablet.assign(groceries, 30_000, "tablet")
            phoneTime = start + 2 * HOUR
            madeAt(null) { phone.assign(groceries, 20_000, "phone") }
            assertEquals(20_000L, phone.assigned(groceries))
            phone.close()
            tablet.close()
        }

    private companion object {
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
    }
}
