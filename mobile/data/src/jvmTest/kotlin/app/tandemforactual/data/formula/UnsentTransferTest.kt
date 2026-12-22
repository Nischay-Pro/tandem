package app.tandemforactual.data.formula

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

class UnsentTransferTest {
    private fun json(text: String) = Json.parseToJsonElement(text).jsonObject

    @Test
    fun aTransferWaitingToSyncCountsAsOneByItsPayee() {
        val budget =
            FormulaBudget(
                transactions =
                    listOf(
                        json("""{"id":"unsent","account":"checking","amount":-100,"date":"2026-11-01","payee":"to-savings"}"""),
                        json("""{"id":"synced","account":"checking","amount":-100,"date":"2026-11-01","transferId":"other"}"""),
                        json("""{"id":"bought","account":"checking","amount":-100,"date":"2026-11-01","payee":"shop"}"""),
                    ),
                categories = emptyList(),
                categoryGroups = emptyList(),
                payees = listOf(json("""{"id":"to-savings","transfer_acct":"savings"}"""), json("""{"id":"shop","name":"Shop"}""")),
                accounts = emptyList(),
                budgetMonths = emptyList(),
                today = "2026-11-02",
            )

        assertEquals(listOf(true, true, false), budget.transactions.map { it.transfer })
    }
}
