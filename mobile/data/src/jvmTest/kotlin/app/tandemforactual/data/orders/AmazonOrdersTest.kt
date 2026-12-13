package app.tandemforactual.data.orders

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AmazonOrdersTest {
    @Test
    fun groupsItemsIntoOrdersAndShipments() {
        val rows =
            readOrderCsv(
                listOf(
                    HEADER,
                    row("111-A", "2026-11-01T10:00:00Z", "12.99", "1", "Visa - 1234", "Closed", "2026-11-02T03:00:00Z", "UPS(1Z1)", "Mug"),
                    row("111-A", "2026-11-01T10:00:00Z", "5.00", "2", "Visa - 1234", "Closed", "2026-11-02T03:00:00Z", "UPS(1Z1)", "Tea"),
                    row("111-A", "2026-11-01T10:00:00Z", "20.00", "1", "Visa - 1234", "Closed", "2026-11-05T03:00:00Z", "USPS(9)", "Lamp"),
                    row(
                        "222-B",
                        "2026-11-03T22:00:00Z",
                        "Not Available",
                        "3",
                        "Gift Certificate/Card and Visa - 5678",
                        "Closed",
                        "Not Available",
                        "",
                        "",
                    ),
                    row("333-C", "2026-11-03T22:00:00Z", "9.00", "1", "Visa - 1234", "Cancelled", "Not Available", "", "Gone"),
                    row("", "2026-11-03T22:00:00Z", "9.00", "1", "Visa - 1234", "Closed", "Not Available", "", "No id"),
                    row("444-D", "2026-11-04T22:00:00Z", "0", "1", "Not Available", "Closed", "Not Available", "", "Free sample"),
                    row("555-E", "someday", "9.00", "1", "Visa - 1234", "Closed", "Not Available", "", "No date"),
                ).joinToString("\n"),
            )
        assertTrue(isAmazonOrderHistory(rows.first()))
        assertFalse(isAmazonRefunds(rows.first()))

        val read = parseAmazonOrders(rows)

        assertEquals(2, read.skippedRows)
        assertEquals(
            listOf(
                RetailOrder(
                    "111-A",
                    AMAZON,
                    "2026-11-01",
                    listOf(
                        RetailCharge("111-A", "2026-11-02", -1_799, listOf(RetailItem("Mug", 1_299), RetailItem("2 × Tea", 500))),
                        RetailCharge("111-A/2", "2026-11-05", -2_000, listOf(RetailItem("Lamp", 2_000))),
                    ),
                    "1234",
                    false,
                    emptySet(),
                ),
                RetailOrder(
                    "222-B",
                    AMAZON,
                    "2026-11-03",
                    listOf(RetailCharge("222-B", "2026-11-03", -2_400, listOf(RetailItem("3 × 222-B", 2_400)))),
                    "5678",
                    true,
                    emptySet(),
                ),
            ),
            read.orders,
        )
    }

    @Test
    fun readsRefundsAsChargesWithTheOppositeSign() {
        val rows =
            readOrderCsv(
                """
                OrderID,ReversalID,RefundCompletionDate,Currency,AmountRefunded,Status
                111-A,R1,2026-11-20T00:00:00Z,USD,12.99,Completed
                111-A,R2,2026-11-25T00:00:00Z,USD,-5.00,Completed
                111-A,R3,2026-11-26T00:00:00Z,USD,0,Completed
                ,R4,2026-11-26T00:00:00Z,USD,3.00,Completed
                """.trimIndent(),
            )
        assertTrue(isAmazonRefunds(rows.first()))
        assertFalse(isAmazonOrderHistory(rows.first()))

        val read = parseAmazonRefunds(rows)

        assertEquals(2, read.skippedRows)
        assertEquals(
            listOf(
                RetailOrder(
                    "111-A",
                    AMAZON,
                    "2026-11-20",
                    listOf(
                        RetailCharge("111-A/r", "2026-11-20", 1_299, emptyList()),
                        RetailCharge("111-A/r2", "2026-11-25", 500, emptyList()),
                    ),
                    null,
                    false,
                    emptySet(),
                ),
            ),
            read.orders,
        )
    }

    @Test
    fun readsTheUnitPriceWhenThereIsNoTotal() {
        val rows =
            readOrderCsv(
                listOf(
                    "Order ID,Order Date,Unit Price,Quantity,Product Name",
                    "9,2026-11-01,2.50,2,Pen",
                    "10,2026-11-01,1.00,x,Ink",
                    "11,2026-11-01,,1,Nib",
                ).joinToString("\n"),
            )
        assertTrue(isAmazonOrderHistory(rows.first()))
        val read = parseAmazonOrders(rows)
        assertEquals(1, read.skippedRows)
        assertEquals(listOf(-500L, -100L), read.orders.map { it.charges.single().amountMinor })
        assertEquals(listOf(null, null), read.orders.map { it.cardDigits })
        assertFalse(isAmazonOrderHistory(listOf("Order ID", "Order Date", "Product Name")))
        assertFalse(isAmazonRefunds(listOf("Order ID", "Amount Refunded")))
    }

    private fun row(vararg cells: String): String {
        val values =
            mapOf(
                "Order ID" to cells[0],
                "Order Date" to cells[1],
                "Total Owed" to cells[2],
                "Unit Price" to "8.00",
                "Quantity" to cells[3],
                "Payment Instrument Type" to cells[4],
                "Order Status" to cells[5],
                "Ship Date" to cells[6],
                "Carrier Name & Tracking Number" to cells[7],
                "Product Name" to cells[8],
            )
        return COLUMNS.joinToString(",") { "\"${values[it].orEmpty()}\"" }
    }

    private companion object {
        val COLUMNS =
            listOf(
                "Website",
                "Order ID",
                "Order Date",
                "Purchase Order Number",
                "Currency",
                "Unit Price",
                "Unit Price Tax",
                "Shipping Charge",
                "Total Discounts",
                "Total Owed",
                "Shipment Item Subtotal",
                "Shipment Item Subtotal Tax",
                "ASIN",
                "Product Condition",
                "Quantity",
                "Payment Instrument Type",
                "Order Status",
                "Shipment Status",
                "Ship Date",
                "Shipping Option",
                "Shipping Address",
                "Billing Address",
                "Carrier Name & Tracking Number",
                "Product Name",
                "Gift Message",
                "Gift Sender Name",
                "Gift Recipient Contact Details",
                "Item Serial Number",
            )
        val HEADER = COLUMNS.joinToString(",") { "\"$it\"" }
    }
}
