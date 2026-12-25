package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.data.actual.CATEGORY_RESTORE_CHANGED
import app.tandemforactual.data.actual.CATEGORY_RESTORE_NAME_TAKEN
import app.tandemforactual.data.actual.SCHEDULE_POST_TRANSACTION_ID_FIELD
import app.tandemforactual.data.actual.SCHEDULE_RESTORE_CHANGED
import app.tandemforactual.data.actual.SCHEDULE_RESTORE_NAME_TAKEN
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.beginBudgetMutation
import app.tandemforactual.data.store.beginScheduleAction
import app.tandemforactual.data.store.completeBudgetMutation
import app.tandemforactual.data.store.readScheduleActionQueue
import app.tandemforactual.ui.core.CATEGORY_RESTORE_UNAVAILABLE_ERROR_CODE
import app.tandemforactual.ui.core.COMPLETE_ACTION
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.INVALID_REQUEST_ERROR_CODE
import app.tandemforactual.ui.core.POST_ACTION
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.RESTART_ACTION
import app.tandemforactual.ui.core.RESTORE_ACTION
import app.tandemforactual.ui.core.SKIP_ACTION
import app.tandemforactual.ui.core.UNPOST_ACTION
import app.tandemforactual.ui.core.UNSKIP_ACTION
import app.tandemforactual.ui.core.format.named
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.deletedCategoryIdsFor
import app.tandemforactual.ui.core.session.budget.restoreBudgetCategory
import app.tandemforactual.ui.core.session.budget.updateBudgetReorderQueue
import app.tandemforactual.ui.core.session.feedback.deferringRefreshWhen
import app.tandemforactual.ui.core.session.feedback.recordBudgetActionOutcome
import app.tandemforactual.ui.core.session.schedules.scheduleRestoreRefusal
import app.tandemforactual.ui.core.session.schedules.undoScheduleCompletion
import app.tandemforactual.ui.core.session.schedules.undoScheduleDelete
import app.tandemforactual.ui.core.session.schedules.undoSchedulePost
import app.tandemforactual.ui.core.session.schedules.undoScheduleSkip
import app.tandemforactual.ui.core.session.transactions.undoNoticeActionLabel
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.categoryIconChoice
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.setCategoryIconChoice
import app.tandemforactual.ui.core.ui.deleteScheduleWithUndo
import app.tandemforactual.ui.core.ui.postScheduleWithUndo
import app.tandemforactual.ui.core.ui.skipScheduleWithUndo
import app.tandemforactual.ui.core.ui.toggleScheduleCompletedWithUndo
import app.tandemforactual.ui.feature.budget.components.deleteCategoryWithUndo
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_category_deleted_notice
import app.tandemforactual.ui.generated.resources.read_only_change_not_saved
import app.tandemforactual.ui.generated.resources.schedule_completed_notice
import app.tandemforactual.ui.generated.resources.schedule_deleted_notice
import app.tandemforactual.ui.generated.resources.schedule_posted_notice
import app.tandemforactual.ui.generated.resources.schedule_restarted_notice
import app.tandemforactual.ui.generated.resources.schedule_skipped_notice
import app.tandemforactual.ui.generated.resources.session_category_delete_failed
import app.tandemforactual.ui.generated.resources.session_category_restore_changed
import app.tandemforactual.ui.generated.resources.session_category_restore_name_taken
import app.tandemforactual.ui.generated.resources.session_category_restore_unavailable
import app.tandemforactual.ui.generated.resources.session_mutation_failed_restore_category
import app.tandemforactual.ui.generated.resources.session_schedule_restore_changed
import app.tandemforactual.ui.generated.resources.session_schedule_restore_name_taken
import app.tandemforactual.ui.generated.resources.session_undo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DeleteUndoTest {
    private val food = LiveCategorySummary("food", "Food", 0, 0, 0)

    private val rent = LiveScheduleSummary("rent", "Rent", "2026-12-01", "\"2026-12-01\"", null, null, null, -100_00, null, "is", true)

    @Test
    fun undoingAScheduleDeleteDropsTheWaitingDeleteOrQueuesARestore(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })

                assertTrue(session.deleteScheduleWithUndo("budget-1", rent, null))
                val notice = checkNotNull(session.transactions.undoNotice)
                assertEquals(uiText(Res.string.schedule_deleted_notice, named("Rent")), notice.message)
                assertEquals(uiText(Res.string.session_undo), undoNoticeActionLabel(notice))
                session.transactions.runUndo(notice)
                assertNull(session.transactions.undoNotice)
                assertEquals(emptyList(), repository.readScheduleActionQueue())

                assertTrue(session.schedules.undoScheduleDelete("budget-1", "rent", null))
                assertEquals(listOf(RESTORE_ACTION to QUEUED_STATUS), repository.readScheduleActionQueue().map { it.action to it.status })
                session.stopWork()
            } finally {
                database.close()
            }
        }

    @Test
    fun undoingACompleteOrARestartReversesIt(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })

                assertTrue(session.toggleScheduleCompletedWithUndo("budget-1", rent, null))
                assertEquals(COMPLETE_ACTION, repository.readScheduleActionQueue().single().action)
                val notice = checkNotNull(session.transactions.undoNotice)
                assertEquals(uiText(Res.string.schedule_completed_notice, named("Rent")), notice.message)
                session.transactions.runUndo(notice)
                assertEquals(emptyList(), repository.readScheduleActionQueue())

                assertTrue(session.toggleScheduleCompletedWithUndo("budget-1", rent.copy(completed = true), null))
                val restarted = checkNotNull(session.transactions.undoNotice)
                assertEquals(uiText(Res.string.schedule_restarted_notice, named("Rent")), restarted.message)
                session.transactions.runUndo(restarted)
                assertEquals(emptyList(), repository.readScheduleActionQueue())

                assertTrue(session.schedules.undoScheduleCompletion("budget-1", "rent", restarted = false, null))
                assertEquals(RESTART_ACTION, repository.readScheduleActionQueue().single().action)
                assertTrue(session.schedules.undoScheduleCompletion("budget-1", "gym", restarted = true, null))
                assertEquals(COMPLETE_ACTION, repository.readScheduleActionQueue().single { it.recordId == "gym" }.action)
                session.stopWork()
            } finally {
                database.close()
            }
        }

    @Test
    fun postingWithTodaysDateSendsTheDateWithTheTransaction(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })

                assertTrue(session.postScheduleWithUndo("budget-1", rent, 0, null, postDate = "2026-11-20"))
                val post = repository.readScheduleActionQueue().single()
                assertTrue(post.patchJson.contains("2026-11-20"))
                assertTrue(post.patchJson.contains(""""expectedNextDate":"2026-12-01""""))
                session.stopWork()
            } finally {
                database.close()
            }
        }

    @Test
    fun undoingAScheduleSkipDropsTheWaitingSkipOrQueuesAnUnskip(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })

                assertTrue(session.skipScheduleWithUndo("budget-1", rent, null))
                val skip = repository.readScheduleActionQueue().single()
                assertEquals(SKIP_ACTION to QUEUED_STATUS, skip.action to skip.status)
                val notice = checkNotNull(session.transactions.undoNotice)
                assertEquals(uiText(Res.string.schedule_skipped_notice, named("Rent"), formatLiveDate("2026-12-01")), notice.message)
                session.transactions.runUndo(notice)
                assertEquals(emptyList(), repository.readScheduleActionQueue())

                assertTrue(session.schedules.undoScheduleSkip("budget-1", "rent", "2026-12-01", null))
                val unskip = repository.readScheduleActionQueue().single()
                assertEquals(UNSKIP_ACTION to QUEUED_STATUS, unskip.action to unskip.status)
                assertTrue(unskip.patchJson.contains(""""expectedNextDate":"2026-12-01""""))
                session.stopWork()
            } finally {
                database.close()
            }
        }

    @Test
    fun aScheduleNoticeWaitsWhileItsActionIsBeingSent(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })

                assertTrue(session.skipScheduleWithUndo("budget-1", rent, null))
                val applying = checkNotNull(session.transactions.undoNotice?.applying)
                assertFalse(applying())
                assertTrue(repository.beginScheduleAction(repository.readScheduleActionQueue().single().operationId))
                session.schedules.refreshScheduleActionQueue("budget-1")
                assertTrue(applying())
                session.stopWork()
            } finally {
                database.close()
            }
        }

    @Test
    fun undoingASchedulePostDropsTheWaitingPostOrQueuesAnUnpost(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })

                assertTrue(session.postScheduleWithUndo("budget-1", rent, 1, null))
                val post = repository.readScheduleActionQueue().single()
                assertEquals(POST_ACTION to QUEUED_STATUS, post.action to post.status)
                assertTrue(post.patchJson.contains(""""expectedPosted":1"""))
                val postedId = Regex(""""transactionId":"([^"]+)"""").find(post.patchJson)?.groupValues?.get(1)
                assertTrue(!postedId.isNullOrBlank())
                val notice = checkNotNull(session.transactions.undoNotice)
                assertEquals(uiText(Res.string.schedule_posted_notice, named("Rent")), notice.message)
                session.transactions.runUndo(notice)
                assertEquals(emptyList(), repository.readScheduleActionQueue())

                val transaction = buildJsonObject { put(SCHEDULE_POST_TRANSACTION_ID_FIELD, "posted-1") }
                assertTrue(session.schedules.undoSchedulePost("budget-1", "rent", "2026-12-01", transaction, null))
                val unpost = repository.readScheduleActionQueue().single()
                assertEquals(UNPOST_ACTION to QUEUED_STATUS, unpost.action to unpost.status)
                assertTrue(unpost.patchJson.contains(""""expectedNextDate":"2026-12-01""""))
                assertTrue(unpost.patchJson.contains(""""transactionId":"posted-1""""))
                session.stopWork()
            } finally {
                database.close()
            }
        }

    @Test
    fun undoGoesThroughTheReadOnlyGuard(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })

                assertTrue(session.deleteScheduleWithUndo("budget-1", rent, null))
                session.setReadOnlyMode(enabled = true)
                session.transactions.runUndo(checkNotNull(session.transactions.undoNotice))

                assertEquals(uiText(Res.string.read_only_change_not_saved), session.transactions.undoNotice?.message)
                assertEquals(listOf(DELETE_ACTION), repository.readScheduleActionQueue().map { it.action })
                session.stopWork()
            } finally {
                database.close()
            }
        }

    @Test
    fun undoingACategoryDeleteStillWaitingDropsItAndBringsBackItsIcon(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                val state = AppState().apply { selectedBudgetId = "budget-1" }
                state.setCategoryIconChoice("food", "Fitness")

                assertTrue(session.deleteCategoryWithUndo(state, food, "groceries"))
                assertNull(state.categoryIconChoice("food"))
                assertEquals(setOf("food"), session.budgetQueue.deletedCategoryIdsFor("budget-1"))
                val delete =
                    session.budgetQueue.budgetReorderQueue.moves
                        .single()
                assertEquals(BudgetReorderKind.DELETE_CATEGORY to "groceries", delete.kind to delete.targetId)
                val notice = checkNotNull(session.transactions.undoNotice)
                assertEquals(uiText(Res.string.budget_category_deleted_notice, named("Food")), notice.message)
                session.transactions.runUndo(notice)

                assertEquals(emptyList(), session.budgetQueue.budgetReorderQueue.moves)
                assertNull(database.outboxDao().find(delete.operationId))
                assertEquals(emptySet(), session.budgetQueue.deletedCategoryIdsFor("budget-1"))
                assertEquals("Fitness", state.categoryIconChoice("food"))
                session.stopWork()
            } finally {
                database.close()
            }
        }

    @Test
    fun undoingACategoryDeleteWhileItIsSendingShowsItAgainAtOnce(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                val state = AppState().apply { selectedBudgetId = "budget-1" }

                assertTrue(session.deleteCategoryWithUndo(state, food, "groceries"))
                val delete =
                    session.budgetQueue.budgetReorderQueue.moves
                        .single()
                assertTrue(repository.beginBudgetMutation(delete.operationId))
                session.transactions.runUndo(checkNotNull(session.transactions.undoNotice))

                val queue = session.budgetQueue.budgetReorderQueue
                assertEquals(listOf(BudgetReorderKind.DELETE_CATEGORY, BudgetReorderKind.RESTORE_CATEGORY), queue.moves.map { it.kind })
                assertEquals(emptySet(), queue.deletedCategoryIdsFor("budget-1"))
                assertEquals(emptyList(), queue.moves.withoutUndoneDeletes())
                val sent = queue.complete(delete, refreshFailed = false, message = null)
                assertEquals(emptySet(), sent.deletedCategoryIdsFor("budget-1"))
                assertEquals(listOf(BudgetReorderKind.RESTORE_CATEGORY), sent.moves.withoutUndoneDeletes().map { it.kind })
                session.stopWork()
            } finally {
                database.close()
            }
        }

    @Test
    fun undoingACategoryDeleteThatAlreadySyncedQueuesARestoreThatHidesNothing(): Unit =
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
                repository.completeBudgetMutation(delete.operationId)
                session.budgetQueue.updateBudgetReorderQueue { it.complete(delete, refreshFailed = false, message = null) }
                session.transactions.runUndo(checkNotNull(session.transactions.undoNotice))

                val queue = session.budgetQueue.budgetReorderQueue
                val restore = queue.moves.single()
                assertEquals(BudgetReorderKind.RESTORE_CATEGORY to "food", restore.kind to restore.itemId)
                assertEquals(emptySet(), queue.deletedCategoryIdsFor("budget-1"))
                val refused = uiText(Res.string.session_category_restore_changed)
                assertEquals(emptySet(), queue.failHead(restore, refused).deletedCategoryIdsFor("budget-1"))
                assertEquals(emptySet(), queue.complete(restore, refreshFailed = false, message = null).deletedCategoryIdsFor("budget-1"))
                session.stopWork()
            } finally {
                database.close()
            }
        }

    @Test
    fun aDeleteWithItsUndoAlreadyQueuedSkipsTheRefreshBetweenThem(): Unit =
        runBlocking {
            val client = TandemApiClient()
            val session = TandemMobileSession(client, null, { 0L })
            session.authenticatedDevice =
                client.restoreStoredSession(
                    """{"serverUrl":"https://home.example.test","token":"t","deviceId":"d","principalId":"p","budgetIds":["budget-1"]}""",
                )
            val apply: suspend () -> Boolean = {
                session.feedback.performBudgetAction("budget-1", null, uiText(Res.string.session_category_delete_failed)) {}
            }

            assertTrue(deferringRefreshWhen({ true }) { apply() })
            assertFalse(session.feedback.budgetActionWasAppliedButRefreshFailed)
            assertFalse(deferringRefreshWhen({ false }) { apply() })
            assertTrue(session.feedback.budgetActionWasAppliedButRefreshFailed)
        }

    @Test
    fun aCategoryRestoreWithoutTheDeletesRecordIsRefusedWithItsReason(): Unit =
        runBlocking {
            val client = TandemApiClient()
            val session = TandemMobileSession(client, null, { 0L })
            session.authenticatedDevice =
                client.restoreStoredSession(
                    """{"serverUrl":"https://home.example.test","token":"t","deviceId":"d","principalId":"p","budgetIds":["budget-1"]}""",
                )
            session.feedback.setBudgetActionRoute(AppRouteEntry(AppRoute.BUDGET, 1))

            val (restored, outcome) = recordBudgetActionOutcome { session.budgetEdits.restoreBudgetCategory("budget-1", "food", null) }

            assertFalse(restored)
            assertFalse(outcome.shouldRetry)
            assertEquals(CATEGORY_RESTORE_UNAVAILABLE_ERROR_CODE, outcome.errorCode)
            assertNotNull(session.budgetActionMessage)
            val unavailable = uiText(Res.string.session_category_restore_unavailable)
            assertEquals(unavailable, budgetEditRefusal(outcome.errorCode))
            assertEquals(unavailable, budgetMutationFailureMessage(outcome.errorCode))
            assertEquals(uiText(Res.string.session_category_restore_changed), budgetMutationFailureMessage(CATEGORY_RESTORE_CHANGED))
            assertEquals(uiText(Res.string.session_schedule_restore_changed), scheduleRestoreRefusal(SCHEDULE_RESTORE_CHANGED))
            assertEquals(uiText(Res.string.session_schedule_restore_name_taken), scheduleRestoreRefusal(SCHEDULE_RESTORE_NAME_TAKEN))
            assertNull(scheduleRestoreRefusal(INVALID_REQUEST_ERROR_CODE))
            val restoreKind = BudgetReorderKind.RESTORE_CATEGORY
            assertEquals(
                uiText(Res.string.session_category_restore_name_taken),
                queuedMutationFailureMessage(restoreKind, CATEGORY_RESTORE_NAME_TAKEN),
            )
            assertEquals(
                uiText(Res.string.session_mutation_failed_restore_category),
                queuedMutationFailureMessage(restoreKind, INVALID_REQUEST_ERROR_CODE),
            )
        }
}
