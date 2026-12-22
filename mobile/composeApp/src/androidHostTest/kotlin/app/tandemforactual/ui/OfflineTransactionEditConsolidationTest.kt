package app.tandemforactual.ui
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.claimNextWrite
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.readSyncCheckpoint
import app.tandemforactual.data.store.returnWriteToQueue
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.blockedTransactionEditMessage
import app.tandemforactual.ui.core.session.transactions.updateTransaction
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_transaction_matches_actual
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OfflineTransactionEditConsolidationTest {
    @Test
    fun aSecondEditAfterAnOfflineSendFailureUpdatesTheSameWaitingOperation() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = seededRepository(database)
                val session = TandemMobileSession(TandemApiClient(), database, { 100L })

                assertTrue(session.edit("11.00", "first offline edit", -1_000L))
                val first = repository.readPendingWrites(BUDGET).single()
                val sending = repository.claimNextWrite(BUDGET)
                assertEquals(first.operationId, sending?.operationId)
                repository.returnWriteToQueue(first.operationId, "network-unavailable")

                assertTrue(session.edit("12.00", "revised while offline", -1_100L))

                val waiting = repository.readPendingWrites(BUDGET).single()
                val patch = Json.parseToJsonElement(waiting.patchJson).jsonObject
                val optimistic =
                    Json
                        .parseToJsonElement(
                            repository.findRecord(BUDGET, "transaction", TRANSACTION_ID)?.localJson
                                ?: error("Expected the edited transaction overlay"),
                        ).jsonObject

                assertEquals(first.operationId, waiting.operationId)
                assertEquals(first.idempotencyKey, waiting.idempotencyKey)
                assertEquals(1, waiting.attemptCount)
                assertEquals("queued", waiting.status)
                assertEquals(-1_200L, patch.long("amount"))
                assertEquals("revised while offline", patch.text("notes"))
                assertEquals(-1_200L, optimistic.long("amount"))
                assertEquals("revised while offline", optimistic.text("notes"))
            } finally {
                database.close()
            }
        }

    @Test
    fun anEditThatIsCurrentlySendingCannotBeConsolidated() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = seededRepository(database)
                val session = TandemMobileSession(TandemApiClient(), database, { 100L })
                assertTrue(session.edit("11.00", "first edit", -1_000L))
                repository.claimNextWrite(BUDGET)

                val saved = session.edit("12.00", "second edit", -1_100L)

                assertFalse(saved)
                assertEquals(blockedTransactionEditMessage("sending"), session.transactionWriteMessage)
                assertEquals(1, repository.readPendingWrites(BUDGET).size)
                assertEquals("sending", repository.readPendingWrites(BUDGET).single().status)
            } finally {
                database.close()
            }
        }

    @Test
    fun aSecondEditAfterARemotePullUsesTheLatestActualRevision() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = seededRepository(database)
                val session = TandemMobileSession(TandemApiClient(), database, { 100L })
                assertTrue(session.edit("11.00", "first offline edit", -1_000L))
                val first = repository.readPendingWrites(BUDGET).single()
                repository.claimNextWrite(BUDGET)
                repository.returnWriteToQueue(first.operationId, "network-unavailable")

                val updatedActual =
                    originalTransaction().copy(
                        revision = "revision-2",
                        bodyJson = originalTransaction().bodyJson.replace("-1000", "-1500"),
                        amountMinor = -1_500L,
                    )
                repository.applyFullSnapshot(
                    budgetId = BUDGET,
                    generation = GENERATION,
                    cursor = "cursor-2",
                    expectedCheckpoint = repository.readSyncCheckpoint(BUDGET),
                    records = listOf(updatedActual),
                )

                assertTrue(session.edit("14.00", "revised after pull", -1_100L))

                val merged = repository.readPendingWrites(BUDGET).single()
                val patch = Json.parseToJsonElement(merged.patchJson).jsonObject
                val rebasedSnapshot =
                    Json
                        .parseToJsonElement(merged.baseSnapshotJson ?: error("Missing edit base"))
                        .jsonObject
                assertEquals(first.operationId, merged.operationId)
                assertEquals("revision-2", merged.baseRevision)
                assertEquals(-1_500L, rebasedSnapshot.long("amount"))
                assertEquals(-1_400L, patch.long("amount"))
                assertEquals("revised after pull", patch.text("notes"))
            } finally {
                database.close()
            }
        }

    @Test
    fun revertingAFailedOfflineEditToActualRemovesTheWaitingEdit() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = seededRepository(database)
                val session = TandemMobileSession(TandemApiClient(), database, { 100L })
                assertTrue(session.edit("11.00", "offline edit", -1_000L))
                val first = repository.readPendingWrites(BUDGET).single()
                repository.claimNextWrite(BUDGET)
                repository.returnWriteToQueue(first.operationId, "network-unavailable")

                assertTrue(session.edit("10.00", "original", -1_100L))

                assertEquals("discarded", repository.findWrite(first.operationId)?.status)
                val restored = repository.findRecord(BUDGET, "transaction", TRANSACTION_ID)
                assertEquals(originalTransaction().bodyJson, restored?.remoteJson)
                assertNull(repository.findRecord(BUDGET, "transaction", TRANSACTION_ID)?.localJson)
                assertNull(session.transactionWriteMessage)
                val notice = session.transactions.undoNotice
                assertEquals(uiText(Res.string.session_transaction_matches_actual), notice?.message)
                assertEquals(InlineMessageKind.INFO, notice?.kind)
            } finally {
                database.close()
            }
        }

    private suspend fun seededRepository(database: TandemDatabase): LocalBudgetRepository {
        val repository = LocalBudgetRepository(database) { 100L }
        repository.applyFullSnapshot(
            budgetId = BUDGET,
            generation = GENERATION,
            cursor = "cursor-1",
            expectedCheckpoint = null,
            records = listOf(originalTransaction()),
        )
        return repository
    }

    private suspend fun TandemMobileSession.edit(
        amountText: String,
        notes: String,
        originalAmountMinor: Long,
    ): Boolean =
        transactions.updateTransaction(
            budgetId = BUDGET,
            transactionId = TRANSACTION_ID,
            amountText = amountText,
            notes = notes,
            originalAmountMinor = originalAmountMinor,
            transactionType = "Spending",
        )

    private fun JsonObject.text(key: String): String = getValue(key).jsonPrimitive.content

    private fun JsonObject.long(key: String): Long = text(key).toLong()

    private fun newDatabase(): TandemDatabase =
        Room
            .inMemoryDatabaseBuilder<TandemDatabase>()
            .setDriver(AndroidSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()

    private fun originalTransaction() =
        RemoteBudgetRecord(
            budgetId = BUDGET,
            recordType = "transaction",
            recordId = TRANSACTION_ID,
            revision = "revision-1",
            bodyJson = """{"id":"$TRANSACTION_ID","amount":-1000,"date":"2026-11-01","account":"checking","notes":"original"}""",
            generation = GENERATION,
            recordDate = "2026-11-01",
            accountId = "checking",
            amountMinor = -1_000L,
            budgetMonth = "2026-11",
        )

    private companion object {
        const val GENERATION = "generation-1"
    }
}
