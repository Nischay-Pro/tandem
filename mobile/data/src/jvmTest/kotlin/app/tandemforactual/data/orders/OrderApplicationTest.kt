package app.tandemforactual.data.orders

import app.tandemforactual.data.database.BudgetRecordEntity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

class OrderApplicationTest {
    private val transaction = OrderTransaction("t1", "2026-11-03", -2_700, "AMZN", "Visa", "Weekly #food", "p1", "c0", false)

    @Test
    fun tagsNotesOnceForEachCharge() {
        assertEquals(setOf("111-1", "111-1/2"), orderTags("order:111-1 and order:111-1/2 and border:x"))
        assertEquals(emptySet(), orderTags(null))
        assertEquals("order:A", withOrderTags(null, listOf("A", "A")))
        assertEquals("Gift order:A order:B", withOrderTags("Gift order:A  ", listOf("A", "B")))
        assertEquals("Gift", withOrderTags("Gift", emptyList()))
    }

    @Test
    fun splitsTheTransactionByItemAcrossItsAmount() {
        val match = match(-2_500, RetailItem("Mug", 1_500), RetailItem("Tea", 1_000), RetailItem("Sticker", 0))
        val application = orderApplication(match, transaction, listOf("kitchen", null))
        assertEquals("Weekly #food order:A", application.notes)
        assertEquals(
            listOf(OrderSplitLine(-1_620, "kitchen", "Mug"), OrderSplitLine(-1_080, null, "Tea")),
            application.lines,
        )
        assertNull(application.categoryId)
        assertEquals(-2_700L, application.lines.sumOf { it.amountMinor })
    }

    @Test
    fun setsTheCategoryForASingleItemOrLeavesItForARefundWithoutItems() {
        val single = orderApplication(match(-2_700, RetailItem("Lamp", 2_500)), transaction, listOf("home"))
        assertEquals(OrderApplication("t1", "Weekly #food order:A", emptyList(), "home"), single)

        val refund = orderApplication(match(1_200), transaction.copy(amountMinor = 1_200, notes = ""), emptyList())
        assertEquals(OrderApplication("t1", "order:A", emptyList(), null), refund)

        val refundItems =
            orderApplication(
                match(1_200, RetailItem("Mug", 600), RetailItem("Tea", 600)),
                transaction.copy(amountMinor = 1_200),
                emptyList(),
            )
        assertEquals(listOf(600L, 600L), refundItems.lines.map { it.amountMinor })
    }

    @Test
    fun sharesATotalByValueWithoutLosingAUnit() {
        assertEquals(listOf(334L, 333L, 333L), spreadProportionally(listOf(100, 100, 100), 1_000))
        assertEquals(listOf(150L, 300L), spreadProportionally(listOf(100, 200), 450))
        assertEquals(listOf(0L, 0L), spreadProportionally(listOf(0, 0), 500))
        assertEquals(1_826L, spreadProportionally(listOf(129, 700, 450, 599), 1_826).sum())
    }

    @Test
    fun suggestsTheLearnedCategoryThenARuleThenTheFallback() {
        val rules =
            listOf(
                rule("""{"tombstone":true,"conditions":[{"field":"notes","op":"contains","value":"tea"}],"actions":[$SET_DRINKS]}"""),
                rule("""{"conditions":[{"field":"payee","op":"is","value":"p1"}],"actions":[$SET_DRINKS]}"""),
                rule("""{"conditions":[],"actions":[$SET_DRINKS]}"""),
                rule(
                    """{"conditions":[{"field":"notes","op":"contains","value":"coffee"}],"actions":[{"field":"notes","op":"set","value":"x"}]}""",
                ),
                rule("""{"conditions":[{"field":"notes","op":"contains","value":"tea"}],"actions":[$SET_DRINKS]}"""),
                rule(
                    """{"conditionsOp":"or","conditions":[{"field":"notes","op":"is","value":"Soap"},{"field":"notes","op":"oneOf","value":["mop",3]}],"actions":[{"field":"category","op":"set","value":"cleaning"}]}""",
                ),
                rule(
                    """{"conditions":[{"field":"notes","op":"matches","value":"^pen\\b"}],"actions":[{"field":"category","op":"set","value":"office"}]}""",
                ),
                rule("""{"conditions":[{"field":"notes","op":"matches","value":"(["}],"actions":[$SET_DRINKS]}"""),
                rule("""{"conditions":[{"field":"notes","op":"matches"}],"actions":[$SET_DRINKS]}"""),
                rule(
                    """{"conditions":[{"field":"notes","op":"doesNotContain","value":"zzz"},{"field":"notes","op":"contains","value":"lamp"}],"actions":[{"field":"category","op":"set","value":"home"}]}""",
                ),
                rule("""{"conditions":[{"field":"notes","op":"doesNotContain","value":""}],"actions":[$SET_DRINKS]}"""),
                rule("""{"conditions":[{"field":"notes","op":"isNot","value":"x"}],"actions":[$SET_DRINKS]}"""),
            )
        val learned = mapOf(orderItemKey("2 × Green Tea, 20 bags") to "pantry")
        assertEquals("greentea20bags", orderItemKey("2 × Green Tea, 20 bags"))
        assertEquals("pantry", suggestItemCategory("Green Tea, 20 bags", learned, rules, "fallback"))
        assertEquals("drinks", suggestItemCategory("Black Tea", learned, rules, "fallback"))
        assertEquals("cleaning", suggestItemCategory("soap", learned, rules, null))
        assertEquals("cleaning", suggestItemCategory("Mop", learned, rules, null))
        assertEquals("office", suggestItemCategory("Pen refills", learned, rules, null))
        assertEquals("home", suggestItemCategory("Desk lamp", learned, rules, null))
        assertEquals("fallback", suggestItemCategory("Coffee", learned, rules, "fallback"))
        assertNull(suggestItemCategory("Spoon", emptyMap(), emptyList(), null))
    }

