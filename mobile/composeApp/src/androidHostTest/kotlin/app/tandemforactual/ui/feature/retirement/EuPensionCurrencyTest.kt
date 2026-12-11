package app.tandemforactual.ui.feature.retirement

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextReplacement
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.PensionEstimate
import app.tandemforactual.data.planning.PlanningSettings
import app.tandemforactual.data.planning.RetirementOutlook
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.regions.eu.retirement.occupational.OccupationalPension
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.newPlanningTestDatabase
import kotlin.test.AfterTest
import kotlin.test.Test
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
class EuPensionCurrencyTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val database = newPlanningTestDatabase()
    private val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
    private val observing = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val state =
        AppState().apply {
            selectedBudgetId = BUDGET
            budgetDisplaySettings = BudgetDisplaySettings("PLN", "zł", 2, "space-comma", false, "after", true)
        }
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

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

    @Test
    fun euStatePensionIsShownAndCountedInTheBudgetCurrency() {
        val estimate = PensionEstimate("eu-state-pension", 300_000, 65)
        val outlook = RetirementOutlook(65, 95, 4_000_000, 0, 600, 1_200, 250)
        with(session.planning) { observing.observe(BUDGET) }
        runBlocking {
            session.planning.savePensionEstimates(BUDGET, mapOf(estimate.pensionId to estimate))
            session.planning.saveRetirementOutlook(BUDGET, outlook)
            withTimeout(5_000) {
                while (session.planning.pensionEstimates != listOf(estimate) || session.planning.retirementOutlook != outlook) delay(10)
            }
        }
        val profiles = listOf(RetirementProfile(OccupationalPension.id, birthYear = 1980))
        show {
            RetirementOutlookCard(state, session, emptyList(), profiles, 2026)
            PublicPensionsSummary(session, "PLN", false) {}
        }

        composeTestRule.onNodeWithText("PLN 3,000 a month").assertExists()
        composeTestRule.onNodeWithText("Add a rate for", substring = true).assertDoesNotExist()
    }

    @Test
    fun anEstimateWithoutAStartAgeWaitsForTheAge() {
        session.planning.settings = PlanningSettings(listOf("EU"))
        show { PublicPensionsScreen(state, navigation, session) }

        val fields = composeTestRule.onAllNodes(hasSetTextAction())
        fields[1].performTextReplacement("3000")
        composeTestRule.onNodeWithText("Enter the age it starts at to save this estimate.").assertExists()
        composeTestRule.onNodeWithText("Save estimates").assertIsNotEnabled()
        fields[0].performTextReplacement("65")
        composeTestRule.onNodeWithText("Enter the age it starts at to save this estimate.").assertDoesNotExist()
        composeTestRule.onNodeWithText("Save estimates").assertIsEnabled()
    }

    private companion object {
        const val BUDGET = "budget-1"
    }
}
