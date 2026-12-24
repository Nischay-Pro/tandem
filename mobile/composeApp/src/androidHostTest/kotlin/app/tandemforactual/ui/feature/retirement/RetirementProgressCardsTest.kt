package app.tandemforactual.ui.feature.retirement

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.data.planning.RetirementTargets
import app.tandemforactual.data.planning.SavingWhatIf
import app.tandemforactual.data.planning.SavingsMilestone
import app.tandemforactual.data.planning.SavingsRate
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_milestone_needs
import app.tandemforactual.ui.generated.resources.retirement_milestone_needs_birth_year
import app.tandemforactual.ui.generated.resources.retirement_milestone_needs_salary
import app.tandemforactual.ui.pressNumber
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RetirementProgressCardsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val hidden = AppState().apply { privacyModeEnabled = true }

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }
    }

    @Test
    fun theGlanceNamesEachBandInWordsWithThePercent() {
        var view by mutableStateOf<GlanceView>(GlanceView.Result(90, 95, null))
        var opened = 0
        show { GlanceCard(hidden, view) { opened++ } }

        composeTestRule.onNodeWithText("On track").assertExists()
        composeTestRule.onNodeWithText("Chance your savings last to age 95").assertExists()
        composeTestRule.onNodeWithContentDescription("90% chance your savings last to age 95: On track").assertExists()

        view = GlanceView.Result(72, 95, null)
        composeTestRule.onNodeWithText("Close").assertExists()
        composeTestRule.onNodeWithContentDescription("72% chance your savings last to age 95: Close").assertExists()

        view = GlanceView.Result(40, 90, SavingWhatIf(35_000, 48))
        composeTestRule.onNodeWithText("Needs attention").assertExists()
        composeTestRule.onNodeWithContentDescription("40% chance your savings last to age 90: Needs attention").assertExists()
        composeTestRule.onNodeWithText("Saving ••• more a month brings this to about 48%.").assertExists()
        composeTestRule.onNodeWithText("Needs attention").performClick()
        composeTestRule.waitUntil(5_000) { opened == 1 }
    }

    @Test
    fun theGlanceAsksForWhatItNeeds() {
        var view by mutableStateOf<GlanceView>(GlanceView.NeedsBirthYear)
        var opened = 0
        show { GlanceCard(hidden, view) { opened++ } }

        composeTestRule.onNodeWithText("Add your birth year in retirement setup to see whether you’re on track.").assertExists()
        view = GlanceView.Running
        composeTestRule.onNodeWithText("Running the simulation…").assertExists()
        view = GlanceView.NotSetUp
        composeTestRule.onNodeWithText("Enter a few assumptions to see whether your savings are likely to last.").assertExists()
        composeTestRule.onNodeWithText("Set up").performClick()
        composeTestRule.waitUntil(5_000) { opened == 1 }
    }

    @Test
    fun theSavingsRateMasksMoneyButKeepsPercents() {
        var rate by mutableStateOf<SavingsRate?>(null)
        var edits = 0
        show { SavingsRateCard(rate, 1_500, hideAmounts = true) { edits++ } }

        composeTestRule.onNodeWithText("Add your yearly salary to see your savings rate.").performClick()
        composeTestRule.waitUntil(5_000) { edits == 1 }

        rate = SavingsRate(800_000, 250_000, 10_000_000, "USD")
        composeTestRule.onNodeWithText("10.5%").assertExists()
        composeTestRule.onNodeWithText("Target 15%").assertExists()
        composeTestRule.onNodeWithText("••• from you and ••• from your employer, of a ••• salary").assertExists()
    }

    @Test
    fun milestonesShowMultiplesAndMaskTheBalance() {
        var hides = 0
        show { MilestoneCard(hidden, SavingsMilestone(40, 240, 300), 12_000_000, "USD") { hides++ } }

        composeTestRule.onNodeWithText("2.4× your salary").assertExists()
        composeTestRule.onNodeWithText("About 3.0× by age 40").assertExists()
        composeTestRule.onNodeWithText("••• saved in the accounts linked to your plans").assertExists()
        composeTestRule.onNodeWithText("Hide savings by age").performClick()
        composeTestRule.waitUntil(5_000) { hides == 1 }
    }

    @Test
    fun savingsByAgeAsksOnlyForWhatIsMissing() {
        assertEquals(Res.string.retirement_milestone_needs, milestoneNeeds(ageKnown = false, salaryKnown = false))
        assertEquals(Res.string.retirement_milestone_needs_salary, milestoneNeeds(ageKnown = true, salaryKnown = false))
        assertEquals(Res.string.retirement_milestone_needs_birth_year, milestoneNeeds(ageKnown = false, salaryKnown = true))
    }

    @Test
    fun setupCountsACountryStepBeforeOneIsChosen() {
        assertEquals(listOf(3, 3, 4), (0..2).map(::setupStepCount))
    }

    @Test
    fun theTargetSheetSavesTheTypedRateAndSalary() {
        var saved: RetirementTargets? = null
        show {
            RetirementTargetsSheet(
                visible = true,
                targets = RetirementTargets(hideMilestones = true),
                settings = null,
                salaryCurrency = "USD",
                saving = SaveState(enabled = true, running = false),
                onDismiss = {},
                onSave = { saved = it },
            )
        }

        composeTestRule.pressNumber("Target savings rate", "")
        composeTestRule.onNodeWithContentDescription("Delete last digit").performClick()
        composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.onNodeWithText("Enter a target from 0 to 100% and a salary above zero.").assertExists()
        assertNull(saved)

        composeTestRule.pressNumber("Target savings rate", "12.5")
        composeTestRule.pressNumber("Yearly salary", "8000000")
        composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.waitUntil(5_000) { saved != null }
        assertEquals(RetirementTargets(1_250, 8_000_000, hideMilestones = true, salaryCurrency = "USD"), saved)
    }

    @Test
    fun typedTargetsNeedAReadableRateAndAPositiveSalary() {
        val targets = RetirementTargets(salaryMinor = 5_000_000)
        assertEquals(RetirementTargets(2_000, null), typedTargets(targets, "20", null, "USD"))
        assertNull(typedTargets(targets, null, null, "USD"))
        assertNull(typedTargets(targets, "15", "0", "USD"))
        assertEquals("15%", percentText(1_500))
        assertEquals("10.5%", percentText(1_050))
        assertEquals("12.55%", percentText(1_255))
        assertEquals("10.05%", percentText(1_005))
        assertEquals("2.5", multipleText(245))
        assertEquals("10.0", multipleText(1_000))
    }
}
