package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.readBudgetMutationQueue
import app.tandemforactual.data.store.replaceBudgetMutationQueue
import app.tandemforactual.ui.core.BUDGET_MUTATION_RECORD
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.session.budget.pendingBudgetMutationsFor
import app.tandemforactual.ui.core.session.budget.pendingCategoryBudgetOverrides
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.waitingEditsFor
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.feature.sync.syncCenterWork
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UnknownStatusFiguresTest {
    private fun edit(
        kind: BudgetReorderKind,
        operationId: String,
        payload: String? = null,
    ) = QueuedBudgetReorder(
        budgetId = "budget-1",
        scopeId = "scope",
        kind = kind,
        itemId = "category-1",
        targetId = null,
        desiredOrder = emptyList(),
        encryptionPassword = null,
        payloadJson = payload,
        operationId = operationId,
    )

    private val assign = edit(BudgetReorderKind.SET_CATEGORY_AMOUNT, "assign", """{"month":"2026-12","amountMinor":500}""")
    private val delete = edit(BudgetReorderKind.DELETE_CATEGORY, "delete")

    @Test
    fun anUnknownAmountIsLeftOutOfFiguresAndCountedOnlyForReview() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        session.budgetQueue.budgetReorderQueueState = BudgetReorderQueueState().enqueue(assign).enqueue(delete)
        assertEquals(mapOf("category-1" to 500L), session.budgetQueue.pendingCategoryBudgetOverrides("budget-1", "2026-12"))
        assertEquals(2, syncCenterWork(state, session).waitingCount)

        session.pendingWrites =
            listOf(assign, delete).map { move ->
                pendingTransactionWrite(action = move.kind.name, status = UNCERTAIN_STATUS)
                    .copy(operationId = move.operationId, recordType = BUDGET_MUTATION_RECORD)
            }

        assertEquals(emptyMap(), session.budgetQueue.pendingCategoryBudgetOverrides("budget-1", "2026-12"))
        val counted = session.budgetQueue.waitingEditsFor("budget-1", emptyList())
        assertEquals(listOf("delete"), counted.edits.map { it.operationId })
        val work = syncCenterWork(state, session)
        assertEquals(0 to 2, work.waitingCount to work.attentionCount)
    }

    @Test
    fun deletingABudgetFromTheServerWaitsForASendAndTakesItsQueuedChanges() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                val preferences = AppPreferencesStore(database)
                seedCachedBudget(repository, preferences, withPendingWrite = false, saveOwner = false)
                preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
                val other = assign.copy(budgetId = "budget-2", operationId = "other")
                val queue = BudgetReorderQueueState().enqueue(assign).enqueue(other)
                repository.replaceBudgetMutationQueue(
                    listOf(assign, other).map(::budgetMutationItem),
                    encodeBudgetReorderQueueMetadata(queue),
                )
                val session =
                    TandemMobileSession(
                        TandemApiClient(http = fakeServer(listOf("budget-1", "budget-2"))),
                        database,
                        { 1_000L },
                        memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
                    )
                session.restoreStoredSession()
                assertTrue(session.budgetQueue.restoreBudgetReorderQueue())

                session.budgetQueue.sendMutex.lock()
                val deleting = launch(Dispatchers.Default) { assertNull(session.deleteBudgetFromServer("budget-1", null)) }
                delay(300)
                assertTrue(deleting.isActive)
                assertEquals(1, session.budgetQueue.pendingBudgetMutationsFor("budget-1").size)
                session.budgetQueue.sendMutex.unlock()
                withTimeout(10_000) { deleting.join() }

                assertTrue(session.budgetQueue.pendingBudgetMutationsFor("budget-1").isEmpty())
                assertEquals(1, session.budgetQueue.pendingBudgetMutationsFor("budget-2").size)
                withTimeout(5_000) {
                    while (repository.readBudgetMutationQueue().items.map { it.operationId } != listOf("other")) delay(10)
                }
                session.stopWork()
            } finally {
                database.close()
            }
        }
}
