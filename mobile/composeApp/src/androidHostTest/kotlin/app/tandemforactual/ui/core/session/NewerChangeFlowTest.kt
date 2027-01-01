package app.tandemforactual.ui.core.session

import android.database.SQLException
import androidx.compose.runtime.snapshots.Snapshot
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.budgetMonthCopy
import app.tandemforactual.api.client.createBudgetCategory
import app.tandemforactual.api.client.createBudgetCategoryGroup
import app.tandemforactual.api.client.setBudgetCategoryAmount
import app.tandemforactual.api.client.signInWithPassword
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.ActualTimestamp
import app.tandemforactual.data.actual.MerkleTrie
import app.tandemforactual.data.actual.MessageEnvelope
import app.tandemforactual.data.actual.SyncProtocol
import app.tandemforactual.data.actual.SyncResponse
import app.tandemforactual.data.actual.ZipArchive
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.SpoiledCopies
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.beginBudgetMutation
import app.tandemforactual.data.store.cancelQueuedBudgetMutation
import app.tandemforactual.data.store.completeBudgetMutationAfterConfirmation
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.ui.core.EMPTY_BUDGET
import app.tandemforactual.ui.core.session.budget.copyBudgetMonth
import app.tandemforactual.ui.core.session.budget.enqueueBudgetCategoryCreate
import app.tandemforactual.ui.core.session.budget.enqueueBudgetCategoryDelete
import app.tandemforactual.ui.core.session.budget.persistCurrentBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.processQueuedBudgetReorders
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.retryBudgetMutation
import app.tandemforactual.ui.core.session.budget.sendHeadIfStillFirst
import app.tandemforactual.ui.core.session.budget.setBudgetCategoryNote
import app.tandemforactual.ui.core.session.budget.settleAfterSend
import app.tandemforactual.ui.core.session.budget.undoBudgetCategoryDelete
import app.tandemforactual.ui.core.session.feedback.BudgetActionOutcome
import app.tandemforactual.ui.feature.budget.components.BudgetMonthTarget
import app.tandemforactual.ui.feature.budget.components.MoneyMove
import app.tandemforactual.ui.feature.budget.components.applyMoneyMove
import app.tandemforactual.ui.feature.budget.components.restoreHeldAmount
import app.tandemforactual.ui.feature.budget.components.undoMoneyMove
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import java.io.File
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Edits made on this device while offline, sent through the real queue after another device changed the same budget. */
@RunWith(RobolectricTestRunner::class)
class NewerChangeFlowTest {
    private val start = System.currentTimeMillis() - 5 * HOUR
    private val month = YearMonth.now()
    private val target = BudgetMonthTarget("budget-1", month.toString(), null)

    @Test
    fun useMyChangeReplacesTheNewerAmount() =
        withBudget {
            val edit = assign(food, 200)
            otherDevice(food, 300)
            send { stopped(edit) }
            assertEquals(300L, assigned(food))

            choose(edit)
            send { assigned(food) == 200L }
        }

    @Test
    fun keepingActualsVersionDropsTheOlderAmount() =
        withBudget {
            val edit = assign(food, 200)
            otherDevice(food, 300)
            send { stopped(edit) }

            session.conflicts.discardWrite("budget-1", edit)
            assertEquals("discarded", status(edit))
            assertEquals(300L, assigned(food))
        }

    @Test
    fun aLaterAmountOfOnesOwnIsSentWithoutAskingAboutTheFirst() =
        withBudget {
            val first = assign(food, 200)
            otherDevice(food, 300)
            time = start + 3 * HOUR
            assign(food, 250)
            send { assigned(food) == 250L }
            assertEquals("superseded", status(first))
        }

    @Test
    fun anAdjustmentAfterACopiedMonthStaysAfterItWhenTheCopyIsUsed() =
        withBudget {
            val copy = copyThenAdjust()
            choose(copy)
            send { assigned(food) == 120L && assigned(rent) == 50L }
        }

    @Test
    fun anAdjustmentAfterACopiedMonthIsSentWhenTheCopyIsDropped() =
        withBudget {
            val copy = copyThenAdjust()
            session.conflicts.discardWrite("budget-1", copy)
            send { assigned(food) == 120L }
            assertEquals(999L, assigned(rent))
        }

