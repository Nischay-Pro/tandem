package app.tandemforactual.api.client

import androidx.room3.Room
import app.tandemforactual.data.actual.createPayee
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.BudgetReadOnlyException
import app.tandemforactual.data.store.BudgetSyncRemoteException
import app.tandemforactual.data.store.PreferenceWriteLock
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.WriteLock
import app.tandemforactual.data.store.claimBudgets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class ReadOnlyBudgetTest {
    @Test
    fun aReadOnlyClientDownloadsButNeverChangesTheBudget(): Unit =
        runBlocking {
            val server = FakeActualServer()
            var reason: ReadOnlyReason? = null
            val phone =
                TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { TODAY }, writeLock = WriteLock { reason })
            phone.signInWithPassword("https://budget.example", "test", "Phone")
            val tablet = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { TODAY })
            tablet.signInWithPassword("https://budget.example", "test", "Tablet")
            val cache = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val budget = phone.budget("group").also { it.sync() }
                reason = ReadOnlyReason.LOCKED

                val refused = assertFailsWith<TandemApiException> { phone.edit("group") { it.createPayee("Blocked") } }
                assertEquals(READ_ONLY_ERROR, refused.errorCode)
                assertEquals(403, refused.httpStatus)
                assertFailsWith<BudgetReadOnlyException> { budget.undoChange("any", { emptySet() }) { emptyList() } }
                assertFailsWith<BudgetReadOnlyException> { budget.bankSync(TODAY) }
                assertFailsWith<BudgetReadOnlyException> { budget.submit("op", "tandem:x", "create", JsonObject(emptyMap()), null) }
                assertFalse(phone.claimDueBankSync("group", null, AppPreferencesStore(cache), System.currentTimeMillis()))
                val queued = assertFailsWith<BudgetSyncRemoteException> { DirectBudgetSyncRemote(phone).submitOperation(create(), null) }
                assertEquals(READ_ONLY_ERROR, queued.errorCode)
                assertTrue(queued.isRetryableBeforeSubmission)

                tablet.edit("group") { it.createPayee("From the tablet") }
                val onServer = server.messages.size
                budget.refreshProjection(TODAY)
                assertEquals(onServer, server.messages.size)
                assertTrue(budget.snapshot(TODAY).records.any { it.type == "payee" && it.body["name"] == JsonPrimitive("From the tablet") })

                reason = null
                phone.edit("group") { it.createPayee("Allowed") }
                assertTrue(server.messages.size > onServer)
            } finally {
                cache.closeDatabase()
                phone.close()
                tablet.close()
            }
        }

    @Test
    fun aReadOnlySyncNeverSaysActualHasEverything(): Unit =
        runBlocking {
            val server = FakeActualServer()
            var reason: ReadOnlyReason? = null
            val phone =
                TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { TODAY }, writeLock = WriteLock { reason })
            phone.signInWithPassword("https://budget.example", "test", "Phone")
            try {
                phone.edit("group") { it.createPayee("Sent") }
                val sent = server.messages.size
                server.failUploads = true
                phone.edit("group") { it.createPayee("Waiting") }
                server.failUploads = false
                reason = ReadOnlyReason.LOCKED

                assertFalse(phone.budgetCopyReachedActual("group", null))
                assertEquals(sent, server.messages.size)

                reason = null
                assertTrue(phone.budgetCopyReachedActual("group", null))
                assertTrue(server.messages.size > sent)
            } finally {
                phone.close()
            }
        }

    @Test
    fun aBudgetFromAnotherServerIsNeitherSyncedNorChanged(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val cache = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            val preferences = AppPreferencesStore(cache)
            val phone =
                TandemApiClient(
                    http = server.http,
                    budgetFiles = TempBudgetFiles(),
                    today = { TODAY },
                    writeLock = PreferenceWriteLock(cache),
                )
            try {
                preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, "first")
                phone.signInWithPassword("https://budget.example", "test", "Phone")
                val budget = phone.budget("group").also { it.sync() }
                preferences.claimBudgets("first", listOf("group"))
                preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, "second")
                val sent = server.messages.size

                val refused = assertFailsWith<BudgetReadOnlyException> { budget.sync() }

                assertEquals(ReadOnlyReason.OTHER_SERVER, refused.reason)
                assertFailsWith<BudgetReadOnlyException> { budget.bankSync(TODAY) }
                assertFalse(phone.claimDueBankSync("group", null, preferences, System.currentTimeMillis()))
                assertEquals(sent, server.messages.size)
            } finally {
                cache.closeDatabase()
                phone.close()
            }
        }

    private fun create() =
        OutboxOperationEntity(
            operationId = "op-1",
            idempotencyKey = "key-1",
            budgetId = "group",
            recordType = "transaction",
            recordId = "tandem:new",
            action = "CREATE",
            baseRevision = null,
            baseSnapshotJson = null,
            patchJson = "{}",
            optimisticJson = null,
            optimisticRecordDate = null,
            optimisticAccountId = null,
            optimisticCategoryId = null,
            optimisticPayeeId = null,
            optimisticAmountMinor = null,
            optimisticBudgetMonth = null,
            status = "sending",
            attemptCount = 0,
            serverOperationId = null,
            lastErrorCode = null,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
        )

    private companion object {
        const val TODAY = "2026-11-21"
    }
}
