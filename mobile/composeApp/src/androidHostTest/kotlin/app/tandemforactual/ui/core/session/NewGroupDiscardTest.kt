package app.tandemforactual.ui.core.session

import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.beginBudgetMutation
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.markBudgetMutationRejected
import app.tandemforactual.data.store.readBudgetMutationQueue
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.replaceBudgetMutationQueue
import app.tandemforactual.data.store.returnBudgetMutationToQueue
import app.tandemforactual.ui.core.BUDGET_UNAVAILABLE_ERROR_CODE
import app.tandemforactual.ui.core.DISCARDED_STATUS
import app.tandemforactual.ui.core.FILE_HAS_RESET_ERROR_CODE
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.TO_BUDGET_ID
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.WaitingDiscardBlock
import app.tandemforactual.ui.core.session.budget.discardedWith
import app.tandemforactual.ui.core.session.budget.mayBeInActual
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.waitingDiscardBlock
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.feature.sync.budgetMutationChangeTitle
import app.tandemforactual.ui.feature.sync.budgetMutationItemName
import app.tandemforactual.ui.feature.sync.budgetMutationPendingSummary
import app.tandemforactual.ui.feature.sync.categoryName
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_pending_change_removed_uncertain
import java.util.concurrent.atomic.AtomicLong
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NewGroupDiscardTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun move(
        kind: BudgetReorderKind,
        itemId: String,
        payload: String? = null,
    ) = QueuedBudgetReorder("budget-1", "scope-$itemId", kind, itemId, null, emptyList(), null, payloadJson = payload)

    private fun createGroup(
        id: String,
        name: String,
        order: List<String>,
    ) = move(BudgetReorderKind.CREATE_CATEGORY_GROUP, id).copy(scopeId = "groups", name = name, desiredOrder = order)

    private fun createCategory(
        id: String,
        name: String,
        groupId: String,
    ) = move(BudgetReorderKind.CREATE_CATEGORY, id).copy(scopeId = groupId, name = name, parentGroupId = groupId)

    private fun moveMoney(
        from: String,
        to: String,
    ) = move(
        BudgetReorderKind.MOVE_BUDGET_MONEY,
        "$from:$to",
        """{"month":"2026-12","fromCategoryId":"$from","toCategoryId":"$to","amountMinor":500}""",
    )

    private val group = createGroup("local-trips", "Trips", listOf("bills", "local-trips"))
    private val flights = createCategory("local-flights", "Flights", "local-trips")
    private val hotels = createCategory("local-hotels", "Hotels", "local-trips")
    private val budgeted = move(BudgetReorderKind.SET_CATEGORY_AMOUNT, "local-flights", """{"month":"2026-12","amountMinor":500}""")
    private val rollover = move(BudgetReorderKind.SET_CATEGORY_CARRYOVER, "local-flights", """{"month":"2026-12","enabled":true}""")
    private val renamed = move(BudgetReorderKind.RENAME_CATEGORY, "local-flights").copy(name = "Air travel")
    private val unrelated = move(BudgetReorderKind.HIDE_CATEGORY, "rent")

    private fun queueOf(vararg moves: QueuedBudgetReorder) = moves.fold(BudgetReorderQueueState()) { state, move -> state.enqueue(move) }

    private fun runQueued(
        moves: List<QueuedBudgetReorder>,
        block: suspend (TandemMobileSession, LocalBudgetRepository) -> Unit,
    ) = runBlocking {
        val database = newDatabase()
        try {
            val repository = LocalBudgetRepository(database) { 200L }
            repository.replaceBudgetMutationQueue(
                moves.map(::budgetMutationItem),
                encodeBudgetReorderQueueMetadata(queueOf(*moves.toTypedArray())),
            )
            val session = TandemMobileSession(TandemApiClient(), database, { 200L })
            assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
            block(session, repository)
            session.stopWork()
        } finally {
            database.close()
        }
    }

    private fun TandemMobileSession.discardedIds() = budgetQueue.discardedWith(group.operationId).map { it.operationId }

    private fun assertKeptBy(outsider: QueuedBudgetReorder) =
        runQueued(listOf(group, flights, budgeted, outsider)) { session, repository ->
            val queued = checkNotNull(repository.findWrite(group.operationId))
            assertFalse(outsider.operationId in session.discardedIds(), outsider.kind.name)
            assertEquals(WaitingDiscardBlock.IN_USE, session.budgetQueue.waitingDiscardBlock(queued, emptyList()), outsider.kind.name)

            session.conflicts.discardWrite("budget-1", group.operationId)

            assertEquals(4, session.budgetQueue.budgetReorderQueue.moves.size, outsider.kind.name)
        }

    @Test
    fun discardingANewGroupTakesItsCategoriesAndTheirEdits() {
        val inside = listOf(group, flights, rollover, budgeted, renamed)
        runQueued(listOf(unrelated) + inside) { session, repository ->
            val queued = checkNotNull(repository.findWrite(group.operationId))
            assertNull(session.budgetQueue.waitingDiscardBlock(queued, emptyList()))
            assertEquals(inside.map { it.operationId }, session.discardedIds())

            session.conflicts.discardWrite("budget-1", group.operationId)

            val queue = session.budgetQueue.budgetReorderQueue
            assertEquals(listOf(unrelated.operationId), queue.moves.map { it.operationId })
            assertEquals(emptyMap(), queue.categoryNameOverrides)
            withTimeout(5_000) {
                while (repository.readBudgetMutationQueue().items.map { it.operationId } != listOf(unrelated.operationId)) delay(10)
            }
        }
    }

    @Test
    fun moneyMovedAmongNewCategoriesAndToBudgetStaysInside() {
        val fromToBudget = moveMoney(TO_BUDGET_ID, "local-flights")
        val between = moveMoney("local-flights", "local-hotels")
        val deleted = move(BudgetReorderKind.DELETE_CATEGORY, "local-hotels").copy(targetId = "local-flights")
        val elsewhere = moveMoney(TO_BUDGET_ID, "rent")
        val queue = queueOf(group, flights, hotels, fromToBudget, between, deleted, elsewhere)

        val discarded = queue.discardUnsentOperation(group.operationId)

        assertEquals(listOf(elsewhere), discarded.moves)
        assertEquals(emptySet(), discarded.deletedCategoryIds)
    }

    @Test
    fun placingTheNewGroupGoesWithItButReorderingOtherGroupsKeepsIt() {
        fun reorder(order: List<String>) =
            move(BudgetReorderKind.CATEGORY_GROUP, "local-trips")
                .copy(scopeId = "groups", desiredOrder = order, baseOrder = listOf("bills", "fun", "local-trips"))
        val placed = reorder(listOf("local-trips", "bills", "fun"))
        val accounts = move(BudgetReorderKind.MOVE_ACCOUNT, "savings").copy(desiredOrder = listOf("b", "a"), baseOrder = listOf("a", "b"))
        assertEquals(listOf(accounts), queueOf(group, placed, accounts).discardUnsentOperation(group.operationId).moves)

        assertKeptBy(reorder(listOf("local-trips", "fun", "bills")))
    }

    @Test
    fun aNewGroupUsedFromOutsideCanNotBeDiscarded() {
        listOf(
            moveMoney("local-flights", "rent"),
            moveMoney("rent", "local-flights"),
            move(BudgetReorderKind.MOVE_CATEGORY_TO_GROUP, "rent").copy(parentGroupId = "local-trips"),
            move(BudgetReorderKind.MOVE_CATEGORY_TO_GROUP, "local-flights").copy(parentGroupId = "bills"),
            move(BudgetReorderKind.DELETE_CATEGORY, "rent").copy(targetId = "local-flights"),
            move(BudgetReorderKind.DELETE_CATEGORY, "local-flights").copy(targetId = "rent"),
        ).forEach(::assertKeptBy)
    }

    @Test
    fun aWaitingTransactionInTheNewCategoryKeepsTheGroup() =
        runQueued(listOf(group, flights, budgeted)) { session, repository ->
            val queued = checkNotNull(repository.findWrite(group.operationId))
            val transaction =
                queued.copy(operationId = "write", recordType = TRANSACTION_RECORD, patchJson = """{"category":"local-flights"}""")
            assertEquals(WaitingDiscardBlock.IN_USE, session.budgetQueue.waitingDiscardBlock(queued, listOf(transaction)))
        }

    @Test
    fun nothingAlreadyStartedIsDiscardedWithTheGroup() =
        runQueued(listOf(group, flights, budgeted)) { session, repository ->
            val queue = session.budgetQueue
            val queued = checkNotNull(repository.findWrite(group.operationId))
            val edit = checkNotNull(repository.findWrite(budgeted.operationId))
            val block = { write: OutboxOperationEntity -> queue.waitingDiscardBlock(queued, listOf(queued, write)) }
            assertEquals(QUEUED_STATUS, edit.status)
            assertNull(block(edit))
            assertEquals(WaitingDiscardBlock.MAYBE_IN_ACTUAL, block(edit.copy(attemptCount = 1)))
            assertEquals(WaitingDiscardBlock.MAYBE_IN_ACTUAL, block(edit.copy(status = SENDING_STATUS)))

            queue.sendingBudgetMutationOperationId = budgeted.operationId
            assertEquals(WaitingDiscardBlock.MAYBE_IN_ACTUAL, block(edit))
            queue.sendingBudgetMutationOperationId = null
        }

    @Test
    fun inAReplacedBudgetTheGroupTakesEvenItsTriedChangesForGood() =
        runQueued(listOf(group, flights, budgeted, unrelated)) { session, repository ->
            val queue = session.budgetQueue
            assertTrue(repository.beginBudgetMutation(budgeted.operationId))
            repository.returnBudgetMutationToQueue(budgeted.operationId, "sign-in-required")
            val queued = checkNotNull(repository.findWrite(group.operationId))
            val writes = repository.readPendingWrites("budget-1")
            assertEquals(WaitingDiscardBlock.MAYBE_IN_ACTUAL, queue.waitingDiscardBlock(queued, writes))
            assertFalse(queue.mayBeInActual(queued))
            assertTrue(queue.mayBeInActual(queued, writes), "a change that goes with the group was tried")

            session.replacedBudgets.report("budget-1", FILE_HAS_RESET_ERROR_CODE)
            assertNull(queue.waitingDiscardBlock(queued, writes))
            assertEquals(listOf(group, flights, budgeted).map { it.operationId }, session.discardedIds())
            queue.sendingBudgetMutationOperationId = budgeted.operationId
            assertEquals(WaitingDiscardBlock.MAYBE_IN_ACTUAL, queue.waitingDiscardBlock(queued, writes))
            queue.sendingBudgetMutationOperationId = null

            session.conflicts.discardWrite("budget-1", group.operationId)

            assertEquals(uiText(Res.string.session_pending_change_removed_uncertain), session.transactionWriteMessage)
            assertEquals(listOf(unrelated.operationId), repository.readBudgetMutationQueue().items.map { it.operationId })
            assertEquals(1, session.unsentChangeCount("budget-1"))
        }

    @Test
    fun theGroupIsDiscardedAfterEverythingInsideItAndADeleteBeforeItsRestore() =
        runBlocking {
            val delete = move(BudgetReorderKind.DELETE_CATEGORY, "rent").copy(targetId = "groceries")
            val restore = move(BudgetReorderKind.RESTORE_CATEGORY, "rent")
            val moves = listOf(group, flights, budgeted, delete, restore)
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.replaceBudgetMutationQueue(
                    moves.map(::budgetMutationItem),
                    encodeBudgetReorderQueueMetadata(queueOf(*moves.toTypedArray())),
                )
                val clock = AtomicLong(200L)
                val session = TandemMobileSession(TandemApiClient(), database, clock::incrementAndGet)
                assertTrue(session.budgetQueue.restoreBudgetReorderQueue())

                session.conflicts.discardWrite("budget-1", group.operationId)
                session.conflicts.discardWrite("budget-1", delete.operationId)

                val writes = moves.map { checkNotNull(repository.findWrite(it.operationId)) }
                assertEquals(setOf(DISCARDED_STATUS), writes.map { it.status }.toSet())
                assertEquals(
                    listOf(budgeted, flights, group, delete, restore).map { it.operationId },
                    writes.sortedBy { it.updatedAtEpochMs }.map { it.operationId },
                )
                session.stopWork()
            } finally {
                database.close()
            }
        }

    @Test
    fun anAmountInARejectedNewCategoryKeepsTheCategorysName() =
        runQueued(listOf(flights, budgeted)) { session, repository ->
            listOf(flights, budgeted).forEach {
                assertTrue(repository.beginBudgetMutation(it.operationId))
                repository.markBudgetMutationRejected(it.operationId, BUDGET_UNAVAILABLE_ERROR_CODE)
            }
            session.budgetQueue.budgetReorderQueueState = BudgetReorderQueueState()
            session.pendingWrites = repository.readPendingWrites("budget-1")

            assertEquals("Flights", session.categoryName("local-flights"))
        }

    @Test
    fun aGroupAddedOrRenamedAfterwardsIsKeptAndDoesNotBlock() {
        val later = createGroup("local-gifts", "Gifts", listOf("bills", "local-trips", "local-gifts"))
        val renameBills =
            move(BudgetReorderKind.RENAME_CATEGORY_GROUP, "bills")
                .copy(scopeId = "groups", name = "Home", desiredOrder = listOf("bills", "local-trips", "local-gifts"))
        runQueued(listOf(group, flights, later, renameBills)) { session, repository ->
            val queued = checkNotNull(repository.findWrite(group.operationId))
            assertEquals(listOf(group, flights).map { it.operationId }, session.discardedIds())
            assertNull(session.budgetQueue.waitingDiscardBlock(queued, emptyList()))
        }
    }

    @Test
    fun changesInOtherGroupsAndBudgetsAreLeftAlone() {
        val power = createCategory("local-power", "Power", "bills")
        val other = budgeted.copy(budgetId = "budget-2", operationId = "other")
        assertEquals(listOf(power, other), queueOf(group, flights, power, other).discardUnsentOperation(group.operationId).moves)
    }

    @Test
    fun theQueueStopsWaitingOnlyWhenItsHeadIsDiscarded() {
        val head = queueOf(group, unrelated).copy(waitingForConnection = true)
        assertFalse(head.discardUnsentOperation(group.operationId).waitingForConnection)
        val behind = queueOf(unrelated, group).copy(waitingForConnection = true)
        assertTrue(behind.discardUnsentOperation(group.operationId).waitingForConnection)
        assertFalse(queueOf(unrelated, group).discardUnsentOperation(group.operationId).waitingForConnection)
    }

    @Test
    fun onlyTheAddAndTheRenameItselfKeepTheNameACategoryWasAddedWith() {
        val money = moveMoney(TO_BUDGET_ID, "local-flights")
        val session = TandemMobileSession(TandemApiClient(), null, { 200L })
        session.budgetQueue.budgetReorderQueueState = queueOf(group, flights, renamed, money, budgeted)
        var titles = emptyList<String>()
        var summary = ""
        composeTestRule.setContent {
            titles =
                session.budgetQueue.discardedWith(group.operationId).map {
                    budgetMutationChangeTitle(it, budgetMutationItemName(it, null, session), AppState(), session)
                }
            summary = budgetMutationPendingSummary(money, AppState(), session)
        }
        composeTestRule.waitForIdle()

        assertEquals(
            listOf("Add category group Trips", "Add category Flights to Trips", "Rename Flights to Air travel"),
            titles.take(3),
        )
        assertEquals(5, titles.size)
        assertTrue("to Air travel" in titles[3], titles[3])
        assertTrue("to Air travel" in titles[4], titles[4])
        assertTrue(summary.endsWith("→ Air travel"), summary)
    }
}
