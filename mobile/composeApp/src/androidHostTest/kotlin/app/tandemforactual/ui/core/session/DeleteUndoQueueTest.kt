package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.data.actual.CATEGORY_RESTORE_CHANGED
import app.tandemforactual.data.actual.CHANGED_ON_ANOTHER_DEVICE
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetMutationOutboxItem
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.beginBudgetMutation
import app.tandemforactual.data.store.completeBudgetMutation
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.markBudgetMutationRejected
import app.tandemforactual.data.store.markBudgetMutationUncertain
import app.tandemforactual.data.store.markScheduleActionRejected
import app.tandemforactual.data.store.readBudgetMutationQueue
import app.tandemforactual.data.store.readScheduleActionQueue
import app.tandemforactual.data.store.replaceBudgetMutationQueue
import app.tandemforactual.data.store.scheduleActionMadeAt
import app.tandemforactual.ui.core.INVALID_REQUEST_ERROR_CODE
import app.tandemforactual.ui.core.OPERATION_REJECTED_ERROR_CODE
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.restoreBudgetReorderQueue
import app.tandemforactual.ui.core.session.budget.settleAfterSend
import app.tandemforactual.ui.core.session.budget.updateBudgetReorderQueue
import app.tandemforactual.ui.core.session.feedback.BudgetActionOutcome
import app.tandemforactual.ui.core.session.schedules.scheduleActionStatusText
import app.tandemforactual.ui.core.session.schedules.undoScheduleDelete
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.categoryIconChoice
import app.tandemforactual.ui.core.state.setCategoryIconChoice
import app.tandemforactual.ui.core.ui.deleteScheduleWithUndo
import app.tandemforactual.ui.feature.budget.components.deleteCategoryWithUndo
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_category_restore_changed
import app.tandemforactual.ui.generated.resources.session_change_save_failed
import app.tandemforactual.ui.generated.resources.session_mutation_failed_restore_category
import app.tandemforactual.ui.generated.resources.session_schedule_changed_elsewhere
import app.tandemforactual.ui.generated.resources.sync_needs_review
import app.tandemforactual.ui.generated.resources.sync_try_again
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val SIGNED_IN =
    """{"serverUrl":"https://home.example.test","token":"t","deviceId":"d","principalId":"p","budgetIds":["budget-1"]}"""

/** Stops the session's background work, so nothing outlives the test and its database. */
internal suspend fun TandemMobileSession.stopWork() = sessionScope.coroutineContext.job.cancelAndJoin()

/** Runs [test] and then ends the session's work, also when it fails, so nothing reads the database once it is closed. */
internal suspend fun TandemMobileSession.whileOpen(test: suspend () -> Unit) =
    try {
        test()
    } finally {
        stopWork()
    }

@RunWith(RobolectricTestRunner::class)
class DeleteUndoQueueTest {
    private val food = LiveCategorySummary("food", "Food", 0, 0, 0)

    private fun move(kind: BudgetReorderKind) = QueuedBudgetReorder("budget-1", "category-food", kind, "food", null, emptyList(), null)

    @Test
    fun onlyARejectedDeleteTakesTheUndoQueuedBehindItWithIt() {
        val delete = move(BudgetReorderKind.DELETE_CATEGORY)
        val restore = move(BudgetReorderKind.RESTORE_CATEGORY)
        val other = move(BudgetReorderKind.RENAME_CATEGORY).copy(itemId = "rent", scopeId = "category-rent", name = "Rent")
        val queue = BudgetReorderQueueState().enqueue(delete).enqueue(restore).enqueue(other)
        val reason = uiText(Res.string.session_mutation_failed_restore_category)

        val rejected = queue.withoutUndoOf(delete).failHead(delete, reason)
        assertEquals(listOf(other), rejected.moves)
        assertEquals(emptySet(), rejected.deletedCategoryIdsFor("budget-1"))
        assertEquals(reason, rejected.statusFor("budget-1", "category-food").message)

        assertEquals(listOf(restore, other), queue.discardOperation(delete.operationId).moves)
        assertEquals(queue, queue.withoutUndoOf(other))
    }

