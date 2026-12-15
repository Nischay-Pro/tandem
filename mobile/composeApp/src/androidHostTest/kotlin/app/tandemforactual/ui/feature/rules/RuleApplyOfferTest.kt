package app.tandemforactual.ui.feature.rules

import app.tandemforactual.data.store.BulkTransactionEdit
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Test

class RuleApplyOfferTest {
    private fun rule(actions: String): JsonObject = Json.parseToJsonElement("""{"conditions":[],"actions":[$actions]}""").jsonObject

    @Test
    fun setActionsBecomeBatchEdits() {
        val edits =
            rule(
                """
                {"op":"set","field":"category","value":"food"},
                {"op":"set","field":"payee","value":"cafe"},
                {"op":"set","field":"account","value":"card"},
                {"op":"set","field":"cleared","value":true},
                {"op":"link-schedule","value":"rent"}
                """.trimIndent(),
            ).ruleBulkEdits()
        assertEquals(
            listOf(
                BulkTransactionEdit.SetCategory("food"),
                BulkTransactionEdit.SetPayee("cafe"),
                BulkTransactionEdit.MoveToAccount("card"),
                BulkTransactionEdit.SetCleared(true),
                BulkTransactionEdit.LinkSchedule("rent"),
            ),
            edits,
        )
    }

    @Test
    fun rulesWithAnActionBatchEditsCantMakeAreNotOffered() {
        assertNull(rule("""{"op":"set","field":"notes","value":"lunch"}""").ruleBulkEdits())
        assertNull(rule("""{"op":"append-notes","value":"lunch"}""").ruleBulkEdits())
        assertNull(rule("""{"op":"set","field":"account"}""").ruleBulkEdits())
        assertNull(rule("").ruleBulkEdits())
    }

    @Test
    fun offerAsksOnlyWhenTheRuleMatchesTransactions() =
        runBlocking {
            var done = 0
            val body = rule("""{"op":"set","field":"category","value":"food"}""")
            val empty = ApplyRuleOffer { emptyList() }
            empty.offer(body) { done++ }
            assertNull(empty.request)
            assertEquals(1, done)

            val offer = ApplyRuleOffer { listOf("t1", "t2") }
            offer.offer(rule("""{"op":"set","field":"notes","value":"x"}""")) { done++ }
            assertEquals(2, done)
            offer.offer(body) { done++ }
            assertEquals(listOf("t1", "t2"), offer.request?.ids)
            assertEquals(2, done)
            assertEquals(true, offer.request?.searchedAll)
            offer.finish()
            assertNull(offer.request)
            assertEquals(3, done)

            val partial = ApplyRuleOffer({ false }) { listOf("t1") }
            partial.offer(body) { done++ }
            assertEquals(false, partial.request?.searchedAll)
        }

    @Test
    fun payeeNamesMatchIgnoringCaseAndSpaces() {
        val payees = listOf("a" to "Airline", "b" to "Auto lender")
        assertEquals("a" to "Airline", payees.payeeNamed("  airline "))
        assertNull(payees.payeeNamed("Airline", exceptId = "a"))
        assertTrue(payees.payeeNamed("Air") == null)
    }
}
