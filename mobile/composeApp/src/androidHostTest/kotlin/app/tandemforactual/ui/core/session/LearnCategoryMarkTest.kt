package app.tandemforactual.ui.core.session

import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.session.transactions.createTransaction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Only an entry saved in the form tells Actual to learn the payee's category from it. */
@RunWith(RobolectricTestRunner::class)
class LearnCategoryMarkTest {
    private val checking = cachedRecord("account", "checking", "r1", """{"id":"checking","name":"Checking"}""")
    private val groceries = cachedRecord("category", "groceries", "r2", """{"id":"groceries","name":"Groceries"}""")

    @Test
    fun aFormSaveCarriesTheMarkAndAnotherSaveDoesNot(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = seedOwnedBudget(database, listOf(checking, groceries))
                val session = signedOutSession(database)
                session.loadLocalRecords("budget-1")

                saved(session, "2026-11-12", learnCategories = true)
                saved(session, "2026-11-13", learnCategories = false)

                val patches =
                    repository
                        .readPendingWrites("budget-1")
                        .filter { it.recordType == "transaction" }
                        .map { Json.parseToJsonElement(it.patchJson).jsonObject }
                        .associateBy { it.getValue("date").jsonPrimitive.content }
                val marked = patches.getValue("2026-11-12")
                val unmarked = patches.getValue("2026-11-13")
                assertEquals("true", marked.getValue("teaches_categories").jsonPrimitive.content)
                assertNull(unmarked["teaches_categories"])
            } finally {
                database.close()
            }
        }

    private suspend fun saved(
        session: TandemMobileSession,
        date: String,
        learnCategories: Boolean,
    ) = assertEquals(
        true,
        session.transactions.createTransaction(
            budgetId = "budget-1",
            accountId = "checking",
            payeeId = null,
            categoryId = "groceries",
            amountText = "-18.40",
            dateText = date,
            notes = "",
            encryptionPassword = null,
            learnCategories = learnCategories,
        ),
        session.transactionWriteMessage?.toString(),
    )
}