    @Test
    fun aFinishedEditAtTheHeadIsSkippedQuietlyAndTheNextOneIsSent() =
        withBudget {
            session.budgetEdits.setBudgetCategoryNote("budget-1", rent, "Done already", null)
            val note = head().operationId
            assign(food, 120)
            finish(note)
            send { assigned(food) == 120L && queueEmpty() }
            assertTrue(
                session.budgetQueue.budgetReorderQueue.statuses.values
                    .none { it.message != null },
            )
        }

    @Test
    fun aChangeWaitingWhileTheCopyIsSetAsideIsSentOnceFromTheNewCopy() =
        withBudget {
            copies.damage()
            val waiting = assign(food, 120)
            val stored = server.messageCount()
            send { status(waiting) == "committed" && queueEmpty() }
            assertEquals(1, copies.setAside)
            val sent = server.messageCount() - stored
            assertEquals(120L, assigned(food))
            assertTrue(sent > 0)
            val again = server.messageCount()
            // The sender never returns by itself, so it gets a moment and is stopped.
            send {
                delay(500)
                true
            }
            assertEquals(again, server.messageCount())
        }

    @Test
    fun aSenderCancelledOnceActualHasTheEditStillMovesTheQueueOn() =
        withBudget {
            session.budgetEdits.setBudgetCategoryNote("budget-1", rent, "Sent", null)
            val request = head()
            session.budgetQueue.persistCurrentBudgetReorderQueue()
            assertTrue(repository.beginBudgetMutation(request.operationId))
            val applied = BudgetActionOutcome(appliedButRefreshFailed = false, shouldRetry = false, httpStatus = null, errorCode = null)
            CoroutineScope(Dispatchers.Unconfined)
                .launch(start = CoroutineStart.UNDISPATCHED) {
                    coroutineContext.job.cancel()
                    session.budgetQueue.settleAfterSend(request, true, false, applied, null, null, null, null)
                }.join()
            assertEquals("committed", status(request.operationId))
            assertTrue(queueEmpty())
        }

    @Test
    fun anEditBehindAFinishedCreateGetsTheIdActualGave() =
        withBudget {
            val gym = tablet.createBudgetCategory("budget-1", group, "Gym", null, "gym")
            val local = session.budgetQueue.enqueueBudgetCategoryCreate("budget-1", group, "Gym", listOf(food, rent), null)
            val create = head().operationId
            assertTrue(session.budgetEdits.setBudgetCategoryNote("budget-1", checkNotNull(local), "Leg day", null))
            val note =
                session.budgetQueue.budgetReorderQueue.moves
                    .last()
                    .operationId
            finish(create)
            send { status(note) == "committed" && queueEmpty() }
            assertTrue(gym in server.noteRows())
            assertTrue(server.noteRows().none { it.startsWith("local-category") })
        }

    @Test
    fun aQueueStoredWithAFinishedEditStartsWithoutIt() =
        withBudget {
            session.budgetEdits.setBudgetCategoryNote("budget-1", rent, "Done already", null)
            val note = head().operationId
            assign(food, 120)
            finish(note)
            session.budgetQueue.budgetQueueLoaded = false
            session.budgetQueue.budgetReorderQueueState = BudgetReorderQueueState()
            assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
            assertEquals(1, session.budgetQueue.budgetReorderQueue.moves.size)
            send { assigned(food) == 120L && queueEmpty() }
        }

    @Test
    fun anEditLeftSendingByACancelledSenderIsCommittedOnceByTheNextOne() =
        withBudget {
            val first = assign(food, 120)
            time = maxOf(time, start + 4 * HOUR)
            runBlocking {
                val sender =
                    launch(Dispatchers.Default, CoroutineStart.LAZY) { session.budgetQueue.processQueuedBudgetReorders() }
                server.whenApplied = {
                    server.whenApplied = null
                    sender.cancel()
                }
                sender.start()
                withTimeout(WAIT_MILLIS) {
                    while (sender.isActive) {
                        Snapshot.sendApplyNotifications()
                        delay(20)
                    }
                }
            }
            assertEquals("sending", status(first))
            val stored = server.messageCount()
            send { status(first) == "committed" && queueEmpty() }
            assertEquals(stored, server.messageCount())
            session.budgetEdits.setBudgetCategoryNote("budget-1", rent, "Next", null)
            val next = head().operationId
            send { status(next) == "committed" && queueEmpty() }
            assertEquals(120L, assigned(food))
        }

