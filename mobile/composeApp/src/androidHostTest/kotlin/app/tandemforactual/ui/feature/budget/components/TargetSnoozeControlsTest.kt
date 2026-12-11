package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.planning.TargetSnooze
import app.tandemforactual.ui.core.format.currentMonthId
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.sync.ChangeHistoryScreen
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_target_snoozed_notice
import app.tandemforactual.ui.newPlanningTestDatabase
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TargetSnoozeControlsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val database = newPlanningTestDatabase()
    private var now = 1_000L
    private val session = TandemMobileSession(TandemApiClient(), database, { now }).apply { categoryRecords = listOf(category()) }
    private val observing = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private val groceries = LiveCategorySummary("groceries", "Groceries", 40_000, -10_000, 30_000)

    @AfterTest
    fun close() {
        observing.cancel()
        database.close()
    }

    private fun show(content: @Composable () -> Unit) {
        with(session.planning) { observing.observe(BUDGET) }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }
    }

    private fun showTemplates() =
        show {
            val scope = rememberCoroutineScope()
            CategoryTemplatesSection(state, session, groceries, scope)
        }

    private fun snooze(month: String) = runBlocking { session.planning.snoozeTarget(BUDGET, "groceries", month) }

    private fun snoozes() =
        runBlocking {
            session.planning
                .planningStore(BUDGET)!!
                .targetSnoozes()
                .first()
        }

    private fun waitFor(text: String) =
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun waitGone(text: String) =
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(hasText(text)).fetchSemanticsNodes().isEmpty() }

    @Test
    fun snoozingShowsTheStateAndTheNoticeUndoesIt() {
        showTemplates()
        waitFor("Snooze target this month")
        composeTestRule.onNodeWithText("Snooze target this month").performClick()
        waitFor("Snoozed this month")
        assertEquals(listOf(TargetSnooze("groceries", currentMonthId())), snoozes())
        composeTestRule.onNodeWithText("Unsnooze target").assertExists()
        composeTestRule.waitUntil(5_000) { session.transactions.undoNotice != null }
        val notice = session.transactions.undoNotice!!
        assertEquals(uiText(Res.string.budget_target_snoozed_notice, "Groceries"), notice.message)

        now = 60_000
        runBlocking { notice.undo!!.invoke() }
        waitGone("Snoozed this month")
        assertEquals(emptyList(), snoozes())
        composeTestRule.onNodeWithText("Snooze target this month").assertExists()
    }

    @Test
    fun unsnoozingLetsTheTargetCountAgain() {
        snooze(currentMonthId())
        showTemplates()
        waitFor("Snoozed this month")
        now = 60_000
        composeTestRule.onNodeWithText("Unsnooze target").performClick()
        waitGone("Snoozed this month")
        assertEquals(emptyList(), snoozes())
    }

    @Test
    fun aSnoozeFromAnotherMonthHasNoEffectAndReadOnlyHidesTheAction() {
        snooze("2020-01")
        state.lockEditing = true
        showTemplates()
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasText("Apply to", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitUntil(5_000) { session.planning.targetSnoozes.isNotEmpty() }
        assertEquals(listOf(TargetSnooze("groceries", "2020-01")), snoozes())
        assertEquals(emptySet(), session.planning.snoozedTargets("2020-01"))
        composeTestRule.onNodeWithText("Snoozed this month").assertDoesNotExist()
        composeTestRule.onNodeWithText("Snooze target this month").assertDoesNotExist()
    }

    @Test
    fun theBudgetRowMarksASnoozedTarget() {
        show { BudgetCategoryCard(state, groceries.copy(targetSnoozed = true), compact = false) {} }
        composeTestRule.onNodeWithContentDescription("Target snoozed this month").assertExists()
    }

    @Test
    fun changeHistoryNamesTheCategoryAndMonth() {
        snooze(currentMonthId())
        show { ChangeHistoryScreen(state, session) }
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasText("Snoozed target for Groceries in", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun category() =
        BudgetRecordEntity(
            budgetId = BUDGET,
            recordType = "category",
            recordId = "groceries",
            remoteJson = """{"id":"groceries","name":"Groceries","note":"#template 400"}""",
            remoteRevision = null,
            localJson = null,
            localDeleted = false,
            remoteDeleted = false,
            syncGeneration = "1",
            recordDate = null,
            accountId = null,
            categoryId = null,
            payeeId = null,
            amountMinor = null,
            budgetMonth = null,
            displayName = "Groceries",
        )

    private companion object {
        const val BUDGET = "budget-1"
    }
}
