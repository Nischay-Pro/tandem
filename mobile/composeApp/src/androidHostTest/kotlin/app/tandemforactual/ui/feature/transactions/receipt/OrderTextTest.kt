package app.tandemforactual.ui.feature.transactions.receipt

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OrderTextTest {
    private val today = "2026-12-05"

    @Test
    fun readsAPlainTextOrderWithPricesOnTheirOwnLines() {
        val order =
            parseSharedOrder(
                """
                Amazon.com
                Hello Alex,
                Thank you for shopping with us. We'll send a confirmation when your items ship.
                Order #112-4839201-5567023
                Placed on Thursday, December 3, 2026
                Arriving: Monday, December 8, 2026
                Echo Dot (5th Gen, 2026 release)
                Quantity: 1
                $49.99
                USB-C Charging Cable, 6 ft (2-Pack)
                Quantity: 2
                $11.98
                Item(s) Subtotal: $61.97
                Shipping & Handling: $0.00
                Total before tax: $61.97
                Estimated tax to be collected: $5.42
                Order Total: $67.39
                """.trimIndent(),
                today,
            )

        assertEquals("Amazon.com", order?.merchant)
        assertEquals("2026-12-03", order?.date)
        assertEquals(6_739L, order?.totalMinor)
        assertNull(order?.currency)
        assertEquals(
            listOf(
                ReceiptLineItem("Echo Dot (5th Gen, 2026 release)", 4_999),
                ReceiptLineItem("USB-C Charging Cable, 6 ft (2-Pack)", 1_198),
            ),
            order?.items,
        )
    }

    @Test
    fun readsAnHtmlReceiptWithDecimalCommas() {
        val order =
            parseSharedOrder(
                """
                <html><head><style>td{font-family:Helvetica}</style><title>Your receipt from Apple.</title></head>
                <body><table>
                <tr><td>Your receipt from Apple.</td></tr>
                <tr><td>DATE</td><td>03.12.2026</td></tr>
                <tr><td>ORDER ID</td><td>MXK2LQ93PT</td></tr>
                <tr><td>iCloud+ with 200 GB Storage</td><td>Monthly</td><td>2,99&nbsp;&euro;</td></tr>
                <tr><td>Procreate</td><td>One-time</td><td>12,99&#160;&#x20AC;</td></tr>
                <tr><td>Subtotal</td><td>13,43&nbsp;&euro;</td></tr>
                <tr><td>VAT charged at 19%</td><td>2,55&nbsp;&euro;</td></tr>
                <tr><td>TOTAL</td><td>15,98&nbsp;&euro;</td></tr>
                </table></body></html>
                """.trimIndent(),
                today,
            )

        assertEquals("Apple", order?.merchant)
        assertEquals("2026-12-03", order?.date)
        assertEquals(1_598L, order?.totalMinor)
        assertEquals("EUR", order?.currency)
        assertEquals(
            listOf(ReceiptLineItem("iCloud+ with 200 GB Storage Monthly", 299), ReceiptLineItem("Procreate One-time", 1_299)),
            order?.items,
        )
    }

    @Test
    fun readsAPoundOrderAndLeavesOutDelivery() {
        val order =
            parseSharedOrder(
                """
                From: Lakeside Books <orders@lakesidebooks.co.uk>
                Subject: Your Lakeside Books order LB-20931 is confirmed
                Thanks for your order!
                Order date: 2 December 2026
                The Midnight Library   1 x £9.99   £9.99
                Dune (Paperback)   2 x £8.50   £17.00
                Delivery   £2.95
                Grand total   £29.94
                Paid with Visa ending 4421
                """.trimIndent(),
                today,
            )

        assertEquals("Lakeside Books", order?.merchant)
        assertEquals("2026-12-02", order?.date)
        assertEquals(2_994L, order?.totalMinor)
        assertEquals("GBP", order?.currency)
        assertEquals(listOf(ReceiptLineItem("The Midnight Library", 999), ReceiptLineItem("Dune (Paperback)", 1_700)), order?.items)
    }

    @Test
    fun readsWholeYenAmountsAsHundredths() {
        val order =
            parseSharedOrder(
                """
                ご注文ありがとうございます
                Thank you for your order from Muji Online!
                Order date: 2026/12/04
                Organic Cotton Socks ¥990
                Aroma Diffuser 4,990円
                Subtotal ¥5,980
                Total ¥5,980
                """.trimIndent(),
                today,
            )

        assertEquals("Muji Online", order?.merchant)
        assertEquals("2026-12-04", order?.date)
        assertEquals(598_000L, order?.totalMinor)
        assertEquals("JPY", order?.currency)
        assertEquals(listOf(ReceiptLineItem("Organic Cotton Socks", 99_000), ReceiptLineItem("Aroma Diffuser", 499_000)), order?.items)
    }

    @Test
    fun readsARupeeOrderWithADayFirstDate() {
        val order =
            parseSharedOrder(
                """
                Flipkart
                Your Order has been placed!
                Order ID: OD430987123456789100
                Order placed on 01/12/2026
                boAt Rockerz 450 Bluetooth Headphones   ₹1,299.00
                Mobile Back Cover   ₹249.00
                Delivery Charges   FREE
                Amount Paid   ₹1,548.00
                """.trimIndent(),
                today,
            )

        assertEquals("Flipkart", order?.merchant)
        assertEquals("2026-12-01", order?.date)
        assertEquals(154_800L, order?.totalMinor)
        assertEquals("INR", order?.currency)
        assertEquals(2, order?.items?.size)
    }

    @Test
    fun readsADeliveryOrderWithQuantitiesAndCurrencyPrefixes() {
        val order =
            parseSharedOrder(
                """
                <div style="x">Order from <b>Tony's Pizzeria</b> #48213</div>
                <div>Dec 4, 2026 at 7:42 PM</div>
                <table><tr><td>1x</td><td>Large Pepperoni Pizza</td><td>C${'$'}21.99</td></tr>
                <tr><td>2x</td><td>Garlic Knots</td><td>C${'$'}9.98</td></tr>
                <tr><td>Subtotal</td><td>C${'$'}31.97</td></tr><tr><td>Dasher tip</td><td>C${'$'}5.00</td></tr>
                <tr><td><b>Total charged</b></td><td><b>C${'$'}41.13</b></td></tr></table>
                """.trimIndent(),
                today,
            )

        assertEquals("Tony's Pizzeria", order?.merchant)
        assertEquals("2026-12-04", order?.date)
        assertEquals(4_113L, order?.totalMinor)
        assertEquals("CAD", order?.currency)
        assertEquals(listOf(ReceiptLineItem("Large Pepperoni Pizza", 2_199), ReceiptLineItem("Garlic Knots", 998)), order?.items)
    }

    @Test
    fun leavesBankAlertsAndMessagesWithoutATotalToThePaymentReader() {
        assertNull(parseSharedOrder("Your card ending 1234 was charged $12.50 at Corner Cafe on Dec 3.", today))
        assertNull(parseSharedOrder("Your order has shipped\nTrack your package\nArriving Monday", today))
        assertNull(parseSharedOrder("Lunch\nSandwich 5.00\nTotal 5.00", today))
    }

    @Test
    fun keepsAUnitPriceAndALineTotalApartWhenACurrencySignSitsBetweenThem() {
        val text =
            """
            Order 12
            Tea 2 x £1.50 £3.00
            Coffee 1 x 9,50 € 9,50 €
            Total £12.50
            """.trimIndent()
        val order = parseSharedOrder(text, today)

        assertEquals(listOf("Order 12", "Tea 2 x 1.50 3.00", "Coffee 1 x 9,50 9,50", "Total 12.50"), order?.lines)
        assertEquals(listOf(ReceiptLineItem("Tea", 300), ReceiptLineItem("Coffee", 950)), order?.items)
    }

    @Test
    fun convertsHundredthsToTheBudgetsMinorUnits() {
        assertEquals(1_234L, hundredthsToMinor(1_234, 2))
        assertEquals(5_980L, hundredthsToMinor(598_000, 0))
        assertEquals(12_340L, hundredthsToMinor(1_234, 3))
        assertEquals(126L, hundredthsToMinor(1_255, 1))
    }
}
