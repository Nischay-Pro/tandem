package app.tandemforactual.ui

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.RoomStart
import app.tandemforactual.data.planning.RrspInputs
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.ca.retirement.tfsa.Tfsa
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.retirement.RrspRoomScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RrspRoomYearsTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
    private val observing = databases.scope()
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private var backs = 0
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = { backs++ }, backToList = {})
    private val year = platformTodayIsoDate().take(4).toInt()
    private val lastYears = mapOf(year - 1 to RrspInputs(8_000_000))

    private fun showWith(profiles: List<RetirementProfile>) {
        with(session.planning) { observing.observe(BUDGET) }
        runBlocking {
            session.planning.saveRetirementProfiles(BUDGET, profiles)
            withTimeout(5_000) { while (session.planning.retirementProfiles.toSet() != profiles.toSet()) delay(10) }
        }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { RrspRoomScreen(state, navigation, session) }
        }
    }

    private fun saved(planId: String) = session.planning.retirementProfiles.first { it.planId == planId }

    @Test
    fun theFiguresAreSavedForTheYearPicked() {
        showWith(listOf(RetirementProfile(Rrsp.id, rrspInputs = lastYears)))

        composeTestRule.onNodeWithText("RRSP room for ${year - 1}").performClick()
        composeTestRule.onNode(hasSetTextAction() and hasText("80000")).performTextReplacement("100000")
        composeTestRule.onNodeWithText("Save").performScrollTo().performClick()

        composeTestRule.waitUntil(5_000) { backs == 1 }
        composeTestRule.waitUntil(5_000) { saved(Rrsp.id).rrspInputs == mapOf(year - 1 to RrspInputs(10_000_000)) }
    }

    @Test
    fun savingOtherRoomLeavesLastYearsRrspFiguresAlone() {
        showWith(listOf(RetirementProfile(Rrsp.id, rrspInputs = lastYears), RetirementProfile(Tfsa.id)))

        composeTestRule.onAllNodes(hasSetTextAction())[3].performTextReplacement("7500")
        composeTestRule.onNodeWithText("Save").performScrollTo().performClick()

        composeTestRule.waitUntil(5_000) { backs == 1 }
        composeTestRule.waitUntil(5_000) { saved(Tfsa.id).roomStart == RoomStart(year, 750_000) }
        assertEquals(lastYears, saved(Rrsp.id).rrspInputs)
    }

    private companion object {
        const val BUDGET = "budget-1"
    }
}
