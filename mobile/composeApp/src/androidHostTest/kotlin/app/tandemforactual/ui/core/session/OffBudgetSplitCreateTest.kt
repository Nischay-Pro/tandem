package app.tandemforactual.ui.core.session

import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.session.transactions.createTransaction
import app.tandemforactual.ui.core.state.NewSplitPart
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A split on an off-budget account keeps its lines without categories, as Actual does, instead of being dropped on Save. */
@RunWith(RobolectricTestRunner::class)
class OffBudgetSplitCreateTest {
    private val brokerage = cachedRecord("account", "brokerage", "r1", """{"id":"brokerage","name":"Brokerage","offbudget":true}""")
    private val groceries = cachedRecord("category", "groceries", "r2", """{"id":"groceries","name":"Groceries"}""")

    @Test
    fun splitLinesOnAnOffBudgetAccountAreSavedWithoutCategories() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = seedOwnedBudget(database, listOf(brokerage, groceries))
                val session = signedOutSession(database)
                session.loadLocalRecords("budget-1")

                assertTrue(
                    session.transactions.createTransaction(
                        budgetId = "budget-1",
                        accountId = "brokerage",
                        payeeId = null,
                        categoryId = null,
                        amountText = "-10.00",
                        dateText = "2026-11-12",
                        notes = "",
                        encryptionPassword = null,
                        splitLines = listOf(NewSplitPart(-600L, "groceries"), NewSplitPart(-400L, "")),
                    ),
                    session.transactionWriteMessage?.toString(),
                )

                val writes = repository.readPendingWrites("budget-1")
                val create = writes.single { it.recordType == "transaction" }
                val patch = Json.parseToJsonElement(create.patchJson)
                val children = patch.jsonObject.getValue("subtransactions").jsonArray
                val lines = children.map { it.jsonObject }
                assertEquals(listOf(-600L, -400L), lines.map { it.getValue("amount").toString().toLong() })
                assertTrue(lines.all { it.getValue("category") is JsonNull })
            } finally {
                database.close()
            }
        }

    @Test
    fun aSplitWithoutCategoriesIsReadyOnlyForAnOffBudgetAccount() {
        val split = TransactionSplitDraft(listOf(SplitLine(1, "6.00"), SplitLine(2, "4.00")))
        val parse: (String) -> Long? = { it.replace(".", "").toLongOrNull() }

        assertFalse(split.isReady(1_000L, parse))
        assertTrue(split.isReady(1_000L, parse, needsCategories = false))
    }
}
