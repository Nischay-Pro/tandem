package app.tandemforactual.ui.core.session

import androidx.compose.runtime.snapshots.Snapshot
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.createBudgetAccount
import app.tandemforactual.api.client.createBudgetCategory
import app.tandemforactual.api.client.createBudgetCategoryGroup
import app.tandemforactual.api.client.signInWithPassword
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.ActualTimestamp
import app.tandemforactual.data.actual.MerkleTrie
import app.tandemforactual.data.actual.MessageEnvelope
import app.tandemforactual.data.actual.SyncProtocol
import app.tandemforactual.data.actual.SyncResponse
import app.tandemforactual.data.actual.ZipArchive
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.queued.WaitingActivity
import app.tandemforactual.data.queued.queuedMonths
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.waitingActivityTotal
import app.tandemforactual.ui.core.EMPTY_BUDGET
import app.tandemforactual.ui.core.session.budget.enqueueBudgetCategoryCreate
import app.tandemforactual.ui.core.session.budget.enqueueBudgetCategoryDelete
import app.tandemforactual.ui.core.session.budget.processQueuedBudgetReorders
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.transactions.createTransaction
import app.tandemforactual.ui.core.state.NewSplitPart
import app.tandemforactual.ui.core.state.queuedEdits
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SplitDeleteFlowTest {
    private val start = System.currentTimeMillis() - 5 * HOUR
    private val today = LocalDate.now().toString()

    @Test
    fun aNewCategoryDeletedIntoFoodWhileOffline() =
        withBudget {
            session.synchronize("budget-1", null)
            session.loadLocalRecords("budget-1")
            val zz = checkNotNull(session.budgetQueue.enqueueBudgetCategoryCreate("budget-1", group, "ZZCat", emptyList(), null))
            session.loadLocalRecords("budget-1")
            assertTrue(newExpense("-7.77", zz), session.transactionWriteMessage?.toString())
            assertTrue(newSplit("-100.00", NewSplitPart(-4000, food), NewSplitPart(-6000, zz)), session.transactionWriteMessage?.toString())
            assertTrue(session.budgetQueue.enqueueBudgetCategoryDelete("budget-1", zz, food, null))
            session.loadLocalRecords("budget-1")
            val ops = repository.readPendingWrites("budget-1").filter { it.recordType == "transaction" }
            val offline = queuedMonths(listOf(today.take(7) to month()), moves().queuedEdits(), repository.waitingActivityTotal("budget-1"))
            assertEquals(-10_777L, offline.single().second.foodSpent(food))

            send { moves().isEmpty() && ops.all { status(it.operationId) !in setOf("queued", "sending") } }
            assertTrue(ops.all { status(it.operationId) == "committed" }, "nothing is rejected")
            assertEquals(3, foodRows())
        }

    @Test
    fun anExpenseInASyncedCategoryDeletedIntoFoodWhileOffline() =
        withBudget {
            val pets = tablet.createBudgetCategory("budget-1", group, "Pets", null, "pets")
            session.synchronize("budget-1", null)
            session.loadLocalRecords("budget-1")
            server.down = true
            assertTrue(newExpense("-7.77", pets), session.transactionWriteMessage?.toString())
            assertTrue(
                newSplit("-100.00", NewSplitPart(-4000, rent), NewSplitPart(-6000, pets)),
                session.transactionWriteMessage?.toString(),
            )
            assertTrue(session.budgetQueue.enqueueBudgetCategoryDelete("budget-1", pets, food, null))
            server.down = false
            session.isServerReachable = true
            session.budgetQueue.budgetReorderRetrySignal += 1
            val ops = repository.readPendingWrites("budget-1").filter { it.recordType == "transaction" }
            send { moves().isEmpty() && ops.all { status(it.operationId) !in setOf("queued", "sending") } }
            assertTrue(ops.all { status(it.operationId) == "committed" }, "nothing is rejected")
            assertEquals(2, foodRows())
        }

    @Test
    fun aChainOfNewCategoriesDeletedWhileOffline() =
        withBudget {
            session.synchronize("budget-1", null)
            session.loadLocalRecords("budget-1")
            val one = checkNotNull(session.budgetQueue.enqueueBudgetCategoryCreate("budget-1", group, "One", emptyList(), null))
            val two = checkNotNull(session.budgetQueue.enqueueBudgetCategoryCreate("budget-1", group, "Two", emptyList(), null))
            session.loadLocalRecords("budget-1")
            assertTrue(newExpense("-1.11", one), session.transactionWriteMessage?.toString())
            assertTrue(newExpense("-2.22", two), session.transactionWriteMessage?.toString())
            assertTrue(session.budgetQueue.enqueueBudgetCategoryDelete("budget-1", one, two, null))
            assertTrue(session.budgetQueue.enqueueBudgetCategoryDelete("budget-1", two, food, null))
            val ops = repository.readPendingWrites("budget-1").filter { it.recordType == "transaction" }
            send { moves().isEmpty() && ops.all { status(it.operationId) !in setOf("queued", "sending") } }
            assertTrue(ops.all { status(it.operationId) == "committed" }, "nothing is rejected")
            assertEquals(2, foodRows())
        }

    private fun JsonObject.foodSpent(food: String): Long =
        getValue("categoryGroups")
            .jsonArray
            .flatMap { it.jsonObject.getValue("categories").jsonArray }
            .map { it.jsonObject }
            .first { it.getValue("id").jsonPrimitive.content == food }
            .getValue("spent")
            .jsonPrimitive.content
            .toLong()

    private suspend fun Rig.foodRows(): Int {
        session.synchronize("budget-1", null)
        return repository.findRecords("budget-1", "transaction").count { it.categoryId == food && !it.remoteDeleted }
    }

    private suspend fun Rig.newExpense(
        amount: String,
        category: String,
    ) = session.transactions.createTransaction("budget-1", account, null, category, amount, today, "", null)

    private suspend fun Rig.newSplit(
        amount: String,
        vararg lines: NewSplitPart,
    ) = session.transactions.createTransaction("budget-1", account, null, null, amount, today, "split", null, splitLines = lines.toList())

    private fun Rig.month(): JsonObject {
        val category = """"budgeted":0,"spent":0,"balance":0,"carryover":false"""
        return Json
            .parseToJsonElement(
                """{"month":"${today.take(MONTH_LENGTH)}","toBudget":0,"incomeAvailable":0,"lastMonthOverspent":0,""" +
                    """"forNextMonth":0,"totalBudgeted":0,"totalSpent":0,"totalBalance":0,"totalIncome":0,""" +
                    """"categoryGroups":[{"id":"$group","is_income":false,"categories":[""" +
                    """{"id":"$food",$category},{"id":"$rent",$category}]}]}""",
            ).jsonObject
    }

    private class Rig(
        val session: TandemMobileSession,
        val tablet: TandemApiClient,
        val server: PlainActualServer,
        val repository: LocalBudgetRepository,
        val group: String,
        val account: String,
        val food: String,
        val rent: String,
        private val setTime: (Long) -> Unit,
    ) {
        var time = 0L
            set(value) {
                field = value
                setTime(value)
            }

        fun moves() = session.budgetQueue.budgetReorderQueue.moves

        suspend fun status(operationId: String) = repository.findWrite(operationId)?.status
    }

    private suspend fun Rig.send(done: suspend Rig.() -> Boolean) =
        runBlocking {
            time = maxOf(time, start + 4 * HOUR)
            val sender = launch(Dispatchers.Default) { session.budgetQueue.processQueuedBudgetReorders() }
            try {
                withTimeout(WAIT_MILLIS) {
                    while (!done()) {
                        Snapshot.sendApplyNotifications()
                        delay(50)
                    }
                }
            } finally {
                sender.cancelAndJoin()
            }
        }

    private fun withBudget(block: suspend Rig.() -> Unit) =
        runBlocking {
            val database = newDatabase()
            try {
                var now = start
                val server = PlainActualServer()
                val tablet = TandemApiClient(http = server.http, budgetFiles = FilesOnDisk(), now = { now })
                tablet.signInWithPassword(FIRST_SERVER, "test", "Tablet")
                val group = tablet.createBudgetCategoryGroup("budget-1", "Home", false, null, "group")
                val food = tablet.createBudgetCategory("budget-1", group, "Food", null, "food")
                val rent = tablet.createBudgetCategory("budget-1", group, "Rent", null, "rent")
                val account = tablet.createBudgetAccount("budget-1", "Checking", false, null, null)
                val repository = LocalBudgetRepository(database) { now }
                val preferences = AppPreferencesStore(database)
                seedCachedBudget(repository, preferences, withPendingWrite = false, saveOwner = false)
                preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
                val session =
                    TandemMobileSession(
                        TandemApiClient(http = server.http, budgetFiles = FilesOnDisk(), now = { now }),
                        database,
                        { now },
                        memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
                    )
                session.restoreStoredSession()
                assertTrue(session.isAuthenticated)
                session.loadBudgets()
                assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
                Rig(session, tablet, server, repository, group, account, food, rent) { now = it }.also { it.time = start + HOUR }.block()
                session.stopWork()
            } finally {
                database.close()
            }
        }

    /** An Actual server with one empty budget that downloads and syncs. */
    class PlainActualServer(
        database: ByteArray = File("src/commonMain/composeResources/$EMPTY_BUDGET").readBytes(),
    ) {
        @Volatile var down = false

        /** While set, the next sync says it arrived on [held] and waits for this. */
        @Volatile var hold: CompletableDeferred<Unit>? = null
        val held = CompletableDeferred<Unit>()

        private val archive = ZipArchive.write(mapOf("db.sqlite" to database))
        private val messages = linkedMapOf<String, MessageEnvelope>()
        private var merkle = MerkleTrie.fromJson("{}")

        val http =
            HttpClient(
                MockEngine { request ->
                    if (down) throw java.io.IOException("offline")
                    val file = """"fileId":"file-1","groupId":"budget-1","name":"Home""""
                    val path = request.url.encodedPath
                    val data =
                        when {
                            path.endsWith("/sync/sync") -> {
                                hold?.let {
                                    held.complete(Unit)
                                    it.await()
                                }
                                return@MockEngine respond(sync((request.body as OutgoingContent.ByteArrayContent).bytes()))
                            }

                            path.endsWith("/sync/download-user-file") -> {
                                return@MockEngine respond(archive)
                            }

                            path.endsWith("/account/validate") -> {
                                """{"validated":true}"""
                            }

                            path.endsWith("/account/login") -> {
                                """{"token":"tablet-token"}"""
                            }

                            path.endsWith("/sync/list-user-files") -> {
                                "[{$file}]"
                            }

                            path.endsWith("/sync/get-user-file-info") -> {
                                "{$file}"
                            }

                            else -> {
                                "{}"
                            }
                        }
                    val body = """{"status":"ok","methods":[{"method":"password","active":1}],"data":$data}"""
                    respond(body, HttpStatusCode.OK, headersOf("Content-Type", "application/json"))
                },
            )

        @Synchronized
        private fun sync(body: ByteArray): ByteArray {
            val sent = SyncProtocol.decodeRequest(body)
            for (message in sent.messages) {
                if (messages.putIfAbsent(message.timestamp, message) == null) {
                    merkle = merkle.insert(checkNotNull(ActualTimestamp.parse(message.timestamp)))
                }
            }
            val known = sent.messages.map { it.timestamp }.toSet()
            val missing = messages.values.filter { it.timestamp > sent.since && it.timestamp !in known }
            return SyncProtocol.encode(SyncResponse(missing, merkle.prune().toJson().toString()))
        }
    }

    internal class FilesOnDisk : ActualBudgetFiles {
        private var file: File? = null

        override fun open(budgetId: String): ActualDatabase? = file?.let { ActualDatabase(AndroidSQLiteDriver().open(it.path)) }

        override fun install(
            budgetId: String,
            bytes: ByteArray,
        ): ActualDatabase {
            file = File.createTempFile("copy", ".sqlite").apply { writeBytes(bytes) }
            return checkNotNull(open(budgetId))
        }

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

    private companion object {
        const val MONTH_LENGTH = 7
        const val HOUR = 3_600_000L
        const val WAIT_MILLIS = 60_000L
    }
}
