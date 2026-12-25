package app.tandemforactual.ui.feature.planning

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.app.sampleScreenContext
import app.tandemforactual.ui.app.screenRegistry
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.planningInputs
import app.tandemforactual.ui.core.state.updatePlanningInputs
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.numberFieldText
import app.tandemforactual.ui.pressNumber
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GoalTimelineInputsTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val session = databases.track(TandemMobileSession(TandemApiClient(), databases.open(), { 1_000L }))
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private val boat = SavingsGoal("boat", "Boat", 500_000, "USD", categoryId = "gifts")
    private var shown by mutableStateOf(true)

    @After
    fun stopSessionWork() = runBlocking { session.stopWork() }

    private fun monthWithGifts(balance: Long) =
        LiveBudgetMonthSummary(
            null,
            null,
            null,
            null,
            listOf(LiveCategoryGroupSummary("fun", "Fun", listOf(LiveCategorySummary("gifts", "Gifts", 0, 0, balance)))),
        )

    private fun show(ready: String = "Add a monthly amount") {
        runBlocking { session.planning.saveSavingsGoal(BUDGET, boat) }
        with(session.planning) { databases.scope().observe(BUDGET) }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                if (shown) {
                    screenRegistry.getValue(AppRoute.GOAL_TIMELINE)(
                        sampleScreenContext(AppRoute.GOAL_TIMELINE, state, session, currentBudgetMonth = monthWithGifts(156_000)),
                    )
                }
            }
        }
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText(ready).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun theMonthlyAmountIsKeptAfterLeaving() {
        show()
        composeTestRule.pressNumber("Each month", "20000")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Add a monthly amount").assertDoesNotExist()

        shown = false
        composeTestRule.waitForIdle()
        shown = true
        composeTestRule.waitForIdle()
        assertEquals(20_000L, state.parseAmountMinorUnits(state.planningInputs.goalMonthly.orEmpty()))
        assertEquals("Each month: 200.00", composeTestRule.numberFieldText("Each month"))
        composeTestRule.onNodeWithText("Goal reached by").assertExists()
        composeTestRule.onNodeWithText("Add a monthly amount").assertDoesNotExist()
    }

    @Test
    fun anAmountStoredInTheOldFormStillReadsRight() {
        state.updatePlanningInputs { copy(goalMonthly = "200") }
        show("Goal reached by")
        assertEquals("Each month: 200.00", composeTestRule.numberFieldText("Each month"))
        composeTestRule.onNodeWithText("Add a monthly amount").assertDoesNotExist()
    }

    @Test
    fun progressCountsThisMonthWhateverBudgetShows() {
        show()
        composeTestRule.onNodeWithText("${state.formatCurrency(344_000)} to go across 1 goal").assertExists()
    }

    @Test
    fun goalsFillInTheOrderTheyWereMovedToThenByDate() {
        val trip = SavingsGoal("trip", "Trip", 1, "USD", targetDate = "2027-06-01")
        val car = SavingsGoal("car", "Car", 1, "USD", targetDate = "2027-01-01")
        val goals = listOf(boat, trip, car)
        assertEquals(listOf(car, trip, boat), goals.inFundingOrder(emptyList()))
        assertEquals(listOf(trip, car, boat), goals.inFundingOrder(listOf("trip", "gone")))
    }
}