    @Test
    fun aRowLeftSendingByAnotherSenderWhileTheLoopRunsIsRecovered() =
        withBudget {
            val first = assign(food, 120)
            val request = head()
            val queue = session.budgetQueue
            time = maxOf(time, start + 4 * HOUR)
            queue.isCorrectingBudgetMutation = true
            runBlocking {
                val loop = launch(Dispatchers.Default) { queue.processQueuedBudgetReorders() }
                val other =
                    launch(Dispatchers.Default, CoroutineStart.LAZY) {
                        session.withNothingSending { queue.sendHeadIfStillFirst(request) }
                    }
                server.whenApplied = {
                    server.whenApplied = null
                    other.cancel()
                }
                other.join()
                assertEquals("sending", status(first))
                val stored = server.messageCount()
                queue.isCorrectingBudgetMutation = false
                withTimeout(WAIT_MILLIS) {
                    while (status(first) != "committed" || !queueEmpty()) {
                        Snapshot.sendApplyNotifications()
                        delay(20)
                    }
                }
                assertEquals(stored, server.messageCount())
                loop.cancelAndJoin()
            }
            session.budgetEdits.setBudgetCategoryNote("budget-1", rent, "Next", null)
            val next = head().operationId
            send { status(next) == "committed" && queueEmpty() }
            assertEquals(120L, assigned(food))
        }

    @Test
    fun anEditWithNoStoredRowThatCantBeStoredAgainFailsInsteadOfVanishing() =
        withBudget {
            session.budgetEdits.setBudgetCategoryNote("budget-1", rent, "Lost", null)
            val lost = head()
            session.budgetEdits.setBudgetCategoryNote("budget-1", food, "Kept", null)
            session.budgetQueue.persistCurrentBudgetReorderQueue()
            assertTrue(repository.cancelQueuedBudgetMutation(lost.operationId))
            session.budgetQueue.budgetQueueLoaded = false
            session.budgetQueue.sendMutex.withLock { session.budgetQueue.sendHeadIfStillFirst(lost) }
            session.budgetQueue.budgetQueueLoaded = true
            assertEquals(1, session.budgetQueue.budgetReorderQueue.moves.size)
            assertTrue(
                session.budgetQueue.budgetReorderQueue.statuses.values
                    .any { it.message != null },
            )
        }

    private fun Rig.head() =
        session.budgetQueue.budgetReorderQueue.moves
            .first()

    private fun Rig.queueEmpty() =
        session.budgetQueue.budgetReorderQueue.moves
            .isEmpty()

    private suspend fun Rig.finish(operationId: String) {
        session.budgetQueue.persistCurrentBudgetReorderQueue()
        assertTrue(repository.beginBudgetMutation(operationId))
        repository.completeBudgetMutationAfterConfirmation(operationId)
    }

    @Test
    fun undoingAnEditInReviewKeepsTheNewerAmount() =
        withBudget {
            val edit = assign(food, 200)
            otherDevice(food, 300)
            send { stopped(edit) }

            assertTrue(session.undoMoneyMove(target, MoneyMove.SetAssigned(food, 200, 0), edit))
            assertEquals("discarded", status(edit))
            assertEquals(emptyList(), session.budgetQueue.budgetReorderQueue.moves)
            assertEquals(300L, assigned(food))
        }

    @Test
    fun undoingAnEditStoppedAMomentAgoSendsNothing() =
        withBudget {
            val edit = assign(food, 200)
            otherDevice(food, 300)
            send { stopped(edit) }

            assertTrue(session.applyMoneyMove(target, MoneyMove.SetAssigned(food, 0, 200), EditIdentity(undoes = edit)))
            assertEquals("superseded", status(edit))
            assertTrue(session.restoreHeldAmount(target, 10, edit))
            assertEquals(emptyList(), session.budgetQueue.budgetReorderQueue.let { it.moves + it.awaitingChoice })
            assertEquals(300L, assigned(food))
        }

