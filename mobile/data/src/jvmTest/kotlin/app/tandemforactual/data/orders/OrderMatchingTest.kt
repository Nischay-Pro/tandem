package app.tandemforactual.data.orders

import app.tandemforactual.data.orders.OrderMatchKind.CHOOSE
import app.tandemforactual.data.orders.OrderMatchKind.CONFIDENT
import app.tandemforactual.data.orders.OrderMatchKind.PARTIAL
import app.tandemforactual.data.orders.OrderMatchKind.UNMATCHED
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OrderMatchingTest {
    @Test
    fun matchesEachShipmentToItsOwnCharge() {
        val order = order("A", charge("A", "2026-11-02", -1_799), charge("A/2", "2026-11-05", -2_000))
        val result =
            matchOrders(
                listOf(order),
                listOf(
                    txn("t1", "2026-11-03", -1_799),
                    txn("t2", "2026-11-06", -2_000, payee = "Amazon.com"),
                    txn("t3", "2026-11-03", -1_799, payee = "Corner shop"),
                ),
            )
        assertEquals(listOf("A" to listOf("t1"), "A/2" to listOf("t2")), result.summary())
        assertEquals(listOf(CONFIDENT, CONFIDENT), result.matches.map { it.kind })
    }

    @Test
    fun chargesOfTheSameAmountTakeTheOnlyTransactionLeftForThem() {
        val result =
            matchOrders(
                listOf(order("B1", charge("B1", "2026-11-01", -500)), order("B2", charge("B2", "2026-11-08", -500))),
                listOf(txn("u1", "2026-11-02", -500), txn("u2", "2026-11-09", -500)),
            )
        assertEquals(listOf("B1" to listOf("u1"), "B2" to listOf("u2")), result.summary())
        assertEquals(listOf(CONFIDENT, CONFIDENT), result.matches.map { it.kind })
    }

    @Test
    fun asksWhenTheChoiceIsNotClear() {
        val contested =
            matchOrders(
                listOf(order("C1", charge("C1", "2026-11-01", -500)), order("C2", charge("C2", "2026-11-01", -500))),
                listOf(txn("v", "2026-11-02", -500)),
            )
        assertEquals(listOf("C1" to listOf("v"), "C2" to listOf("v")), contested.summary())
        assertEquals(listOf(CHOOSE, CHOOSE), contested.matches.map { it.kind })

        val duplicates =
            matchOrders(
                listOf(order("D", charge("D", "2026-11-01", -500))),
                listOf(txn("w2", "2026-11-03", -500), txn("w1", "2026-11-03", -500), txn("w0", "2026-11-02", -500, payee = "Shop")),
            )
        assertEquals(listOf("D" to listOf("w1", "w2", "w0")), duplicates.summary())
        assertEquals(CHOOSE, duplicates.matches.single().kind)
    }

    @Test
    fun matchesAnOrderChargedOnceForAllItsShipments() {
        val whole = order("W", charge("W", "2026-11-01", -1_000), charge("W/2", "2026-11-03", -500))
        val twice = order("V", charge("V", "2026-11-10", -350), charge("V/2", "2026-11-11", -250))
        val result =
            matchOrders(
                listOf(whole, twice),
                listOf(txn("w", "2026-11-04", -1_500), txn("v1", "2026-11-12", -600), txn("v2", "2026-11-13", -600)),
            )
        assertEquals(listOf("W+W/2" to listOf("w"), "V+V/2" to listOf("v1", "v2")), result.summary())
        assertEquals(listOf(CONFIDENT, CHOOSE), result.matches.map { it.kind })
        assertEquals(-1_500L, result.matches.first().amountMinor)
        assertEquals("2026-11-01", result.matches.first().date)
    }

    @Test
    fun matchesSeveralOrdersPaidByOneCharge() {
        val x = order("X", charge("X", "2026-11-01", -1_000, RetailItem("Pen", 1_000)))
        val y = order("Y", charge("Y", "2026-11-02", -1_500, RetailItem("Ink", 1_500)))
        val combined = matchOrders(listOf(x, y), listOf(txn("c", "2026-11-03", -2_500)))
        assertEquals(listOf("X+Y" to listOf("c")), combined.summary())
        assertEquals(CONFIDENT, combined.matches.single().kind)
        assertEquals(
            listOf("Pen", "Ink"),
            combined.matches
                .single()
                .items
                .map { it.name },
        )

        val unclear =
            matchOrders(
                listOf(x, y, order("Z", charge("Z", "2026-11-02", -1_500))),
                listOf(txn("c", "2026-11-03", -2_500)),
            )
        assertEquals(listOf(UNMATCHED, UNMATCHED, UNMATCHED), unclear.matches.map { it.kind })
    }

    @Test
    fun matchesRefundsToMoneyComingBack() {
        val order = order("R", charge("R", "2026-11-01", -1_200), charge("R/r", "2026-11-10", 1_200))
        val result = matchOrders(listOf(order), listOf(txn("r", "2026-11-30", 1_200), txn("p", "2026-11-02", -1_200)))
        assertEquals(listOf("R" to listOf("p"), "R/r" to listOf("r")), result.summary())
        assertEquals(listOf(CONFIDENT, CONFIDENT), result.matches.map { it.kind })
    }

    @Test
    fun offersSmallerPaymentsForOrdersPaidPartlyByGiftCard() {
        val gift = order("G", charge("G", "2026-11-01", -5_000), split = true)
        val plain = order("N", charge("N", "2026-11-01", -4_500))
        val result =
            matchOrders(
                listOf(gift, plain),
                listOf(
                    txn("g1", "2026-11-02", -3_000),
                    txn("g2", "2026-11-03", -6_000),
                    txn("g3", "2026-11-02", -2_000, payee = "Shop"),
                    txn("g4", "2026-11-04", 500),
                ),
            )
        assertEquals(listOf("G" to listOf("g1"), "N" to emptyList()), result.summary())
        assertEquals(listOf(PARTIAL, UNMATCHED), result.matches.map { it.kind })
    }

    @Test
    fun onlyLooksWithinTheDaysAPaymentCanPost() {
        val order = order("D", charge("D", "2026-11-10", -700))
        val tooLateOrEarly = matchOrders(listOf(order), listOf(txn("late", "2026-11-21", -700), txn("early", "2026-11-06", -700)))
        assertEquals(UNMATCHED, tooLateOrEarly.matches.single().kind)
        val justInside = matchOrders(listOf(order), listOf(txn("in", "2026-11-07", -700), txn("last", "2026-11-20", -700)))
        assertEquals(listOf("D" to listOf("in", "last")), justInside.summary())
    }

    @Test
    fun skipsWhatIsAppliedSetAsideOrAlreadySplit() {
        val p = order("P", charge("P", "2026-11-01", -100), charge("P/2", "2026-11-01", -200), dismissed = setOf("P/2"))
        val q = order("Q", charge("Q", "2026-11-01", -300))
        val result =
            matchOrders(
                listOf(p, q),
                listOf(
                    txn("p1", "2026-11-02", -100, notes = "Gift order:P"),
                    txn("p2", "2026-11-02", -200),
                    txn("q", "2026-11-02", -300, split = true),
                    txn("zero", "2026-11-02", 0),
                ),
            )
        assertEquals(listOf("P"), result.applied.map { it.charge.key })
        assertEquals(listOf("P/2"), result.dismissed.map { it.charge.key })
        assertEquals(listOf("Q" to emptyList()), result.summary())
    }

    @Test
    fun countsTheOrdersCardAsTheRetailer() {
        val order = order("K", charge("K", "2026-11-01", -999), retailer = "Costco", card = "1234")
        val result = matchOrders(listOf(order), listOf(txn("k", "2026-11-02", -999, payee = "PAYPAL", account = "Visa 1234")))
        assertEquals(CONFIDENT, result.matches.single().kind)
        val notes = matchOrders(listOf(order), listOf(txn("k", "2026-11-02", -999, payee = "PAYPAL", notes = "card 1234")))
        assertEquals(CONFIDENT, notes.matches.single().kind)
        val other = matchOrders(listOf(order), listOf(txn("k", "2026-11-02", -999, payee = "PAYPAL", account = "Visa 9999")))
        assertEquals(CHOOSE, other.matches.single().kind)
    }

    @Test
    fun givesTheSameAnswerWhateverTheOrderOfItsInput() {
        val orders =
            listOf(
                order("A", charge("A", "2026-11-02", -1_799), charge("A/2", "2026-11-05", -2_000)),
                order("B", charge("B", "2026-11-02", -1_799)),
                order("X", charge("X", "2026-11-01", -1_000)),
                order("Y", charge("Y", "2026-11-02", -1_500)),
            )
        val transactions =
            listOf(
                txn("t1", "2026-11-03", -1_799),
                txn("t2", "2026-11-06", -2_000),
                txn("t3", "2026-11-04", -1_799),
                txn("c", "2026-11-03", -2_500),
            )
        val expected = matchOrders(orders, transactions)
        assertEquals(expected, matchOrders(orders.reversed(), transactions.reversed()))
        assertEquals(expected, matchOrders(orders.shuffled(kotlin.random.Random(7)), transactions.shuffled(kotlin.random.Random(3))))
    }

    @Test
    fun recognisesTheRetailerInThePayee() {
        assertTrue(retailerMatches("Amazon", "AMZN Mktp US*2K4"))
        assertTrue(retailerMatches("Walmart", "WM SUPERCENTER #12"))
        assertTrue(retailerMatches("Costco Wholesale", "COSTCO WHSE #0123"))
        assertTrue(retailerMatches("A-B Mart", "ABMART"))
        assertFalse(retailerMatches("Target", "Starbucks"))
        assertFalse(retailerMatches("", "Shop"))
        assertFalse(retailerMatches("Shop", ""))
        assertFalse(retailerMatches("Al", "Hotel"))
    }

    private fun OrderMatching.summary() = matches.map { match -> match.key to match.candidates.map { it.id } }

    private fun order(
        id: String,
        vararg charges: RetailCharge,
        retailer: String = AMAZON,
        card: String? = null,
        split: Boolean = false,
        dismissed: Set<String> = emptySet(),
    ) = RetailOrder(id, retailer, charges.minOf { it.date }, charges.toList(), card, split, dismissed)

    private fun charge(
        key: String,
        date: String,
        amount: Long,
        vararg items: RetailItem,
    ) = RetailCharge(key, date, amount, items.toList())

    private fun txn(
        id: String,
        date: String,
        amount: Long,
        payee: String = "AMZN Mktp US",
        account: String = "Checking",
        notes: String = "",
        split: Boolean = false,
    ) = OrderTransaction(id, date, amount, payee, account, notes, null, null, split)
}
