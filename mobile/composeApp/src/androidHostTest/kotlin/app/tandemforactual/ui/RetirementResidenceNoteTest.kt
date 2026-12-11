package app.tandemforactual.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.JurisdictionPeriod
import app.tandemforactual.data.planning.PeriodKind
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.regions.Region
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.retirement.RetirementScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RetirementResidenceNoteTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
    private val observing = databases.scope()
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private fun showEuPlanLivingIn(region: Region) {
        val profiles = listOf(RetirementProfile("eu-occupational-pension"))
        with(session.planning) { observing.observe(BUDGET) }
        runBlocking {
            session.planning.saveRetirementProfiles(BUDGET, profiles)
            session.planning.saveJurisdictionPeriods(BUDGET, listOf(JurisdictionPeriod("p1", PeriodKind.RESIDENCE, region, "2020-01")))
            withTimeout(5_000) {
                while (session.planning.retirementProfiles != profiles || session.planning.jurisdictionPeriods.isEmpty()) delay(10)
            }
        }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                RetirementScreen(state, navigation, session, emptyList())
            }
        }
        composeTestRule.onNodeWithText("EUROPEAN UNION").assertExists()
    }

    private fun notLivingHereNotes() = composeTestRule.onAllNodesWithText(NOT_LIVING_HERE, substring = true).fetchSemanticsNodes().size

    @Test
    fun livingInPolandCountsAsLivingInTheEu() {
        showEuPlanLivingIn(Region.PL)
        assertEquals(0, notLivingHereNotes())
    }

    @Test
    fun livingOutsideTheEuSaysSo() {
        showEuPlanLivingIn(Region.US)
        assertEquals(1, notLivingHereNotes())
    }

    private companion object {
        const val BUDGET = "budget-1"
        const val NOT_LIVING_HERE = "You don’t live here now."
    }
}