    @Test
    fun anAmountSetAfterADeleteIntoItsCategoryStaysAsSet() =
        withBudget {
            tablet.setBudgetCategoryAmount("budget-1", food, month.toString(), 100, null, "food amount")
            val delete = deleteFoodIntoRent()
            otherDevice(rent, 999)
            send { stopped(delete) }
            val later = assign(rent, 500)
            assertEquals(
                setOf(later),
                session.budgetQueue.budgetReorderQueue
                    .heldMoves()
                    .map { it.operationId }
                    .toSet(),
            )

            choose(delete)
            send {
                session.budgetQueue.budgetReorderQueue.moves
                    .isEmpty()
            }
            assertEquals(500L, assigned(rent), "not 600, with the deleted category's 100 added on top")
            assertEquals(0L, assigned(food))
        }

    @Test
    fun undoingAnUnsentDeleteLeavesOnlyTheLaterAmount() =
        withBudget {
            val delete = deleteFoodIntoRent()
            val later = assign(rent, 500)
            assertTrue(session.budgetQueue.undoBudgetCategoryDelete("budget-1", food, delete, null))
            assertEquals(
                listOf(later),
                session.budgetQueue.budgetReorderQueue.moves
                    .map { it.operationId },
            )
        }

    private suspend fun Rig.deleteFoodIntoRent(): String {
        time = start + HOUR
        assertTrue(session.budgetQueue.enqueueBudgetCategoryDelete("budget-1", food, rent, null))
        return session.budgetQueue.budgetReorderQueue.moves
            .last()
            .operationId
    }

    /** Copies last month here, then sets food; another device changes rent. Sending stops the copy and holds the adjustment. */
    private suspend fun Rig.copyThenAdjust(): String {
        val lastMonth = month.minusMonths(1).toString()
        tablet.setBudgetCategoryAmount("budget-1", food, lastMonth, 100, null, "last food")
        tablet.setBudgetCategoryAmount("budget-1", rent, lastMonth, 50, null, "last rent")
        time = start + HOUR
        assertTrue(session.budgetEdits.copyBudgetMonth("budget-1", month.toString(), null))
        val copy =
            session.budgetQueue.budgetReorderQueue.moves
                .last()
                .operationId
        val adjusted = assign(food, 120)
        assertTrue(session.budgetEdits.setBudgetCategoryNote("budget-1", food, "Still sent", null))
        val note =
            session.budgetQueue.budgetReorderQueue.moves
                .last()
                .operationId
        otherDevice(rent, 999)
        send { stopped(copy) && status(note) == "committed" }
        assertEquals("queued", status(adjusted))
        return copy
    }

    private class Rig(
        val session: TandemMobileSession,
        val tablet: TandemApiClient,
        val repository: LocalBudgetRepository,
        val food: String,
        val rent: String,
        val group: String,
        val server: PlainActualServer,
        val copies: FilesOnDisk,
        private val setTime: (Long) -> Unit,
    ) {
        var time = 0L
            set(value) {
                field = value
                setTime(value)
            }

        suspend fun status(operationId: String) = repository.findWrite(operationId)?.status

        /** Whether the refusal is stored and the queue has settled it, so stopping the sender can't cut that short. */
        suspend fun stopped(operationId: String) =
            repository.findWrite(operationId)?.waitsForNewerChoice() == true &&
                session.budgetQueue.budgetReorderQueue.awaitingChoice
                    .any { it.operationId == operationId }

        suspend fun choose(operationId: String) {
            time += HOUR / 2
            session.loadLocalRecords("budget-1")
            session.budgetQueue.retryBudgetMutation(operationId)
            withTimeout(WAIT_MILLIS) { while (status(operationId) != "superseded") delay(10) }
        }
    }

    private suspend fun Rig.assign(
        category: String,
        amount: Long,
    ): String {
        if (time < start + HOUR) time = start + HOUR
        val edit = EditIdentity()
        assertTrue(session.applyMoneyMove(target, MoneyMove.SetAssigned(category, amount, 0), edit))
        return edit.operationId
    }

