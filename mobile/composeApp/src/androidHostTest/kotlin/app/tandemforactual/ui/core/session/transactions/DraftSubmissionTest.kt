package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.claimNextWrite
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.markWriteRejected
import app.tandemforactual.data.store.markWriteUncertain
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.supersededByCode
import app.tandemforactual.ui.core.INVALID_REQUEST_ERROR_CODE
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.cachedRecord
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.seedOwnedBudget
import app.tandemforactual.ui.core.session.signedOutSession
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DraftSubmissionTest {
    private class Budget(
        val repository: LocalBudgetRepository,
        val session: TandemMobileSession,
        val database: TandemDatabase,
    )

    private fun withBudget(block: suspend Budget.() -> Unit) =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = seedOwnedBudget(database, records)
                val session = signedOutSession(database)
                session.loadLocalRecords("budget-1")
                Budget(repository, session, database).block()
            } finally {
                database.close()
            }
        }

    private val records =
        listOf(
            cachedRecord("account", "checking", "r1", """{"id":"checking","name":"Everyday Checking","offbudget":false}"""),
            cachedRecord("category", "groceries", "r2", """{"id":"groceries","name":"Groceries"}"""),
        )

    private suspend fun Budget.save(
        id: String,
        amountText: String = "-42.50",
    ) = session.transactions.createTransaction(
        budgetId = "budget-1",
        accountId = "checking",
        payeeId = null,
        categoryId = "groceries",
        amountText = amountText,
        dateText = "2026-11-12",
        notes = "Weekly shop",
        encryptionPassword = null,
        transactionId = id,
        operationId = id,
    )

    private suspend fun Budget.writes() = repository.readPendingWrites("budget-1").filter { it.recordType == "transaction" }

    @Test
    fun aDeathBeforeTheWriteLeavesNothingToFindSoTheFormComesBackFilled() =
        withBudget {
            assertEquals(false, session.transactions.draftSaved("budget-1", "draft-1"))
            assertEquals(emptyList(), writes())
        }

    @Test
    fun aDeathAfterTheWriteIsFoundByItsIdSoTheFormIsDroppedQuietly() =
        withBudget {
            assertTrue(save("draft-1"))

            assertEquals(true, session.transactions.draftSaved("budget-1", "draft-1"))
        }

    @Test
    fun aDeathDuringTheWriteIsFoundWhateverStateItsWriteIsIn() =
        withBudget {
            assertTrue(save("draft-1"))
            val write = writes().single()
            repository.claimNextWrite("budget-1")
            repository.markWriteUncertain(write.operationId, "network-error")

            assertEquals(true, session.transactions.draftSaved("budget-1", "draft-1"))
        }

    @Test
    fun aWriteTurnedDownDidNotSaveTheEntrySoTheFormComesBack() =
        withBudget {
            assertTrue(save("draft-1"))
            val write = writes().single()
            repository.claimNextWrite("budget-1")
            repository.markWriteRejected(write.operationId, INVALID_REQUEST_ERROR_CODE)

            assertEquals(false, session.transactions.draftSaved("budget-1", "draft-1"))
        }

    @Test
    fun aWriteAnotherEditReplacedStillCountsAsSavedAndKeepsItsId() =
        withBudget {
            assertTrue(save("draft-1"))
            val outbox = database.outboxDao()
            val first = writes().single()
            outbox.insert(first.copy(operationId = "bulk-op", idempotencyKey = "bulk:g1:bulk-op"))
            outbox.put(first.copy(status = "superseded", lastErrorCode = supersededByCode("bulk-op")))

            assertEquals(true, session.transactions.draftSaved("budget-1", "draft-1"))
            assertEquals("draft-1", session.transactions.usableDraftId("budget-1", "draft-1"))
        }

    @Test
    fun aCreateBroughtBackUnderANewOperationIdStillCountsAsTheSavedEntry() =
        withBudget {
            assertTrue(save("draft-1"))
            val outbox = database.outboxDao()
            val first = writes().single()
            outbox.put(first.copy(status = "discarded"))
            outbox.insert(first.copy(operationId = "restored-op", idempotencyKey = "restored:restored-op", status = "queued"))

            assertEquals(true, session.transactions.draftSaved("budget-1", "draft-1"))
            assertEquals("draft-1", session.transactions.usableDraftId("budget-1", "draft-1"))
        }

    @Test
    fun savingTwiceWithTheSameIdGivesOneEntry() =
        withBudget {
            assertTrue(save("draft-1"))
            assertTrue(save("draft-1"))

            assertEquals(1, writes().size)
            assertNotNull(repository.findRecord("budget-1", "transaction", "draft-1"))
        }

    @Test
    fun aDifferentDraftIsNeverTakenForTheSavedOne() =
        withBudget {
            assertTrue(save("draft-1"))

            assertEquals(false, session.transactions.draftSaved("budget-1", "draft-2"))
        }

    @Test
    fun aTurnedDownTryGivesTheDraftAFreshIdAndAnOpenOneKeepsIt() =
        withBudget {
            assertEquals("draft-1", session.transactions.usableDraftId("budget-1", "draft-1"))
            assertTrue(save("draft-1"))
            assertEquals("draft-1", session.transactions.usableDraftId("budget-1", "draft-1"))

            val write = writes().single()
            repository.claimNextWrite("budget-1")
            repository.markWriteRejected(write.operationId, INVALID_REQUEST_ERROR_CODE)

            assertNotEquals("draft-1", session.transactions.usableDraftId("budget-1", "draft-1"))
        }
}
