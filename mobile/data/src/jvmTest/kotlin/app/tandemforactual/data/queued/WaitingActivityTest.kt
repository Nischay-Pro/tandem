package app.tandemforactual.data.queued

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** Waiting transaction changes counted as Actual's `sum-amount` cells count them once the changes sync. */
class WaitingActivityTest {
    private val lookups =
        TransactionLookups(
            offBudget = setOf("brokerage"),
            transferAccounts = mapOf("to-savings" to "savings", "to-brokerage" to "brokerage", "to-checking" to "checking"),
        )

    private fun tx(fields: String): JsonObject = Json.parseToJsonElement("""{"id":"t","account":"checking",$fields}""") as JsonObject

    private fun activity(
        before: JsonObject?,
        after: JsonObject?,
        with: TransactionLookups = lookups,
    ) = transactionActivity(before, after, with).months

    @Test
    fun aNewOrDeletedTransactionCountsInItsMonthAndCategory() {
        val food = tx(""""date":"2026-12-05","amount":-1200,"category":"food"""")
        assertEquals(mapOf("2026-12" to mapOf("food" to -1200L)), activity(null, food))
        assertEquals(mapOf("2026-12" to mapOf("food" to 1200L)), activity(food, null))
    }

    @Test
    fun aRefundCountsPositiveInItsSpendingCategoryAndAChargeNegativeInAnIncomeCategory() {
        val refund = tx(""""date":"2026-12-05","amount":2500,"category":"food"""")
        assertEquals(mapOf("2026-12" to mapOf("food" to 2500L)), activity(null, refund))
        val charge = tx(""""date":"2026-12-05","amount":-900,"category":"salary"""")
        assertEquals(mapOf("2026-12" to mapOf("salary" to -900L)), activity(null, charge))
        assertEquals(
            mapOf("2026-12" to mapOf("food" to -2500L, "salary" to 2500L)),
            activity(refund, tx(""""date":"2026-12-05","amount":2500,"category":"salary"""")),
        )
    }

    @Test
    fun anEditMovesTheAmountToItsNewMonthCategoryOrOutOfTheBudget() {
        val food = tx(""""date":"2026-12-05","amount":-1200,"category":"food"""")
        assertEquals(
            mapOf("2026-12" to mapOf("food" to -300L)),
            activity(food, tx(""""date":"2026-12-05","amount":-1500,"category":"food"""")),
        )
        assertEquals(
            mapOf("2026-12" to mapOf("food" to 1200L), "2026-11" to mapOf("food" to -1200L)),
            activity(food, tx(""""date":"2026-11-30","amount":-1200,"category":"food"""")),
        )
        assertEquals(
            mapOf("2026-12" to mapOf("food" to 1200L, "fun" to -1200L)),
            activity(food, tx(""""date":"2026-12-05","amount":-1200,"category":"fun"""")),
        )
        assertEquals(
            mapOf("2026-12" to mapOf("food" to 1200L)),
            activity(
                food,
                JsonObject(food + ("account" to Json.parseToJsonElement("\"brokerage\""))),
            ),
        )
        assertEquals(emptyMap<String, Map<String, Long>>(), activity(food, food))
    }

    @Test
    fun aSplitCountsItsLinesAndNeverItself() {
        val split =
            tx(
                """"date":"2026-12-05","amount":-3000,"category":null,"isParent":true,"payee":"shop",""" +
                    """"subtransactions":[{"amount":-1000,"category":"food"},{"amount":-2000,"category":"fun"}]""",
            )
        assertEquals(mapOf("2026-12" to mapOf("food" to -1000L, "fun" to -2000L)), activity(null, split))
        assertEquals(
            emptyMap<String, Map<String, Long>>(),
            activity(null, tx(""""date":"2026-12-05","amount":-3000,"category":"food","isParent":true""")),
        )
    }

    @Test
    fun aTransferHasACategoryOnlyWhenItLeavesTheBudget() {
        assertEquals(
            emptyMap<String, Map<String, Long>>(),
            activity(null, tx(""""date":"2026-12-05","amount":-500,"category":"food","payee":"to-savings"""")),
        )
        assertEquals(
            mapOf("2026-12" to mapOf("food" to -500L)),
            activity(null, tx(""""date":"2026-12-05","amount":-500,"category":"food","payee":"to-brokerage"""")),
        )
        val line = """"subtransactions":[{"amount":-500,"category":"food","payee":"to-savings"},{"amount":-100,"category":"fun"}]"""
        assertEquals(mapOf("2026-12" to mapOf("fun" to -100L)), activity(null, tx(""""date":"2026-12-05","amount":-600,$line""")))
    }

    @Test
    fun theOtherSideOfATransferIntoTheBudgetMovesWithIt() {
        val partner =
            Json.parseToJsonElement(
                """{"id":"in","account":"checking","date":"2026-11-02","amount":800,"category":"income"}""",
            ) as JsonObject
        val withPartner = TransactionLookups(lookups.offBudget, lookups.transferAccounts, mapOf("in" to partner))
        val out =
            Json.parseToJsonElement(
                """{"id":"out","account":"brokerage","date":"2026-11-02","amount":-800,"payee":"to-checking","transferId":"in"}""",
            ) as JsonObject

        assertEquals(mapOf("2026-11" to mapOf("income" to -800L)), activity(out, null, withPartner))
        assertEquals(
            mapOf("2026-11" to mapOf("income" to 200L)),
            activity(out, JsonObject(out + ("amount" to Json.parseToJsonElement("-1000"))), withPartner),
        )
        val bothOnBudget = JsonObject(out + ("account" to Json.parseToJsonElement("\"savings\"")))
        assertEquals(mapOf("2026-11" to mapOf("income" to -800L)), activity(out, bothOnBudget, withPartner))
        val noLongerATransfer = JsonObject(out + ("payee" to Json.parseToJsonElement("\"shop\"")))
        assertEquals(mapOf("2026-11" to mapOf("income" to -800L)), activity(out, noLongerATransfer, withPartner))
    }

    @Test
    fun activityAddsUpAndSaysWhichMonthsItReaches() {
        val first = WaitingActivity(mapOf("2026-11" to mapOf("food" to -100L)))
        val second = WaitingActivity(mapOf("2026-11" to mapOf("food" to 100L), "2026-12" to mapOf("fun" to -5L)))
        assertEquals(WaitingActivity(mapOf("2026-12" to mapOf("fun" to -5L))), first + second)
        assertEquals(first + second, listOf(first, second).total())
        assertEquals(first, first + WaitingActivity())
        assertEquals(first, WaitingActivity() + first)
        assertTrue(second.reaches("2026-11"))
        assertFalse(second.reaches("2026-10"))
        assertEquals("2026-11", second.startBefore("2026-12"))
        assertNull(second.startBefore("2026-11"))
        assertEquals(mapOf("fun" to -5L), second.of("2026-12"))
        assertEquals(emptyMap<String, Long>(), second.of("2026-01"))
    }
}