    private suspend fun Rig.otherDevice(
        category: String,
        amount: Long,
    ) {
        val before = time
        time = start + 2 * HOUR
        tablet.setBudgetCategoryAmount("budget-1", category, month.toString(), amount, null, "tablet $category")
        time = before
    }

    /** What Actual has assigned, read by the other device from the copy it would make into next month. */
    private suspend fun Rig.assigned(category: String): Long {
        tablet.setBudgetCategoryAmount("budget-1", rent, month.plusMonths(6).toString(), time % 100_000, null)
        return tablet.budgetMonthCopy("budget-1", month.plusMonths(1).toString(), null)[category] ?: 0L
    }

    /** Connects at four o'clock and sends the queue until [done]. */
    private suspend fun Rig.send(done: suspend Rig.() -> Boolean) =
        runBlocking {
            time = maxOf(time, start + 4 * HOUR)
            val sender = launch(Dispatchers.Default) { session.budgetQueue.processQueuedBudgetReorders() }
            withTimeout(WAIT_MILLIS) {
                while (!done()) {
                    // Compose does this in the app, and the sender waits on it.
                    Snapshot.sendApplyNotifications()
                    delay(50)
                }
            }
            sender.cancelAndJoin()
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
                val repository = LocalBudgetRepository(database) { now }
                val preferences = AppPreferencesStore(database)
                seedCachedBudget(repository, preferences, withPendingWrite = false, saveOwner = false)
                preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
                val copies = FilesOnDisk()
                val session =
                    TandemMobileSession(
                        TandemApiClient(http = server.http, budgetFiles = copies, now = { now }),
                        database,
                        { now },
                        memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
                    )
                session.restoreStoredSession()
                assertTrue(session.isAuthenticated)
                session.loadBudgets()
                assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
                Rig(session, tablet, repository, food, rent, group, server, copies) { now = it }.also { it.time = start }.block()
                session.stopWork()
            } finally {
                database.close()
            }
        }

    /** An Actual server with one empty budget that downloads and syncs. */
    private class PlainActualServer {
        var whenApplied: (() -> Unit)? = null

        @Synchronized
        fun messageCount() = messages.size

        @Synchronized
        fun noteRows() =
            messages.values
                .map { SyncProtocol.decodeMessage(it.content) }
                .filter { it.dataset == "notes" }
                .map { it.row }

        private val archive = ZipArchive.write(mapOf("db.sqlite" to File("src/commonMain/composeResources/$EMPTY_BUDGET").readBytes()))
        private val messages = linkedMapOf<String, MessageEnvelope>()
        private var merkle = MerkleTrie.fromJson("{}")

        val http =
            HttpClient(
                MockEngine { request ->
                    val file = """"fileId":"file-1","groupId":"budget-1","name":"Home""""
                    val path = request.url.encodedPath
                    val data =
                        when {
                            path.endsWith("/sync/sync") -> {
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
            if (sent.messages.isNotEmpty()) whenApplied?.invoke()
            val known = sent.messages.map { it.timestamp }.toSet()
            val missing = messages.values.filter { it.timestamp > sent.since && it.timestamp !in known }
            return SyncProtocol.encode(SyncResponse(missing, merkle.prune().toJson().toString()))
        }
    }

    private class FilesOnDisk : ActualBudgetFiles {
        private var file: File? = null
        private var damaged = false
        var setAside = 0

        /** Leaves a copy that SQLite would call damaged, until it's set aside. */
        fun damage() {
            file = File.createTempFile("copy", ".sqlite")
            damaged = true
        }

        override val spoiled =
            object : SpoiledCopies {
                override fun setAside(
                    budgetId: String,
                    label: String,
                ) {
                    file = null
                    damaged = false
                    this@FilesOnDisk.setAside += 1
                }

                override fun discard(budgetId: String) = Unit

                override val notices: Set<String> get() = emptySet()

                override fun forgetNotice(budgetId: String) = Unit
            }

        override fun open(budgetId: String): ActualDatabase? {
            if (damaged) throw SQLException("file is not a database")
            return file?.let { ActualDatabase(AndroidSQLiteDriver().open(it.path)) }
        }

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
        const val HOUR = 3_600_000L
        const val WAIT_MILLIS = 30_000L
    }
}
