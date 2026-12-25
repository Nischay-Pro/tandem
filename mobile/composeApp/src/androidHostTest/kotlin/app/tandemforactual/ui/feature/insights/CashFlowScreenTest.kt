package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.readScheduleActionQueue
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.OVERDUE_DATE
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CashFlowScreenTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val checking = LiveAccountSummary("checking", "Checking", 10_000, AccountKind.BANK, false)

    private val opened = mutableListOf<String>()

    private val database = databases.open()

    private val repository = LocalBudgetRepository(database) { 1_000L }

    private val state = AppState().apply { selectedBudgetId = BUDGET }

    private fun navigation() =
        AppNavigation(
            open = {},
            openSchedule = { opened.add(it) },
            reset = {},
            replaceTop = {},
            newTransaction = {},
            selectTab = {},
            back = {},
            backToList = {},
        )

    private fun schedule(
        id: String,
        name: String,
        next: String,
    ) = LiveScheduleSummary(id, name, next, "\"$next\"", "checking", "Checking", null, -1_000, null, "is", true)

    private fun showCashFlow(schedules: List<LiveScheduleSummary>) {
        runBlocking {
            repository.applyFullSnapshot(
                budgetId = BUDGET,
                generation = "generation-1",
                cursor = "cursor-1",
                expectedCheckpoint = null,
                records =
                    listOf(
                        RemoteBudgetRecord(BUDGET, "transaction", "txn-1", "revision-1", """{"id":"txn-1"}""", "generation-1"),
                    ),
            )
            AppPreferencesStore(database).putValue(
                "internal:budget-cache-owner-v1",
                """{"serverUrl":"https://old.example.test","principalId":"principal-old"}""",
            )
        }
        val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CashFlowScreen(state, session, navigation(), listOf(checking), schedules)
            }
        }
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(hasText("60 days")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun showOverdueRent() =
        showCashFlow(
            listOf(
                schedule("rent", "Rent", OVERDUE_DATE),
                schedule("gym", "Gym", ActualDates.addDays(platformTodayIsoDate(), 5)),
            ),
        )

    private fun awaitMonthsAhead() {
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasText("Expected in 6 months")).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** The months-ahead card appears above the payments once it's worked out, so a tap before that can miss its row. */
    private fun openRent() {
        awaitMonthsAhead()
        composeTestRule
            .onNodeWithText("Rent")
            .performScrollTo()
            .assertHasClickAction()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Post now").assertExists()
    }

    private fun awaitQueued(): OutboxOperationEntity {
        composeTestRule.waitUntil(5_000) { runBlocking { repository.readScheduleActionQueue() }.isNotEmpty() }
        return runBlocking { repository.readScheduleActionQueue() }.single()
    }

    private fun OutboxOperationEntity.expectedNextDate(): String? =
        Json
            .parseToJsonElement(patchJson)
            .jsonObject["expectedNextDate"]
            ?.jsonPrimitive
            ?.content

    private fun awaitSheetClosed() {
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(hasText("Post now")).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun todaysBalanceIsTheCountingModulesOnBudgetTotal() {
        showCashFlow(emptyList())

        composeTestRule.onNodeWithText("Today ${formatCurrency(0, null)} across 1 on-budget account").assertExists()
    }

    @Test
    fun shorteningTheHorizonClearsAPointPickedBeyondIt() {
        showCashFlow(emptyList())

        composeTestRule.onNodeWithText("90 days").performClick()
        val chart = composeTestRule.onNodeWithContentDescription("Projected balance for the next 90 days")
        chart.performSemanticsAction(SemanticsActions.SetProgress) { action ->
            assertTrue(action(80f))
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("30 days").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("In 30 days").assertExists()
    }

    @Test
    fun theMonthsAheadProjectionSwitchesHorizons() {
        showCashFlow(listOf(schedule("gym", "Gym", ActualDates.addDays(platformTodayIsoDate(), 5))))

        awaitMonthsAhead()
        composeTestRule.onNodeWithText("24 months").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Expected in 24 months").assertExists()
        composeTestRule.onNodeWithText("There isn’t a full month of history yet, so only schedules are projected.").assertExists()
    }

    @Test
    fun tappingAnOverduePaymentOpensItsActionsRightHereAndPostsIt() {
        showOverdueRent()

        composeTestRule.onNodeWithText("Gym").assertHasNoClickAction()
        openRent()
        composeTestRule.onNodeWithText("Post now").performClick()

        val queued = awaitQueued()
        assertEquals("rent" to "post", queued.recordId to queued.action)
        assertEquals(OVERDUE_DATE, queued.expectedNextDate())
        awaitSheetClosed()
        assertTrue(opened.isEmpty())
    }

    @Test
    fun anOverduePaymentCanBeSkippedFromCashFlow() {
        showOverdueRent()

        openRent()
        composeTestRule.onNodeWithText("Skip next date").performClick()

        val queued = awaitQueued()
        assertEquals("rent" to "skip", queued.recordId to queued.action)
        assertEquals(OVERDUE_DATE, queued.expectedNextDate())
        awaitSheetClosed()
    }

    @Test
    fun editingFromTheSheetOpensTheScheduleEditor() {
        showOverdueRent()

        openRent()
        composeTestRule.onNodeWithText("Edit schedule").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf("rent"), opened)
        assertEquals("rent", state.pendingScheduleEditId)
        awaitSheetClosed()
    }

    @Test
    fun deletingFromTheSheetAsksFirstThenQueuesIt() {
        showOverdueRent()

        openRent()
        composeTestRule.onNodeWithText("Delete").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Delete schedule?").assertExists()
        composeTestRule.onNodeWithText("Delete").performClick()

        val queued = awaitQueued()
        assertEquals("rent" to "delete", queued.recordId to queued.action)
        awaitSheetClosed()
    }

    @Test
    fun anOpenSheetSurvivesTheDisplayCurrencyChanging() {
        showOverdueRent()
        openRent()

        state.budgetDisplaySettings = BudgetDisplaySettings("EUR", "€", 2, null, false, "before", false)
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(hasText("60 days")).fetchSemanticsNodes().isNotEmpty() }

        composeTestRule.onNodeWithText("Post now").assertExists()
    }

    @Test
    fun theMonthsAheadCardAlwaysHoldsItsPlace() {
        showOverdueRent()

        val holding = hasContentDescription("Loading") or hasText("Expected in 6 months")
        assertTrue(composeTestRule.onAllNodes(holding).fetchSemanticsNodes().isNotEmpty())
        awaitMonthsAhead()
    }
}
