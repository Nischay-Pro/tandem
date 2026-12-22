package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.beginBudgetMutation
import app.tandemforactual.data.store.budgetWrites
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.hasCachedSnapshot
import app.tandemforactual.data.store.markBudgetMutationRejected
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.replaceBudgetMutationQueue
import app.tandemforactual.data.store.returnBudgetMutationToQueue
import app.tandemforactual.ui.core.BUDGET_UNAVAILABLE_ERROR_CODE
import app.tandemforactual.ui.core.CACHE_OWNER_FIELD
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.FILE_HAS_RESET_ERROR_CODE
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.SCHEDULE_ACTION_RECORD
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.WaitingDiscardBlock
import app.tandemforactual.ui.core.session.budget.mayBeInActual
import app.tandemforactual.ui.core.session.budget.pendingBudgetMutationsFor
import app.tandemforactual.ui.core.session.budget.persistCurrentBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.processQueuedBudgetReorders
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.settleAfterSend
import app.tandemforactual.ui.core.session.budget.waitingDiscardBlock
import app.tandemforactual.ui.core.session.feedback.BudgetActionOutcome
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_mutation_budget_replaced
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReplacedBudgetsTest {
    private val newGroup =
        QueuedBudgetReorder(
            budgetId = "budget-1",
            scopeId = "groups",
            kind = BudgetReorderKind.CREATE_CATEGORY_GROUP,
            itemId = "group-1",
            targetId = null,
            desiredOrder = emptyList(),
            encryptionPassword = null,
            name = "Trips",
            operationId = "add-group",
        )
    private val newCategory =
        newGroup.copy(
            kind = BudgetReorderKind.CREATE_CATEGORY,
            itemId = "category-1",
            name = "Flights",
            parentGroupId = "group-1",
            operationId = "add-category",
        )

    @Test
    fun signingInAgainKeepsAndSendsEditsWhenTheServerStillHasTheBudget() =
        withWaitingEdits(serverBudgets = listOf("budget-1")) { session, repository ->
            assertTrue(session.signInWithPassword(FIRST_SERVER, "secret", "Phone"))

            assertFalse("budget-1" in session.replacedBudgets)
            assertTrue(session.budgetsKeepingChanges().isEmpty())
            assertEquals(listOf("add-group", "add-category"), session.queuedIds())
            sendingWhile({ session.budgetQueue.processQueuedBudgetReorders() }) {
                withTimeout(5_000) { while (repository.attempts("add-group") == 0) delay(10) }
            }
        }

    @Test
    fun signingInAgainKeepsEditsUnsentWhenTheServerReplacedTheBudget() =
        withWaitingEdits(serverBudgets = listOf("budget-2")) { session, repository ->
            assertTrue(session.signInWithPassword(FIRST_SERVER, "secret", "Phone"))

            assertTrue("budget-1" in session.replacedBudgets)
            assertEquals(setOf("budget-1"), session.budgetsKeepingChanges())
            sendingWhile({ session.budgetQueue.processQueuedBudgetReorders() }) { delay(500) }
            assertEquals(listOf("add-group", "add-category"), session.queuedIds())
            assertEquals(setOf("add-group", "add-category"), repository.budgetWrites("budget-1").map { it.operationId }.toSet())
            assertTrue(repository.budgetWrites("budget-1").all { it.status == QUEUED_STATUS && it.attemptCount == 0 })
            assertTrue(repository.budgetWrites("budget-2").isEmpty())
        }

    @Test
    fun aSendThatFindsTheBudgetGoneKeepsTheEditAndEverythingInsideIt() =
        withWaitingEdits { session, repository ->
            assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
            assertTrue(repository.beginBudgetMutation("add-group"))

            session.budgetQueue.settleAfterSend(
                request = session.budgetQueue.pendingBudgetMutationsFor("budget-1").first(),
                moved = false,
                isRefreshOnlyRequest = false,
                actionOutcome =
                    BudgetActionOutcome(
                        appliedButRefreshFailed = false,
                        shouldRetry = false,
                        httpStatus = HttpStatus.BAD_REQUEST,
                        errorCode = BUDGET_UNAVAILABLE_ERROR_CODE,
                    ),
                createdCategoryGroupId = null,
                createdCategoryId = null,
                createdPayeeId = null,
                createdAccountId = null,
            )
            session.budgetQueue.persistCurrentBudgetReorderQueue()

            assertTrue("budget-1" in session.replacedBudgets)
            assertEquals(listOf("add-group", "add-category"), session.queuedIds())
            assertEquals(QUEUED_STATUS, repository.findWrite("add-group")?.status)
            assertEquals(QUEUED_STATUS, repository.findWrite("add-category")?.status)
        }

    @Test
    fun anEditTriedBeforeTheBudgetWasReplacedCanStillBeDiscarded() =
        withWaitingEdits(edits = listOf(newCategory)) { session, repository ->
            assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
            assertTrue(repository.beginBudgetMutation("add-category"))
            val tried = repository.returnBudgetMutationToQueue("add-category", "sign-in-required")
            val writes = repository.readPendingWrites("budget-1")
            assertEquals(WaitingDiscardBlock.MAYBE_IN_ACTUAL, session.budgetQueue.waitingDiscardBlock(tried, writes))

            assertTrue(session.replacedBudgets.report("budget-1", FILE_HAS_RESET_ERROR_CODE))

            assertNull(session.budgetQueue.waitingDiscardBlock(tried, writes))
        }

    @Test
    fun aScheduleActionForAReplacedBudgetWaitsUnsent() =
        withWaitingEdits(serverBudgets = listOf("budget-2"), edits = emptyList()) { session, repository ->
            checkNotNull(session.mainStorage).database.outboxDao().put(scheduleDelete())
            assertTrue(session.signInWithPassword(FIRST_SERVER, "secret", "Phone"))

            sendingWhile({ session.schedules.processQueuedScheduleActions() }) { delay(500) }

            assertEquals(QUEUED_STATUS, repository.findWrite("operation-1")?.status)
            assertEquals(0, repository.attempts("operation-1"))
        }

    @Test
    fun downloadingAReplacedBudgetAgainKeepsTheCopyHoldingItsEdits() =
        withWaitingEdits(serverBudgets = listOf("budget-2")) { session, repository ->
            assertTrue(session.signInWithPassword(FIRST_SERVER, "secret", "Phone"))

            assertNotNull(session.downloadBudgetAgainOrKeepChanges("budget-1", null, null))

            assertTrue(repository.hasCachedSnapshot("budget-1"))
            assertEquals(setOf("add-group", "add-category"), repository.budgetWrites("budget-1").map { it.operationId }.toSet())
        }

    @Test
    fun downloadingABudgetTheServerStillHasReplacesItsCopy() =
        withWaitingEdits(serverBudgets = listOf("budget-1")) { session, repository ->
            assertTrue(session.signInWithPassword(FIRST_SERVER, "secret", "Phone"))

            assertNotNull(session.downloadBudgetAgainOrKeepChanges("budget-1", null, null))

            assertFalse(repository.hasCachedSnapshot("budget-1"))
            assertEquals(setOf("add-group", "add-category"), repository.budgetWrites("budget-1").map { it.operationId }.toSet())
        }

    @Test
    fun aLockedEncryptedBudgetWithUnsentEditsStaysInTheSavedBudgets() =
        withWaitingEdits(serverBudgets = listOf("budget-2"), edits = emptyList()) { session, _ ->
            session.markVaultUnsentEdits("vault-1", unsent = true)

            assertTrue(session.signInWithPassword(FIRST_SERVER, "secret", "Phone"))

            assertEquals(mapOf("budget-1" to false, "vault-1" to true), session.cachedBudgets.associate { it.budgetId to it.isEncrypted })
            assertEquals(setOf("vault-1"), session.budgetsKeepingChanges())
        }

    @Test
    fun anOpenEncryptedBudgetDoesNotHideTheCopyHoldingTheEdits() =
        withWaitingEdits(serverBudgets = listOf("vault-1")) { session, _ ->
            assertTrue(session.signInWithPassword(FIRST_SERVER, "secret", "Phone"))
            val vault = newDatabase()
            try {
                session.bindEncryptedBudgetDatabase("vault-1", vault)

                assertTrue(session.loadCachedBudgets().any { it.budgetId == "budget-1" && !it.isEncrypted })
                assertEquals(setOf("budget-1"), session.budgetsKeepingChanges())
                session.stopWork()
            } finally {
                vault.close()
            }
        }

    @Test
    fun aChangeCountsOnceWhileItWaitsInTheQueue() =
        withWaitingEdits { session, _ ->
            assertTrue(session.budgetQueue.restoreBudgetReorderQueue())

            assertEquals(2, session.unsentChangeCount("budget-1"))
        }

    @Test
    fun onlyATriedOrUnconfirmedChangeMayBeInActual() =
        withWaitingEdits(edits = listOf(newCategory)) { session, repository ->
            assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
            assertFalse(session.budgetQueue.mayBeInActual(assertNotNull(repository.findWrite("add-category"))))

            repository.beginBudgetMutation("add-category")
            val tried = repository.returnBudgetMutationToQueue("add-category", "sign-in-required")

            assertTrue(session.budgetQueue.mayBeInActual(tried))
            assertTrue(session.budgetQueue.mayBeInActual(pendingTransactionWrite(status = "uncertain")))
            assertTrue(session.budgetQueue.mayBeInActual(pendingTransactionWrite(serverOperationId = "applied")))
            assertFalse(session.budgetQueue.mayBeInActual(pendingTransactionWrite(status = "conflict")))
        }

    @Test
    fun everyStrandedTransactionAndScheduleChangeCanBeRemoved() =
        withWaitingEdits(edits = emptyList()) { session, repository ->
            val stranded =
                listOf(
                    pendingTransactionWrite(action = "DELETE"),
                    pendingTransactionWrite(status = "uncertain"),
                    pendingTransactionWrite(status = "conflict"),
                    pendingTransactionWrite(serverOperationId = "applied"),
                    scheduleDelete().copy(attemptCount = 1),
                    scheduleDelete().copy(status = "uncertain"),
                ).mapIndexed {
                    index,
                    write,
                    ->
                    write.copy(operationId = "op-$index", idempotencyKey = "key-$index", recordId = "record-$index")
                }
            val outbox = checkNotNull(session.mainStorage).database.outboxDao()
            stranded.forEach { outbox.put(it) }
            session.replacedBudgets.report("budget-1", FILE_HAS_RESET_ERROR_CODE)
            assertNotNull(session.removeBudgetBlocker("budget-1"))

            stranded.forEach { session.conflicts.discardWrite("budget-1", it.operationId) }

            assertEquals(List(stranded.size) { "discarded" }, stranded.map { repository.findWrite(it.operationId)?.status })
            assertNull(session.removeBudgetBlocker("budget-1"))
        }

    @Test
    fun editsAnOlderVersionMarkedRejectedAreExplainedAndCanBeDiscarded() =
        withWaitingEdits(serverBudgets = listOf("budget-2")) { session, repository ->
            listOf("add-group", "add-category").forEach {
                assertTrue(repository.beginBudgetMutation(it))
                repository.markBudgetMutationRejected(it, BUDGET_UNAVAILABLE_ERROR_CODE)
            }
            assertTrue(session.signInWithPassword(FIRST_SERVER, "secret", "Phone"))

            assertEquals(setOf("budget-1"), session.budgetsKeepingChanges())
            assertEquals(2, session.unsentChangeCount("budget-1"))
            assertEquals(uiText(Res.string.session_mutation_budget_replaced), budgetMutationFailureMessage(BUDGET_UNAVAILABLE_ERROR_CODE))

            session.conflicts.discardWrite("budget-1", "add-group")
            session.conflicts.discardWrite("budget-1", "add-category")

            assertTrue(session.budgetsKeepingChanges().isEmpty())
            assertNull(session.removeBudgetBlocker("budget-1"))
        }

    @Test
    fun onlyAMissingBudgetCountsAsReplacedUntilTheServerListsItsBudgets() {
        var listed: Set<String>? = null
        val replaced = ReplacedBudgets { listed }

        assertFalse("budget-1" in replaced)
        assertFalse(replaced.report("budget-1", "address_unreachable"))
        assertFalse("budget-1" in replaced)
        assertTrue(replaced.report("budget-1", FILE_HAS_RESET_ERROR_CODE))
        assertTrue("budget-1" in replaced)
        replaced.found("budget-1")
        assertFalse("budget-1" in replaced)

        replaced.report("budget-1", BUDGET_UNAVAILABLE_ERROR_CODE)
        listed = setOf("budget-1")
        replaced.listed()
        assertFalse("budget-1" in replaced)
        listed = setOf("budget-2")
        assertTrue("budget-1" in replaced)
        replaced.found("budget-1")
        assertFalse("budget-1" in replaced, "a sync that reached it outranks an older list")
        assertTrue(replaced.report("budget-1", FILE_HAS_RESET_ERROR_CODE))
        assertTrue("budget-1" in replaced)
        replaced.found("budget-1")
        replaced.listed()
        assertTrue("budget-1" in replaced, "a newer list decides again")
    }

    private fun withWaitingEdits(
        serverBudgets: List<String> = emptyList(),
        edits: List<QueuedBudgetReorder> = listOf(newGroup, newCategory),
        block: suspend (TandemMobileSession, LocalBudgetRepository) -> Unit,
    ) = runBlocking {
        val database: TandemDatabase = newDatabase()
        try {
            val repository = LocalBudgetRepository(database) { 1_000L }
            val preferences = AppPreferencesStore(database)
            seedCachedBudget(repository, preferences, withPendingWrite = false, saveOwner = false)
            preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
            val queue = edits.fold(BudgetReorderQueueState()) { state, move -> state.enqueue(move) }
            repository.replaceBudgetMutationQueue(edits.map(::budgetMutationItem), encodeBudgetReorderQueueMetadata(queue))
            val session = TandemMobileSession(TandemApiClient(http = fakeServer(serverBudgets)), database, { 1_000L })
            block(session, repository)
            session.stopWork()
        } finally {
            database.close()
        }
    }

    private suspend fun sendingWhile(
        send: suspend () -> Unit,
        block: suspend () -> Unit,
    ) = coroutineScope {
        val sender = launch(Dispatchers.Default) { send() }
        block()
        sender.cancelAndJoin()
    }

    private fun TandemMobileSession.queuedIds() = budgetQueue.pendingBudgetMutationsFor("budget-1").map { it.operationId }

    private suspend fun LocalBudgetRepository.attempts(operationId: String): Int = findWrite(operationId)?.attemptCount ?: 0

    private fun scheduleDelete() =
        pendingTransactionWrite(action = DELETE_ACTION).copy(
            recordType = SCHEDULE_ACTION_RECORD,
            recordId = "schedule-1",
            patchJson = buildJsonObject { put(CACHE_OWNER_FIELD, firstOwner) }.toString(),
        )
}
