package app.tandemforactual.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.PensionEstimate
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.SpouseBenefit
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.us.pension.SocialSecurity
import app.tandemforactual.data.regions.us.retirement.k401.K401
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.retirement.PublicPensionsSummary
import app.tandemforactual.ui.feature.retirement.planMoney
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
class SocialSecuritySpousalSummaryTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val database = newPlanningTestDatabase()
    private val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
    private val observing = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @AfterTest
    fun close() {
        observing.cancel()
        database.close()
    }

    private fun save(
        own: PensionEstimate,
        spouse: SpouseBenefit,
    ) {
        val profiles = listOf(RetirementProfile(K401.id, birthYear = 1965))
        with(session.planning) { observing.observe(BUDGET) }
        runBlocking {
            session.planning.saveRetirementSetup(BUDGET, listOf("US"), profiles, MaritalStatus.MARRIED)
            withTimeout(5_000) {
                while (session.planning.retirementProfiles != profiles || session.planning.maritalStatus != MaritalStatus.MARRIED) delay(10)
            }
            session.planning.savePensionEstimates(BUDGET, mapOf(SocialSecurity.ID to own))
            session.planning.saveSpouseBenefit(BUDGET, spouse)
            withTimeout(5_000) {
                while (session.planning.spouseBenefit != spouse || session.planning.pensionEstimates != listOf(own)) delay(10)
            }
        }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                PublicPensionsSummary(session, "USD", hideAmounts = false, onOpen = {})
            }
        }
    }

    @Test
    fun withNoOwnBenefitTheSummaryShowsTheSpousalPartFromWhenItStarts() {
        save(PensionEstimate(SocialSecurity.ID, 0, 62), SpouseBenefit(240_000, 1968))

        composeTestRule.onAllNodesWithText("Social Security").assertCountEquals(1)
        composeTestRule.onNodeWithText("From age 65, with the spousal part").assertExists()
        composeTestRule.onNodeWithText("${planMoney(100_000, "USD")} a month").assertExists()
    }

    @Test
    fun aLaterSpousalPartGetsItsOwnRowWithTheNewTotal() {
        save(PensionEstimate(SocialSecurity.ID, 56_000, 62), SpouseBenefit(240_000, 1968))
        val later = SocialSecurity.spousal(56_000, 62, 1965, 240_000, 1968)

        composeTestRule.onAllNodesWithText("Social Security").assertCountEquals(2)
        composeTestRule.onNodeWithText("From age 62").assertExists()
        composeTestRule.onNodeWithText("${planMoney(56_000, "USD")} a month").assertExists()
        composeTestRule.onNodeWithText("From age 65, with the spousal part").assertExists()
        composeTestRule.onNodeWithText("${planMoney(later.totalMinor, "USD")} a month").assertExists()
        assertEquals(
            listOf(PensionEstimate(SocialSecurity.ID, 56_000, 62), PensionEstimate(SocialSecurity.ID, later.topUpMinor, 65)),
            session.planning.pensionIncomes,
        )
    }

    @Test
    fun withYourOwnBenefitOnlyThereIsOneRow() {
        save(PensionEstimate(SocialSecurity.ID, 150_000, 67), SpouseBenefit(240_000, 1975))

        composeTestRule.onAllNodesWithText("Social Security").assertCountEquals(1)
        composeTestRule.onNodeWithText("From age 67").assertExists()
        composeTestRule.onNodeWithText("${planMoney(150_000, "USD")} a month").assertExists()
        composeTestRule.onNodeWithText("with the spousal part", substring = true).assertDoesNotExist()
    }

    private companion object {
        const val BUDGET = "budget-1"
    }
}
