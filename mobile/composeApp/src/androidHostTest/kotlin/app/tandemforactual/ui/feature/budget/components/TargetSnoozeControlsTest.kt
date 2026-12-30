package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.planning.TargetSnooze
import app.tandemforactual.data.planning.targetSnoozes
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.SESSION
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.format.currentMonthId
import app.tandemforactual.ui.core.format.named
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
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import java.util.concurrent.CountDownLatch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TargetSnoozeControlsTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private var now = 1_000L
    private val session = TandemMobileSession(TandemApiClient(), database, { now }).apply { categoryRecords = listOf(category()) }
    private val observing = databases.scope()
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private val groceries = LiveCategorySummary("groceries", "Groceries", 40_000, -10_000, 30_000)

    private fun show(content: @Composable () -> Unit) {
        with(session.planning) { observing.observe(BUDGET) }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }
    }

    private fun showTemplates(shown: TandemMobileSession = session) =
        show {
            val scope = rememberCoroutineScope()
            CategoryTemplatesSection(state, shown, groceries, scope)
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

    /** The page shows a save before its coroutine has let go of the planning lock, which every test shares. */
    private fun waitForTheSaveToEnd(saving: TandemMobileSession) =
        composeTestRule.waitUntil(5_000) { saving.transactions.undoNotice != null }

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
        assertEquals(uiText(Res.string.budget_target_snoozed_notice, named("Groceries")), notice.message)

        now = 60_000
        runBlocking { notice.undo!!.invoke() }
        waitGone("Snoozed this month")
        assertEquals(emptyList(), snoozes())
        composeTestRule.onNodeWithText("Snooze target this month").assertExists()
    }

    /** A signed-in session whose look at where the templates are kept waits for [answer], then fails. */
    private fun sessionAnsweringOn(answer: CountDownLatch): TandemMobileSession {
        val http = HttpClient(MockEngine { respond("""{"status":"ok","data":{}}""", HttpStatusCode.OK) })
        val client = TandemApiClient(http = http, budgetFiles = HeldBudgetFiles(answer))
        runBlocking { client.restoreStoredSession(SESSION) }
        return TandemMobileSession(client, database, { now }).apply { categoryRecords = listOf(category()) }
    }

    private class HeldBudgetFiles(
        private val answer: CountDownLatch,
    ) : ActualBudgetFiles {
        override fun sealedKeyInfo(budgetId: String): String? {
            answer.await()
            error("No copy")
        }

        override fun open(budgetId: String): ActualDatabase? = null

        override fun install(
            budgetId: String,
            bytes: ByteArray,
        ): ActualDatabase = error("No copy")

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

    @Test
    fun theSnoozeButtonAppearsOnlyWhereItStays() {
        val answer = CountDownLatch(1)
        val held = sessionAnsweringOn(answer)
        with(held.planning) { observing.observe(BUDGET) }
        showTemplates(held)
        try {
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("Snooze target this month").assertDoesNotExist()
        } finally {
            answer.countDown()
        }
        waitFor("Snooze target this month")
        composeTestRule.onNodeWithText("Snooze target this month").performClick()
        waitFor("Snoozed this month")
        waitForTheSaveToEnd(held)
    }

    @Test
    fun unsnoozingLetsTheTargetCountAgain() {
        snooze(currentMonthId())
        showTemplates()
        waitFor("Snoozed this month")
        now = 60_000
        composeTestRule.onNodeWithText("Unsnooze target").performClick()
        waitGone("Snoozed this month")
        waitForTheSaveToEnd(session)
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
}
