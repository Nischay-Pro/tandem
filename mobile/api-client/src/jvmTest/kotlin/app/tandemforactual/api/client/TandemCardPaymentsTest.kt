package app.tandemforactual.api.client

import app.tandemforactual.data.actual.CardPayment
import app.tandemforactual.data.actual.SignFlipResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive

class TandemCardPaymentsTest {
    @Test
    fun reversesImportedSignsAndPaysTheCardWithTheImportedPayment(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { "2026-11-21" })
            client.signInWithPassword("https://budget.example", "test", "Phone")
            val budget = client.budget("group")
            budget.sync()
            val checking =
                budget
                    .snapshot("2026-11-21")
                    .records
                    .first { it.type == "account" && it.body["name"] == JsonPrimitive("Checking") }
                    .id
            val card = client.createBudgetAccount("group", "Visa", false, null, null)
            val rows = (1..5).map { StatementImportItem("2026-11-1$it", it * 1_000L, "Shop $it", null, "tandem-import-$it") }
            client.importBudgetAccountTransactions("group", card, rows, null)

            val finding = client.budgetSignCheck("group", card, isCard = true, encryptionPassword = null)!!
            assertEquals(5, finding.transactionIds.size)
            assertEquals(listOf(finding), client.budgetSignChecks("group", mapOf(checking to false, card to true), null))
            assertFalse(client.budgetFileImportFlip("group", card, "csv", null))
            assertEquals(SignFlipResult(5, false), client.flipBudgetImportedSigns("group", card, finding.transactionIds, true, null))
            assertTrue(client.budgetFileImportFlip("group", card, "qif", null))
            client.setBudgetFileImportFlip("group", card, "qif", false, null)
            assertFalse(client.budgetFileImportFlip("group", card, "qif", null))
            assertNull(client.budgetSignCheck("group", card, isCard = true, encryptionPassword = null))
            assertEquals(5, client.flipBudgetImportedSigns("group", card, finding.transactionIds, null, null).reversed)
            client.dismissBudgetSignCheck("group", card, finding.newestDate, null)
            assertNull(client.budgetSignCheck("group", card, isCard = true, encryptionPassword = null))

            val matches = client.budgetCardPaymentMatches("group", card, checking, 1_000, "2026-11-12", null)
            val imported = matches.card!!
            assertEquals("2026-11-11", imported.date)
            val paid = client.payBudgetCard("group", CardPayment(card, checking, 1_000, "2026-11-12", cardMatchId = imported.id), null)
            assertEquals(imported.id, paid.cardTransactionId)
            val ledger = client.budgetAccountLedger("group", checking, "2026-11-01", "2026-11-30", null)
            assertEquals(-1_000L, ledger.single { it.id == paid.fundingTransactionId }.amountMinor)
        }
}
