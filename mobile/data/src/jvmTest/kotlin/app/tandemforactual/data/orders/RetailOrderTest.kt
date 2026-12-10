package app.tandemforactual.data.orders

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

class RetailOrderTest {
    private val mug = RetailItem("Mug", 1_200)
    private val shipment = RetailCharge("111-1", "2026-11-02", -1_299, listOf(mug, RetailItem("Spoon", 99)))
    private val refund = RetailCharge("111-1/r", "2026-11-20", 1_200, emptyList())
    private val order = RetailOrder("111-1", "Amazon", "2026-11-01", listOf(shipment, refund), "1234", false, setOf("111-1/r"))

    @Test
    fun keepsOrdersAsJson() {
        assertEquals(order, RetailOrder.fromJson(order.toJson()))
        val bare = order.copy(cardDigits = null, splitPayment = true, dismissed = emptySet())
        assertEquals(bare, RetailOrder.fromJson(bare.toJson()))
        assertEquals("amazon:111-1", order.recordId)
        assertTrue(refund.refund)
        assertFalse(shipment.refund)
    }

    @Test
    fun leavesOutWhatItCannotRead() {
        assertNull(RetailOrder.fromJson(JsonObject(emptyMap())))
        assertNull(RetailOrder.fromJson(json("""{"id":"1"}""")))
        assertNull(RetailOrder.fromJson(json("""{"id":"1","retailer":"Shop"}""")))
        assertNull(RetailOrder.fromJson(json("""{"id":null,"retailer":"Shop","date":"2026-11-01"}""")))
        val partial =
            RetailOrder.fromJson(
                json(
                    """{"id":"1","retailer":"Shop","date":"2026-11-01","charges":[
                    {"date":"2026-11-01","amount":-1},{"key":"1","amount":-1},{"key":"1","date":"2026-11-01"},5,
                    {"key":"1","date":"2026-11-01","amount":-100,"items":[["Tea",100],["Bad"],[1,2],"x"]}],
                    "dismissed":[{},"1"],"splitPayment":"yes"}""",
                ),
            )
        assertEquals(
            RetailOrder(
                "1",
                "Shop",
                "2026-11-01",
                listOf(RetailCharge("1", "2026-11-01", -100, listOf(RetailItem("Tea", 100)))),
                null,
                false,
                setOf("1"),
            ),
            partial,
        )
    }

    @Test
    fun aLaterExportReplacesChargesOfTheSameKind() {
        val kept = RetailOrder("9", "Shop", "2026-11-01", listOf(shipment.copy(key = "9")), null, false, setOf("9"))
        val refunds = RetailOrder("9", "Shop", "2026-11-25", listOf(refund.copy(key = "9/r")), "4321", true, emptySet())
        val withRefund = kept.mergedWith(refunds)
        assertEquals(listOf("9", "9/r"), withRefund.charges.map { it.key })
        assertEquals("2026-11-01", withRefund.date)
        assertEquals("4321", withRefund.cardDigits)
        assertTrue(withRefund.splitPayment)
        assertEquals(setOf("9"), withRefund.dismissed)

        val reshipped =
            RetailOrder("9", "Shop", "2026-10-30", listOf(shipment.copy(key = "9", amountMinor = -500)), null, false, emptySet())
        val merged = withRefund.mergedWith(reshipped)
        assertEquals(listOf(-500L, 1_200L), merged.charges.map { it.amountMinor })
        assertEquals("2026-10-30", merged.date)
        assertEquals("4321", merged.cardDigits)
    }

    @Test
    fun keysChargesTheSameWayEveryTime() {
        val charges =
            orderCharges(
                "A 1#2",
                listOf(
                    Triple("2026-11-03", -300L, emptyList()),
                    Triple("2026-11-01", -200L, emptyList()),
                    Triple("2026-11-09", 100L, emptyList()),
                    Triple("2026-11-01", -100L, emptyList()),
                    Triple("2026-11-08", 50L, emptyList()),
                ),
            )
        assertEquals(listOf("A-1-2", "A-1-2/2", "A-1-2/3", "A-1-2/r", "A-1-2/r2"), charges.map { it.key })
        assertEquals(listOf(-200L, -100L, -300L, 50L, 100L), charges.map { it.amountMinor })
        assertEquals("costcowholesale", retailerKey("Costco Wholesale"))
    }

    private fun json(text: String) = Json.parseToJsonElement(text).jsonObject
}
