package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.actual.GoalTemplateOutcome
import app.tandemforactual.data.actual.GoalTemplateValues
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.ui.core.format.named
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.noteOverridesFor
import app.tandemforactual.ui.core.session.budget.pendingCategoryBudgetOverrides
import app.tandemforactual.ui.core.session.transactions.undoNoticeActionLabel
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.feature.budget.components.BudgetMonthTarget
import app.tandemforactual.ui.feature.budget.components.applyCategoryTemplates
import app.tandemforactual.ui.feature.budget.components.applyCategoryTemplatesWithUndo
import app.tandemforactual.ui.feature.budget.components.removeGoalTemplateWithUndo
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_template_removed_notice
import app.tandemforactual.ui.generated.resources.budget_templates_applied_notice
import app.tandemforactual.ui.generated.resources.budget_templates_applied_unchanged
import app.tandemforactual.ui.generated.resources.budget_undo_set_hidden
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
class CategoryTemplateUndoTest {
    private val household = LiveCategorySummary("category-1", "Household", 140_00, 0, 140_00)

    private val target = BudgetMonthTarget("budget-1", "2026-12", null)

    private val money: (Long) -> String = { "$" + it / 100 + "." + (it % 100).toString().padStart(2, '0') }

    private fun outcome(budgeted: Long) =
        GoalTemplateOutcome(1, emptyList(), listOf(GoalTemplateValues("category-1", budgeted, budgeted, false)), emptyList())

    private fun withSession(block: suspend (TandemMobileSession) -> Unit): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                seedCachedBudget(LocalBudgetRepository(database) { 1_000L }, AppPreferencesStore(database), withPendingWrite = false)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                block(session)
                session.stopWork()
            } finally {
                database.close()
            }
        }

    private fun TandemMobileSession.assigned() = budgetQueue.pendingCategoryBudgetOverrides("budget-1", "2026-12")["category-1"]

    private fun TandemMobileSession.note() = budgetQueue.noteOverridesFor("budget-1", BudgetReorderKind.SET_CATEGORY_NOTE)["category-1"]

    private fun TandemMobileSession.waiting() = budgetQueue.budgetReorderQueue.moves

    @Test
    fun applyingTemplatesSaysWhatChangedAndUndoTakesItBackUnsent() =
        withSession { session ->
            assertTrue(session.applyCategoryTemplatesWithUndo(target, household, emptySet(), outcome(25_00), money))
            assertEquals(25_00L, session.assigned())
            val notice = checkNotNull(session.transactions.undoNotice)
            assertEquals(uiText(Res.string.budget_templates_applied_notice, named("Household"), "$140.00", "$25.00"), notice.message)
            assertEquals(uiText(Res.string.session_undo), undoNoticeActionLabel(notice))

            session.transactions.runUndo(notice)
            assertNull(session.transactions.undoNotice)
            assertNull(session.assigned(), "the templates never reached Actual, so the budget's own amount shows again")
            assertTrue(session.waiting().isEmpty(), "nothing is left to send")
        }

    @Test
    fun hiddenAmountsStayHiddenInTheNotice() =
        withSession { session ->
            assertTrue(session.applyCategoryTemplatesWithUndo(target, household, emptySet(), outcome(25_00), null))
            assertEquals(uiText(Res.string.budget_undo_set_hidden, named("Household")), session.transactions.undoNotice?.message)
        }

    @Test
    fun applyingWhatIsAlreadyAssignedHasNothingToUndo() =
        withSession { session ->
            assertTrue(session.applyCategoryTemplatesWithUndo(target, household, emptySet(), outcome(140_00), money))
            val notice = checkNotNull(session.transactions.undoNotice)
            assertEquals(uiText(Res.string.budget_templates_applied_unchanged, named("Household")), notice.message)
            assertNull(notice.undo)
        }

    @Test
    fun nothingIsAppliedOrOfferedWhenTheBudgetIsMissing() =
        withSession { session ->
            assertFalse(session.applyCategoryTemplates(target, household, emptySet(), money))
            assertFalse(session.applyCategoryTemplatesWithUndo(target.copyTo(""), household, emptySet(), outcome(25_00), money))
            assertFalse(session.removeGoalTemplateWithUndo(target.copyTo(""), "category-1", "#template 25", 0, "$25.00 a month"))
            assertNull(session.transactions.undoNotice)
        }

    @Test
    fun removingATemplateLineCanBeUndoneUnsent() =
        withSession { session ->
            val note = "Groceries and cleaning\n#template 25\n#goal 300"
            assertTrue(session.removeGoalTemplateWithUndo(target, "category-1", note, 0, "$25.00 a month"))
            assertEquals("Groceries and cleaning\n#goal 300", session.note())
            val notice = checkNotNull(session.transactions.undoNotice)
            assertEquals(uiText(Res.string.budget_template_removed_notice, "$25.00 a month"), notice.message)

            session.transactions.runUndo(notice)
            assertNull(session.transactions.undoNotice)
            assertNull(session.note(), "the edit never reached Actual, so the budget's own note shows again")
            assertTrue(session.waiting().isEmpty(), "nothing is left to send")
        }

    private fun BudgetMonthTarget.copyTo(budgetId: String) = BudgetMonthTarget(budgetId, month, encryptionPassword)
}
