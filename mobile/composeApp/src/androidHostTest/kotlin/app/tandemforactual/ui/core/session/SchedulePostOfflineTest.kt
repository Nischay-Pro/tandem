package app.tandemforactual.ui.core.session

import androidx.compose.runtime.snapshots.Snapshot
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.createBudgetAccount
import app.tandemforactual.api.client.manageBudgetSchedule
import app.tandemforactual.api.client.signInWithPassword
import app.tandemforactual.data.actual.ActualTimestamp
import app.tandemforactual.data.actual.MerkleTrie
import app.tandemforactual.data.actual.MessageEnvelope
import app.tandemforactual.data.actual.SyncProtocol
import app.tandemforactual.data.actual.SyncResponse
import app.tandemforactual.data.actual.ZipArchive
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.readScheduleActionQueue
import app.tandemforactual.ui.core.EMPTY_BUDGET
import app.tandemforactual.ui.core.POST_ACTION
import app.tandemforactual.ui.core.SKIP_ACTION
import app.tandemforactual.ui.core.session.schedules.manageBudgetSchedule
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import java.io.File
import java.net.ConnectException
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A schedule posted or skipped while Actual can't be reached waits on the device and reaches it exactly once. */
@RunWith(RobolectricTestRunner::class)
class SchedulePostOfflineTest {
    private val due = LocalDate.now().plusDays(10).toString()

    @Test
    fun aPostSentToAServerThatNeverAnswersWaitsThroughAClosedAppAndIsMadeOnce() = closedWhileSending(POST_ACTION, Fault.SILENT)

    @Test
    fun aSkipSentToAServerThatNeverAnswersMovesTheDateOnce() = closedWhileSending(SKIP_ACTION, Fault.SILENT)

    @Test
    fun aPostActualStoredWithoutAnsweringBeforeTheAppClosedIsNotMadeTwice() = closedWhileSending(POST_ACTION, Fault.STORED_SILENT)

    @Test
    fun aSkipActualStoredWithoutAnsweringBeforeTheAppClosedMovesTheDateOnce() = closedWhileSending(SKIP_ACTION, Fault.STORED_SILENT)

    @Test
    fun aPostInterruptedOnTwoStartsInARowIsMadeOnce() = closedWhileSending(POST_ACTION, Fault.SILENT, Fault.SILENT)

    @Test
    fun aPostActualStoredThatIsInterruptedAgainOnTheNextStartIsNotMadeTwice() =
        closedWhileSending(POST_ACTION, Fault.STORED_SILENT, Fault.SILENT)

    @Test
    fun aPostAnsweredAfterTheTimeLimitIsNotMadeTwice() =
        withSchedule {
            server.fault = Fault.STORED_LATE
            act(POST_ACTION)
            sendUntil { queue().isEmpty() }
            server.fault = null
            session.synchronize(BUDGET, null)
            assertDoneOnce(POST_ACTION)
        }

    @Test
    fun aPostRefusedByTheServerWaitsAndIsMadeOnce() =
        withSchedule {
            server.fault = Fault.REFUSED
            act(POST_ACTION)
            // The screen's list is read again after the store, and the next sender goes by the list.
            sendUntil {
                session.schedules.pendingScheduleActions
                    .singleOrNull()
                    ?.let { it.status == "queued" && it.lastErrorCode != null } ==
                    true
            }
            assertWaiting()
            server.fault = null
            session.schedules.retryQueuedScheduleActions()
            sendUntil { queue().isEmpty() }
            assertDoneOnce(POST_ACTION)
        }

    private fun closedWhileSending(
        action: String,
        vararg faults: Fault,
    ) = withSchedule {
        act(action)
        // One fault for each time the app closes with the change being sent.
        faults.forEach { fault ->
            server.fault = fault
            server.unanswered = CompletableDeferred()
            sendUntil { server.unanswered.isCompleted }
            assertEquals("sending", queue().single().status)

            server.fault = Fault.REFUSED
            restart()
            session.schedules.restoreScheduleActionQueue()
            session.loadLocalRecords(BUDGET)
            if (fault == Fault.SILENT) assertWaiting()
        }

        server.fault = null
        sendUntil { queue().isEmpty() }
        session.synchronize(BUDGET, null)
        assertDoneOnce(action)
    }

    private fun Rig.assertWaiting() {
        assertEquals(1, session.waitingEditCount(BUDGET))
        assertEquals(0, session.reviewEditCount(BUDGET))
    }

    private fun Rig.assertDoneOnce(action: String) {
        assertEquals(if (action == POST_ACTION) 1 else 0, server.rowsLinkedTo(SCHEDULE))
        assertEquals(2, server.nextDates().size, "the schedule moved on once")
    }

    private suspend fun Rig.act(action: String) {
        val transaction = buildJsonObject { put("transactionId", "posted-1") }
        val saved =
            session.schedules.manageBudgetSchedule(
                BUDGET,
                SCHEDULE,
                action,
                null,
                null,
                transaction.takeIf { action == POST_ACTION },
                expectedNextDate = due,
            )
        assertEquals(true, saved, session.budgetActionMessage?.toString())
    }

