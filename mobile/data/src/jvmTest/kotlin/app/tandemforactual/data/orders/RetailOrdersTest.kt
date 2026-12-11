package app.tandemforactual.data.orders

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class RetailOrdersTest {
    private fun ordersTest(block: suspend RetailOrders.() -> Unit) =
        runBlocking {
            val db = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                RetailOrders(PlanningStore(db.planningRecordDao(), "budget", PlanningCipher(PlanningCipher.newKey())) { 1_000L }).block()
            } finally {
                db.close()
            }
        }

    private val ship = RetailCharge("A", "2026-11-02", -1_000, listOf(RetailItem("Mug", 1_000)))
    private val order = RetailOrder("A", AMAZON, "2026-11-01", listOf(ship), null, false, emptySet())

    @Test
    fun importingTheSameOrdersAgainChangesNothing() =
        ordersTest {
            val old = order.copy(id = "Old", date = "2024-01-01")
            assertEquals(OrderImportResult(1, 0, 0, 1), import(listOf(order, old), since = "2025-01-01"))
            assertEquals(OrderImportResult(0, 0, 1, 0), import(listOf(order), since = "2025-01-01"))

            val refund = order.copy(charges = listOf(RetailCharge("A/r", "2026-11-20", 500, emptyList())))
            assertEquals(OrderImportResult(0, 1, 1, 0), import(listOf(refund, refund), since = "2025-01-01"))
            assertEquals(listOf(listOf("A", "A/r")), orders().first().map { saved -> saved.charges.map { it.key } })
        }

    @Test
    fun keepsWhatThePersonSetAsideAcrossImports() =
        ordersTest {
            import(listOf(order), since = "2025-01-01")
            setDismissed(order, "A", dismissed = true)
            assertEquals(setOf("A"), orders().first().single().dismissed)
            import(listOf(order.copy(charges = listOf(ship.copy(amountMinor = -1_100)))), since = "2025-01-01")
            assertEquals(setOf("A"), orders().first().single().dismissed)
            setDismissed(order, "A", dismissed = false)
            assertEquals(emptySet(), orders().first().single().dismissed)
            setDismissed(order.copy(id = "Missing"), "Missing", dismissed = true)
            assertEquals(1, orders().first().size)

            delete(orders().first())
            assertTrue(orders().first().isEmpty())
        }

    @Test
    fun keepsAMappingPerRetailer() =
        ordersTest {
            val mapping = OrderColumnMapping("Target", mapOf(OrderField.DATE to "Date", OrderField.TOTAL to "Total"), dayFirst = false)
            save(mapping)
            save(mapping.copy(dayFirst = true))
            assertEquals(listOf(mapping.copy(dayFirst = true)), mappings().first())
        }

    @Test
    fun remembersTheCategoryEachItemWasGiven() =
        ordersTest {
            learn(AMAZON, emptyMap())
            assertEquals(emptyMap(), itemCategories().first())
            learn(AMAZON, mapOf("Mug" to "kitchen", "2 × Tea" to "drinks"))
            learn(AMAZON, mapOf("mug" to "gifts"))
            val amazon = itemCategories().first()
            assertEquals(mapOf("amazon" to mapOf("tea" to "drinks", "mug" to "gifts")), amazon)
            assertEquals(listOf("tea", "mug"), amazon.getValue("amazon").keys.toList())

            learn("Target", (0..MAX_LEARNED).associate { "Item $it" to "c$it" })
            val target = itemCategories().first().getValue("target")
            assertEquals(MAX_LEARNED, target.size)
            assertEquals("item1", target.keys.first())
        }
}
