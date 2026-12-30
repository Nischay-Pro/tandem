package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.actual.UndoResult
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalScheduleActionOutboxItem
import app.tandemforactual.data.store.enqueueScheduleAction
import app.tandemforactual.data.store.replaceBudgetMutationQueue
import app.tandemforactual.data.store.textsNamedByWaitingWrites
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.session.insights.InsightsController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val BUDGET_ID = "budget-1"

@RunWith(RobolectricTestRunner::class)
class WaitingUndoReferencesTest {
    @get:Rule
    val databases = TestDatabases()

    private val database = databases.open()
    private val repository = LocalBudgetRepository(database) { 1_000L }

    private fun queued(
        kind: BudgetReorderKind,
        itemId: String,
        operationId: String,
        targetId: String? = null,
        payload: String? = null,
    ) = QueuedBudgetReorder(
        budgetId = BUDGET_ID,
        scopeId = "scope",
        kind = kind,
        itemId = itemId,
        targetId = targetId,
        desiredOrder = emptyList(),
        encryptionPassword = null,
        payloadJson = payload,
        operationId = operationId,
    )

    private suspend fun queue(vararg moves: QueuedBudgetReorder) =
        repository.replaceBudgetMutationQueue(
            moves.map(::budgetMutationItem),
            encodeBudgetReorderQueueMetadata(moves.fold(BudgetReorderQueueState()) { state, move -> state.enqueue(move) }),
        )

    private suspend fun named() = repository.textsNamedByWaitingWrites(BUDGET_ID)

    private fun assertNames(
        named: Set<String>?,
        vararg ids: String,
    ) = assertEquals(emptyList(), ids.filter { named?.contains(it) != true })

    @Test
    fun queuedBudgetChangesNameWhatTheyWouldUse(): Unit =
        runBlocking {
            queue(
                queued(BudgetReorderKind.SET_CATEGORY_AMOUNT, "category-gifts", "a", payload = """{"month":"2026-11"}"""),
                queued(BudgetReorderKind.MOVE_CATEGORY_TO_GROUP, "category-1", "b", targetId = "group-new"),
                queued(BudgetReorderKind.MERGE_PAYEE, "payee-old", "c", payload = """{"targetPayeeId":"payee-new"}"""),
            )

            assertNames(named(), "category-gifts", "group-new", "payee-new")
        }

    @Test
    fun queuedScheduleActionsAndEntriesNameWhatTheyWouldUse(): Unit =
        runBlocking {
            repository.enqueueScheduleAction(
                LocalScheduleActionOutboxItem("s", BUDGET_ID, "schedule-new", "post", """{"expectedDate":"2026-11-21"}""", 1L),
            )
            val entry = pendingTransactionWrite().copy(patchJson = """{"subtransactions":[{"category":"category-split"}]}""")
            database.outboxDao().put(entry)

            assertNames(named(), "schedule-new", "category-split")
        }

    @Test
    fun aWaitingChangeThatCanNotBeReadLeavesItUntold(): Unit =
        runBlocking {
            database.outboxDao().put(pendingTransactionWrite().copy(patchJson = "{"))

            assertNull(named())
        }

    @Test
    fun anUndoWhoseRefreshFailsStillSaysWhatItDid(): Unit =
        runBlocking {
            val controller =
                InsightsController(
                    TandemApiClient(),
                    { _, _ -> emptyList() },
                    { emptySet() },
                    { _, _, _ -> UndoResult(1, 0) },
                ) { _, _, _, action ->
                    action()
                    false
                }

            assertEquals(UndoResult(1, 0), controller.undoChange(BUDGET_ID, "change", null))
        }
}
