package app.tandemforactual.ui.feature.retirement

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.PensionEstimate
import app.tandemforactual.data.planning.RetirementOutlook
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.RetirementTargets
import app.tandemforactual.data.planning.RrspInputs
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import app.tandemforactual.data.regions.us.pension.SocialSecurity
import app.tandemforactual.data.regions.us.retirement.k401.K401
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.numberFieldText
import app.tandemforactual.ui.pressNumber
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val BUDGET = "number-fields"

@RunWith(RobolectricTestRunner::class)
class RetirementNumberFieldsTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val session = databases.track(TandemMobileSession(TandemApiClient(), databases.open(), { 1_000L }))
    private val observing = databases.scope()
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private var backs = 0
    private var opened by mutableIntStateOf(0)
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = { backs++ }, backToList = {})

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { key(opened) { content() } }
        }
    }

    private fun syncProfiles(profiles: List<RetirementProfile>) {
        with(session.planning) { observing.observe(BUDGET) }
        runBlocking {
            session.planning.saveRetirementProfiles(BUDGET, profiles)
            withTimeout(5_000) { while (session.planning.retirementProfiles.toSet() != profiles.toSet()) delay(10) }
        }
    }

    private fun fieldText(label: String) = composeTestRule.numberFieldText(label)

    @Test
    fun theEmployerMatchKeepsEveryDecimalAndReopensTheSame() {
        syncProfiles(listOf(RetirementProfile(K401.id)))
        show { MatchEditorScreen(state, navigation, session) }

        composeTestRule.onNodeWithText("50% of the first 6% of pay").performClick()
        composeTestRule.pressNumber("Employer adds (%)", "5.25")
        composeTestRule.pressNumber("You plan to contribute", "7.5")
        composeTestRule.pressNumber("Your yearly salary", "80000.5")
        composeTestRule.pressNumber("Yearly match cap", "1500.5")
        composeTestRule.onNodeWithText("Save match").performScrollTo().performClick()

        composeTestRule.waitUntil(5_000) { backs == 1 }
        composeTestRule.waitUntil(5_000) {
            session.planning.retirementProfiles
                .firstOrNull()
                ?.contributionBasisPoints == 750
        }
        val saved = session.planning.retirementProfiles.first()
        assertEquals(8_000_050L, saved.salaryMinor)
        assertEquals(150_050L, saved.match?.capMinor)
        assertEquals(
            525,
            saved.match
                ?.tiers
                ?.first()
                ?.rateBasisPoints,
        )

        opened++
        composeTestRule.waitForIdle()
        assertEquals("You plan to contribute (% of pay): 7.5 %", fieldText("You plan to contribute"))
        assertEquals("Your yearly salary (\$): 80,000.50", fieldText("Your yearly salary"))
        assertEquals("Yearly match cap (\$, optional): 1,500.50", fieldText("Yearly match cap"))
        assertEquals("Employer adds (%): 5.25 %", fieldText("Employer adds (%)"))
    }

    @Test
    fun aMonthlyPublicPensionKeepsItsDecimal() {
        val profiles = listOf(RetirementProfile(K401.id, birthYear = 1965))
        with(session.planning) { observing.observe(BUDGET) }
        runBlocking {
            session.planning.saveRetirementSetup(BUDGET, listOf("US"), profiles, null)
            withTimeout(5_000) { while (session.planning.retirementProfiles != profiles) delay(10) }
        }
        show { PublicPensionsScreen(state, navigation, session) }

        composeTestRule.pressNumber("Monthly estimate at 67", "2500.5")
        composeTestRule.onNodeWithText("Save estimates").performScrollTo().performClick()

        composeTestRule.waitUntil(5_000) { backs == 1 }
        composeTestRule.waitUntil(5_000) { session.planning.pensionEstimates == listOf(PensionEstimate(SocialSecurity.ID, 250_050, 67)) }

        opened++
        composeTestRule.waitForIdle()
        assertEquals("Monthly estimate at 67: 2,500.50", fieldText("Monthly estimate at 67"))
    }

    @Test
    fun theSavingsRateKeepsItsSecondDecimalAndSaysWhereItStops() {
        var saved: RetirementTargets? = null
        var targets by mutableStateOf(RetirementTargets(hideMilestones = true))
        show {
            RetirementTargetsSheet(true, targets, null, "USD", SaveState(enabled = true, running = false), {}, { saved = it })
        }

        composeTestRule.pressNumber("Target savings rate (%)", "5.255")
        composeTestRule.onNodeWithText("Up to 2 decimals here.").assertExists()
        assertEquals("Target savings rate (%): 5.25 %", fieldText("Target savings rate"))
        composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.waitUntil(5_000) { saved != null }
        assertEquals(525, saved?.targetSavingsRateBasisPoints)

        targets = assertNotNull(saved)
        opened++
        composeTestRule.waitForIdle()
        assertEquals("Target savings rate (%): 5.25 %", fieldText("Target savings rate"))
    }

    @Test
    fun theAssumptionsKeepTheirDecimalsWhenSavedAndOpenedAgain() {
        var saved: RetirementOutlook? = null
        var outlook by mutableStateOf<RetirementOutlook?>(null)
        show {
            RetirementOutlookSheet(true, outlook, 40, null, SaveState(enabled = true, running = false), {}, { saved = it })
        }

        composeTestRule.pressNumber("Yearly spending in retirement", "40000.5")
        composeTestRule.pressNumber("Average yearly return", "7.25")
        composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.waitUntil(5_000) { saved != null }
        assertEquals(4_000_050L, saved?.yearlySpendingMinor)
        assertEquals(725, saved?.returnBasisPoints)

        outlook = saved
        opened++
        composeTestRule.waitForIdle()
        assertEquals("Yearly spending in retirement: 40,000.50", fieldText("Yearly spending in retirement"))
        assertEquals("Average yearly return: 7.25 %", fieldText("Average yearly return"))
    }

    @Test
    fun theRoomFiguresKeepTheirDecimalsWhenSavedAndOpenedAgain() {
        val year = platformTodayIsoDate().take(4).toInt()
        syncProfiles(listOf(RetirementProfile(Rrsp.id, rrspInputs = mapOf(year - 1 to RrspInputs(8_000_000)))))
        show { RrspRoomScreen(state, navigation, session) }

        composeTestRule.pressNumber("Earned income in ${year - 1}", "100000.5")
        composeTestRule.onNodeWithText("Save").performScrollTo().performClick()

        composeTestRule.waitUntil(5_000) { backs == 1 }
        composeTestRule.waitUntil(5_000) {
            session.planning.retirementProfiles
                .first()
                .rrspInputs[year]
                ?.earnedIncomeMinor == 10_000_050L
        }

        opened++
        composeTestRule.waitForIdle()
        assertEquals("Earned income in ${year - 1}: 100,000.50", fieldText("Earned income in ${year - 1}"))
    }

    @Test
    fun aCurrencyWithoutDecimalsTakesWholeUnitsAndHasNoDecimalKey() {
        var saved: RetirementTargets? = null
        val yen = BudgetDisplaySettings("JPY", "¥", 0, "comma-dot", false, "before", false)
        show {
            RetirementTargetsSheet(
                true,
                RetirementTargets(
                    hideMilestones = true,
                ),
                yen,
                "JPY",
                SaveState(enabled = true, running = false),
                {},
                {
                    saved =
                        it
                },
            )
        }

        composeTestRule.pressNumber("Target savings rate", "10")
        composeTestRule.pressNumber("Yearly salary", "9000000")
        composeTestRule.onNodeWithContentDescription("Decimal separator").assertDoesNotExist()
        composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.waitUntil(5_000) { saved != null }
        assertEquals(900_000_000L, saved?.salaryMinor)
    }

    @Test
    fun aPlanLimitKeepsItsDecimalWhenSavedAndOpenedAgain() {
        syncProfiles(listOf(RetirementProfile(K401.id)))
        show { PlanLimitsScreen(state, navigation, session) }
        val name = RetirementPlans.byId(K401.id)!!.displayName

        composeTestRule.pressNumber("$name limit for", "23000.5")
        composeTestRule.onNodeWithText("Save limits").performScrollTo().performClick()

        composeTestRule.waitUntil(5_000) { backs == 1 }
        composeTestRule.waitUntil(5_000) {
            session.planning.retirementProfiles
                .first()
                .limitOverrides.values
                .contains(2_300_050L)
        }

        opened++
        composeTestRule.waitForIdle()
        assertEquals("23,000.50", fieldText("$name limit for").substringAfterLast(": "))
    }
}
