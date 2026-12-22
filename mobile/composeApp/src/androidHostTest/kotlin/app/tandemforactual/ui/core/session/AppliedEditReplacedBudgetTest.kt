package app.tandemforactual.ui.core.session

import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.beginBudgetMutation
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.hasCachedSnapshot
import app.tandemforactual.data.store.replaceBudgetMutationQueue
import app.tandemforactual.data.store.returnBudgetMutationToQueue
import app.tandemforactual.ui.core.FILE_HAS_RESET_ERROR_CODE
import app.tandemforactual.ui.core.OPERATION_UNCERTAIN_ERROR_CODE
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.SCHEDULE_ACTION_RECORD
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.session.budget.pendingBudgetMutationsFor
import app.tandemforactual.ui.core.session.budget.processQueuedBudgetReorders
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppliedEditReplacedBudgetTest {
    private val assign =
        QueuedBudgetReorder(
            budgetId = "budget-1",
            scopeId = "budget-2026-11",
            kind = BudgetReorderKind.SET_CATEGORY_AMOUNT,
            itemId = "category-1",
            targetId = null,
            desiredOrder = emptyList(),
            encryptionPassword = null,
            payloadJson = """{"month":"2026-11","amountMinor":500}""",
            operationId = "assign",
        )

    @Test
    fun anEditAppliedBeforeClosingStaysWaitingWhenTheBudgetIsResetBeforeTheResend() =
        withSentEdit(CopyWithAppliedEdit("assign")) { session, database ->
            val repository = LocalBudgetRepository(database) { 1_000L }
            session.loadBudgets()
            assertFalse("budget-1" in session.replacedBudgets)
            assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
            assertEquals(QUEUED_STATUS, repository.findWrite("assign")?.status)

            val sender = launch(Dispatchers.Default) { session.budgetQueue.processQueuedBudgetReorders() }
            withTimeout(10_000) {
                while (repository.findWrite("assign")?.lastErrorCode != FILE_HAS_RESET_ERROR_CODE) delay(10)
            }
            sender.cancelAndJoin()

            assertEquals(QUEUED_STATUS, repository.findWrite("assign")?.status)
            assertEquals(listOf("assign"), session.budgetQueue.pendingBudgetMutationsFor("budget-1").map { it.operationId })
            assertTrue("budget-1" in session.replacedBudgets)
            assertEquals(setOf("budget-1"), session.budgetsKeepingChanges())
        }

    @Test
    fun downloadingAgainKeepsAnAppliedEditForReviewWhateverItsLastSendSaid() {
        listOf(FILE_HAS_RESET_ERROR_CODE, "retry-later").forEach { lastError ->
            withSentEdit(CopyWithAppliedEdit("assign")) { session, database ->
                val repository = LocalBudgetRepository(database) { 1_000L }
                repository.returnBudgetMutationToQueue("assign", lastError)

                assertNotNull(session.downloadBudgetAgain("budget-1", null))

                assertHeldForReview(repository.findWrite("assign"))
                assertFalse(repository.beginBudgetMutation("assign"), "never sent to the fresh copy by itself")
            }
        }
    }

    @Test
    fun downloadingAgainKeepsAnAppliedScheduleChangeForReviewButStillSendsOneThatNeverRan() =
        withSentEdit(CopyWithAppliedEdit("skip")) { session, database ->
            val repository = LocalBudgetRepository(database) { 1_000L }
            repository.returnBudgetMutationToQueue("assign", "retry-later")
            val skip = pendingTransactionWrite(action = "skip").copy(recordType = SCHEDULE_ACTION_RECORD, attemptCount = 1)
            database.outboxDao().put(skip.copy(operationId = "skip", idempotencyKey = "skip-key"))

            assertNotNull(session.downloadBudgetAgain("budget-1", null))

            assertHeldForReview(repository.findWrite("skip"))
            assertEquals(QUEUED_STATUS, repository.findWrite("assign")?.status)
        }

    @Test
    fun aCopyThatCanNotBeOpenedMayHaveAppliedTheEdit() =
        withSentEdit(DamagedCopy) { session, database ->
            val repository = LocalBudgetRepository(database) { 1_000L }
            repository.returnBudgetMutationToQueue("assign", "retry-later")
            val untried = assign.copy(operationId = "untried", itemId = "category-2")
            repository.replaceBudgetMutationQueue(
                listOf(assign, untried).map(::budgetMutationItem),
                encodeBudgetReorderQueueMetadata(BudgetReorderQueueState().enqueue(assign).enqueue(untried)),
            )

            assertNotNull(session.downloadBudgetAgain("budget-1", null))

            assertHeldForReview(repository.findWrite("assign"))
            assertEquals(QUEUED_STATUS, repository.findWrite("untried")?.status, "a change never tried can't have been applied")
        }

    @Test
    fun downloadingAgainWaitsForAnEditBeingSent() =
        withSentEdit(CopyWithAppliedEdit("assign")) { session, database ->
            val repository = LocalBudgetRepository(database) { 1_000L }
            listOf(session.budgetQueue.sendMutex, session.schedules.sendMutex).forEach { sending ->
                sending.lock()
                val download = launch(Dispatchers.Default) { session.downloadBudgetAgain("budget-1", null) }
                delay(300)
                assertTrue(download.isActive)
                assertTrue(repository.hasCachedSnapshot("budget-1"))
                download.cancelAndJoin()
                sending.unlock()
            }
        }

    private fun assertHeldForReview(write: OutboxOperationEntity?) {
        assertEquals(UNCERTAIN_STATUS, write?.status)
        assertEquals(OPERATION_UNCERTAIN_ERROR_CODE, write?.lastErrorCode)
    }

    /** A signed-in session whose [assign] was being sent when Tandem closed, with [copy] as the budget's device copy. */
    private fun withSentEdit(
        copy: ActualBudgetFiles,
        block: suspend CoroutineScope.(TandemMobileSession, TandemDatabase) -> Unit,
    ) = runBlocking {
        val database = newDatabase()
        try {
            val repository = LocalBudgetRepository(database) { 1_000L }
            val preferences = AppPreferencesStore(database)
            seedCachedBudget(repository, preferences, withPendingWrite = false, saveOwner = false)
            preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
            repository.replaceBudgetMutationQueue(
                listOf(budgetMutationItem(assign)),
                encodeBudgetReorderQueueMetadata(BudgetReorderQueueState().enqueue(assign)),
            )
            assertTrue(repository.beginBudgetMutation("assign"))
            val session =
                TandemMobileSession(
                    TandemApiClient(http = resetServer(), budgetFiles = copy),
                    database,
                    { 1_000L },
                    memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
                )
            session.restoreStoredSession()
            assertTrue(session.isAuthenticated)
            block(session, database)
            session.stopWork()
        } finally {
            database.close()
        }
    }

    /** A server that still lists the budget but reset its sync history after this device's copy was made. */
    private fun resetServer() =
        HttpClient(
            MockEngine { request ->
                val path = request.url.encodedPath
                if (path.endsWith("/sync/sync")) return@MockEngine respond("file-has-reset", HttpStatusCode.BadRequest)
                val data =
                    when {
                        path.endsWith("/account/validate") -> """{"validated":true}"""
                        path.endsWith("/sync/list-user-files") -> """[{"fileId":"file-1","groupId":"budget-1","name":"Home"}]"""
                        else -> "{}"
                    }
                respond("""{"status":"ok","data":$data}""", HttpStatusCode.OK, headersOf("Content-Type", "application/json"))
            },
        )

    /** A device copy that applied [operationId] just before Tandem closed. */
    private class CopyWithAppliedEdit(
        private val operationId: String,
    ) : KeptCopy() {
        override fun open(budgetId: String): ActualDatabase =
            ActualDatabase(AndroidSQLiteDriver().open(":memory:")).also { db ->
                db.execute("CREATE TABLE messages_clock (id INTEGER PRIMARY KEY, clock TEXT)")
                db.execute(
                    "CREATE TABLE messages_crdt (id INTEGER PRIMARY KEY, timestamp TEXT NOT NULL UNIQUE, " +
                        "dataset TEXT NOT NULL, row TEXT NOT NULL, column TEXT NOT NULL, value BLOB NOT NULL)",
                )
                db.execute(
                    "CREATE TABLE tandem_direct_sync " +
                        "(id INTEGER PRIMARY KEY, file_id TEXT NOT NULL, group_id TEXT NOT NULL, timestamp TEXT)",
                )
                db.execute("INSERT INTO tandem_direct_sync (id, file_id, group_id) VALUES (1, 'file-1', ?)", budgetId)
                db.execute("CREATE TABLE tandem_budget_edits (operation_id TEXT PRIMARY KEY, outcome TEXT NOT NULL)")
                db.execute("INSERT INTO tandem_budget_edits (operation_id, outcome) VALUES (?, '')", operationId)
            }
    }

    private object DamagedCopy : KeptCopy() {
        override fun open(budgetId: String): ActualDatabase = error("The copy can't be read")
    }

    private abstract class KeptCopy : ActualBudgetFiles {
        override fun install(
            budgetId: String,
            bytes: ByteArray,
        ): ActualDatabase = error("The device already has a copy")

        override fun remove(budgetId: String) = Unit

        override fun snapshot(
            budgetId: String,
            write: (path: String) -> Unit,
        ): ByteArray = ByteArray(0)

        override fun retire(
            budgetId: String,
            label: String,
        ) = Unit
    }
}