    @Test
    fun aRestoreQueuedBehindItsDeleteCancelsItUntilEitherLeavesTheQueue() {
        val delete = move(BudgetReorderKind.DELETE_CATEGORY).copy(targetId = "groceries")
        val restore = move(BudgetReorderKind.RESTORE_CATEGORY)
        val deleted = BudgetReorderQueueState().enqueue(delete)
        val undone = deleted.enqueue(restore)

        assertEquals(setOf("food"), deleted.deletedCategoryIdsFor("budget-1"))
        assertEquals(emptySet(), undone.deletedCategoryIdsFor("budget-1"))
        assertEquals(emptyList(), undone.moves.withoutUndoneDeletes())
        assertEquals(emptySet(), undone.complete(delete, refreshFailed = false, message = null).deletedCategoryIdsFor("budget-1"))
        assertEquals(setOf("food"), undone.withdraw(restore).deletedCategoryIdsFor("budget-1"))
        assertEquals(emptySet(), undone.failHead(delete, null).deletedCategoryIdsFor("budget-1"))

        val again = move(BudgetReorderKind.DELETE_CATEGORY)
        val redeleted = undone.enqueue(again)
        assertEquals(setOf("food"), redeleted.deletedCategoryIdsFor("budget-1"))
        assertEquals(listOf(again), redeleted.moves.withoutUndoneDeletes())
        assertEquals(setOf("food"), redeleted.complete(delete, refreshFailed = false, message = null).deletedCategoryIdsFor("budget-1"))

        val unrelated =
            listOf(
                move(BudgetReorderKind.DELETE_CATEGORY).copy(budgetId = "budget-2"),
                move(BudgetReorderKind.DELETE_CATEGORY).copy(itemId = "rent"),
                move(BudgetReorderKind.RENAME_CATEGORY),
                restore,
            )
        assertEquals(unrelated, unrelated.withoutUndoneDeletes())
        val secondRestore = move(BudgetReorderKind.RESTORE_CATEGORY)
        assertEquals(listOf(secondRestore), listOf(delete, restore, secondRestore).withoutUndoneDeletes())
    }

