package app.tandemforactual.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.Household
import app.tandemforactual.data.planning.HouseholdPerson
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.RrspInputs
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.household.HouseholdSetupScreen
import app.tandemforactual.ui.feature.retirement.MatchEditorScreen
import app.tandemforactual.ui.feature.retirement.PlanLimitsScreen
import app.tandemforactual.ui.feature.retirement.PublicPensionsScreen
import app.tandemforactual.ui.feature.retirement.RrspRoomScreen
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlanningFormSavesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val database = newPlanningTestDatabase()
    private val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
    private val observing = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private var backs = 0
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = { backs++ }, backToList = {})

    @AfterTest
    fun close() {
        observing.cancel()
        database.close()
    }

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }
    }

    private fun household(vararg names: String) =
        Household(names.mapIndexed { index, name -> HouseholdPerson("p${index + 1}", name, 0) }, emptyMap(), emptySet())

    private fun syncHousehold(household: Household) {
        runBlocking {
            session.planning.saveHousehold(BUDGET, household)
            withTimeout(5_000) { while (session.planning.household != household) delay(10) }
        }
    }

    @Test
    fun readOnlyModeDisablesRetirementSaves() {
        state.lockEditing = true
        session.planning.retirementProfiles = listOf(RetirementProfile(Rrsp.id, rrspInputs = RrspInputs(5_000_000)))
        show {
            PublicPensionsScreen(state, navigation, session)
            PlanLimitsScreen(state, navigation, session)
            MatchEditorScreen(state, navigation, session)
            RrspRoomScreen(state, navigation, session)
        }

        listOf("Save estimates", "Save limits", "Save match", "Save").forEach {
            composeTestRule.onNodeWithText(it).assertIsNotEnabled()
        }
        composeTestRule.onNodeWithText("Use the yearly limits instead").assertIsNotEnabled()
    }

    @Test
    fun usingTheYearlyLimitsAsksFirst() {
        val profile = RetirementProfile(Rrsp.id, rrspInputs = RrspInputs(5_000_000))
        session.planning.retirementProfiles = listOf(profile)
        show { RrspRoomScreen(state, navigation, session) }

        composeTestRule.onNodeWithText("Use the yearly limits instead").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Use the yearly limits?").assertExists()
        composeTestRule.onNodeWithText("Keep my figures").performClick()
        composeTestRule.runOnIdle { assertEquals(0, backs) }
        assertEquals(listOf(profile), session.planning.retirementProfiles)
    }

    @Test
    fun aRefusedHouseholdSaveKeepsTheFormOpen() {
        session.setReadOnlyMode(true)
        show { HouseholdSetupScreen(state, session, navigation, emptyList(), emptyList()) }

        composeTestRule.onAllNodes(hasSetTextAction())[0].performTextReplacement("Alex")
        composeTestRule.onNodeWithText("Save").performScrollTo().performClick()

        composeTestRule.waitUntil(5_000) { session.transactions.undoNotice != null }
        composeTestRule.runOnIdle { assertEquals(0, backs) }
        composeTestRule.onNode(hasSetTextAction() and hasText("Alex")).assertExists()
        assertEquals(0, runBlocking { session.planning.backupRecords(BUDGET) }?.size)
    }

    @Test
    fun aSyncedHouseholdChangeKeepsTheDraft() {
        with(session.planning) { observing.observe(BUDGET) }
        syncHousehold(household("Alex", "Sam"))
        show { HouseholdSetupScreen(state, session, navigation, emptyList(), emptyList()) }

        composeTestRule.onNode(hasSetTextAction() and hasText("Alex")).performTextReplacement("Alexandra")
        syncHousehold(household("Alex", "Samuel"))
        composeTestRule.waitForIdle()

        composeTestRule.onNode(hasSetTextAction() and hasText("Alexandra")).assertExists()
        assertEquals(0, composeTestRule.onAllNodesWithText("Samuel").fetchSemanticsNodes().size)

        composeTestRule.onNodeWithText("Save").performScrollTo().performClick()
        composeTestRule.waitUntil(5_000) { backs == 1 }
        composeTestRule.waitUntil(5_000) { session.planning.household == household("Alexandra", "Sam") }
    }

    private companion object {
        const val BUDGET = "budget-1"
    }
}
