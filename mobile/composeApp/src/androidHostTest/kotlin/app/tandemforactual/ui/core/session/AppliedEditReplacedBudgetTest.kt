package app.tandemforactual.ui.core.session

import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.SyncProtocol
import app.tandemforactual.data.actual.SyncResponse
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.BudgetSyncSummary
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.beginBudgetMutation
import app.tandemforactual.data.store.budgetWrites
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.hasCachedSnapshot
import app.tandemforactual.data.store.markBudgetMutationUncertain
import app.tandemforactual.data.store.removeBudget
import app.tandemforactual.data.store.replaceBudgetMutationQueue
import app.tandemforactual.data.store.retryBudgetMutationAfterReview
import app.tandemforactual.data.store.returnBudgetMutationToQueue
import app.tandemforactual.data.store.unsentWrites
import app.tandemforactual.ui.core.CACHE_OWNER_FIELD
import app.tandemforactual.ui.core.COMMITTED_STATUS
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.FILE_HAS_RESET_ERROR_CODE
import app.tandemforactual.ui.core.OPERATION_IN_PROGRESS_ERROR_CODE
import app.tandemforactual.ui.core.OPERATION_UNCERTAIN_ERROR_CODE
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.SCHEDULE_ACTION_RECORD
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.SEND_INTERRUPTED_ERROR_CODE
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.session.budget.BudgetEditQueue
import app.tandemforactual.ui.core.session.budget.pendingBudgetMutationsFor
import app.tandemforactual.ui.core.session.budget.persistCurrentBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.processQueuedBudgetReorders
import app.tandemforactual.ui.core.session.budget.recheckUncertainEdits
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.retryBudgetMutation
import app.tandemforactual.ui.core.session.budget.sendBudgetMutationAgain
import app.tandemforactual.ui.core.session.budget.settleAfterSend
import app.tandemforactual.ui.core.session.feedback.BudgetActionOutcome
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private val QUIET_SYNC = BudgetSyncSummary(false, 0, 0, 0, 0, 0, 0)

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
            withSentEdit(CopyWithAppliedEdit("assign"), lastError) { session, database ->
                val repository = LocalBudgetRepository(database) { 1_000L }

                assertNotNull(session.downloadBudgetAgain("budget-1", null))

                assertHeldForReview(repository.findWrite("assign"))
                assertFalse(repository.beginBudgetMutation("assign"), "never sent to the fresh copy by itself")
            }
        }
    }

    @Test
    fun downloadingAgainKeepsAnAppliedScheduleChangeForReviewButStillSendsOneThatNeverRan() =
        withSentEdit(CopyWithAppliedEdit("skip"), lastError = "retry-later") { session, database ->
            val repository = LocalBudgetRepository(database) { 1_000L }
            val skip = pendingTransactionWrite(action = "skip").copy(recordType = SCHEDULE_ACTION_RECORD, attemptCount = 1)
            database.outboxDao().put(skip.copy(operationId = "skip", idempotencyKey = "skip-key"))

            assertNotNull(session.downloadBudgetAgain("budget-1", null))

            assertHeldForReview(repository.findWrite("skip"))
            assertEquals(QUEUED_STATUS, repository.findWrite("assign")?.status)
        }

    @Test
    fun aCopyThatCanNotBeOpenedMayHaveAppliedTheEdit() {
        val untried = assign.copy(operationId = "untried", itemId = "category-2")
        withSentEdit(DamagedCopy, lastError = "retry-later", waiting = listOf(untried)) { session, database ->
            val repository = LocalBudgetRepository(database) { 1_000L }

            assertNotNull(session.downloadBudgetAgain("budget-1", null))

            assertHeldForReview(repository.findWrite("assign"))
            assertEquals(QUEUED_STATUS, repository.findWrite("untried")?.status, "a change never tried can't have been applied")
        }
    }

    @Test
    fun downloadingAgainFinishesWhatTheOldCopyAppliedOnceActualHasIt() {
        listOf("assign", "skip").forEach { applied ->
            withSentEdit(CopyWithAppliedEdit(applied), lastError = "retry-later", server = SyncServer(reset = false)) { session, database ->
                val repository = LocalBudgetRepository(database) { 1_000L }
                val skip = pendingTransactionWrite(action = "skip").copy(recordType = SCHEDULE_ACTION_RECORD, attemptCount = 1)
                database.outboxDao().put(skip.copy(operationId = "skip", idempotencyKey = "skip-key"))

                assertNotNull(session.downloadBudgetAgain("budget-1", null))

                assertNull(repository.findWrite(applied), "nothing is left to send or review")
                assertTrue(repository.budgetWrites("budget-1").none { it.status == UNCERTAIN_STATUS })
            }
        }
    }

    @Test
    fun checkingActualSettlesAnUnknownEditThisDeviceAppliedOnceNothingIsReplacingTheCopy() =
        withSentEdit(CopyWithAppliedEdit("assign"), lastError = "retry-later") { session, database ->
            val repository = LocalBudgetRepository(database) { 1_000L }
            assertTrue(repository.beginBudgetMutation("assign"))
            repository.markBudgetMutationUncertain("assign", OPERATION_UNCERTAIN_ERROR_CODE)
            session.loadLocalRecords("budget-1")

            session.budgetQueue.sendMutex.lock()
            session.budgetQueue.retryBudgetMutation("assign")
            delay(300)
            assertHeldForReview(repository.findWrite("assign"))
            session.budgetQueue.sendMutex.unlock()

            withTimeout(10_000) { while (repository.findWrite("assign")?.status != QUEUED_STATUS) delay(10) }
        }

    @Test
    fun aBudgetEditWhoseRowIsReplacedMidSendNeverStopsTheSender() =
        replacingRowsMidSend("assign") { it.budgetQueue.processQueuedBudgetReorders() }

    @Test
    fun aScheduleChangeWhoseRowIsReplacedMidSendNeverStopsTheSender() =
        replacingRowsMidSend("operation-1") { it.schedules.processQueuedScheduleActions() }

    @Test
    fun anEditKnownToBeAppliedIsCompletedEvenIfItsRowWasReplacedMidSend() =
        withSentEdit(CopyWithAppliedEdit("assign"), lastError = "retry-later") { session, database ->
            val repository = LocalBudgetRepository(database) { 1_000L }
            assertTrue(repository.beginBudgetMutation("assign"))
            repository.removeBudget("budget-1", keeping = repository.unsentWrites("budget-1"))
            assertHeldForReview(repository.findWrite("assign"))

            session.settleAsMoved()

            assertEquals(COMMITTED_STATUS, repository.findWrite("assign")?.status)
            assertTrue(session.budgetQueue.pendingBudgetMutationsFor("budget-1").isEmpty())
        }

    @Test
    fun anEditWhoseBudgetIsRemovedMidSendIsSettledWithoutItsRow() =
        withSentEdit(CopyWithAppliedEdit("assign"), lastError = "retry-later") { session, database ->
            val repository = LocalBudgetRepository(database) { 1_000L }
            assertTrue(repository.beginBudgetMutation("assign"))
            repository.removeBudget("budget-1")

            session.settleAsMoved()

            assertNull(repository.findWrite("assign"))
            assertTrue(session.budgetQueue.pendingBudgetMutationsFor("budget-1").isEmpty())
        }

    /** Swaps the rows under a running [send], as Download again did before it waited, then lets the send fail. */
    private fun replacingRowsMidSend(
        operationId: String,
        send: suspend (TandemMobileSession) -> Unit,
    ) {
        val server = SyncServer(gate = CompletableDeferred())
        withSentEdit(CopyWithAppliedEdit("none"), lastError = "retry-later", server = server) { session, database ->
            val repository = LocalBudgetRepository(database) { 1_000L }
            database.outboxDao().put(
                pendingTransactionWrite(action = DELETE_ACTION).copy(
                    recordType = SCHEDULE_ACTION_RECORD,
                    patchJson = buildJsonObject { put(CACHE_OWNER_FIELD, firstOwner) }.toString(),
                ),
            )
            session.loadBudgets()
            val sender = launch(Dispatchers.Default) { send(session) }
            withTimeout(10_000) { server.asked.await() }
            assertEquals(SENDING_STATUS, repository.findWrite(operationId)?.status)

            repository.removeBudget("budget-1", keeping = repository.unsentWrites("budget-1"))
            server.gate?.complete(Unit)

            withTimeout(10_000) { while ("budget-1" !in session.replacedBudgets) delay(10) }
            delay(300)
            assertTrue(sender.isActive)
            assertHeldForReview(repository.findWrite(operationId))
            sender.cancelAndJoin()
        }
    }

    /** Settles a send as the sender does, saving the queue at the end: saves started before that may still hold the edit. */
    private suspend fun TandemMobileSession.settleAsMoved() {
        budgetQueue.settleAfterSend(
            request = budgetQueue.pendingBudgetMutationsFor("budget-1").single(),
            moved = true,
            isRefreshOnlyRequest = false,
            actionOutcome = BudgetActionOutcome(false, shouldRetry = false, httpStatus = null, errorCode = null),
            createdCategoryGroupId = null,
            createdCategoryId = null,
            createdPayeeId = null,
            createdAccountId = null,
        )
        budgetQueue.persistCurrentBudgetReorderQueue()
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

    /** [assign] was left unsure with [code], then the copy [copy] was asked again: what the edit's row says after. */
    private fun statusAfterRecheck(
        copy: ActualBudgetFiles,
        code: String,
    ): String? {
        var status: String? = null
        withSentEdit(copy) { session, database ->
            val repository = LocalBudgetRepository(database) { 1_000L }
            repository.leaveUnsure(code)
            assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
            session.budgetQueue.recheckUncertainEdits("budget-1")
            status = repository.findWrite("assign")?.status
        }
        return status
    }

    @Test
    fun anUnsureEditTheCopySavedGoesBackInTheQueueWhateverMadeItUnsure() {
        listOf(SEND_INTERRUPTED_ERROR_CODE, OPERATION_UNCERTAIN_ERROR_CODE).forEach { code ->
            assertEquals(QUEUED_STATUS, statusAfterRecheck(CopyWithAppliedEdit("assign"), code), code)
        }
    }

    @Test
    fun anUnsureEditTheCopyHasNoMarkForStaysForReviewSoAReplacedCopyNeverSendsItTwice() {
        listOf(SEND_INTERRUPTED_ERROR_CODE, OPERATION_UNCERTAIN_ERROR_CODE).forEach { code ->
            assertEquals(UNCERTAIN_STATUS, statusAfterRecheck(CopyWithAppliedEdit(null), code), code)
        }
    }

    @Test
    fun anUnsureEditStaysForReviewWhenTheCopyCanNotSay() =
        assertEquals(UNCERTAIN_STATUS, statusAfterRecheck(DamagedCopy, SEND_INTERRUPTED_ERROR_CODE))

    private val tryAgainCodes = listOf(SEND_INTERRUPTED_ERROR_CODE, OPERATION_IN_PROGRESS_ERROR_CODE)

    /** Taps Try again [taps] times on [assign] left unsure with [code], and waits for the retry to finish. */
    private fun tryAgain(
        copy: ActualBudgetFiles,
        code: String,
        taps: Int = 1,
        sync: BudgetSyncSummary? = QUIET_SYNC,
        reviewing: Boolean = true,
        check: suspend (RetryRig, LocalBudgetRepository) -> Unit,
    ) = withSentEdit(copy) { session, database ->
        val repository = LocalBudgetRepository(database) { 1_000L }
        val rig = RetryRig(session, BudgetEditQueue(AnsweredSync(session, sync)) { session.budgetEdits })
        repository.leaveUnsure(code)
        assertTrue(rig.budgetQueue.restoreBudgetReorderQueue())
        session.loadLocalRecords("budget-1")
        if (reviewing) rig.budgetQueue.reviewedOperationIds = setOf("assign")
        repeat(taps) { rig.budgetQueue.retryBudgetMutation("assign") }
        withTimeout(10_000) { while (rig.budgetQueue.retryingOperationIds.isNotEmpty()) delay(10) }
        check(rig, repository)
    }

    /** What a check with Actual answered, given to the queue instead of syncing: null is a sync that failed. */
    private class AnsweredSync(
        session: TandemMobileSession,
        private val answer: BudgetSyncSummary?,
    ) : SessionHost by session {
        override suspend fun synchronize(
            budgetId: String,
            encryptionPassword: String?,
            sendQueuedWrites: Boolean,
            reconcileUncertainOperationId: String?,
            retryQueuedBudgetMutations: Boolean,
            background: Boolean,
        ): BudgetSyncSummary? = answer
    }

    /** The session, with the queue under test in place of its own. */
    private class RetryRig(
        private val session: TandemMobileSession,
        val budgetQueue: BudgetEditQueue,
    ) {
        val transactionWriteMessage get() = session.transactionWriteMessage

        fun setReadOnlyMode(
            enabled: Boolean,
            sample: Boolean,
            actualUnsupported: Boolean,
        ) = session.setReadOnlyMode(enabled, sample, actualUnsupported)
    }

    @Test
    fun tryAgainOnAnUnsureEditTheCopySavedFinishesItWithoutSendingItAnew() =
        tryAgainCodes.forEach { code ->
            tryAgain(CopyWithAppliedEdit("assign"), code) { session, repository ->
                assertEquals(QUEUED_STATUS, repository.findWrite("assign")?.status, code)
                assertEquals(1, session.budgetQueue.pendingBudgetMutationsFor("budget-1").count { it.operationId == "assign" })
                assertTrue(session.budgetQueue.cannotTellOperationIds.isEmpty(), "a saved edit never offers Send again")
            }
        }

    @Test
    fun tryAgainOnAnUnsureEditTheCopyHasNoMarkForSendsNothingAndSaysSo() =
        tryAgainCodes.forEach { code ->
            tryAgain(CopyWithAppliedEdit(null), code) { session, repository ->
                assertEquals(UNCERTAIN_STATUS, repository.findWrite("assign")?.status, code)
                assertNotNull(session.transactionWriteMessage, code)
                assertEquals(setOf("assign"), session.budgetQueue.cannotTellOperationIds, code)
            }
        }

    @Test
    fun tryAgainOnAnUnsureEditWhenTheCopyCanNotBeReadSendsNothingAndSaysSo() =
        tryAgainCodes.forEach { code ->
            tryAgain(DamagedCopy, code, sync = null) { session, repository ->
                assertEquals(UNCERTAIN_STATUS, repository.findWrite("assign")?.status, code)
                assertNotNull(session.transactionWriteMessage, code)
            }
        }

    @Test
    fun tappingTryAgainTwiceQueuesTheSavedEditOnce() =
        tryAgainCodes.forEach { code ->
            tryAgain(CopyWithAppliedEdit("assign"), code, taps = 2) { session, repository ->
                assertEquals(QUEUED_STATUS, repository.findWrite("assign")?.status, code)
                assertEquals(1, session.budgetQueue.pendingBudgetMutationsFor("budget-1").count { it.operationId == "assign" })
            }
        }

    @Test
    fun sendAgainSendsTheEditOnceAfterACheckThatCouldNotTellEvenOnADoubleTap() =
        tryAgainCodes.forEach { code ->
            tryAgain(CopyWithAppliedEdit(null), code) { session, repository ->
                session.budgetQueue.sendBudgetMutationAgain("assign")
                session.budgetQueue.sendBudgetMutationAgain("assign")
                withTimeout(10_000) { while (session.budgetQueue.retryingOperationIds.isNotEmpty()) delay(10) }

                assertEquals(QUEUED_STATUS, repository.findWrite("assign")?.status, code)
                assertEquals(1, session.budgetQueue.pendingBudgetMutationsFor("budget-1").count { it.operationId == "assign" })
                assertTrue(session.budgetQueue.cannotTellOperationIds.isEmpty())
            }
        }

    @Test
    fun aCheckThatCouldNotSyncOffersNothingToSendAgain() =
        tryAgain(CopyWithAppliedEdit(null), SEND_INTERRUPTED_ERROR_CODE, sync = null) { session, repository ->
            assertEquals(UNCERTAIN_STATUS, repository.findWrite("assign")?.status)
            assertTrue(session.budgetQueue.cannotTellOperationIds.isEmpty())
        }

    @Test
    fun aCheckThatEndsAfterThePageWasLeftOffersNothingToSendAgain() =
        tryAgain(CopyWithAppliedEdit(null), SEND_INTERRUPTED_ERROR_CODE, reviewing = false) { session, _ ->
            assertTrue(session.budgetQueue.cannotTellOperationIds.isEmpty())
        }

    @Test
    fun sendAgainWhileReadOnlyKeepsTheButton() =
        tryAgain(CopyWithAppliedEdit(null), SEND_INTERRUPTED_ERROR_CODE) { session, repository ->
            session.setReadOnlyMode(true, false, false)
            session.budgetQueue.sendBudgetMutationAgain("assign")
            withTimeout(10_000) { while (session.budgetQueue.retryingOperationIds.isNotEmpty()) delay(10) }

            assertEquals(UNCERTAIN_STATUS, repository.findWrite("assign")?.status)
            assertEquals(setOf("assign"), session.budgetQueue.cannotTellOperationIds)
        }

    @Test
    fun sendAgainDoesNothingBeforeACheckHasFoundNoAnswer() =
        withSentEdit(CopyWithAppliedEdit(null), server = SyncServer(reset = false)) { session, database ->
            val repository = LocalBudgetRepository(database) { 1_000L }
            repository.leaveUnsure(SEND_INTERRUPTED_ERROR_CODE)
            assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
            session.loadLocalRecords("budget-1")

            session.budgetQueue.sendBudgetMutationAgain("assign")
            delay(300)

            assertEquals(UNCERTAIN_STATUS, repository.findWrite("assign")?.status)
        }

    @Test
    fun sendAgainWaitsForASenderStillRunning() =
        tryAgain(CopyWithAppliedEdit(null), OPERATION_IN_PROGRESS_ERROR_CODE) { session, repository ->
            session.budgetQueue.sendMutex.lock()
            session.budgetQueue.sendBudgetMutationAgain("assign")
            delay(300)
            assertEquals(UNCERTAIN_STATUS, repository.findWrite("assign")?.status)
            session.budgetQueue.sendMutex.unlock()

            withTimeout(10_000) { while (repository.findWrite("assign")?.status != QUEUED_STATUS) delay(10) }
        }

    @Test
    fun tryAgainWaitsForASenderStillRunning() =
        withSentEdit(CopyWithAppliedEdit("assign"), server = SyncServer(reset = false)) { session, database ->
            val repository = LocalBudgetRepository(database) { 1_000L }
            repository.leaveUnsure(OPERATION_IN_PROGRESS_ERROR_CODE)
            assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
            session.loadLocalRecords("budget-1")

            session.budgetQueue.sendMutex.lock()
            session.budgetQueue.retryBudgetMutation("assign")
            delay(300)
            assertEquals(UNCERTAIN_STATUS, repository.findWrite("assign")?.status)
            session.budgetQueue.sendMutex.unlock()

            withTimeout(10_000) { while (repository.findWrite("assign")?.status != QUEUED_STATUS) delay(10) }
        }

    /**
     * Starting a session settles an edit that was being sent, so [assign] is queued or unsure by now. Sends it again and
     * leaves it unsure with [code], as a close during that send would.
     */
    private suspend fun LocalBudgetRepository.leaveUnsure(code: String) {
        if (findWrite("assign")?.status == UNCERTAIN_STATUS) retryBudgetMutationAfterReview("assign")
        assertTrue(beginBudgetMutation("assign"))
        markBudgetMutationUncertain("assign", code)
    }

    private fun assertHeldForReview(write: OutboxOperationEntity?) {
        assertEquals(UNCERTAIN_STATUS, write?.status)
        assertEquals(OPERATION_UNCERTAIN_ERROR_CODE, write?.lastErrorCode)
    }

    /**
     * A signed-in session with [copy] as the budget's device copy. [assign] was being sent when Tandem closed, or went back
     * to the queue with [lastError] before that, with the [waiting] edits behind it.
     */
    private fun withSentEdit(
        copy: ActualBudgetFiles,
        lastError: String? = null,
        waiting: List<QueuedBudgetReorder> = emptyList(),
        server: SyncServer = SyncServer(),
        block: suspend CoroutineScope.(TandemMobileSession, TandemDatabase) -> Unit,
    ) = runBlocking {
        val database = newDatabase()
        try {
            val repository = LocalBudgetRepository(database) { 1_000L }
            val preferences = AppPreferencesStore(database)
            seedCachedBudget(repository, preferences, withPendingWrite = false, saveOwner = false)
            preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
            val moves = listOf(assign) + waiting
            repository.replaceBudgetMutationQueue(
                moves.map(::budgetMutationItem),
                encodeBudgetReorderQueueMetadata(moves.fold(BudgetReorderQueueState()) { state, move -> state.enqueue(move) }),
            )
            assertTrue(repository.beginBudgetMutation("assign"))
            lastError?.let { repository.returnBudgetMutationToQueue("assign", it) }
            val session =
                TandemMobileSession(
                    TandemApiClient(http = server.http, budgetFiles = copy),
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

    /** A server that lists the budget. With [reset] its sync history was reset after this device's copy was made. */
    private class SyncServer(
        private val reset: Boolean = true,
        val gate: CompletableDeferred<Unit>? = null,
    ) {
        val asked = CompletableDeferred<Unit>()

        val http =
            HttpClient(
                MockEngine { request ->
                    val path = request.url.encodedPath
                    if (path.endsWith("/sync/sync")) {
                        asked.complete(Unit)
                        gate?.await()
                        return@MockEngine if (reset) {
                            respond("file-has-reset", HttpStatusCode.BadRequest)
                        } else {
                            respond(SyncProtocol.encode(SyncResponse(emptyList(), "{}")))
                        }
                    }
                    val answer =
                        when {
                            path.endsWith("/account/validate") -> """"data":{"validated":true}"""
                            path.endsWith("/account/login-methods") -> """"methods":[{"method":"password","active":1}]"""
                            path.endsWith("/sync/list-user-files") -> """"data":[{"fileId":"file-1","groupId":"budget-1","name":"Home"}]"""
                            else -> """"data":{}"""
                        }
                    respond("""{"status":"ok",$answer}""", HttpStatusCode.OK, headersOf("Content-Type", "application/json"))
                },
            )
    }

    /** A device copy that applied [operationId] just before Tandem closed. */
    private class CopyWithAppliedEdit(
        private val operationId: String?,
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
                operationId?.let { db.execute("INSERT INTO tandem_budget_edits (operation_id, outcome) VALUES (?, '')", it) }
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