    private class Rig(
        val database: TandemDatabase,
        val repository: LocalBudgetRepository,
        val server: Server,
        val files: SplitDeleteFlowTest.FilesOnDisk,
    ) {
        lateinit var session: TandemMobileSession

        suspend fun queue() = repository.readScheduleActionQueue()

        /** A new process over the same database and copy. */
        suspend fun restart() {
            session =
                TandemMobileSession(
                    TandemApiClient(http = server.http, budgetFiles = files),
                    database,
                    System::currentTimeMillis,
                    memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
                )
            session.restoreStoredSession()
            session.loadBudgets()
        }

        suspend fun sendUntil(done: suspend () -> Boolean) =
            coroutineScope {
                val sender = launch(Dispatchers.Default) { session.schedules.processQueuedScheduleActions() }
                try {
                    val finished =
                        withTimeoutOrNull(WAIT_MILLIS) {
                            while (!done()) {
                                Snapshot.sendApplyNotifications()
                                delay(20)
                            }
                        }
                    assertNotNull(finished, "still ${queue().map { it.status to it.lastErrorCode }}")
                } finally {
                    sender.cancelAndJoin()
                }
            }
    }

    private fun withSchedule(block: suspend Rig.() -> Unit) =
        runBlocking {
            val database = newDatabase()
            try {
                val server = Server()
                val tablet = TandemApiClient(http = server.http, budgetFiles = SplitDeleteFlowTest.FilesOnDisk())
                tablet.signInWithPassword(FIRST_SERVER, "test", "Tablet")
                val account = tablet.createBudgetAccount(BUDGET, "Joint current", false, null, null)
                val fields =
                    buildJsonObject {
                        put("accountId", account)
                        put("amountOp", "is")
                        put("amountMinor", -3300)
                        put(
                            "date",
                            buildJsonObject {
                                put("frequency", "monthly")
                                put("start", due)
                            },
                        )
                    }
                tablet.manageBudgetSchedule(BUDGET, SCHEDULE, "create", "Car service plan", null, fields)
                val repository = LocalBudgetRepository(database) { System.currentTimeMillis() }
                val preferences = AppPreferencesStore(database)
                seedCachedBudget(repository, preferences, withPendingWrite = false, saveOwner = false)
                preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
                val rig = Rig(database, repository, server, SplitDeleteFlowTest.FilesOnDisk())
                rig.restart()
                rig.session.synchronize(BUDGET, null)
                rig.session.loadLocalRecords(BUDGET)
                rig.block()
                rig.session.stopWork()
            } finally {
                database.close()
            }
        }

    private enum class Fault { SILENT, STORED_SILENT, STORED_LATE, REFUSED }

    /** An Actual server with one empty budget; [fault] is how it fails. */
    private class Server {
        @Volatile var fault: Fault? = null

        @Volatile var unanswered = CompletableDeferred<Unit>()

        private val archive = ZipArchive.write(mapOf("db.sqlite" to File("src/commonMain/composeResources/$EMPTY_BUDGET").readBytes()))
        private val messages = linkedMapOf<String, MessageEnvelope>()
        private var merkle = MerkleTrie.fromJson("{}")

        val http =
            HttpClient(
                MockEngine { request ->
                    if (fault == Fault.REFUSED) throw ConnectException("refused")
                    if (fault == Fault.SILENT) silence()
                    val file = """"fileId":"file-1","groupId":"$BUDGET","name":"Home""""
                    val path = request.url.encodedPath
                    val data =
                        when {
                            path.endsWith("/sync/sync") -> {
                                val body = (request.body as OutgoingContent.ByteArrayContent).bytes()
                                val carries = SyncProtocol.decodeRequest(body).messages.isNotEmpty()
                                val reply = sync(body)
                                if (carries && fault == Fault.STORED_SILENT) silence()
                                if (carries && fault == Fault.STORED_LATE) throw SocketTimeoutException("late", null)
                                return@MockEngine respond(reply)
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

        private suspend fun silence(): Nothing {
            unanswered.complete(Unit)
            awaitCancellation()
        }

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

        @Synchronized
        private fun stored() = messages.values.map { SyncProtocol.decodeMessage(it.content) }

        fun rowsLinkedTo(schedule: String) =
            stored()
                .filter { it.dataset == "transactions" && it.column == "schedule" && it.value.endsWith(schedule) }
                .map { it.row }
                .toSet()
                .size

        /** Every next date the schedule was ever given. */
        fun nextDates() =
            stored()
                .filter { it.dataset == "schedules_next_date" && it.column == "local_next_date" }
                .map { it.value }
                .toSet()
    }

    private companion object {
        const val BUDGET = "budget-1"
        const val SCHEDULE = "car-service"
        const val WAIT_MILLIS = 30_000L
    }
}
