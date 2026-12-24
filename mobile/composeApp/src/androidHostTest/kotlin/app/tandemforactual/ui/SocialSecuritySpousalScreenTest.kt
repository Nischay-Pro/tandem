package app.tandemforactual.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.PensionEstimate
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.SpouseBenefit
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.us.pension.SocialSecurity
import app.tandemforactual.data.regions.us.retirement.k401.K401
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.retirement.PublicPensionsScreen
import app.tandemforactual.ui.feature.retirement.PublicPensionsSummary
import app.tandemforactual.ui.feature.retirement.planMoney
import app.tandemforactual.ui.feature.sync.extensionFieldLabel
import app.tandemforactual.ui.feature.sync.extensionNoun
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_history_field_spouse_benefit
import app.tandemforactual.ui.generated.resources.sync_history_field_spouse_birth_year
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_spouse_benefit
import app.tandemforactual.ui.pressNumber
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
class SocialSecuritySpousalScreenTest {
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

    private fun setUp(status: MaritalStatus) {
        val profiles = listOf(RetirementProfile(K401.id, birthYear = 1965))
        with(session.planning) { observing.observe(BUDGET) }
        runBlocking {
            session.planning.saveRetirementSetup(BUDGET, listOf("US"), profiles, status)
            withTimeout(5_000) {
                while (session.planning.retirementProfiles != profiles || session.planning.maritalStatus != status) delay(10)
            }
        }
    }

    @Test
    fun aMarriedPersonSeesTheirOwnBenefitToppedUp() {
        setUp(MaritalStatus.MARRIED)
        show { PublicPensionsScreen(state, navigation, session) }

        composeTestRule.onNodeWithText("Spousal benefit").performScrollTo().assertExists()
        composeTestRule.pressNumber("Monthly estimate at 67", "80000")
        composeTestRule.pressNumber("Spouse’s monthly benefit at full retirement age", "240000")
        composeTestRule.pressNumber("Spouse’s birth year", "1968")
        composeTestRule.onNodeWithText("Their full retirement age is 67", substring = true).performScrollTo().assertExists()
        composeTestRule.onNode(hasText("Expected a month at 67", substring = true)).performScrollTo().assertExists()
        composeTestRule.onNode(hasText(planMoney(40_000, "USD"))).assertExists()
        composeTestRule.onNode(hasText(planMoney(120_000, "USD"))).assertExists()
        composeTestRule.onNode(hasText("in full at your full retirement age", substring = true)).assertExists()

        composeTestRule
            .onNodeWithText("Start at 62")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("Start at 62").assertIsSelected()
        composeTestRule.onNodeWithText("Monthly estimate at 62").performScrollTo().assertExists()
        composeTestRule.onNode(hasText("Expected a month at 62", substring = true)).performScrollTo().assertExists()
        composeTestRule.onNodeWithText("Spousal part").assertDoesNotExist()
        composeTestRule.onNode(hasText("reduced for starting 24 months before", substring = true)).performScrollTo().assertExists()
        val later = SocialSecurity.spousal(80_000, 62, 1965, 240_000, 1968)
        composeTestRule
            .onNodeWithText(
                "Your spouse can file from 62, in 2030, when you’re 65. From then the spousal part adds about " +
                    "${planMoney(later.topUpMinor, "USD")} a month, for ${planMoney(later.totalMinor, "USD")} in all.",
            ).performScrollTo()
            .assertExists()
        composeTestRule.onNodeWithText("Save estimates").performScrollTo().performClick()

        composeTestRule.waitUntil(5_000) { backs == 1 }
        composeTestRule.waitUntil(5_000) {
            session.planning.spouseBenefit == SpouseBenefit(240_000, 1968) &&
                session.planning.pensionEstimates == listOf(PensionEstimate(SocialSecurity.ID, 80_000, 62))
        }
        assertEquals(listOf(PensionEstimate(SocialSecurity.ID, 80_000, 62)), session.planning.expectedPensions)
        assertEquals(
            listOf(PensionEstimate(SocialSecurity.ID, 80_000, 62), PensionEstimate(SocialSecurity.ID, later.topUpMinor, 65)),
            session.planning.pensionIncomes,
        )
    }

    @Test
    fun withNoOwnRecordTheSpousalPartIsStillSaved() {
        setUp(MaritalStatus.MARRIED_SEPARATELY)
        show { PublicPensionsScreen(state, navigation, session) }

        composeTestRule.pressNumber("Spouse’s monthly benefit at full retirement age", "240000")
        composeTestRule.onNode(hasText("Your own benefit", substring = true)).performScrollTo().assertExists()
        composeTestRule.onNodeWithText("Save estimates").performScrollTo().performClick()

        composeTestRule.waitUntil(5_000) { backs == 1 }
        composeTestRule.waitUntil(5_000) { session.planning.pensionEstimates == listOf(PensionEstimate(SocialSecurity.ID, 0, 67)) }
        assertEquals(
            120_000,
            session.planning.expectedPensions
                .single()
                .monthlyMinor,
        )
    }

    @Test
    fun theSummaryShowsTheToppedUpAmount() {
        setUp(MaritalStatus.MARRIED)
        runBlocking {
            session.planning.savePensionEstimates(BUDGET, mapOf(SocialSecurity.ID to PensionEstimate(SocialSecurity.ID, 80_000, 67)))
            session.planning.saveSpouseBenefit(BUDGET, SpouseBenefit(240_000, null))
            withTimeout(5_000) { while (session.planning.spouseBenefit == null || session.planning.pensionEstimates.isEmpty()) delay(10) }
        }
        show { PublicPensionsSummary(session, "USD", hideAmounts = false, onOpen = {}) }

        composeTestRule.onNodeWithText("${planMoney(120_000, "USD")} a month").assertExists()
    }

    @Test
    fun singlePeopleAreNotAskedAboutASpouse() {
        setUp(MaritalStatus.SINGLE)
        show { PublicPensionsScreen(state, navigation, session) }

        composeTestRule.onNodeWithText("Monthly estimate at 67").assertExists()
        composeTestRule.onNodeWithText("Spousal benefit").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Monthly estimate at 67:", substring = true).assertExists()
        composeTestRule.onNodeWithContentDescription("Spouse’s monthly benefit", substring = true).assertDoesNotExist()
    }

    @Test
    fun changeHistoryNamesTheSpouseBenefit() {
        assertEquals(Res.plurals.sync_history_noun_ext_spouse_benefit, extensionNoun(SpouseBenefit.TYPE))
        assertEquals(Res.string.sync_history_field_spouse_benefit, extensionFieldLabel(SpouseBenefit.MONTHLY))
        assertEquals(Res.string.sync_history_field_spouse_birth_year, extensionFieldLabel(SpouseBenefit.BIRTH_YEAR))
    }
}
