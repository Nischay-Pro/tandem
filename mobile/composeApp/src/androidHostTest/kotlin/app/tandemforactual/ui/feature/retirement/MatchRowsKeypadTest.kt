package app.tandemforactual.ui.feature.retirement

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.regions.us.retirement.k401.EmployerMatch
import app.tandemforactual.data.regions.us.retirement.k401.K401
import app.tandemforactual.data.regions.us.retirement.k401.MatchBand
import app.tandemforactual.data.regions.us.retirement.k401.MatchTier
import app.tandemforactual.data.regions.us.retirement.k401.Vesting
import app.tandemforactual.data.regions.us.retirement.k401.VestingStep
import app.tandemforactual.ui.TestDatabases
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
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val BUDGET = "match-rows"

@RunWith(RobolectricTestRunner::class)
class MatchRowsKeypadTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val session = databases.track(TandemMobileSession(TandemApiClient(), databases.open(), { 1_000L }))
    private val observing = databases.scope()
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private fun show(
        match: EmployerMatch,
        content: @Composable () -> Unit = { MatchEditorScreen(state, navigation, session) },
    ) {
        val profiles = listOf(RetirementProfile(K401.id, match = match))
        with(session.planning) { observing.observe(BUDGET) }
        runBlocking {
            session.planning.saveRetirementProfiles(BUDGET, profiles)
            withTimeout(5_000) { while (session.planning.retirementProfiles.toSet() != profiles.toSet()) delay(10) }
        }
        composeTestRule.setContent { TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() } }
    }

    private fun rate(index: Int) = composeTestRule.numberFieldText("Employer adds (%)", index)

    private fun removeTier(index: Int) {
        composeTestRule
            .onAllNodes(hasContentDescription("Remove tier") and hasClickAction())[index]
            .performScrollTo()
            .performClick()
    }

    private val three =
        EmployerMatch(
            listOf(
                MatchTier(10_000, MatchBand.PERCENT_OF_SALARY, 300),
                MatchTier(5_000, MatchBand.AMOUNT, 200_000),
                MatchTier(2_500, MatchBand.PERCENT_OF_SALARY, 100),
            ),
        )

    @Test
    fun removingAnEarlierTierKeepsTheOpenFieldOnItsOwnTier() {
        show(three)
        composeTestRule.pressNumber("Employer adds (%)", "", index = 1)
        removeTier(0)
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasContentDescription("7") and hasClickAction()).performClick()

        assertEquals("Employer adds (%): 7 %", rate(0))
        assertEquals("Employer adds (%): 25 %", rate(1))
    }

    @Test
    fun aSumWaitingOnATierIsWorkedOutOnThatTierWhenAnEarlierTierGoes() {
        show(three)
        composeTestRule.pressNumber("Of the next (\$)", "15+")
        removeTier(0)
        composeTestRule.waitForIdle()

        assertEquals("Of the next (\$): 0.15", composeTestRule.numberFieldText("Of the next (\$)"))
        assertEquals("Employer adds (%): 50 %", rate(0))
        assertEquals("Employer adds (%): 25 %", rate(1))
        assertEquals("Of the next (% of pay): 1 %", composeTestRule.numberFieldText("Of the next (% of pay)"))
    }

    @Test
    fun removingTheTierWithTheSumWaitingLeavesTheOthersAsTheyWere() {
        show(three)
        composeTestRule.pressNumber("Of the next (\$)", "15+")
        removeTier(1)
        composeTestRule.waitForIdle()

        assertEquals("Employer adds (%): 100 %", rate(0))
        assertEquals("Employer adds (%): 25 %", rate(1))
        assertEquals("Of the next (% of pay): 3 %", composeTestRule.numberFieldText("Of the next (% of pay)", 0))
        assertEquals("Of the next (% of pay): 1 %", composeTestRule.numberFieldText("Of the next (% of pay)", 1))
    }

    @Test
    fun aPresetReplacesTheTiersAndLeavesNoStaleDigits() {
        show(three)
        composeTestRule.pressNumber("Employer adds (%)", "", index = 2)
        composeTestRule.onNodeWithText("50% of the first 6% of pay").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals("Employer adds (%): 50 %", rate(0))
    }

    @Test
    fun removingAnEarlierVestingStepKeepsTheOpenFieldOnItsOwnStep() {
        show(EmployerMatch(three.tiers, vesting = Vesting(listOf(VestingStep(1, 2_000), VestingStep(2, 5_000), VestingStep(3, 10_000)))))
        composeTestRule.pressNumber("After (years)", "", index = 1)
        composeTestRule
            .onAllNodes(hasContentDescription("Remove step") and hasClickAction())[0]
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasContentDescription("9") and hasClickAction()).performClick()

        assertEquals("After (years): 9", composeTestRule.numberFieldText("After (years)", 0))
        assertEquals("After (years): 3", composeTestRule.numberFieldText("After (years)", 1))
    }

    @Test
    fun switchingATiersUnitClearsItsSizeInsteadOfCarryingTheNumberOver() {
        show(EmployerMatch(listOf(MatchTier(10_000, MatchBand.PERCENT_OF_SALARY, 300))))
        assertEquals("Of the next (% of pay): 3 %", composeTestRule.numberFieldText("Of the next (% of pay)"))

        composeTestRule.onNodeWithText("Dollar amount").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertTrue("Empty" in composeTestRule.numberFieldText("Of the next (\$)"))
        composeTestRule.onNodeWithText("% of pay").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue("Empty" in composeTestRule.numberFieldText("Of the next (% of pay)"))
    }
}
