package app.tandemforactual.data.planning

import androidx.room3.Room
import app.tandemforactual.data.counting.Counting
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.counting.CountingWindow
import app.tandemforactual.data.counting.USD
import app.tandemforactual.data.counting.UncategorizedOutflow
import app.tandemforactual.data.counting.account
import app.tandemforactual.data.counting.book
import app.tandemforactual.data.counting.category
import app.tandemforactual.data.counting.tx
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

class HouseholdTest {
    private val sam = HouseholdPerson("p1", "Sam", 50)
    private val alex = HouseholdPerson("p2", "Alex", 50)
    private val household =
        Household(listOf(sam, alex), mapOf("sam-card" to "p1", "alex-card" to "p2", "old" to "p9"), setOf("groceries", "rent"))

    private fun spend(
        id: String,
        account: String,
        category: String?,
        amount: Long,
        date: String = "2026-12-03",
        transfer: String? = null,
        parent: Boolean = false,
    ) = tx(id, amount, category, account, date, transfer, parent)

    @Test
    fun roundTripsThroughJsonAndSkipsWhatItCannotRead() {
        assertEquals(household, Household.fromJson(household.toJson()))
        val odd =
            Json
                .parseToJsonElement(
                    """{"people":[{"id":"p4","share":250},{"name":"No id"},"text"],"accounts":{"a":"p4","b":{}},"sharedCategories":["c",{}]}""",
                ).jsonObject
        assertEquals(Household(listOf(HouseholdPerson("p4", "", 100)), mapOf("a" to "p4"), setOf("c")), Household.fromJson(odd))
        assertEquals(Household(emptyList(), emptyMap(), emptySet()), Household.fromJson(JsonObject(emptyMap())))
        assertEquals("p3", household.nextPersonId())
        assertEquals("p1", Household(listOf(HouseholdPerson("me", "Me", 0)), emptyMap(), emptySet()).nextPersonId())
        assertEquals(sam, household.ownerOf("sam-card"))
        assertNull(household.ownerOf("old"))
        assertNull(household.ownerOf(null))
    }

    @Test
    fun splitsTheMonthByWhosePaidAndSettlesSharedCosts() {
        val records =
            listOf(
                spend("1", "sam-card", "groceries", -9_000),
                spend("2", "alex-card", "groceries", -3_000),
                spend("3", "joint", "rent", -100_000),
                spend("4", "sam-card", "fun", -2_500),
                spend("5", "alex-card", null, -1_000),
                spend("6", "alex-card", null, 5_000),
                spend("7", "alex-card", "salary", 400_000),
                spend("8", "sam-card", "groceries", -7_000, date = "2026-11-30"),
                spend("9", "sam-card", "groceries", -7_000, transfer = "joint"),
                spend("10", "sam-card", "groceries", -7_000, parent = true),
                spend("11", "brokerage", "groceries", -7_000),
                spend("13", "sam-card", "groceries", 1_000),
                spend("14", "yen-card", "groceries", -500),
            )
        val accounts =
            listOf(
                account("sam-card"),
                account("alex-card"),
                account("joint"),
                account("brokerage", offBudget = true),
                account("yen-card", currency = "JPY"),
            )
        val categories = listOf(category("groceries"), category("rent"), category("fun"), category("salary", income = true))
        val december = CountingWindow("2026-12-01", "2026-12-31", soFar = false)
        val counted = Counting.rows(book(records, accounts, categories), december, USD, CountingOptions())
        val month = HouseholdSpending.month(household, counted)
        assertEquals(mapOf("p1" to 10_500L, "p2" to 3_000L, null to 100_000L), month.spentBy)
        assertEquals(mapOf("p1" to 8_000L, "p2" to 3_000L), month.sharedPaidBy)
        assertEquals(100_000L, month.sharedFromJointMinor)
        assertEquals(listOf(Settlement("p2", "p1", 2_500)), month.settlements)
        assertEquals(UncategorizedOutflow(1, 1_000), month.uncategorized)
        assertEquals(mapOf("JPY" to -500L), month.unconverted)
    }

    @Test
    fun settlesByShareAndAmongMorePeople() {
        val jo = HouseholdPerson("p3", "Jo", 0)
        val even = listOf(sam.copy(sharePercent = 0), alex.copy(sharePercent = 0), jo)
        assertEquals(
            listOf(Settlement("p3", "p1", 3_333), Settlement("p2", "p1", 2_333)),
            HouseholdSpending.settle(even, mapOf("p1" to 9_000, "p2" to 1_000)),
        )
        assertEquals(
            listOf(Settlement("p2", "p1", 6_000)),
            HouseholdSpending.settle(listOf(sam.copy(sharePercent = 40), alex.copy(sharePercent = 60)), mapOf("p1" to 10_000)),
        )
        assertEquals(
            listOf(Settlement("p2", "p1", 1_000), Settlement("p2", "p3", 1_000)),
            HouseholdSpending.settle(
                listOf(sam, alex.copy(sharePercent = 100), jo.copy(sharePercent = 0)),
                mapOf(
                    "p1" to 2_000,
                    "p3" to 1_000,
                ),
            ),
        )
        assertEquals(emptyList(), HouseholdSpending.settle(listOf(sam), mapOf("p1" to 5_000)))
        assertEquals(emptyList(), HouseholdSpending.settle(listOf(sam, alex), emptyMap()))
        assertEquals(emptyList(), HouseholdSpending.settle(listOf(sam, alex), mapOf("p1" to 5_000, "p2" to 5_000)))
    }

    @Test
    fun storesTheHouseholdAsOnePlanningRecord(): Unit =
        runBlocking {
            val database = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val store = PlanningStore(database.planningRecordDao(), "b", PlanningCipher(PlanningCipher.newKey())) { 1L }
                assertNull(store.household().first())
                store.save(household)
                assertEquals(household, store.household().first())
                store.deleteHousehold()
                assertNull(store.household().first())
            } finally {
                database.close()
            }
        }
}
