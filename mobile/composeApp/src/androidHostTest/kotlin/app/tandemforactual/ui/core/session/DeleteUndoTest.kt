package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.readScheduleActionQueue
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.RESTORE_ACTION
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.deletedCategoryIdsFor
import app.tandemforactual.ui.core.session.budget.restoreBudgetCategory
import app.tandemforactual.ui.core.session.schedules.undoScheduleDelete
import app.tandemforactual.ui.core.session.transactions.undoNoticeActionLabel
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.categoryIconChoice
import app.tandemforactual.ui.core.state.setCategoryIconChoice
import app.tandemforactual.ui.core.ui.deleteScheduleWithUndo
import app.tandemforactual.ui.feature.budget.components.deleteCategoryWithUndo
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_category_deleted_notice
import app.tandemforactual.ui.generated.resources.read_only_change_not_saved
import app.tandemforactual.ui.generated.resources.schedule_deleted_notice
import app.tandemforactual.ui.generated.resources.session_category_restore_unavailable
import app.tandemforactual.ui.generated.resources.session_undo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DeleteUndoTest {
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
                assertEquals(uiText(Res.string.schedule_deleted_notice, "Rent"), notice.message)
                assertEquals(uiText(Res.string.session_undo), undoNoticeActionLabel(notice))
                session.transactions.runUndo(notice)
                assertNull(session.transactions.undoNotice)
                assertEquals(emptyList(), repository.readScheduleActionQueue())

                assertTrue(session.schedules.undoScheduleDelete("budget-1", "rent", null))
                assertEquals(listOf(RESTORE_ACTION to QUEUED_STATUS), repository.readScheduleActionQueue().map { it.action to it.status })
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
            } finally {
                database.close()
            }
        }

    @Test
    fun undoingACategoryDeleteQueuesARestoreAfterItAndBringsBackItsIcon(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                val state = AppState().apply { selectedBudgetId = "budget-1" }
                state.setCategoryIconChoice("food", "Fitness")

                assertTrue(session.deleteCategoryWithUndo(state, LiveCategorySummary("food", "Food", 0, 0, 0), "groceries"))
                assertNull(state.categoryIconChoice("food"))
                assertEquals(setOf("food"), session.budgetQueue.deletedCategoryIdsFor("budget-1"))
                val notice = checkNotNull(session.transactions.undoNotice)
                assertEquals(uiText(Res.string.budget_category_deleted_notice, "Food"), notice.message)
                session.transactions.runUndo(notice)

                val moves = session.budgetQueue.budgetReorderQueue.moves
                assertEquals(listOf(BudgetReorderKind.DELETE_CATEGORY, BudgetReorderKind.RESTORE_CATEGORY), moves.map { it.kind })
                assertEquals(listOf("food", "food"), moves.map { it.itemId })
                assertEquals("groceries", moves.first().targetId)
                assertEquals(emptySet(), session.budgetQueue.deletedCategoryIdsFor("budget-1"))
                assertEquals("Fitness", state.categoryIconChoice("food"))
            } finally {
                database.close()
            }
        }

    @Test
    fun aCategoryRestoreWithoutTheDeletesRecordChangesNothing(): Unit =
        runBlocking {
            val session = TandemMobileSession(TandemApiClient(), null, { 0L })

            assertFalse(session.budgetEdits.restoreBudgetCategory("budget-1", "food", null))
            assertEquals(uiText(Res.string.session_category_restore_unavailable), session.budgetActionMessage)
        }
}