    @Test
    fun aRestoreActualRefusesFailsAndLeavesTheCategoryAsTheBudgetHasIt(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                val restore = move(BudgetReorderKind.RESTORE_CATEGORY)
                val queue = BudgetReorderQueueState().enqueue(restore)
                repository.replaceBudgetMutationQueue(listOf(budgetMutationItem(restore)), encodeBudgetReorderQueueMetadata(queue))
                val client = TandemApiClient().apply { restoreStoredSession(SIGNED_IN) }
                val session = TandemMobileSession(client, database, { 200L }).apply { isServerReachable = true }
                assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
                assertTrue(repository.beginBudgetMutation(restore.operationId))
                val refused = BudgetActionOutcome(false, false, HttpStatus.UNPROCESSABLE_CONTENT, CATEGORY_RESTORE_CHANGED)

                session.budgetQueue.settleAfterSend(restore, false, false, refused, null, null, null, null)

                val settled = session.budgetQueue.budgetReorderQueue
                assertEquals(REJECTED_STATUS, repository.findWrite(restore.operationId)?.status)
                assertEquals(emptyList(), settled.moves)
                assertEquals(emptySet(), settled.deletedCategoryIdsFor("budget-1"))
                assertEquals(uiText(Res.string.session_category_restore_changed), settled.statusFor("budget-1", "category-food").message)
                session.stopWork()
            } finally {
                database.close()
            }
        }

    @Test
    fun anEditANewerChangeStoppedWaitsForAChoiceWithoutHoldingUpTheQueue(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                val stopped = move(BudgetReorderKind.RENAME_CATEGORY).copy(name = "Meals")
                val other = move(BudgetReorderKind.RENAME_CATEGORY).copy(itemId = "rent", scopeId = "category-rent", name = "Flat")
                val queue = BudgetReorderQueueState().enqueue(stopped).enqueue(other)
                repository.replaceBudgetMutationQueue(
                    listOf(budgetMutationItem(stopped), budgetMutationItem(other)),
                    encodeBudgetReorderQueueMetadata(queue),
                )
                val client = TandemApiClient().apply { restoreStoredSession(SIGNED_IN) }
                val session = TandemMobileSession(client, database, { 200L }).apply { isServerReachable = true }
                assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
                assertTrue(repository.beginBudgetMutation(stopped.operationId))
                val refused = BudgetActionOutcome(false, false, HttpStatus.UNPROCESSABLE_CONTENT, CHANGED_ON_ANOTHER_DEVICE)

                session.budgetQueue.settleAfterSend(stopped, false, false, refused, null, null, null, null)

                val kept = checkNotNull(repository.findWrite(stopped.operationId))
                assertTrue(kept.waitsForNewerChoice())
                assertEquals(Res.string.sync_needs_review, budgetMutationStatusLabel(kept))
                val next = session.budgetQueue.budgetReorderQueue
                assertEquals(listOf(other.operationId), next.moves.map { it.operationId })
                assertFalse(next.waitingForConnection)
                session.stopWork()

                val restarted = TandemMobileSession(TandemApiClient(), database, { 300L })
                assertTrue(restarted.budgetQueue.restoreBudgetReorderQueue())
                val restored = restarted.budgetQueue.budgetReorderQueue
                assertEquals(listOf(other.operationId), restored.moves.map { it.operationId })
                assertFalse(restored.waitingForConnection)
                restarted.stopWork()
            } finally {
                database.close()
            }
        }

    @Test
    fun aScheduleChangeANewerOneStoppedIsSentAgainAsMadeNow(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                var time = 1_000L
                val repository = LocalBudgetRepository(database) { time }
                seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { time })
                val rent = LiveScheduleSummary("rent", "Rent", "2026-12-01", "\"2026-12-01\"", null, null, null, -100_00, null, "is", true)
                assertTrue(session.deleteScheduleWithUndo("budget-1", rent, null))
                val waiting = repository.readScheduleActionQueue().single()
                assertEquals(1_000L, waiting.createdAtEpochMs)
                val stopped = repository.markScheduleActionRejected(waiting.operationId, CHANGED_ON_ANOTHER_DEVICE)
                assertTrue(stopped.waitsForNewerChoice())
                assertEquals(uiText(Res.string.session_schedule_changed_elsewhere), scheduleActionStatusText(stopped))

                time = 5_000L
                assertTrue(session.schedules.useOverNewerChange(stopped))
                val again = repository.readScheduleActionQueue().single()
                assertEquals("queued" to 5_000L, again.status to again.scheduleActionMadeAt)
                assertFalse(session.schedules.useOverNewerChange(again))
                session.stopWork()
            } finally {
                database.close()
            }
        }

    @Test
    fun discardingAQueuedScheduleDeleteOrRestoreUpdatesTheListAtOnce(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                val rent = LiveScheduleSummary("rent", "Rent", "2026-12-01", "\"2026-12-01\"", null, null, null, -100_00, null, "is", true)

                assertTrue(session.deleteScheduleWithUndo("budget-1", rent, null))
                session.conflicts.discardWrite("budget-1", repository.readScheduleActionQueue().single().operationId)
                assertEquals(emptyList(), session.schedules.pendingScheduleActions)

                assertTrue(session.schedules.undoScheduleDelete("budget-1", "rent", null))
                val restore = repository.readScheduleActionQueue().single()
                assertEquals(listOf(restore.operationId), session.schedules.pendingScheduleActions.map { it.operationId })
                session.conflicts.discardWrite("budget-1", restore.operationId)
                assertEquals(emptyList(), session.schedules.pendingScheduleActions)
                session.stopWork()
            } finally {
                database.close()
            }
        }

    @Test
    fun discardingTheRestoreQueuedBehindASendingDeleteShowsTheDeleteAgain(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                val state = AppState().apply { selectedBudgetId = "budget-1" }

                assertTrue(session.deleteCategoryWithUndo(state, food, null))
                val delete =
                    session.budgetQueue.budgetReorderQueue.moves
                        .single()
                assertTrue(repository.beginBudgetMutation(delete.operationId))
                session.transactions.runUndo(checkNotNull(session.transactions.undoNotice))
                val restore =
                    session.budgetQueue.budgetReorderQueue.moves
                        .last()
                assertEquals(emptySet(), session.budgetQueue.budgetReorderQueue.deletedCategoryIdsFor("budget-1"))

                session.conflicts.discardWrite("budget-1", restore.operationId)

                val queue = session.budgetQueue.budgetReorderQueue
                assertEquals(listOf(delete.operationId), queue.moves.map { it.operationId })
                assertEquals(setOf("food"), queue.deletedCategoryIdsFor("budget-1"))
                assertEquals(listOf(delete), queue.moves.withoutUndoneDeletes())
                session.stopWork()
            } finally {
                database.close()
            }
        }

    @Test
    fun discardingAGroupChangeBehindTheHeadShowsWhatIsStillQueuedForTheGroup() {
        val head = move(BudgetReorderKind.RENAME_CATEGORY).copy(itemId = "rent", scopeId = "category-rent", name = "Rent")
        val bills = group(BudgetReorderKind.RENAME_CATEGORY_GROUP, "Bills")
        val utilities = group(BudgetReorderKind.RENAME_CATEGORY_GROUP, "Utilities")
        val hide = group(BudgetReorderKind.HIDE_CATEGORY_GROUP, null)
        val queue = BudgetReorderQueueState().enqueue(head).enqueue(utilities).enqueue(hide)

        val discarded = queue.discardOperation(utilities.operationId).discardOperation(hide.operationId)
        assertEquals(listOf(head), discarded.moves)
        assertEquals(emptyMap(), discarded.categoryGroupNameOverridesFor("budget-1"))
        assertEquals(emptyMap(), discarded.categoryGroupVisibilityOverridesFor("budget-1"))

        val renamedTwice = BudgetReorderQueueState().enqueue(head).enqueue(bills).enqueue(utilities)
        val earlierName = renamedTwice.discardOperation(utilities.operationId)
        assertEquals(mapOf("bills" to "Bills"), earlierName.categoryGroupNameOverridesFor("budget-1"))
    }

    @Test
    fun discardingAGroupCreateOrCategoryDeleteBehindTheHeadDropsTheChangesThatNeedIt() {
        val head = move(BudgetReorderKind.RENAME_CATEGORY).copy(itemId = "rent", scopeId = "category-rent", name = "Rent")
        val create = group(BudgetReorderKind.CREATE_CATEGORY_GROUP, "Bills").copy(itemId = "local-bills")
        val inGroup =
            move(BudgetReorderKind.CREATE_CATEGORY)
                .copy(itemId = "local-power", scopeId = "local-bills", name = "Power", parentGroupId = "local-bills")
        val created = BudgetReorderQueueState().enqueue(head).enqueue(create).enqueue(inGroup)
        assertEquals(listOf(head), created.discardOperation(create.operationId).moves)

        val delete = move(BudgetReorderKind.DELETE_CATEGORY)
        val restore = move(BudgetReorderKind.RESTORE_CATEGORY)
        val again = move(BudgetReorderKind.DELETE_CATEGORY)
        val deleted = BudgetReorderQueueState().enqueue(head).enqueue(delete).enqueue(restore)
        val discarded = deleted.discardOperation(delete.operationId)
        assertEquals(listOf(head), discarded.moves)
        assertEquals(emptySet(), discarded.deletedCategoryIdsFor("budget-1"))
        val redeleted = deleted.enqueue(again).discardOperation(delete.operationId)
        assertEquals(listOf(head, again), redeleted.moves)
        assertEquals(setOf("food"), redeleted.deletedCategoryIdsFor("budget-1"))
    }

    private fun group(
        kind: BudgetReorderKind,
        name: String?,
    ) = QueuedBudgetReorder("budget-1", "groups", kind, "bills", null, emptyList(), null, name = name)

    @Test
    fun discardingAnUncertainDeleteKeepsItsUndoQueued(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                val delete = move(BudgetReorderKind.DELETE_CATEGORY)
                val restore = move(BudgetReorderKind.RESTORE_CATEGORY)
                val queue = BudgetReorderQueueState().enqueue(delete).enqueue(restore)
                repository.replaceBudgetMutationQueue(
                    listOf(delete, restore).map(::budgetMutationItem),
                    encodeBudgetReorderQueueMetadata(queue),
                )
                assertTrue(repository.beginBudgetMutation(delete.operationId))
                repository.markBudgetMutationUncertain(delete.operationId, "operation_uncertain")
                val session = TandemMobileSession(TandemApiClient(), database, { 200L })
                assertTrue(session.budgetQueue.restoreBudgetReorderQueue())

                session.conflicts.discardWrite("budget-1", delete.operationId)

                assertEquals(
                    listOf(restore.operationId),
                    session.budgetQueue.budgetReorderQueue.moves
                        .map { it.operationId },
                )
                assertEquals(listOf(restore.operationId), repository.readBudgetMutationQueue().items.map { it.operationId })
                session.stopWork()
            } finally {
                database.close()
            }
        }

    @Test
    fun undoAfterTheDeleteWasRejectedQueuesNothing(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                val state = AppState().apply { selectedBudgetId = "budget-1" }
                state.setCategoryIconChoice("food", "Fitness")

                assertTrue(session.deleteCategoryWithUndo(state, food, null))
                val delete =
                    session.budgetQueue.budgetReorderQueue.moves
                        .single()
                assertTrue(repository.beginBudgetMutation(delete.operationId))
                repository.markBudgetMutationRejected(delete.operationId, INVALID_REQUEST_ERROR_CODE)
                session.budgetQueue.updateBudgetReorderQueue { it.failHead(delete, null) }
                session.transactions.runUndo(checkNotNull(session.transactions.undoNotice))

                assertEquals(emptyList(), session.budgetQueue.budgetReorderQueue.moves)
                assertEquals("Fitness", state.categoryIconChoice("food"))
                session.stopWork()
            } finally {
                database.close()
            }
        }

    @Test
    fun anEarlierRejectedDeleteDoesNotStopUndoingALaterOne(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                val state = AppState().apply { selectedBudgetId = "budget-1" }

                assertTrue(session.deleteCategoryWithUndo(state, food, null))
                val rejected =
                    session.budgetQueue.budgetReorderQueue.moves
                        .single()
                assertTrue(repository.beginBudgetMutation(rejected.operationId))
                repository.markBudgetMutationRejected(rejected.operationId, INVALID_REQUEST_ERROR_CODE)
                session.budgetQueue.updateBudgetReorderQueue { it.failHead(rejected, null) }

                assertTrue(session.deleteCategoryWithUndo(state, food, null))
                val committed =
                    session.budgetQueue.budgetReorderQueue.moves
                        .single()
                assertTrue(repository.beginBudgetMutation(committed.operationId))
                repository.completeBudgetMutation(committed.operationId)
                session.budgetQueue.updateBudgetReorderQueue { it.complete(committed, refreshFailed = false, message = null) }
                session.transactions.runUndo(checkNotNull(session.transactions.undoNotice))

                assertEquals(
                    listOf(BudgetReorderKind.RESTORE_CATEGORY),
                    session.budgetQueue.budgetReorderQueue.moves
                        .map { it.kind },
                )
                session.stopWork()
            } finally {
                database.close()
            }
        }

    @Test
    fun aDeleteActualRejectsDropsTheUndoQueuedBehindIt(): Unit =
        runBlocking {
            val signedIn = TandemApiClient().apply { restoreStoredSession(SIGNED_IN) }
            val rejections =
                listOf(
                    signedIn to BudgetActionOutcome(false, false, HttpStatus.UNPROCESSABLE_CONTENT, INVALID_REQUEST_ERROR_CODE),
                    TandemApiClient() to BudgetActionOutcome(false, false, HttpStatus.CONFLICT, OPERATION_REJECTED_ERROR_CODE),
                )
            for ((client, outcome) in rejections) {
                val database = newDatabase()
                try {
                    val repository = LocalBudgetRepository(database) { 200L }
                    val delete = move(BudgetReorderKind.DELETE_CATEGORY)
                    val restore = move(BudgetReorderKind.RESTORE_CATEGORY)
                    val queue = BudgetReorderQueueState().enqueue(delete).enqueue(restore)
                    repository.replaceBudgetMutationQueue(
                        listOf(delete, restore).map(::budgetMutationItem),
                        encodeBudgetReorderQueueMetadata(queue),
                    )
                    val session = TandemMobileSession(client, database, { 200L }).apply { isServerReachable = true }
                    assertTrue(session.budgetQueue.restoreBudgetReorderQueue())
                    assertTrue(repository.beginBudgetMutation(delete.operationId))

                    session.budgetQueue.settleAfterSend(delete, false, false, outcome, null, null, null, null)

                    assertEquals(REJECTED_STATUS, repository.findWrite(delete.operationId)?.status, outcome.errorCode)
                    assertEquals(emptyList(), session.budgetQueue.budgetReorderQueue.moves, outcome.errorCode)
                    session.stopWork()
                } finally {
                    database.close()
                }
            }
        }

    @Test
    fun aFailedSaveAfterUndoOffersARetryThatKeepsTryingUntilItSaves(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = false)
                var failSaves = false
                val persistence =
                    object : BudgetMutationQueuePersistence {
                        override suspend fun read() = repository.readBudgetMutationQueue()

                        override suspend fun replace(
                            items: List<LocalBudgetMutationOutboxItem>,
                            metadataJson: String,
                            supersededOperationIds: Set<String>,
                        ) {
                            check(!failSaves) { "disk unavailable" }
                            repository.replaceBudgetMutationQueue(items, metadataJson, supersededOperationIds)
                        }
                    }
                val session =
                    TandemMobileSession(TandemApiClient(), database, { 1_000L }, budgetMutationQueuePersistenceOverride = persistence)
                session.feedback.setBudgetActionRoute(AppRouteEntry(AppRoute.BUDGET, 1))
                val state = AppState().apply { selectedBudgetId = "budget-1" }
                assertTrue(session.deleteCategoryWithUndo(state, food, null))
                session.sessionScope.coroutineContext.job.children
                    .toList()
                    .joinAll()

                failSaves = true
                session.transactions.runUndo(checkNotNull(session.transactions.undoNotice))
                assertEquals(emptyList(), session.budgetQueue.budgetReorderQueue.moves)
                assertEquals(uiText(Res.string.session_change_save_failed), session.budgetActionMessage)
                assertEquals(uiText(Res.string.sync_try_again), session.feedback.budgetActionMessageActionLabel)

                assertFalse(checkNotNull(session.feedback.budgetActionRetryAction).invoke())
                assertEquals(uiText(Res.string.session_change_save_failed), session.budgetActionMessage)

                failSaves = false
                assertTrue(checkNotNull(session.feedback.budgetActionRetryAction).invoke())
                assertNull(session.budgetActionMessage)
                assertNull(session.feedback.budgetActionRetryAction)
                assertEquals(emptyList(), repository.readBudgetMutationQueue().items)
                session.stopWork()
            } finally {
                database.close()
            }
        }
}
