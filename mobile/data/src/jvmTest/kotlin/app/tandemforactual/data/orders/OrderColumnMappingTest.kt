package app.tandemforactual.data.orders

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

class OrderColumnMappingTest {
    private val header = listOf("Order Number", "Order Date", "Item", "Price", "Qty", "Order Total", "Payment Method", "Ship Date")

    @Test
    fun guessesEachFieldFromTheHeaderNames() {
        val mapping = guessOrderMapping(header, "Target")
        assertEquals(
            mapOf(
                OrderField.ORDER_ID to "Order Number",
                OrderField.DATE to "Order Date",
                OrderField.ITEM to "Item",
                OrderField.PRICE to "Price",
                OrderField.QUANTITY to "Qty",
                OrderField.TOTAL to "Order Total",
                OrderField.PAYMENT to "Payment Method",
                OrderField.CHARGE_DATE to "Ship Date",
            ),
            mapping.columns,
        )
        assertTrue(mapping.ready)
        assertTrue(mapping.fits(header.reversed()))
        assertFalse(mapping.fits(header.drop(1)))

        val lineTotals = guessOrderMapping(listOf("Date", "Description", "Item Total", "Quantity"), "")
        assertEquals(
            mapOf(OrderField.DATE to "Date", OrderField.ITEM to "Description", OrderField.PRICE to "Item Total"),
            lineTotals.columns,
        )
        assertFalse(lineTotals.ready)
        assertFalse(lineTotals.copy(retailer = "Shop", columns = mapOf(OrderField.DATE to "Date")).ready)
        assertTrue(lineTotals.copy(retailer = "Shop", columns = mapOf(OrderField.DATE to "Date", OrderField.TOTAL to "Total")).ready)
        assertFalse(lineTotals.copy(retailer = "Shop", columns = mapOf(OrderField.ITEM to "Description")).ready)
        assertFalse(lineTotals.copy(columns = emptyMap()).fits(header))
        assertEquals(emptyMap(), guessOrderMapping(listOf("Colour", "Size"), "").columns)
    }

    @Test
    fun keepsMappingsAsJson() {
        val mapping = guessOrderMapping(header, "Target").copy(dayFirst = true)
        assertEquals(mapping, OrderColumnMapping.fromJson(mapping.toJson()))
        assertNull(OrderColumnMapping.fromJson(json("""{"retailer":" "}""")))
        assertNull(OrderColumnMapping.fromJson(json("""{"columns":{}}""")))
        assertEquals(
            OrderColumnMapping("Shop", mapOf(OrderField.DATE to "When"), dayFirst = false),
            OrderColumnMapping.fromJson(json("""{"retailer":"Shop","columns":{"DATE":"When","SIZE":"Size","ITEM":{}}}""")),
        )
    }

    @Test
    fun readsOrdersShipmentsAndRefundsWithTheMapping() {
        val rows =
            readOrderCsv(
                """
                Order Number,Order Date,Item,Price,Qty,Order Total,Payment Method,Ship Date
                T1,11/01/2026,Shirt,10.00,2,32.40,Visa ending 4321,11/02/2026
                T1,11/01/2026,Socks,5.00,1,32.40,Visa ending 4321,11/04/2026
                T2,11/03/2026,Shirt,-10.00,1,,Visa ending 4321,
                T3,11/05/2026,,4.00,1,,Gift card,
                ,11/06/2026,Pen,1.00,1,1.08,,
                bad,someday,Pen,1.00,1,,,
                T4,11/07/2026,Bag,,1,,,
                T5,11/08/2026,Free,0.00,1,,,
                """.trimIndent(),
            )

        val read = parseMappedOrders(rows, guessOrderMapping(rows.first(), "Target"))

        assertEquals(2, read.skippedRows)
        assertEquals(
            listOf(
                RetailOrder(
                    "T1",
                    "Target",
                    "2026-11-01",
                    listOf(
                        RetailCharge("T1", "2026-11-02", -2_592, listOf(RetailItem("2 × Shirt", 2_000))),
                        RetailCharge("T1/2", "2026-11-04", -648, listOf(RetailItem("Socks", 500))),
                    ),
                    "4321",
                    false,
                    emptySet(),
                ),
                RetailOrder(
                    "T2",
                    "Target",
                    "2026-11-03",
                    listOf(RetailCharge("T2/r", "2026-11-03", 1_000, listOf(RetailItem("Shirt", 1_000)))),
                    "4321",
                    false,
                    emptySet(),
                ),
                RetailOrder(
                    "T3",
                    "Target",
                    "2026-11-05",
                    listOf(RetailCharge("T3", "2026-11-05", -400, listOf(RetailItem("Target", 400)))),
                    null,
                    true,
                    emptySet(),
                ),
                RetailOrder(
                    "2026-11-06-108",
                    "Target",
                    "2026-11-06",
                    listOf(RetailCharge("2026-11-06-108", "2026-11-06", -108, listOf(RetailItem("Pen", 100)))),
                    null,
                    false,
                    emptySet(),
                ),
            ),
            read.orders,
        )
    }

    @Test
    fun usesEachShipmentsOwnTotalOrTheItemsWithoutOne() {
        val rows =
            readOrderCsv(
                """
                Order,Date,Price,Total,Shipped
                A,2026-11-01,10.00,10.80,2026-11-02
                A,2026-11-01,5.00,5.40,2026-11-03
                B,2026-11-01,7.00,,2026-11-02
                B,2026-11-01,3.00,,2026-11-04
                """.trimIndent(),
            )
        val guess = guessOrderMapping(rows.first(), "Shop")
        val mapping = guess.copy(columns = guess.columns + (OrderField.CHARGE_DATE to "Shipped"))

        val orders = parseMappedOrders(rows, mapping).orders

        assertEquals(listOf(listOf(-1_080L, -540L), listOf(-700L, -300L)), orders.map { order -> order.charges.map { it.amountMinor } })
    }

    @Test
    fun readsAKnownExportOrAsksHowToReadAnother() {
        val amazon = "Order ID,Order Date,Total Owed,Product Name\n1,2026-11-01,5.00,Pen"
        assertEquals(listOf("1"), assertIs<OrderFile.Read>(readOrderFile(amazon, emptyList())).import.orders.map { it.id })
        val refunds = "Order ID,Refund Date,Refund Amount\n1,2026-11-05,5.00"
        val refundOrders = assertIs<OrderFile.Read>(readOrderFile(refunds, emptyList())).import.orders
        assertEquals(listOf("1/r"), refundOrders.flatMap { order -> order.charges.map { it.key } })

        val target = header.joinToString(",") + "\nT1,11/01/2026,Shirt,10.00,1,10.00,Visa,"
        val saved = guessOrderMapping(header, "Target").copy(dayFirst = true)
        val other = OrderColumnMapping("Other", mapOf(OrderField.DATE to "When"), dayFirst = false)
        assertEquals(saved, assertIs<OrderFile.NeedsMapping>(readOrderFile(target, listOf(other, saved))).mapping)
        val guessed = assertIs<OrderFile.NeedsMapping>(readOrderFile(target, emptyList()))
        assertEquals("", guessed.mapping.retailer)
        assertEquals(2, guessed.rows.size)

        assertEquals(OrderFile.Unreadable, readOrderFile("", emptyList()))
        assertEquals(OrderFile.Unreadable, readOrderFile("Order ID,Date", emptyList()))
        assertEquals(OrderFile.Unreadable, readOrderFile("Just one column\nvalue", emptyList()))
    }

    private fun json(text: String) = Json.parseToJsonElement(text).jsonObject
}