    @Test
    fun readsTheTransactionsOrdersCanMatch() {
        val payees = listOf(record("payee", "p1", """{"name":"Amazon"}"""), record("payee", "p2", "{}", displayName = "Shop"))
        val accounts = listOf(record("account", "a1", """{"name":"Visa 1234"}"""))
        val records =
            listOf(
                record("transaction", "t1", """{"importedPayee":"AMZN Mktp","notes":"order:A"}""", payeeId = "p1", accountId = "a1"),
                record("transaction", "t2", """{"isParent":true}""", payeeId = "p2", accountId = "gone"),
                record("transaction", "t3", """{"subtransactions":[{"id":"c"}]}""", notes = "Kept"),
                record("transaction", "t4", """{"isChild":true}"""),
                record("transaction", "t5", "{}", deleted = true),
                record("transaction", "t6", "{}", transfer = true),
                record("transaction", "t7", "not json"),
                record("transaction", "t8", "{}", date = null),
                record("transaction", "t9", "{}", amount = null),
                record("transaction", "t10", "{}", parent = true),
            )
        val read = orderTransactions(records, payees, accounts)
        assertEquals(
            listOf(
                OrderTransaction("t1", "2026-11-03", -500, "Amazon AMZN Mktp", "Visa 1234", "order:A", "p1", null, false),
                OrderTransaction("t2", "2026-11-03", -500, "Shop", "", "", "p2", null, true),
                OrderTransaction("t3", "2026-11-03", -500, "", "", "Kept", null, null, true),
                OrderTransaction("t10", "2026-11-03", -500, "", "", "", null, null, true),
            ),
            read,
        )
    }

    private fun match(
        amount: Long,
        vararg items: RetailItem,
    ): OrderMatch {
        val order =
            RetailOrder("A", AMAZON, "2026-11-01", listOf(RetailCharge("A", "2026-11-01", amount, items.toList())), null, false, emptySet())
        return OrderMatch(listOf(OrderCharge(order, order.charges.single())), OrderMatchKind.CONFIDENT, listOf(transaction))
    }

    private fun rule(json: String) = Json.parseToJsonElement(json).jsonObject

    private fun record(
        type: String,
        id: String,
        json: String,
        payeeId: String? = null,
        accountId: String? = null,
        notes: String? = null,
        displayName: String? = null,
        deleted: Boolean = false,
        transfer: Boolean? = null,
        date: String? = "2026-11-03",
        amount: Long? = -500,
        parent: Boolean = false,
    ) = BudgetRecordEntity(
        budgetId = "b",
        recordType = type,
        recordId = id,
        remoteJson = json,
        remoteRevision = "r",
        localJson = null,
        localDeleted = deleted,
        remoteDeleted = false,
        syncGeneration = "g",
        recordDate = date,
        accountId = accountId,
        categoryId = null,
        payeeId = payeeId,
        amountMinor = amount,
        budgetMonth = null,
        displayName = displayName,
        notes = notes,
        transfer = transfer,
        isParent = parent,
    )

    private companion object {
        const val SET_DRINKS = """{"field":"category","op":"set","value":"drinks"}"""
    }
}
