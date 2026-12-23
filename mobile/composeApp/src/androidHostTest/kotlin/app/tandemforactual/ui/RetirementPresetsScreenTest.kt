package app.tandemforactual.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.PlanningSettings
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.RoomStart
import app.tandemforactual.data.planning.UkAllowanceInputs
import app.tandemforactual.data.regions.au.pension.AuAgePension
import app.tandemforactual.data.regions.au.retirement.nonconcessional.AuSuperNonConcessional
import app.tandemforactual.data.regions.au.retirement.superannuation.AuSuper
import app.tandemforactual.data.regions.global.pension.PublicPensions
import app.tandemforactual.data.regions.uk.pension.UkStatePension
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.ui.core.format.platformDeviceSeparators
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.templates.moneyDisplay
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.retirement.PlanLimitsScreen
import app.tandemforactual.ui.feature.retirement.PublicPensionsScreen
import app.tandemforactual.ui.feature.retirement.defaultStartAge
import app.tandemforactual.ui.feature.retirement.planMoney
import app.tandemforactual.ui.feature.retirement.planMoneyExact
import app.tandemforactual.ui.pressNumber
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RetirementPresetsScreenTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
    private val observing = databases.scope()
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private var backs = 0

    private fun shown(hundredths: Long) = moneyDisplay(hundredths, 2, platformDeviceSeparators())

    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = { backs++ }, backToList = {})

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }
    }

    private fun syncProfiles(profiles: List<RetirementProfile>) {
        with(session.planning) { observing.observe(BUDGET) }
        runBlocking {
            session.planning.saveRetirementProfiles(BUDGET, profiles)
            withTimeout(5_000) { while (session.planning.retirementProfiles.toSet() != profiles.toSet()) delay(10) }
        }
    }

    @Test
    fun ukAllowanceFieldsSaveTheTaperAndReliefMethod() {
        syncProfiles(listOf(RetirementProfile(UkPension.id)))
        show { PlanLimitsScreen(state, navigation, session) }

        composeTestRule.pressNumber("Threshold income for", "30000000")
        composeTestRule.pressNumber("Adjusted income for", "30000000")
        composeTestRule.onNodeWithText("Relief at source").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("Relief at source").assertIsSelected()
        composeTestRule.onNodeWithText("£40,000", substring = true).assertExists()
        composeTestRule.onNodeWithText("Save limits").performScrollTo().performClick()

        composeTestRule.waitUntil(5_000) { backs == 1 }
        composeTestRule.waitUntil(5_000) {
            session.planning.retirementProfiles
                .firstOrNull()
                ?.ukAllowance != null
        }
        val year = UkPension.planYear(platformTodayIsoDate())
        val expected = UkAllowanceInputs(year, 30_000_000, 30_000_000, reliefAtSource = true)
        assertEquals(
            expected,
            session.planning.retirementProfiles
                .first()
                .ukAllowance,
        )
    }

    @Test
    fun unusedSuperCapCarriedForwardIsSavedForThisFinancialYear() {
        syncProfiles(listOf(RetirementProfile(AuSuper.id)))
        show { PlanLimitsScreen(state, navigation, session) }

        composeTestRule.onNodeWithText("myGov shows this", substring = true).assertExists()
        composeTestRule.pressNumber("Unused concessional cap carried forward", "500000")
        composeTestRule.onNodeWithText("Save limits").performScrollTo().performClick()

        composeTestRule.waitUntil(5_000) { backs == 1 }
        val start = RoomStart(AuSuper.planYear(platformTodayIsoDate()), 500_000)
        composeTestRule.waitUntil(5_000) {
            session.planning.retirementProfiles
                .firstOrNull()
                ?.roomStart == start
        }
    }

    @Test
    fun totalSuperBalanceAndDeductionClaimAreSavedOnEverySuperPlanForThisFinancialYear() {
        val year = AuSuper.planYear(platformTodayIsoDate())
        val older = mapOf(year - 3 to 100_000L)
        syncProfiles(
            listOf(
                RetirementProfile(AuSuper.id, deductionClaims = older),
                RetirementProfile(AuSuperNonConcessional.id, deductionClaims = older),
            ),
        )
        show { PlanLimitsScreen(state, navigation, session) }

        composeTestRule.onNodeWithText("Tandem works this out from your linked super accounts", substring = true).assertExists()
        composeTestRule.pressNumber("Total super balance on 30 June", "190000000")
        composeTestRule.pressNumber("Personal contributions you’ll claim", "300000", index = 0)
        composeTestRule.pressNumber("Personal contributions you’ll claim", "500000", index = 1)
        composeTestRule.onNodeWithText("Save limits").performScrollTo().performClick()

        composeTestRule.waitUntil(5_000) { backs == 1 }
        val entered = RoomStart(year, 190_000_000)
        val claims = older + mapOf(year - 1 to 300_000L, year to 500_000L)
        composeTestRule.waitUntil(5_000) {
            val saved = session.planning.retirementProfiles
            saved.size == 2 && saved.all { it.superBalance == entered && it.deductionClaims == claims }
        }
    }

    @Test
    fun ukStatePensionFillsTheMonthlyAmountFromQualifyingYears() {
        session.planning.settings = PlanningSettings(listOf("UK", "EU"))
        session.planning.retirementProfiles = listOf(RetirementProfile(UkPension.id, birthYear = 1990))
        show { PublicPensionsScreen(state, navigation, session) }

        composeTestRule.onNodeWithText("Monthly estimate at 68").assertExists()
        composeTestRule.onNodeWithText("Qualifying years on your record").assertExists()
        composeTestRule.pressNumber("Qualifying years on your record", "35")
        val year = UkPension.planYear(platformTodayIsoDate())
        val monthly = UkStatePension.monthly(UkStatePension.weekly(year, 35))
        composeTestRule.onNodeWithContentDescription("Monthly estimate at 68: ${shown(monthly)}", substring = true).assertExists()
        composeTestRule.onNodeWithText("Starts at age").assertExists()
        composeTestRule.onNodeWithText("Monthly estimate").assertExists()
    }

    @Test
    fun agePensionFillsTheFullRate() {
        session.planning.settings = PlanningSettings(listOf("AU"))
        show { PublicPensionsScreen(state, navigation, session) }

        composeTestRule.onNodeWithText("Use the couple rate").performScrollTo().performClick()
        val rate = AuAgePension.rateOn(platformTodayIsoDate())
        val couple = AuAgePension.monthly(rate.coupleEachMinor)
        composeTestRule
            .onNodeWithContentDescription(
                "Monthly estimate",
                substring = true,
            ).assertContentDescriptionContains(shown(couple), substring = true)
        composeTestRule.onNodeWithText("Use the single rate").performScrollTo().performClick()
        composeTestRule
            .onNodeWithContentDescription(
                "Monthly estimate",
                substring = true,
            ).assertContentDescriptionContains(shown(AuAgePension.monthly(rate.singleMinor)), substring = true)
        assertEquals(1, composeTestRule.onAllNodesWithText("Age Pension").fetchSemanticsNodes().size)
    }

    @Test
    fun startAgesAndAmountsFollowTheCountry() {
        val uk = PublicPensions.byId(UkStatePension.ID)!!
        assertEquals(67, defaultStartAge(uk, 1970))
        assertEquals(67, defaultStartAge(uk, null))
        assertNull(defaultStartAge(PublicPensions.byId("eu-state-pension")!!, 1970))
        assertEquals("£241.30", planMoneyExact(24_130, "GBP"))
        assertEquals("A$1,135.40", planMoneyExact(113_540, "AUD"))
        assertEquals("€2,100", planMoney(210_000, "EUR"))
    }
}
